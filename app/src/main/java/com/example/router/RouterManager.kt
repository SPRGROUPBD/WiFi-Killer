package com.example.router

import com.example.data.db.RouterEntity
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WiFiKillerRepository
import com.example.data.db.WifiBand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Coordinates modular RouterAdapter instances without exposing or logging raw credentials.
 */
class RouterManager(
    private val repository: WiFiKillerRepository,
    val networkDiscovery: NetworkDiscoveryService
) {
    private val adapters: Map<RouterIntegrationType, RouterAdapter> = mapOf(
        RouterIntegrationType.OPENWRT_UBUS to OpenWrtUbusAdapter(networkDiscovery),
        RouterIntegrationType.MIKROTIK_API to MikroTikRouterOsAdapter(networkDiscovery),
        RouterIntegrationType.TENDA_LOCAL to TendaLocalAdapter(networkDiscovery),
        RouterIntegrationType.TPLINK_LOCAL to TpLinkLocalAdapter(networkDiscovery),
        RouterIntegrationType.CUSTOM_HTTP_API to CustomCompatibleApiAdapter(networkDiscovery)
    )

    fun adapterFor(type: RouterIntegrationType): RouterAdapter =
        adapters.getValue(type)

    fun toConfig(router: RouterEntity): RouterConfig {
        val decryptedPassword = repository.decryptRouterPassword(router)
        return RouterConfig(
            id = router.id,
            routerName = router.routerName,
            routerIp = router.routerIP,
            port = router.port,
            useHttps = router.useHttps,
            username = router.username,
            password = decryptedPassword,
            integrationType = router.integrationType,
            customOffEndpoint = router.customOffEndpoint,
            customOnEndpoint = router.customOnEndpoint,
            allowRemoteManagement = false
        )
    }

    fun toRemoteConfig(router: RouterEntity): RouterConfig? {
        if (!router.remoteManagementEnabled) return null
        val host = router.remoteHost.trim()
        if (host.isEmpty() || !networkDiscovery.isValidRemoteHost(host)) return null
        val port = router.remotePort.takeIf { it in 1..65535 } ?: if (router.remoteUseHttps) 443 else 8888
        val decryptedPassword = repository.decryptRouterPassword(router)
        return RouterConfig(
            id = router.id,
            routerName = router.routerName,
            routerIp = host,
            port = port,
            useHttps = router.remoteUseHttps,
            username = router.username,
            password = decryptedPassword,
            integrationType = router.integrationType,
            customOffEndpoint = router.customOffEndpoint,
            customOnEndpoint = router.customOnEndpoint,
            allowRemoteManagement = true
        )
    }

    suspend fun testConnection(config: RouterConfig): RouterConnectionResult =
        adapterFor(config.integrationType).testConnection(config)

    suspend fun getStatus(router: RouterEntity): RouterRadioStatus {
        val adapter = adapterFor(router.integrationType)
        val lanStatus = adapter.getStatus(toConfig(router))
        if (lanStatus.authenticated) return lanStatus

        val remoteCfg = toRemoteConfig(router) ?: return lanStatus
        val remoteStatus = adapter.getStatus(remoteCfg)
        return if (remoteStatus.authenticated || (!lanStatus.reachable && remoteStatus.reachable)) {
            remoteStatus
        } else {
            lanStatus
        }
    }

    suspend fun setWifiEnabled(
        router: RouterEntity,
        enabled: Boolean,
        bands: Set<WifiBand>
    ): RouterOperationResult {
        val adapter = adapterFor(router.integrationType)
        val lanResult = adapter.setWifiEnabled(toConfig(router), enabled, bands)
        if (lanResult.success) return lanResult

        val remoteCfg = toRemoteConfig(router) ?: return lanResult
        val remoteResult = adapter.setWifiEnabled(remoteCfg, enabled, bands)
        return if (remoteResult.success) {
            remoteResult.copy(routerStatusSummary = "${remoteResult.routerStatusSummary} via Remote Web")
        } else {
            RouterOperationResult(
                success = false,
                verifiedStateEnabled = remoteResult.verifiedStateEnabled ?: lanResult.verifiedStateEnabled,
                routerStatusSummary = remoteResult.routerStatusSummary,
                errorMessage = "LAN failed (${lanResult.errorMessage ?: lanResult.routerStatusSummary}). Remote failed (${remoteResult.errorMessage ?: remoteResult.routerStatusSummary}).",
                unsupportedReason = remoteResult.unsupportedReason ?: lanResult.unsupportedReason
            )
        }
    }

    suspend fun checkCompatibility(config: RouterConfig): CompatibilityReport =
        adapterFor(config.integrationType).checkCompatibility(config)

    suspend fun installNativeSchedule(
        router: RouterEntity,
        windows: List<PrayerWifiWindowSpec>
    ): NativeScheduleResult =
        adapterFor(router.integrationType).installNativeSchedule(toConfig(router), windows)

    suspend fun detectRouterBrand(
        routerIp: String,
        port: Int = 80,
        useHttps: Boolean = false
    ): RouterBrandProbeResult = withContext(Dispatchers.IO) {
        val trimmed = routerIp.trim()
        if (!networkDiscovery.isSafeLocalOrPrivateHost(trimmed)) {
            return@withContext RouterBrandProbeResult(
                reachable = false,
                isPublicIpError = true,
                detectedBrand = "Public / WAN IP",
                suggestedType = RouterIntegrationType.TENDA_LOCAL,
                suggestedPort = 80,
                suggestedUseHttps = false,
                detail = "$trimmed is not a local LAN IP. Use your Wi-Fi gateway IP (e.g. 192.168.0.1 or 192.168.1.1)."
            )
        }

        val mikrotikApiOpen = networkDiscovery.probeTcpPort(trimmed, 8728, timeoutMs = 800)
        if (mikrotikApiOpen) {
            return@withContext RouterBrandProbeResult(
                reachable = true,
                detectedBrand = "MikroTik RouterOS",
                suggestedType = RouterIntegrationType.MIKROTIK_API,
                suggestedPort = 8728,
                suggestedUseHttps = false,
                detail = "Detected MikroTik RouterOS API service on $trimmed:8728."
            )
        }

        val candidateEndpoints = buildList {
            if (port in 1..65535 && port != 8728 && port != 8729) {
                add(port to useHttps)
                if (useHttps) add(port to false)
            }
            add(80 to false)
            add(8080 to false)
            add(443 to true)
            add(8443 to true)
        }.distinct()

        val client = networkDiscovery.newOkHttpBuilder(trimmed, connectTimeoutSec = 3, readTimeoutSec = 4)
            .followRedirects(true)
            .build()

        var matchedEndpoint: Triple<Int, Boolean, Pair<String, String>>? = null
        var reachablePort: Pair<Int, Boolean>? = null

        for ((candPort, candHttps) in candidateEndpoints) {
            if (!networkDiscovery.probeTcpPort(trimmed, candPort, timeoutMs = 1200)) continue
            if (reachablePort == null) reachablePort = candPort to candHttps

            val scheme = if (candHttps) "https" else "http"
            val defaultPort = if (candHttps) 443 else 80
            val portSuffix = if (candPort == defaultPort) "" else ":$candPort"
            val base = "$scheme://$trimmed$portSuffix"

            // Check OpenWrt /ubus JSON-RPC first
            val ubusDetected = runCatching {
                val req = Request.Builder()
                    .url("$base/ubus")
                    .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string()?.trimStart().orEmpty()
                    resp.isSuccessful && body.startsWith("{") && body.contains("jsonrpc")
                }
            }.getOrDefault(false)

            if (ubusDetected) {
                return@withContext RouterBrandProbeResult(
                    reachable = true,
                    detectedBrand = "OpenWrt (ubus RPC)",
                    suggestedType = RouterIntegrationType.OPENWRT_UBUS,
                    suggestedPort = candPort,
                    suggestedUseHttps = candHttps,
                    detail = "Detected active OpenWrt /ubus JSON-RPC endpoint at $base/ubus."
                )
            }

            val landing = runCatching {
                val req = Request.Builder().url("$base/").get().build()
                client.newCall(req).execute().use { resp ->
                    val serverHeader = resp.header("Server").orEmpty()
                    val body = resp.body?.string().orEmpty()
                    serverHeader to body
                }
            }.getOrNull()

            if (landing != null) {
                matchedEndpoint = Triple(candPort, candHttps, landing)
                break
            }
        }

        if (matchedEndpoint == null) {
            val checkedDesc = candidateEndpoints.take(3).joinToString { "${it.first}" }
            return@withContext RouterBrandProbeResult(
                reachable = false,
                detectedBrand = "Unreachable",
                suggestedType = RouterIntegrationType.TENDA_LOCAL,
                suggestedPort = reachablePort?.first ?: 80,
                suggestedUseHttps = false,
                detail = "No router web admin port ($checkedDesc) responded at $trimmed. Ensure your phone is connected to the router Wi-Fi."
            )
        }

        val (httpPort, foundHttps, landing) = matchedEndpoint
        val scheme = if (foundHttps) "https" else "http"
        val defaultPort = if (foundHttps) 443 else 80
        val portSuffix = if (httpPort == defaultPort) "" else ":$httpPort"
        val base = "$scheme://$trimmed$portSuffix"

        val server = landing.first.lowercase()
        val html = landing.second
        val lower = html.lowercase()
        val title = Regex("""<title>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)?.trim()?.take(60).orEmpty()

        when {
            lower.contains("openwrt") || lower.contains("luci") -> RouterBrandProbeResult(
                reachable = true,
                detectedBrand = title.ifBlank { "OpenWrt / LuCI" },
                suggestedType = RouterIntegrationType.OPENWRT_UBUS,
                suggestedPort = httpPort,
                suggestedUseHttps = foundHttps,
                detail = "Detected OpenWrt LuCI interface ($title) at $base."
            )
            lower.contains("mikrotik") || lower.contains("routeros") -> RouterBrandProbeResult(
                reachable = true,
                detectedBrand = title.ifBlank { "MikroTik RouterOS" },
                suggestedType = RouterIntegrationType.MIKROTIK_API,
                suggestedPort = 8728,
                suggestedUseHttps = false,
                detail = "Detected MikroTik WebFig. Enable /ip service api (port 8728) for full radio & native scheduler control."
            )
            lower.contains("tenda") || lower.contains("reasy") || lower.contains("goform") || lower.contains("/login/auth") -> RouterBrandProbeResult(
                reachable = true,
                detectedBrand = title.ifBlank { "Tenda Router" },
                suggestedType = RouterIntegrationType.TENDA_LOCAL,
                suggestedPort = httpPort,
                suggestedUseHttps = foundHttps,
                detail = "Detected Tenda web interface${if (title.isNotBlank()) " ($title)" else ""} at $base (Port $httpPort, HTTP${if (foundHttps) "S" else ""}). Enter your Tenda admin password and Verify & Save."
            )
            lower.contains("tp-link") || lower.contains("tplink") || lower.contains("archer") ||
                lower.contains("tl-wr") || lower.contains("mercusys") || lower.contains("deco") ||
                server.contains("tp-link") -> RouterBrandProbeResult(
                reachable = true,
                detectedBrand = title.ifBlank { "TP-Link Router" },
                suggestedType = RouterIntegrationType.TPLINK_LOCAL,
                suggestedPort = httpPort,
                suggestedUseHttps = foundHttps,
                detail = "Detected TP-Link interface${if (title.isNotBlank()) " ($title)" else ""} at $base."
            )
            else -> {
                val otherBrand = when {
                    lower.contains("d-link") || lower.contains("dlink") -> "D-Link Router"
                    lower.contains("netis") -> "Netis Router"
                    lower.contains("asus") -> "ASUS Router"
                    lower.contains("huawei") -> "Huawei Router"
                    lower.contains("xiaomi") || lower.contains("miwifi") -> "Xiaomi / Mi WiFi Router"
                    lower.contains("cudy") -> "Cudy Router"
                    title.isNotBlank() -> title
                    else -> "Router Web UI"
                }
                RouterBrandProbeResult(
                    reachable = true,
                    detectedBrand = otherBrand,
                    suggestedType = RouterIntegrationType.CUSTOM_HTTP_API,
                    suggestedPort = httpPort,
                    suggestedUseHttps = foundHttps,
                    detail = "Found '$otherBrand' at $base. Stock web UI may not allow undocumented Wi-Fi toggling; use Custom Local API / Home Assistant bridge or OpenWrt if supported."
                )
            }
        }
    }
}

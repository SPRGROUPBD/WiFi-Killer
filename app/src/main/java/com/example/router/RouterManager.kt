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
            customOnEndpoint = router.customOnEndpoint
        )
    }

    suspend fun testConnection(config: RouterConfig): RouterConnectionResult =
        adapterFor(config.integrationType).testConnection(config)

    suspend fun getStatus(router: RouterEntity): RouterRadioStatus =
        adapterFor(router.integrationType).getStatus(toConfig(router))

    suspend fun setWifiEnabled(
        router: RouterEntity,
        enabled: Boolean,
        bands: Set<WifiBand>
    ): RouterOperationResult =
        adapterFor(router.integrationType).setWifiEnabled(toConfig(router), enabled, bands)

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
                detail = "$trimmed is not a local LAN IP. Use your Wi-Fi gateway IP (e.g. 192.168.0.1 or 192.168.1.1)."
            )
        }

        val httpPort = port.takeIf { it in 1..65535 && it != 8728 && it != 8729 } ?: if (useHttps) 443 else 80
        val mikrotikApiOpen = networkDiscovery.probeTcpPort(trimmed, 8728, timeoutMs = 1000)
        if (mikrotikApiOpen) {
            return@withContext RouterBrandProbeResult(
                reachable = true,
                detectedBrand = "MikroTik RouterOS",
                suggestedType = RouterIntegrationType.MIKROTIK_API,
                suggestedPort = 8728,
                detail = "Detected MikroTik RouterOS API service on $trimmed:8728."
            )
        }

        val webOpen = networkDiscovery.probeTcpPort(trimmed, httpPort, timeoutMs = 1500)
        if (!webOpen) {
            return@withContext RouterBrandProbeResult(
                reachable = false,
                detectedBrand = "Unreachable",
                suggestedType = RouterIntegrationType.TENDA_LOCAL,
                suggestedPort = httpPort,
                detail = "No router web admin port ($httpPort) responded at $trimmed. Ensure your phone is connected to the router Wi-Fi."
            )
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
        val scheme = if (useHttps) "https" else "http"
        val defaultPort = if (useHttps) 443 else 80
        val portSuffix = if (httpPort == defaultPort) "" else ":$httpPort"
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
                suggestedPort = httpPort,
                detail = "Detected active OpenWrt /ubus JSON-RPC endpoint at $base/ubus."
            )
        }

        // Inspect landing HTML & Server header
        val landing = runCatching {
            val req = Request.Builder().url("$base/").get().build()
            client.newCall(req).execute().use { resp ->
                val serverHeader = resp.header("Server").orEmpty()
                val body = resp.body?.string().orEmpty()
                serverHeader to body
            }
        }.getOrElse { "" to "" }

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
                detail = "Detected OpenWrt LuCI interface ($title)."
            )
            lower.contains("mikrotik") || lower.contains("routeros") -> RouterBrandProbeResult(
                reachable = true,
                detectedBrand = title.ifBlank { "MikroTik RouterOS" },
                suggestedType = RouterIntegrationType.MIKROTIK_API,
                suggestedPort = 8728,
                detail = "Detected MikroTik WebFig. Enable /ip service api (port 8728) for full radio & native scheduler control."
            )
            lower.contains("tenda") || lower.contains("reasy") || lower.contains("goform") || lower.contains("/login/auth") -> RouterBrandProbeResult(
                reachable = true,
                detectedBrand = title.ifBlank { "Tenda Router" },
                suggestedType = RouterIntegrationType.TENDA_LOCAL,
                suggestedPort = httpPort,
                detail = "Detected Tenda web interface${if (title.isNotBlank()) " ($title)" else ""}. Enter your Tenda admin password and verify."
            )
            lower.contains("tp-link") || lower.contains("tplink") || lower.contains("archer") ||
                lower.contains("tl-wr") || lower.contains("mercusys") || lower.contains("deco") ||
                server.contains("tp-link") -> RouterBrandProbeResult(
                reachable = true,
                detectedBrand = title.ifBlank { "TP-Link Router" },
                suggestedType = RouterIntegrationType.TPLINK_LOCAL,
                suggestedPort = httpPort,
                detail = "Detected TP-Link interface${if (title.isNotBlank()) " ($title)" else ""}. Run Compatibility Check to verify if your firmware exposes local userRpm controls."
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
                    detail = "Found '$otherBrand' at $base. Stock web UI may not allow undocumented Wi-Fi toggling; use Custom Local API / Home Assistant bridge or OpenWrt if supported."
                )
            }
        }
    }
}

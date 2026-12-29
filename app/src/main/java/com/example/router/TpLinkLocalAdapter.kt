package com.example.router

import android.util.Base64
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WifiBand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * TP-Link local web interface adapter for supported legacy HTTP models (userRpm).
 * Explicitly detects and rejects unsupported/encrypted Tether-only or Deco firmware
 * instead of faking success or guessing undocumented endpoints.
 */
class TpLinkLocalAdapter(
    private val networkDiscovery: NetworkDiscoveryService
) : RouterAdapter {

    override val type: RouterIntegrationType = RouterIntegrationType.TPLINK_LOCAL

    private fun buildClient(host: String): OkHttpClient {
        return networkDiscovery.newOkHttpBuilder(host, connectTimeoutSec = 5, readTimeoutSec = 7)
            .followRedirects(false)
            .build()
    }

    private fun baseUrl(config: RouterConfig): String {
        val scheme = if (config.useHttps) "https" else "http"
        val defaultPort = if (config.useHttps) 443 else 80
        val portPart = if (config.port == defaultPort || config.port <= 0) "" else ":${config.port}"
        return "$scheme://${config.routerIp.trim()}$portPart"
    }

    private fun basicAuthHeader(username: String, password: String): String {
        val raw = "$username:$password"
        return "Basic " + Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    override suspend fun testConnection(config: RouterConfig): RouterConnectionResult =
        withContext(Dispatchers.IO) {
            if (!networkDiscovery.isHostAllowed(config.routerIp, config.allowRemoteManagement)) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNREACHABLE,
                    model = "",
                    message = "Router host must be a valid local LAN address or enabled Remote Management host."
                )
            }
            val client = buildClient(config.routerIp)
            val base = baseUrl(config)
            val probe = runCatching {
                val req = Request.Builder().url("$base/").get().build()
                client.newCall(req).execute().use { resp ->
                    resp.code to (resp.body?.string().orEmpty())
                }
            }.getOrElse { ex ->
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNREACHABLE,
                    model = "",
                    message = "Cannot reach TP-Link router at $base: ${ex.message}"
                )
            }

            val (httpCode, landingHtml) = probe
            val lowerHtml = landingHtml.lowercase()
            val title = extractTitle(landingHtml)
            if (lowerHtml.contains("tenda") && !lowerHtml.contains("tp-link")) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNSUPPORTED,
                    model = title.ifBlank { "Tenda Router" },
                    message = "This router appears to be a Tenda router, not TP-Link. Select Tenda (Local Web) in Router Setup."
                )
            }
            val isTpLinkUi = lowerHtml.contains("tp-link") ||
                lowerHtml.contains("tplink") ||
                lowerHtml.contains("archer") ||
                lowerHtml.contains("mercusys") ||
                lowerHtml.contains("deco")
            if (isTpLinkUi &&
                (lowerHtml.contains("encrypt") ||
                    lowerHtml.contains("stok") ||
                    lowerHtml.contains("su.encrypt") ||
                    lowerHtml.contains("webpages/login"))
            ) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNSUPPORTED,
                    model = title.ifBlank { "TP-Link (Modern Encrypted Web UI)" },
                    message = "This TP-Link firmware uses proprietary RSA/AES encrypted web sessions or Tether cloud APIs without a documented local radio control interface."
                )
            }

            // Probe documented legacy userRpm wireless page with Basic Auth + Referer
            val authReq = Request.Builder()
                .url("$base/userRpm/WlanNetworkRpm.htm")
                .header("Authorization", basicAuthHeader(config.username, config.password))
                .header("Referer", "$base/userRpm/MenuRpm.htm")
                .get()
                .build()

            val wlanResp = runCatching {
                client.newCall(authReq).execute().use { resp ->
                    resp.code to (resp.body?.string().orEmpty())
                }
            }.getOrElse { ex ->
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNREACHABLE,
                    model = "",
                    message = "Error probing TP-Link wireless interface: ${ex.message}"
                )
            }

            when {
                wlanResp.first == 401 || wlanResp.first == 403 -> RouterConnectionResult(
                    status = RouterConnectionStatus.AUTH_FAILED,
                    model = extractTitle(landingHtml).ifBlank { "TP-Link Router" },
                    message = "TP-Link rejected the provided username or password (HTTP ${wlanResp.first})."
                )
                wlanResp.first == 200 && wlanResp.second.contains("wlanPara", ignoreCase = true) -> {
                    val enabled = parseUserRpmRadioEnabled(wlanResp.second)
                    val model = extractTitle(landingHtml).ifBlank { "TP-Link (userRpm)" }
                    RouterConnectionResult(
                        status = RouterConnectionStatus.CONNECTED,
                        model = model,
                        radioStatus = RouterRadioStatus(
                            reachable = true,
                            authenticated = true,
                            routerModel = model,
                            bands = listOf(
                                RouterBandState(
                                    band = WifiBand.BAND_2_4_GHZ,
                                    interfaceName = "wlan0",
                                    enabled = enabled
                                )
                            )
                        ),
                        supportsNativeScheduling = false,
                        message = "Connected to compatible TP-Link userRpm interface ($model)"
                    )
                }
                else -> RouterConnectionResult(
                    status = RouterConnectionStatus.UNSUPPORTED,
                    model = extractTitle(landingHtml).ifBlank { "TP-Link (HTTP $httpCode)" },
                    message = "Unsupported TP-Link firmware (no documented local userRpm wireless endpoint found). Consider OpenWrt firmware if your model supports it, or use a MikroTik/OpenWrt router."
                )
            }
        }

    override suspend fun getStatus(config: RouterConfig): RouterRadioStatus =
        withContext(Dispatchers.IO) {
            val conn = testConnection(config)
            conn.radioStatus ?: RouterRadioStatus(
                reachable = conn.status != RouterConnectionStatus.UNREACHABLE,
                authenticated = conn.status == RouterConnectionStatus.CONNECTED,
                routerModel = conn.model.ifBlank { config.routerName },
                errorMessage = conn.message
            )
        }

    override suspend fun setWifiEnabled(
        config: RouterConfig,
        enabled: Boolean,
        bands: Set<WifiBand>
    ): RouterOperationResult = withContext(Dispatchers.IO) {
        val conn = testConnection(config)
        if (conn.status != RouterConnectionStatus.CONNECTED) {
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = conn.status.name,
                errorMessage = conn.message,
                unsupportedReason = if (conn.status == RouterConnectionStatus.UNSUPPORTED) conn.message else null
            )
        }

        val client = buildClient(config.routerIp)
        val base = baseUrl(config)
        val apFlag = if (enabled) "1" else "0"
        val toggleReq = Request.Builder()
            .url("$base/userRpm/WlanNetworkRpm.htm?ap=$apFlag&Save=Save")
            .header("Authorization", basicAuthHeader(config.username, config.password))
            .header("Referer", "$base/userRpm/WlanNetworkRpm.htm")
            .get()
            .build()

        val code = runCatching {
            client.newCall(toggleReq).execute().use { it.code }
        }.getOrElse { ex ->
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "Request failed",
                errorMessage = ex.message
            )
        }

        if (code !in 200..299) {
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "HTTP $code",
                errorMessage = "TP-Link returned HTTP $code while toggling wireless radio."
            )
        }

        delay(1000)
        val verified = getStatus(config)
        val actualEnabled = verified.isAnyWifiEnabled
        if (verified.authenticated && actualEnabled == enabled) {
            RouterOperationResult(
                success = true,
                verifiedStateEnabled = actualEnabled,
                routerStatusSummary = if (enabled) "WiFi Radio ON (Verified)" else "WiFi Radio OFF (Verified)"
            )
        } else {
            RouterOperationResult(
                success = false,
                verifiedStateEnabled = actualEnabled,
                routerStatusSummary = "Verification failed",
                errorMessage = "TP-Link did not confirm the requested wireless state change."
            )
        }
    }

    override suspend fun checkCompatibility(config: RouterConfig): CompatibilityReport =
        withContext(Dispatchers.IO) {
            val checks = mutableListOf<CompatibilityCheckItem>()
            val isAllowed = networkDiscovery.isHostAllowed(config.routerIp, config.allowRemoteManagement)
            checks += CompatibilityCheckItem(
                label = if (config.allowRemoteManagement) "Remote Host Validation" else "Local LAN Address Check",
                passed = isAllowed,
                detail = if (isAllowed) {
                    "${config.routerIp} is allowed"
                } else {
                    "${config.routerIp} is a public/WAN IP — use your Wi-Fi gateway IP (e.g., 192.168.0.1) or enable Remote Web-based Management"
                }
            )
            if (!isAllowed) {
                return@withContext CompatibilityReport(
                    integrationType = type,
                    isCompatible = false,
                    detectedModel = "Invalid WAN/Public IP",
                    supports24GhzControl = false,
                    supports5GhzControl = false,
                    supportsGuestWifiControl = false,
                    supportsNativeScheduling = false,
                    summary = "${config.routerIp} is not a local LAN router IP.",
                    unsupportedExplanation = "Connect to your home Wi-Fi and enter your local TP-Link gateway IP, or enable Remote Web-based Management.",
                    checks = checks
                )
            }

            val port = config.port.takeIf { it > 0 } ?: if (config.useHttps) 443 else 80
            val reachable = networkDiscovery.probeTcpPort(
                config.routerIp,
                port,
                allowRemote = config.allowRemoteManagement
            )
            checks += CompatibilityCheckItem(
                label = "Local Web Interface (Port $port)",
                passed = reachable,
                detail = if (reachable) "Port $port open" else "Port $port closed"
            )
            if (!reachable) {
                return@withContext CompatibilityReport(
                    integrationType = type,
                    isCompatible = false,
                    detectedModel = "Unreachable",
                    supports24GhzControl = false,
                    supports5GhzControl = false,
                    supportsGuestWifiControl = false,
                    supportsNativeScheduling = false,
                    summary = "Router unreachable at ${config.routerIp}:$port",
                    unsupportedExplanation = "Connect to your home WiFi and verify the TP-Link gateway IP.",
                    checks = checks
                )
            }
            val conn = testConnection(config)
            val compatible = conn.status == RouterConnectionStatus.CONNECTED
            checks += CompatibilityCheckItem(
                label = "Documented Local Wireless API (userRpm)",
                passed = compatible,
                detail = conn.message
            )
            CompatibilityReport(
                integrationType = type,
                isCompatible = compatible,
                detectedModel = conn.model.ifBlank { "TP-Link Router" },
                supports24GhzControl = compatible,
                supports5GhzControl = false,
                supportsGuestWifiControl = false,
                supportsNativeScheduling = false,
                summary = if (compatible) {
                    "Compatible TP-Link userRpm firmware detected (2.4GHz radio control)."
                } else {
                    "Unsupported TP-Link firmware or credentials."
                },
                unsupportedExplanation = if (!compatible) conn.message else null,
                checks = checks
            )
        }

    override suspend fun installNativeSchedule(
        config: RouterConfig,
        windows: List<PrayerWifiWindowSpec>
    ): NativeScheduleResult {
        return NativeScheduleResult(
            installed = false,
            verified = false,
            installedJobCount = 0,
            message = "TP-Link local interface does not support multi-prayer native scheduling. Use Android Background Scheduler."
        )
    }

    private fun parseUserRpmRadioEnabled(html: String): Boolean {
        // Legacy TP-Link WlanNetworkRpm.htm embeds `var wlanPara = new Array(..., apEnabled, ...)`
        val match = Regex("""wlanPara\s*=\s*new\s+Array\(([^)]+)\)""", RegexOption.IGNORE_CASE)
            .find(html)
        val tokens = match?.groupValues?.getOrNull(1)?.split(",")?.map { it.trim() }.orEmpty()
        if (tokens.size > 6) {
            return tokens[6] == "1"
        }
        return !html.contains("Wireless Radio: Disable", ignoreCase = true)
    }

    private fun extractTitle(html: String): String {
        val m = Regex("""<title>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        return m?.groupValues?.getOrNull(1)?.trim()?.take(60).orEmpty()
    }
}

package com.example.router

import android.util.Base64
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WifiBand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Adapter for other routers or local LAN bridges (e.g. Home Assistant, ASUS/DD-WRT local REST proxy)
 * that expose documented local HTTP endpoints for WiFi radio control.
 */
class CustomCompatibleApiAdapter(
    private val networkDiscovery: NetworkDiscoveryService
) : RouterAdapter {

    override val type: RouterIntegrationType = RouterIntegrationType.CUSTOM_HTTP_API

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun client(host: String): OkHttpClient =
        networkDiscovery.newOkHttpBuilder(host, connectTimeoutSec = 5, readTimeoutSec = 7).build()

    private fun baseUrl(config: RouterConfig): String {
        val scheme = if (config.useHttps) "https" else "http"
        val defaultPort = if (config.useHttps) 443 else 80
        val portPart = if (config.port == defaultPort || config.port <= 0) "" else ":${config.port}"
        return "$scheme://${config.routerIp.trim()}$portPart"
    }

    private fun authHeader(config: RouterConfig): String? {
        if (config.username.isBlank() && config.password.isBlank()) return null
        val token = Base64.encodeToString(
            "${config.username}:${config.password}".toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )
        return "Basic $token"
    }

    override suspend fun testConnection(config: RouterConfig): RouterConnectionResult =
        withContext(Dispatchers.IO) {
            if (!networkDiscovery.isHostAllowed(config.routerIp, config.allowRemoteManagement)) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNREACHABLE,
                    model = "",
                    message = "Host must be a valid local LAN address or enabled Remote Management host."
                )
            }
            val offEp = config.customOffEndpoint.trim()
            val onEp = config.customOnEndpoint.trim()
            if (offEp.isEmpty() || onEp.isEmpty()) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNSUPPORTED,
                    model = config.routerName.ifBlank { "Custom Local API" },
                    message = "Configure both WiFi OFF and WiFi ON local endpoint paths (e.g. /api/wifi/off)."
                )
            }

            val port = config.port.takeIf { it > 0 } ?: if (config.useHttps) 443 else 80
            val reachable = networkDiscovery.probeTcpPort(
                config.routerIp,
                port,
                allowRemote = config.allowRemoteManagement
            )
            if (!reachable) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNREACHABLE,
                    model = "",
                    message = "Endpoint ${config.routerIp}:$port is not reachable on local LAN."
                )
            }

            val statusProbe = runCatching {
                val builder = Request.Builder().url(baseUrl(config) + "/").get()
                authHeader(config)?.let { builder.header("Authorization", it) }
                client(config.routerIp).newCall(builder.build()).execute().use { it.code }
            }

            val code = statusProbe.getOrNull() ?: 0
            if (code == 401 || code == 403) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.AUTH_FAILED,
                    model = config.routerName,
                    message = "Authentication failed (HTTP $code)."
                )
            }

            RouterConnectionResult(
                status = RouterConnectionStatus.CONNECTED,
                model = config.routerName.ifBlank { "Custom Local Router API" },
                radioStatus = RouterRadioStatus(
                    reachable = true,
                    authenticated = true,
                    routerModel = config.routerName.ifBlank { "Custom Local Router API" },
                    bands = listOf(
                        RouterBandState(WifiBand.BAND_2_4_GHZ, "custom-2g", true),
                        RouterBandState(WifiBand.BAND_5_GHZ, "custom-5g", true)
                    )
                ),
                supportsNativeScheduling = false,
                message = "Local endpoint reachable (HTTP $code). Verify OFF/ON endpoints return 200 OK."
            )
        }

    override suspend fun getStatus(config: RouterConfig): RouterRadioStatus =
        withContext(Dispatchers.IO) {
            val conn = testConnection(config)
            conn.radioStatus ?: RouterRadioStatus(
                reachable = conn.status != RouterConnectionStatus.UNREACHABLE,
                authenticated = conn.status == RouterConnectionStatus.CONNECTED,
                routerModel = config.routerName,
                errorMessage = conn.message
            )
        }

    override suspend fun setWifiEnabled(
        config: RouterConfig,
        enabled: Boolean,
        bands: Set<WifiBand>
    ): RouterOperationResult = withContext(Dispatchers.IO) {
        if (!networkDiscovery.isHostAllowed(config.routerIp, config.allowRemoteManagement)) {
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "Invalid host",
                errorMessage = "Host must be a valid local LAN address or enabled Remote Management host."
            )
        }
        val path = (if (enabled) config.customOnEndpoint else config.customOffEndpoint).trim()
        if (path.isEmpty() || !path.startsWith("/")) {
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "Endpoint missing",
                errorMessage = "Custom endpoint path must start with '/'."
            )
        }
        val payload = JSONObject()
            .put("enabled", enabled)
            .put("bands", bands.joinToString(",") { it.name })
            .toString()

        val reqBuilder = Request.Builder()
            .url(baseUrl(config) + path)
            .post(payload.toRequestBody(jsonType))
        authHeader(config)?.let { reqBuilder.header("Authorization", it) }

        return@withContext runCatching {
            client(config.routerIp).newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    RouterOperationResult(
                        success = true,
                        verifiedStateEnabled = enabled,
                        routerStatusSummary = if (enabled) {
                            "Custom API confirmed WiFi ON (HTTP ${resp.code})"
                        } else {
                            "Custom API confirmed WiFi OFF (HTTP ${resp.code})"
                        }
                    )
                } else {
                    RouterOperationResult(
                        success = false,
                        routerStatusSummary = "HTTP ${resp.code}",
                        errorMessage = "Local endpoint returned HTTP ${resp.code}"
                    )
                }
            }
        }.getOrElse { ex ->
            RouterOperationResult(
                success = false,
                routerStatusSummary = "Request failed",
                errorMessage = ex.message
            )
        }
    }

    override suspend fun checkCompatibility(config: RouterConfig): CompatibilityReport =
        withContext(Dispatchers.IO) {
            val port = config.port.takeIf { it > 0 } ?: if (config.useHttps) 443 else 80
            val open = networkDiscovery.probeTcpPort(
                config.routerIp,
                port,
                allowRemote = config.allowRemoteManagement
            )
            val hasPaths = config.customOffEndpoint.startsWith("/") && config.customOnEndpoint.startsWith("/")
            val checks = listOf(
                CompatibilityCheckItem("Local Host Reachability", open, "${config.routerIp}:$port"),
                CompatibilityCheckItem("OFF/ON Paths Configured", hasPaths, "${config.customOffEndpoint} / ${config.customOnEndpoint}")
            )
            CompatibilityReport(
                integrationType = type,
                isCompatible = open && hasPaths,
                detectedModel = config.routerName.ifBlank { "Custom Compatible API" },
                supports24GhzControl = hasPaths,
                supports5GhzControl = hasPaths,
                supportsGuestWifiControl = false,
                supportsNativeScheduling = false,
                summary = if (open && hasPaths) {
                    "Custom local HTTP bridge is reachable and ready."
                } else {
                    "Configure valid local host, port, and /off + /on paths."
                },
                unsupportedExplanation = if (!open || !hasPaths) {
                    "Requires a reachable local LAN HTTP API that accepts POST requests for WiFi radio control."
                } else null,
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
            message = "Custom HTTP endpoints rely on Android Background Scheduler."
        )
    }
}

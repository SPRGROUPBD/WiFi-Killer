package com.example.router

import android.util.Base64
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WifiBand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Tenda local HTTP web interface adapter for models exposing documented /login/Auth + /goform/
 * wireless endpoints (e.g. Tenda F3, N301, AC6, AC8, AC10, AC11 hardware revisions using
 * standard goform JSON endpoints).
 *
 * Only modifies wireless radio parameters (never WAN or router reboot), preserves existing SSID
 * and security fields, and honestly marks encrypted/incompatible firmware as UNSUPPORTED.
 */
class TendaLocalAdapter(
    private val networkDiscovery: NetworkDiscoveryService
) : RouterAdapter {

    override val type: RouterIntegrationType = RouterIntegrationType.TENDA_LOCAL

    private class MemoryCookieJar : CookieJar {
        private val store = ConcurrentHashMap<String, MutableList<Cookie>>()
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val list = store.getOrPut(url.host) { mutableListOf() }
            synchronized(list) {
                for (cookie in cookies) {
                    list.removeAll { it.name == cookie.name }
                    list.add(cookie)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return store[url.host]?.toList().orEmpty()
        }
    }

    private fun buildClient(host: String): OkHttpClient {
        return networkDiscovery.newOkHttpBuilder(host, connectTimeoutSec = 5, readTimeoutSec = 8)
            .cookieJar(MemoryCookieJar())
            .followRedirects(false)
            .build()
    }

    private fun baseUrl(config: RouterConfig): String {
        val scheme = if (config.useHttps) "https" else "http"
        val defaultPort = if (config.useHttps) 443 else 80
        val portPart = if (config.port == defaultPort || config.port <= 0) "" else ":${config.port}"
        return "$scheme://${config.routerIp.trim()}$portPart"
    }

    private fun fetchLandingPage(client: OkHttpClient, base: String): Pair<Int, String> {
        val req = Request.Builder().url("$base/").get().build()
        val first = client.newCall(req).execute().use { resp ->
            Triple(resp.code, resp.header("Location"), resp.body?.string().orEmpty())
        }
        val location = first.second
        if (first.first in 300..399 && !location.isNullOrBlank()) {
            val nextUrl = if (location.startsWith("http", ignoreCase = true)) {
                location
            } else {
                val path = if (location.startsWith("/")) location else "/$location"
                "$base$path"
            }
            return runCatching {
                client.newCall(Request.Builder().url(nextUrl).get().build()).execute().use { r ->
                    r.code to r.body?.string().orEmpty()
                }
            }.getOrDefault(first.first to first.third)
        }
        return first.first to first.third
    }

    override suspend fun testConnection(config: RouterConfig): RouterConnectionResult =
        withContext(Dispatchers.IO) {
            if (!networkDiscovery.isHostAllowed(config.routerIp, config.allowRemoteManagement)) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNREACHABLE,
                    model = "",
                    message = if (config.allowRemoteManagement) {
                        "${config.routerIp} is not a valid remote IP or DDNS hostname."
                    } else {
                        "${config.routerIp} is not a local LAN IP. Use your router gateway (e.g. 192.168.0.1) or enable Remote Web-based Management."
                    }
                )
            }

            val client = buildClient(config.routerIp)
            val base = baseUrl(config)
            val landing = runCatching {
                fetchLandingPage(client, base)
            }.getOrElse { ex ->
                val hint80 = if (!config.allowRemoteManagement && (config.useHttps || config.port != 80)) {
                    if (networkDiscovery.probeTcpPort(config.routerIp, 80, timeoutMs = 1000)) {
                        " Your router IS responding on HTTP Port 80 — turn OFF 'Use HTTPS' and set Port to 80."
                    } else ""
                } else ""
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNREACHABLE,
                    model = "",
                    message = "Cannot reach Tenda router at $base: ${ex.message}.$hint80"
                )
            }

            val (httpCode, landingHtml) = landing
            val title = extractTitle(landingHtml)

            // Check if landing page clearly belongs to another brand
            val lowerHtml = landingHtml.lowercase()
            if (lowerHtml.contains("tp-link") || lowerHtml.contains("tplink")) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNSUPPORTED,
                    model = title.ifBlank { "TP-Link Router" },
                    message = "This router appears to be a TP-Link router, not Tenda. Select TP-Link in Router Setup."
                )
            }
            if (lowerHtml.contains("luci") || lowerHtml.contains("openwrt")) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNSUPPORTED,
                    model = title.ifBlank { "OpenWrt Router" },
                    message = "This router appears to run OpenWrt/LuCI, not Tenda. Select OpenWrt (ubus RPC) in Router Setup."
                )
            }

            val looksLikeTenda = lowerHtml.contains("tenda") ||
                lowerHtml.contains("goform") ||
                lowerHtml.contains("reasy") ||
                lowerHtml.contains("/login/auth")

            // Attempt Tenda login if password provided or login endpoint exists
            val authResult = authenticateIfNeeded(client, base, config.username, config.password, lowerHtml)
            if (authResult == AuthOutcome.INVALID_CREDENTIALS) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.AUTH_FAILED,
                    model = title.ifBlank { "Tenda Router" },
                    message = "Tenda router rejected the admin password. Verify your router web login password."
                )
            }

            val statusFetch = fetchWifiJson(client, base)
            if (statusFetch == null) {
                return@withContext RouterConnectionResult(
                    status = if (looksLikeTenda) RouterConnectionStatus.UNSUPPORTED else RouterConnectionStatus.UNSUPPORTED,
                    model = title.ifBlank { "Tenda (HTTP $httpCode)" },
                    message = if (looksLikeTenda) {
                        "Tenda web UI detected (${title.ifBlank { "HTTP $httpCode" }}), but documented /goform/ wireless JSON endpoints did not respond. Your firmware may require custom/encrypted auth or a newer app-only protocol."
                    } else {
                        "No Tenda /goform/ wireless interface responded on $base (HTTP $httpCode${if (title.isNotBlank()) ", page: $title" else ""})."
                    }
                )
            }

            val (endpoint, wifiJson) = statusFetch
            val sysInfo = fetchSystemInfo(client, base, config.routerIp)
            val sysModel = fetchSystemModel(client, base).ifBlank {
                title.ifBlank { "Tenda Router" }
            }
            val bands = parseBands(client, base, wifiJson)
            if (bands.isEmpty()) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNSUPPORTED,
                    model = sysModel,
                    firmwareVersion = sysInfo?.firmwareVersion.orEmpty(),
                    message = "Connected to Tenda ($endpoint), but no wireless radio fields (wifiEn / wlEn) were exposed."
                )
            }

            RouterConnectionResult(
                status = RouterConnectionStatus.CONNECTED,
                model = sysModel,
                firmwareVersion = sysInfo?.firmwareVersion.orEmpty(),
                radioStatus = RouterRadioStatus(
                    reachable = true,
                    authenticated = true,
                    routerModel = sysModel,
                    firmwareVersion = sysInfo?.firmwareVersion.orEmpty(),
                    bands = bands,
                    systemInfo = sysInfo
                ),
                supportsNativeScheduling = false,
                message = "Connected to Tenda ($sysModel) via $endpoint"
            )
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
        if (!networkDiscovery.isHostAllowed(config.routerIp, config.allowRemoteManagement)) {
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "Invalid host",
                errorMessage = if (config.allowRemoteManagement) {
                    "${config.routerIp} is not a valid remote IP or hostname."
                } else {
                    "${config.routerIp} is not a local LAN IP."
                }
            )
        }

        val client = buildClient(config.routerIp)
        val base = baseUrl(config)
        val landingHtml = runCatching {
            fetchLandingPage(client, base).second.lowercase()
        }.getOrDefault("")

        val auth = authenticateIfNeeded(client, base, config.username, config.password, landingHtml)
        if (auth == AuthOutcome.INVALID_CREDENTIALS) {
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "Authentication failed",
                errorMessage = "Tenda router rejected the admin password."
            )
        }

        val current = fetchWifiJson(client, base)
            ?: return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "Unsupported / Unreachable",
                errorMessage = "Unable to read current wireless state from Tenda /goform/ API.",
                unsupportedReason = "No documented Tenda /goform/ wireless API responded."
            )

        val (readEndpoint, currentJson) = current
        val flag = if (enabled) "1" else "0"
        val writeSuccess = postWifiUpdate(client, base, readEndpoint, currentJson, flag, bands)
        if (!writeSuccess) {
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "Command rejected",
                errorMessage = "Tenda router rejected the wireless toggle request."
            )
        }

        delay(1000)
        val verifiedJson = fetchWifiJson(client, base)?.second
        val verifiedBands = verifiedJson?.let { parseBands(client, base, it) }.orEmpty()
        val matching = verifiedBands.filter { it.band in bands }.ifEmpty { verifiedBands }
        val confirmed = matching.isNotEmpty() && matching.all { it.enabled == enabled }

        if (confirmed) {
            RouterOperationResult(
                success = true,
                verifiedStateEnabled = enabled,
                routerStatusSummary = if (enabled) "WiFi Radio ON (Verified)" else "WiFi Radio OFF (Verified)"
            )
        } else {
            RouterOperationResult(
                success = false,
                verifiedStateEnabled = verifiedBands.any { it.enabled },
                routerStatusSummary = "Verification mismatch",
                errorMessage = "Tenda received the request, but post-check did not confirm expected radio state."
            )
        }
    }

    override suspend fun checkCompatibility(config: RouterConfig): CompatibilityReport =
        withContext(Dispatchers.IO) {
            val checks = mutableListOf<CompatibilityCheckItem>()
            val isAllowed = networkDiscovery.isHostAllowed(config.routerIp, config.allowRemoteManagement)
            val modeLabel = if (config.allowRemoteManagement) "Remote Host Validation" else "Local LAN Address Check"
            checks += CompatibilityCheckItem(
                label = modeLabel,
                passed = isAllowed,
                detail = if (isAllowed) {
                    if (config.allowRemoteManagement) {
                        "${config.routerIp} is a valid Remote Web-based Management host"
                    } else {
                        "${config.routerIp} is a local LAN address"
                    }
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
                    unsupportedExplanation = "Connect to your home Wi-Fi and use your local gateway IP (usually 192.168.0.1 for Tenda), or enable Remote Web-based Management in Router Setup.",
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
                detail = if (reachable) "Port $port responded on ${config.routerIp}" else "Port $port did not respond"
            )
            if (!reachable) {
                val port80Open = (config.useHttps || port != 80) &&
                    networkDiscovery.probeTcpPort(config.routerIp, 80, timeoutMs = 1000)
                return@withContext CompatibilityReport(
                    integrationType = type,
                    isCompatible = false,
                    detectedModel = "Unreachable",
                    supports24GhzControl = false,
                    supports5GhzControl = false,
                    supportsGuestWifiControl = false,
                    supportsNativeScheduling = false,
                    summary = "Tenda router unreachable at ${config.routerIp}:$port",
                    unsupportedExplanation = if (port80Open) {
                        "Port $port did not respond, but HTTP port 80 IS open on ${config.routerIp}. Set Port to 80 and turn OFF Use HTTPS."
                    } else {
                        "Verify your phone is on the Tenda Wi-Fi and check the web admin port (usually 80)."
                    },
                    checks = checks
                )
            }

            val conn = testConnection(config)
            val compatible = conn.status == RouterConnectionStatus.CONNECTED
            val bands = conn.radioStatus?.bands.orEmpty()
            val has24 = bands.any { it.band == WifiBand.BAND_2_4_GHZ }
            val has5 = bands.any { it.band == WifiBand.BAND_5_GHZ }
            val hasGuest = bands.any { it.band == WifiBand.GUEST_WIFI }

            checks += CompatibilityCheckItem(
                label = "Tenda Authentication & /goform/ Wireless API",
                passed = compatible,
                detail = conn.message
            )
            checks += CompatibilityCheckItem(
                label = "Wireless Band Discovery",
                passed = bands.isNotEmpty(),
                detail = if (bands.isNotEmpty()) {
                    bands.joinToString { "${it.interfaceName} (${it.band.name})" }
                } else {
                    "No /goform/ wireless parameters discovered"
                }
            )
            checks += CompatibilityCheckItem(
                label = "Scheduler Mode",
                passed = true,
                detail = "Android background controller executes daily prayer ON/OFF schedules over LAN"
            )

            CompatibilityReport(
                integrationType = type,
                isCompatible = compatible && bands.isNotEmpty(),
                detectedModel = conn.model.ifBlank { "Tenda Router" },
                supports24GhzControl = has24,
                supports5GhzControl = has5,
                supportsGuestWifiControl = hasGuest,
                supportsNativeScheduling = false,
                summary = if (compatible && bands.isNotEmpty()) {
                    "Compatible Tenda router detected (${conn.model})"
                } else {
                    "Tenda check incomplete: ${conn.message}"
                },
                unsupportedExplanation = if (!compatible || bands.isEmpty()) conn.message else null,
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
            message = "Tenda local web interface relies on Android Background Scheduler for multi-prayer ON/OFF control."
        )
    }

    private enum class AuthOutcome { OK, INVALID_CREDENTIALS, NOT_REQUIRED }

    private fun authenticateIfNeeded(
        client: OkHttpClient,
        base: String,
        username: String,
        password: String,
        landingHtmlLower: String
    ): AuthOutcome {
        if (password.isBlank()) return AuthOutcome.NOT_REQUIRED

        val user = username.ifBlank { "admin" }
        val encodedB64 = Base64.encodeToString(password.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val md5Hex = MessageDigest.getInstance("MD5")
            .digest(password.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        val authPayloads = listOf(
            "/login/Auth" to listOf("username" to user, "password" to encodedB64),
            "/login/Auth" to listOf("username" to user, "password" to md5Hex),
            "/goform/login" to listOf("username" to user, "password" to password)
        )

        var sawAuthRejection = false
        for ((path, pairs) in authPayloads) {
            val bodyBuilder = FormBody.Builder()
            pairs.forEach { (k, v) -> bodyBuilder.add(k, v) }
            val req = Request.Builder()
                .url("$base$path")
                .header("Referer", "$base/login.html")
                .post(bodyBuilder.build())
                .build()

            val outcome = runCatching {
                client.newCall(req).execute().use { resp ->
                    val location = resp.header("Location").orEmpty().lowercase()
                    val body = resp.body?.string().orEmpty()
                    val code = resp.code
                    when {
                        code == 404 -> "404"
                        code == 401 || code == 403 -> "rejected"
                        location.contains("login") -> "rejected"
                        body.trimStart().startsWith("{") -> {
                            val json = JSONObject(body)
                            val err = json.optString("errCode", json.optString("error", "0"))
                            if (err == "0" || err.isBlank()) "ok" else "rejected"
                        }
                        code in 200..399 -> "ok"
                        else -> "unknown"
                    }
                }
            }.getOrDefault("error")

            if (outcome == "ok") return AuthOutcome.OK
            if (outcome == "rejected") sawAuthRejection = true
            if (outcome == "404" && landingHtmlLower.contains("/login/auth")) continue
        }

        return if (sawAuthRejection) AuthOutcome.INVALID_CREDENTIALS else AuthOutcome.NOT_REQUIRED
    }

    private fun fetchWifiJson(client: OkHttpClient, base: String): Pair<String, JSONObject>? {
        val readCandidates = listOf(
            "/goform/getStatus?modules=wifiBasicCfg",
            "/goform/getWifi",
            "/goform/WifiBasicGet",
            "/goform/WifiRadioGet",
            "/goform/getWrlStatus",
            "/goform/getWrlInfo",
            "/goform/GetWrlBasicInfo",
            "/goform/getStatus"
        )
        for (path in readCandidates) {
            val req = Request.Builder()
                .url("$base$path")
                .header("Referer", "$base/index.html")
                .get()
                .build()
            val parsed = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string()?.trim().orEmpty()
                    if (!body.startsWith("{")) return@use null
                    val obj = JSONObject(body)
                    when {
                        hasWifiKeys(obj) -> obj
                        obj.optJSONObject("wifiBasicCfg")?.let { hasWifiKeys(it) } == true ->
                            obj.getJSONObject("wifiBasicCfg")
                        else -> null
                    }
                }
            }.getOrNull()
            if (parsed != null) return path.substringBefore("?") to parsed
        }
        return null
    }

    private fun fetchSystemInfo(client: OkHttpClient, base: String, fallbackLanIp: String): RouterSystemInfo? {
        val paths = listOf(
            "/goform/getStatus?modules=internetStatus,systemInfo,lanCfg,wanCfg",
            "/goform/getStatus",
            "/goform/getSysStatus",
            "/goform/sysStatus",
            "/goform/getHomePageInfo",
            "/goform/getDeviceInfo"
        )
        for (path in paths) {
            val req = Request.Builder()
                .url("$base$path")
                .header("Referer", "$base/index.html")
                .get()
                .build()
            val info = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string()?.trim().orEmpty()
                    if (!body.startsWith("{")) return@use null
                    parseTendaSystemInfo(JSONObject(body), fallbackLanIp)
                }
            }.getOrNull()
            if (info != null && info.hasAnyData()) return info
        }
        return null
    }

    private fun parseTendaSystemInfo(root: JSONObject, fallbackLanIp: String): RouterSystemInfo {
        val sys = root.optJSONObject("systemInfo") ?: root
        val inet = root.optJSONObject("internetStatus") ?: root
        val lan = root.optJSONObject("lanCfg") ?: root
        val wan = root.optJSONObject("wanCfg") ?: root

        val rawDuration = readFirstString(sys, listOf("connectTime", "wanConnectTime", "upTime", "connectionDuration"))
            ?: readFirstString(inet, listOf("connectTime", "wanConnectTime", "upTime"))
            ?: ""
        val formattedDuration = rawDuration.toLongOrNull()?.let { formatDurationSeconds(it) } ?: rawDuration

        val connTypeRaw = readFirstString(sys, listOf("wanConnectType", "connectType", "wanType", "connType"))
            ?: readFirstString(inet, listOf("wanConnectType", "connectType", "wanType"))
            ?: readFirstString(wan, listOf("wanType", "connectType"))
            ?: ""
        val connType = when (connTypeRaw.lowercase()) {
            "pppoe", "2" -> "PPPoE"
            "dhcp", "0" -> "DHCP"
            "static", "1" -> "Static IP"
            else -> connTypeRaw
        }

        val info = RouterSystemInfo(
            connectionType = connType,
            connectionDuration = formattedDuration,
            wanMacAddress = readFirstString(sys, listOf("wanMac", "mac", "wanMacAddr"))
                ?: readFirstString(wan, listOf("wanMac", "mac"))
                ?: "",
            lanIpAddress = readFirstString(lan, listOf("lanIP", "lanIp", "ip"))
                ?: readFirstString(sys, listOf("lanIP", "lanIp"))
                ?: fallbackLanIp.trim(),
            firmwareVersion = readFirstString(sys, listOf("softVersion", "firmVer", "firmwareVersion", "version"))
                ?: readFirstString(root, listOf("softVersion", "firmVer"))
                ?: "",
            wanIpAddress = readFirstString(sys, listOf("wanIP", "wanIp"))
                ?: readFirstString(inet, listOf("wanIP", "wanIp"))
                ?: "",
            subnetMask = readFirstString(sys, listOf("wanMask", "subnetMask", "mask"))
                ?: readFirstString(inet, listOf("wanMask", "mask"))
                ?: "",
            defaultGateway = readFirstString(sys, listOf("wanGateway", "defaultGateway", "gateway"))
                ?: readFirstString(inet, listOf("wanGateway", "gateway"))
                ?: "",
            preferredDns = readFirstString(sys, listOf("wanDns1", "dns1", "preferredDns", "primaryDns"))
                ?: readFirstString(inet, listOf("wanDns1", "dns1"))
                ?: "",
            alternateDns = readFirstString(sys, listOf("wanDns2", "dns2", "alternateDns", "secondaryDns"))
                ?: readFirstString(inet, listOf("wanDns2", "dns2"))
                ?: ""
        )
        return info
    }

    private fun formatDurationSeconds(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "0s"
        val days = totalSeconds / 86_400
        val hours = (totalSeconds % 86_400) / 3_600
        val mins = (totalSeconds % 3_600) / 60
        val secs = totalSeconds % 60
        return buildString {
            if (days > 0) append("${days}d ")
            if (hours > 0) append("${hours}h ")
            if (mins > 0) append("${mins}m ")
            append("${secs}s")
        }.trim()
    }

    private fun fetchSystemModel(client: OkHttpClient, base: String): String {
        val paths = listOf("/goform/getSysStatus", "/goform/sysStatus", "/goform/getDeviceInfo")
        for (path in paths) {
            val req = Request.Builder()
                .url("$base$path")
                .header("Referer", "$base/index.html")
                .get()
                .build()
            val model = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use ""
                    val body = resp.body?.string()?.trim().orEmpty()
                    if (!body.startsWith("{")) return@use ""
                    val obj = JSONObject(body)
                    obj.optString("model").ifBlank {
                        obj.optString("deviceName").ifBlank {
                            obj.optString("softVersion").ifBlank {
                                obj.optString("firmVer")
                            }
                        }
                    }
                }
            }.getOrDefault("")
            if (model.isNotBlank()) return model
        }
        return ""
    }

    private fun hasWifiKeys(json: JSONObject): Boolean {
        val knownKeys = listOf("wifiEn", "wlEn", "wifi_en", "wl_en", "wlanEn", "wifi2gEn", "wifiEn_5g", "wl5gEn")
        return knownKeys.any { json.has(it) }
    }

    private fun parseBands(client: OkHttpClient, base: String, json: JSONObject): List<RouterBandState> {
        val bands = mutableListOf<RouterBandState>()
        val en24 = readBoolFlag(json, listOf("wifiEn", "wlEn", "wifi_en", "wl_en", "wlanEn", "wifi2gEn"))
        if (en24 != null) {
            val ssid24 = readFirstString(json, listOf("wifiSSID", "ssid", "wlSsid", "ssid_2g"))
            bands += RouterBandState(
                band = WifiBand.BAND_2_4_GHZ,
                interfaceName = "wifi-2.4g",
                enabled = en24,
                ssid = ssid24
            )
        }

        val en5 = readBoolFlag(json, listOf("wifiEn_5g", "wl5gEn", "wifi5gEn", "wl_en_5g"))
        if (en5 != null) {
            val ssid5 = readFirstString(json, listOf("wifiSSID_5g", "ssid_5g", "wl5gSsid"))
            bands += RouterBandState(
                band = WifiBand.BAND_5_GHZ,
                interfaceName = "wifi-5g",
                enabled = en5,
                ssid = ssid5
            )
        }

        // Optional guest WiFi check
        val guestDirect = readBoolFlag(json, listOf("guestEn", "guestWifiEn"))
        if (guestDirect != null) {
            bands += RouterBandState(
                band = WifiBand.GUEST_WIFI,
                interfaceName = "wifi-guest",
                enabled = guestDirect,
                ssid = readFirstString(json, listOf("guestSSID", "guestSsid"))
            )
        } else {
            runCatching {
                val req = Request.Builder()
                    .url("$base/goform/getGuestInfo")
                    .header("Referer", "$base/index.html")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string()?.trim().orEmpty()
                    if (resp.isSuccessful && body.startsWith("{")) {
                        val g = JSONObject(body)
                        val gEn = readBoolFlag(g, listOf("guestEn", "guestWifiEn", "en"))
                        if (gEn != null) {
                            bands += RouterBandState(
                                band = WifiBand.GUEST_WIFI,
                                interfaceName = "wifi-guest",
                                enabled = gEn,
                                ssid = readFirstString(g, listOf("guestSSID", "guestSsid", "ssid"))
                            )
                        }
                    }
                }
            }
        }
        return bands
    }

    private fun postWifiUpdate(
        client: OkHttpClient,
        base: String,
        readEndpoint: String,
        currentJson: JSONObject,
        flag: String,
        bands: Set<WifiBand>
    ): Boolean {
        val writeEndpoint = when (readEndpoint) {
            "/goform/getWifi", "/goform/getStatus" -> "/goform/setWifiBasic"
            "/goform/WifiBasicGet" -> "/goform/WifiBasicSet"
            "/goform/WifiRadioGet" -> "/goform/WifiRadioSet"
            "/goform/GetWrlBasicInfo" -> "/goform/SetWrlBasicInfo"
            else -> "/goform/setWifiBasic"
        }

        val form = FormBody.Builder()
        val keys = currentJson.keys()
        val copiedKeys = mutableSetOf<String>()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = currentJson.opt(k)?.toString() ?: continue
            val newVal = when {
                k in listOf("wifiEn", "wlEn", "wifi_en", "wl_en", "wlanEn", "wifi2gEn") &&
                    WifiBand.BAND_2_4_GHZ in bands -> flag
                k in listOf("wifiEn_5g", "wl5gEn", "wifi5gEn", "wl_en_5g") &&
                    WifiBand.BAND_5_GHZ in bands -> flag
                k in listOf("guestEn", "guestWifiEn") &&
                    WifiBand.GUEST_WIFI in bands -> flag
                else -> v
            }
            form.add(k, newVal)
            copiedKeys += k
        }
        if ("wifiEn" !in copiedKeys && "wlEn" !in copiedKeys && WifiBand.BAND_2_4_GHZ in bands) {
            form.add("wifiEn", flag)
        }

        val endpoints = listOf(
            writeEndpoint,
            "/goform/setWifiBasic",
            "/goform/WifiBasicSet",
            "/goform/WifiRadioSet",
            "/goform/SetWrlBasicInfo"
        ).distinct()
        for (ep in endpoints) {
            val req = Request.Builder()
                .url("$base$ep")
                .header("Origin", base)
                .header("Referer", "$base/index.html")
                .post(form.build())
                .build()
            val ok = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val body = resp.body?.string()?.trim().orEmpty()
                    val lower = body.lowercase()
                    when {
                        body.isEmpty() -> true
                        body.startsWith("{") -> {
                            val obj = JSONObject(body)
                            val err = obj.optString("errCode", "0")
                            err == "0" || err.isBlank()
                        }
                        lower.contains("<!doctype") || lower.contains("<html") || lower.contains("login.html") -> false
                        else -> true
                    }
                }
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    private fun readBoolFlag(json: JSONObject, keys: List<String>): Boolean? {
        for (k in keys) {
            if (!json.has(k)) continue
            val raw = json.opt(k)?.toString()?.trim()?.lowercase().orEmpty()
            return when (raw) {
                "1", "true", "on", "enable", "enabled" -> true
                "0", "false", "off", "disable", "disabled" -> false
                else -> continue
            }
        }
        return null
    }

    private fun readFirstString(json: JSONObject, keys: List<String>): String? {
        for (k in keys) {
            val v = json.optString(k)
            if (v.isNotBlank()) return v
        }
        return null
    }

    private fun extractTitle(html: String): String {
        val m = Regex("""<title>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        return m?.groupValues?.getOrNull(1)?.trim()?.take(60).orEmpty()
    }
}

package com.example.router

import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WifiBand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * OpenWrt JSON-RPC (/ubus) router adapter.
 * Controls only UCI `wireless` radio/interface sections and reloads wireless (`network.reload`),
 * never modifying WAN interfaces or rebooting the router.
 */
class OpenWrtUbusAdapter(
    private val networkDiscovery: NetworkDiscoveryService
) : RouterAdapter {

    override val type: RouterIntegrationType = RouterIntegrationType.OPENWRT_UBUS

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildClient(host: String): OkHttpClient {
        return networkDiscovery.newOkHttpBuilder(host, connectTimeoutSec = 5, readTimeoutSec = 8)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private fun endpointUrl(config: RouterConfig): String {
        val scheme = if (config.useHttps) "https" else "http"
        val defaultPort = if (config.useHttps) 443 else 80
        val portPart = if (config.port == defaultPort || config.port <= 0) "" else ":${config.port}"
        return "$scheme://${config.routerIp.trim()}$portPart/ubus"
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
            val url = endpointUrl(config)
            val loginResult = login(client, url, config.username, config.password)
            if (loginResult.isFailure) {
                val err = loginResult.exceptionOrNull()
                val status = when (err) {
                    is AuthException -> RouterConnectionStatus.AUTH_FAILED
                    is NonUbusRouterException -> RouterConnectionStatus.UNSUPPORTED
                    else -> RouterConnectionStatus.UNREACHABLE
                }
                return@withContext RouterConnectionResult(
                    status = status,
                    model = (err as? NonUbusRouterException)?.detectedTitle.orEmpty(),
                    message = err?.message ?: "Unable to connect to OpenWrt ubus endpoint."
                )
            }

            val session = loginResult.getOrThrow()
            val board = callUbus(client, url, session, "system", "board", JSONObject())
            val model = board.optString("model").ifBlank {
                board.optString("board_name", "OpenWrt Router")
            }
            val release = board.optJSONObject("release")?.optString("description").orEmpty()
            val radioStatus = fetchRadioStatus(client, url, session, model, release, config.routerIp)
            val cronCapable = checkCronWriteCapability(client, url, session)

            RouterConnectionResult(
                status = RouterConnectionStatus.CONNECTED,
                model = model,
                firmwareVersion = release,
                radioStatus = radioStatus,
                supportsNativeScheduling = cronCapable,
                message = "Connected to OpenWrt ($model)"
            )
        }

    override suspend fun getStatus(config: RouterConfig): RouterRadioStatus =
        withContext(Dispatchers.IO) {
            if (!networkDiscovery.isHostAllowed(config.routerIp, config.allowRemoteManagement)) {
                return@withContext RouterRadioStatus(
                    reachable = false,
                    authenticated = false,
                    routerModel = config.routerName,
                    errorMessage = "Invalid router address."
                )
            }
            val client = buildClient(config.routerIp)
            val url = endpointUrl(config)
            val loginResult = login(client, url, config.username, config.password)
            if (loginResult.isFailure) {
                val err = loginResult.exceptionOrNull()
                return@withContext RouterRadioStatus(
                    reachable = err is AuthException,
                    authenticated = false,
                    routerModel = config.routerName,
                    errorMessage = err?.message ?: "Router unreachable"
                )
            }
            val session = loginResult.getOrThrow()
            val board = callUbus(client, url, session, "system", "board", JSONObject())
            val model = board.optString("model").ifBlank { config.routerName }
            val release = board.optJSONObject("release")?.optString("description").orEmpty()
            fetchRadioStatus(client, url, session, model, release, config.routerIp)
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
                errorMessage = "Router host must be a local LAN address or enabled Remote Management host."
            )
        }
        val client = buildClient(config.routerIp)
        val url = endpointUrl(config)
        val loginResult = login(client, url, config.username, config.password)
        if (loginResult.isFailure) {
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "Authentication/Connection failed",
                errorMessage = loginResult.exceptionOrNull()?.message
            )
        }
        val session = loginResult.getOrThrow()

        // Inspect UCI wireless config to find sections matching requested bands
        val uciWireless = callUbus(
            client,
            url,
            session,
            "uci",
            "get",
            JSONObject().put("config", "wireless")
        )
        val values = uciWireless.optJSONObject("values")
            ?: return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "No wireless configuration",
                errorMessage = "OpenWrt returned no UCI wireless sections. Ensure rpcd UCI permissions are enabled."
            )

        val targetSections = resolveTargetSections(values, bands)
        if (targetSections.isEmpty()) {
            return@withContext RouterOperationResult(
                success = false,
                routerStatusSummary = "No matching WiFi bands",
                errorMessage = "No matching OpenWrt wireless sections found for selected bands: ${bands.joinToString()}."
            )
        }

        val disabledFlag = if (enabled) "0" else "1"
        for (section in targetSections) {
            val setParams = JSONObject()
                .put("config", "wireless")
                .put("section", section)
                .put("values", JSONObject().put("disabled", disabledFlag))
            callUbus(client, url, session, "uci", "set", setParams)
        }

        callUbus(
            client,
            url,
            session,
            "uci",
            "commit",
            JSONObject().put("config", "wireless")
        )
        // Reload network/wireless configuration only (never reboots router or drops WAN)
        callUbus(client, url, session, "network", "reload", JSONObject())

        // Wait briefly for hostapd/radio state transition and verify actual router radio state
        delay(1200)
        val verifiedStatus = fetchRadioStatus(client, url, session, config.routerName, "", config.routerIp)
        val matchingStates = verifiedStatus.bands.filter { it.band in bands }
        val confirmed = if (matchingStates.isNotEmpty()) {
            matchingStates.all { it.enabled == enabled }
        } else {
            // Re-check UCI state directly if status object is still settling
            val postUci = callUbus(
                client,
                url,
                session,
                "uci",
                "get",
                JSONObject().put("config", "wireless")
            ).optJSONObject("values")
            targetSections.all { sec ->
                val d = postUci?.optJSONObject(sec)?.optString("disabled", "0")
                if (enabled) d != "1" else d == "1"
            }
        }

        if (confirmed) {
            RouterOperationResult(
                success = true,
                verifiedStateEnabled = enabled,
                routerStatusSummary = if (enabled) "WiFi Radio ON (Verified)" else "WiFi Radio OFF (Verified)"
            )
        } else {
            RouterOperationResult(
                success = false,
                verifiedStateEnabled = verifiedStatus.isAnyWifiEnabled,
                routerStatusSummary = "Verification mismatch",
                errorMessage = "Command sent to OpenWrt, but router did not confirm expected radio state."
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
                    "${config.routerIp} is allowed for this check"
                } else {
                    "${config.routerIp} is a public/WAN IP — use your Wi-Fi gateway (e.g., 192.168.1.1) or enable Remote Web-based Management"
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
                    unsupportedExplanation = "Connect to your home Wi-Fi and use your local router IP (192.168.1.1), or enable Remote Web-based Management in Router Setup.",
                    checks = checks
                )
            }

            val port = config.port.takeIf { it > 0 } ?: if (config.useHttps) 443 else 80
            val httpOpen = networkDiscovery.probeTcpPort(
                config.routerIp,
                port,
                allowRemote = config.allowRemoteManagement
            )
            checks += CompatibilityCheckItem(
                label = "Local LAN Port Reachable",
                passed = httpOpen,
                detail = if (httpOpen) "Port $port responded on ${config.routerIp}" else "Port $port did not respond"
            )
            if (!httpOpen) {
                return@withContext CompatibilityReport(
                    integrationType = type,
                    isCompatible = false,
                    detectedModel = "Unreachable",
                    supports24GhzControl = false,
                    supports5GhzControl = false,
                    supportsGuestWifiControl = false,
                    supportsNativeScheduling = false,
                    summary = "Router is unreachable on ${config.routerIp}:$port.",
                    unsupportedExplanation = "Ensure your phone is on the home WiFi and OpenWrt uhttpd/ubus is running.",
                    checks = checks
                )
            }

            val conn = testConnection(config)
            val authed = conn.status == RouterConnectionStatus.CONNECTED
            checks += CompatibilityCheckItem(
                label = "OpenWrt ubus Authentication",
                passed = authed,
                detail = conn.message
            )

            val bands = conn.radioStatus?.bands.orEmpty()
            val has24 = bands.any { it.band == WifiBand.BAND_2_4_GHZ }
            val has5 = bands.any { it.band == WifiBand.BAND_5_GHZ }
            val hasGuest = bands.any { it.band == WifiBand.GUEST_WIFI }
            checks += CompatibilityCheckItem(
                label = "Wireless Radio Discovery",
                passed = bands.isNotEmpty(),
                detail = if (bands.isNotEmpty()) {
                    "Detected: ${bands.joinToString { "${it.interfaceName} (${it.band.name})" }}"
                } else {
                    "No wireless radios reported by network.wireless.status"
                }
            )
            checks += CompatibilityCheckItem(
                label = "Native Cron Scheduling ACL",
                passed = conn.supportsNativeScheduling,
                detail = if (conn.supportsNativeScheduling) {
                    "ubus file/exec ACL permits router-native cron scheduling"
                } else {
                    "Read-only or restricted file ACL; Android background controller will execute schedules"
                }
            )

            CompatibilityReport(
                integrationType = type,
                isCompatible = authed && bands.isNotEmpty(),
                detectedModel = conn.model.ifBlank { "OpenWrt Device" },
                supports24GhzControl = has24,
                supports5GhzControl = has5,
                supportsGuestWifiControl = hasGuest,
                supportsNativeScheduling = conn.supportsNativeScheduling,
                summary = if (authed && bands.isNotEmpty()) {
                    "Verified OpenWrt compatibility (${conn.model})"
                } else {
                    "OpenWrt ubus check incomplete: ${conn.message}"
                },
                unsupportedExplanation = if (!authed || bands.isEmpty()) {
                    "OpenWrt requires rpcd-mod-luci / ubus session, uci, and network.wireless permissions."
                } else null,
                checks = checks
            )
        }

    override suspend fun installNativeSchedule(
        config: RouterConfig,
        windows: List<PrayerWifiWindowSpec>
    ): NativeScheduleResult = withContext(Dispatchers.IO) {
        val client = buildClient(config.routerIp)
        val url = endpointUrl(config)
        val loginResult = login(client, url, config.username, config.password)
        if (loginResult.isFailure) {
            return@withContext NativeScheduleResult(
                installed = false,
                verified = false,
                installedJobCount = 0,
                message = loginResult.exceptionOrNull()?.message ?: "OpenWrt login failed"
            )
        }
        val session = loginResult.getOrThrow()
        val existingCron = runCatching {
            callUbus(
                client,
                url,
                session,
                "file",
                "read",
                JSONObject().put("path", "/etc/crontabs/root")
            ).optString("data", "")
        }.getOrElse {
            return@withContext NativeScheduleResult(
                installed = false,
                verified = false,
                installedJobCount = 0,
                message = "OpenWrt ubus 'file' ACL is disabled. Using Android background scheduler instead."
            )
        }

        val uciWireless = callUbus(
            client,
            url,
            session,
            "uci",
            "get",
            JSONObject().put("config", "wireless")
        ).optJSONObject("values")

        val cleaned = existingCron.lines()
            .filterNot { it.contains("# wifikiller") }
            .joinToString("\n")
            .trimEnd()

        val generatedLines = mutableListOf<String>()
        for (w in windows) {
            val sections = if (uciWireless != null) resolveTargetSections(uciWireless, w.bands) else listOf("radio0")
            val offCmd = sections.joinToString("; ") { "uci set wireless.$it.disabled=1" } +
                "; uci commit wireless; wifi reload # wifikiller_${w.prayerName.name}_off"
            val onCmd = sections.joinToString("; ") { "uci set wireless.$it.disabled=0" } +
                "; uci commit wireless; wifi reload # wifikiller_${w.prayerName.name}_on"
            generatedLines += "${w.offMinute} ${w.offHour} * * * $offCmd"
            generatedLines += "${w.onMinute} ${w.onHour} * * * $onCmd"
        }

        val newCron = buildString {
            if (cleaned.isNotEmpty()) {
                append(cleaned)
                append("\n")
            }
            generatedLines.forEach {
                append(it)
                append("\n")
            }
        }

        val writeRes = runCatching {
            callUbus(
                client,
                url,
                session,
                "file",
                "write",
                JSONObject()
                    .put("path", "/etc/crontabs/root")
                    .put("data", newCron)
            )
            callUbus(
                client,
                url,
                session,
                "file",
                "exec",
                JSONObject()
                    .put("command", "/etc/init.d/cron")
                    .put("params", JSONArray().put("restart"))
            )
        }

        if (writeRes.isFailure) {
            return@withContext NativeScheduleResult(
                installed = false,
                verified = false,
                installedJobCount = 0,
                message = "Could not write /etc/crontabs/root via ubus: ${writeRes.exceptionOrNull()?.message}"
            )
        }

        val verifyRead = runCatching {
            callUbus(
                client,
                url,
                session,
                "file",
                "read",
                JSONObject().put("path", "/etc/crontabs/root")
            ).optString("data", "")
        }.getOrDefault("")

        val verifiedCount = verifyRead.lines().count { it.contains("# wifikiller_") }
        NativeScheduleResult(
            installed = verifiedCount > 0,
            verified = verifiedCount == generatedLines.size,
            installedJobCount = verifiedCount,
            message = if (verifiedCount == generatedLines.size) {
                "Verified $verifiedCount native cron jobs installed on OpenWrt."
            } else {
                "Cron write succeeded with $verifiedCount/${generatedLines.size} verified lines."
            }
        )
    }

    private fun resolveTargetSections(values: JSONObject, bands: Set<WifiBand>): List<String> {
        val radioSections = mutableListOf<String>()
        val guestSections = mutableListOf<String>()

        val keys = values.keys()
        while (keys.hasNext()) {
            val sectionName = keys.next()
            val sec = values.optJSONObject(sectionName) ?: continue
            val type = sec.optString(".type")
            if (type == "wifi-device") {
                val bandStr = sec.optString("band").lowercase()
                val hwmode = sec.optString("hwmode").lowercase()
                val channel = sec.optInt("channel", 0)
                val band = when {
                    bandStr.contains("5") || hwmode.contains("a") || channel > 14 -> WifiBand.BAND_5_GHZ
                    else -> WifiBand.BAND_2_4_GHZ
                }
                if (band in bands) {
                    radioSections += sectionName
                }
            } else if (type == "wifi-iface") {
                val network = sec.optString("network").lowercase()
                val ssid = sec.optString("ssid").lowercase()
                if ((network.contains("guest") || ssid.contains("guest") || sectionName.contains("guest", ignoreCase = true)) &&
                    WifiBand.GUEST_WIFI in bands
                ) {
                    guestSections += sectionName
                }
            }
        }
        return (radioSections + guestSections).distinct()
    }

    private fun fetchRadioStatus(
        client: OkHttpClient,
        url: String,
        session: String,
        model: String,
        release: String,
        lanIp: String
    ): RouterRadioStatus {
        val sysInfo = fetchSystemInfo(client, url, session, release, lanIp)
        val wirelessStatus = runCatching {
            callUbus(client, url, session, "network.wireless", "status", JSONObject())
        }.getOrElse {
            return RouterRadioStatus(
                reachable = true,
                authenticated = true,
                routerModel = model,
                firmwareVersion = release,
                errorMessage = it.message,
                systemInfo = sysInfo
            )
        }

        val bands = mutableListOf<RouterBandState>()
        val keys = wirelessStatus.keys()
        while (keys.hasNext()) {
            val radioName = keys.next()
            val radioObj = wirelessStatus.optJSONObject(radioName) ?: continue
            val up = radioObj.optBoolean("up", false)
            val disabled = radioObj.optBoolean("disabled", !up)
            val config = radioObj.optJSONObject("config")
            val bandStr = config?.optString("band")?.lowercase().orEmpty()
            val hwmode = config?.optString("hwmode")?.lowercase().orEmpty()
            val channel = config?.optInt("channel", 0) ?: 0
            val band = if (bandStr.contains("5") || hwmode.contains("a") || channel > 14) {
                WifiBand.BAND_5_GHZ
            } else {
                WifiBand.BAND_2_4_GHZ
            }

            val interfaces = radioObj.optJSONArray("interfaces")
            var primarySsid: String? = null
            if (interfaces != null) {
                for (i in 0 until interfaces.length()) {
                    val iface = interfaces.optJSONObject(i) ?: continue
                    val ifaceCfg = iface.optJSONObject("config")
                    val ssid = ifaceCfg?.optString("ssid")
                    val net = ifaceCfg?.optJSONArray("network")?.optString(0).orEmpty()
                    if (primarySsid == null && !ssid.isNullOrBlank()) primarySsid = ssid
                    if (net.contains("guest", ignoreCase = true) ||
                        (ssid != null && ssid.contains("guest", ignoreCase = true))
                    ) {
                        val vifDisabled = ifaceCfg?.optBoolean("disabled", disabled) ?: disabled
                        bands += RouterBandState(
                            band = WifiBand.GUEST_WIFI,
                            interfaceName = iface.optString("section", "$radioName-guest"),
                            enabled = up && !vifDisabled,
                            ssid = ssid
                        )
                    }
                }
            }

            bands += RouterBandState(
                band = band,
                interfaceName = radioName,
                enabled = up && !disabled,
                ssid = primarySsid
            )
        }

        return RouterRadioStatus(
            reachable = true,
            authenticated = true,
            routerModel = model,
            firmwareVersion = release,
            bands = bands,
            systemInfo = sysInfo
        )
    }

    private fun fetchSystemInfo(
        client: OkHttpClient,
        url: String,
        session: String,
        release: String,
        lanIp: String
    ): RouterSystemInfo? {
        val wan = runCatching {
            callUbus(client, url, session, "network.interface.wan", "status", JSONObject())
        }.getOrNull()
        val ipv4 = wan?.optJSONArray("ipv4-address")?.optJSONObject(0)
        val wanIp = ipv4?.optString("address").orEmpty()
        val maskBits = ipv4?.optInt("mask", -1) ?: -1
        val subnetMask = if (maskBits in 0..32) cidrToMask(maskBits) else ""
        val routeArr = wan?.optJSONArray("route")
        var gateway = ""
        if (routeArr != null) {
            for (i in 0 until routeArr.length()) {
                val r = routeArr.optJSONObject(i) ?: continue
                if (r.optString("target") == "0.0.0.0") {
                    gateway = r.optString("nexthop")
                    break
                }
            }
        }
        val dnsArr = wan?.optJSONArray("dns-server")
        val uptimeSec = wan?.optLong("uptime", 0L) ?: 0L
        val info = RouterSystemInfo(
            connectionType = wan?.optString("proto").orEmpty().uppercase(),
            connectionDuration = if (uptimeSec > 0L) formatUptime(uptimeSec) else "",
            lanIpAddress = lanIp.trim(),
            firmwareVersion = release,
            wanIpAddress = wanIp,
            subnetMask = subnetMask,
            defaultGateway = gateway,
            preferredDns = dnsArr?.optString(0).orEmpty(),
            alternateDns = dnsArr?.optString(1).orEmpty()
        )
        return info.takeIf { it.hasAnyData() }
    }

    private fun cidrToMask(prefix: Int): String {
        val mask = if (prefix == 0) 0 else -1 shl (32 - prefix)
        return "${(mask ushr 24) and 0xFF}.${(mask ushr 16) and 0xFF}.${(mask ushr 8) and 0xFF}.${mask and 0xFF}"
    }

    private fun formatUptime(totalSeconds: Long): String {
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

    private fun checkCronWriteCapability(client: OkHttpClient, url: String, session: String): Boolean {
        return runCatching {
            callUbus(
                client,
                url,
                session,
                "file",
                "stat",
                JSONObject().put("path", "/etc/crontabs/root")
            )
            true
        }.getOrDefault(false)
    }

    private fun login(
        client: OkHttpClient,
        url: String,
        username: String,
        password: String
    ): Result<String> {
        return runCatching {
            val payload = JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", 1)
                .put("method", "call")
                .put(
                    "params",
                    JSONArray()
                        .put("00000000000000000000000000000000")
                        .put("session")
                        .put("login")
                        .put(
                            JSONObject()
                                .put("username", username)
                                .put("password", password)
                        )
                )
            val resp = postJson(client, url, payload)
            val resultArr = resp.optJSONArray("result")
                ?: throw IOException("Unexpected non-ubus response from router")
            val code = resultArr.optInt(0, -1)
            if (code != 0) {
                throw AuthException("OpenWrt authentication rejected (ubus code $code). Check username/password.")
            }
            val data = resultArr.optJSONObject(1)
            val session = data?.optString("ubus_rpc_session").orEmpty()
            if (session.isBlank()) {
                throw AuthException("OpenWrt did not return a session token.")
            }
            session
        }
    }

    private fun callUbus(
        client: OkHttpClient,
        url: String,
        session: String,
        obj: String,
        method: String,
        args: JSONObject
    ): JSONObject {
        val payload = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 2)
            .put("method", "call")
            .put(
                "params",
                JSONArray()
                    .put(session)
                    .put(obj)
                    .put(method)
                    .put(args)
            )
        val resp = postJson(client, url, payload)
        val error = resp.optJSONObject("error")
        if (error != null) {
            throw IOException("ubus $obj.$method error: ${error.optString("message")}")
        }
        val resultArr = resp.optJSONArray("result")
            ?: throw IOException("Missing ubus result for $obj.$method")
        val code = resultArr.optInt(0, -1)
        if (code != 0) {
            throw IOException("ubus $obj.$method returned status code $code")
        }
        return resultArr.optJSONObject(1) ?: JSONObject()
    }

    private fun postJson(client: OkHttpClient, url: String, payload: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            val trimmed = body.trimStart()
            if (trimmed.startsWith("<") || response.header("Content-Type")?.contains("html", ignoreCase = true) == true) {
                val title = extractHtmlTitle(body)
                val hint = when {
                    body.contains("tenda", ignoreCase = true) -> " This looks like a Tenda router — select Tenda in Router Setup."
                    body.contains("tp-link", ignoreCase = true) || body.contains("tplink", ignoreCase = true) ->
                        " This looks like a TP-Link router — select TP-Link in Router Setup."
                    else -> " Select Tenda, TP-Link, or Other Router if this is not an OpenWrt router."
                }
                throw NonUbusRouterException(
                    detectedTitle = title,
                    message = "Router returned a web page${if (title.isNotBlank()) " ($title)" else ""} instead of OpenWrt /ubus JSON-RPC.$hint"
                )
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} from $url")
            }
            if (!trimmed.startsWith("{")) {
                throw NonUbusRouterException(
                    detectedTitle = "",
                    message = "Unexpected non-JSON response from $url."
                )
            }
            return JSONObject(trimmed)
        }
    }

    private fun extractHtmlTitle(html: String): String {
        val m = Regex("""<title>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        return m?.groupValues?.getOrNull(1)?.trim()?.take(60).orEmpty()
    }

    private class AuthException(message: String) : Exception(message)
    private class NonUbusRouterException(val detectedTitle: String, message: String) : IOException(message)
}

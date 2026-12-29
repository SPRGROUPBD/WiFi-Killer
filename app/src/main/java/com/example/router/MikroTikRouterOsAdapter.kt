package com.example.router

import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WifiBand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import javax.net.ssl.SSLSocketFactory

/**
 * MikroTik RouterOS Binary API adapter (TCP port 8728 / TLS 8729).
 * Supports RouterOS v6/v7 wireless & wifi interfaces, state verification,
 * and native /system/scheduler ON/OFF job installation.
 * Never disables WAN interfaces or reboots the router.
 */
class MikroTikRouterOsAdapter(
    private val networkDiscovery: NetworkDiscoveryService
) : RouterAdapter {

    override val type: RouterIntegrationType = RouterIntegrationType.MIKROTIK_API

    override suspend fun testConnection(config: RouterConfig): RouterConnectionResult =
        withContext(Dispatchers.IO) {
            if (!networkDiscovery.isHostAllowed(config.routerIp, config.allowRemoteManagement)) {
                return@withContext RouterConnectionResult(
                    status = RouterConnectionStatus.UNREACHABLE,
                    model = "",
                    message = "Router host must be a valid local LAN address or enabled Remote Management host."
                )
            }
            runCatching {
                openSession(config).use { client ->
                    val rb = client.execute("/system/routerboard/print").firstOrNull().orEmpty()
                    val res = client.execute("/system/resource/print").firstOrNull().orEmpty()
                    val model = rb["model"] ?: res["board-name"] ?: "MikroTik RouterOS"
                    val version = res["version"].orEmpty()
                    val radioStatus = queryRadioStatus(client, model, version, res["uptime"].orEmpty(), config.routerIp)
                    RouterConnectionResult(
                        status = RouterConnectionStatus.CONNECTED,
                        model = model,
                        firmwareVersion = version,
                        radioStatus = radioStatus,
                        supportsNativeScheduling = true,
                        message = "Connected to MikroTik ($model, RouterOS $version)"
                    )
                }
            }.getOrElse { ex ->
                val status = if (ex is MikroTikAuthException) {
                    RouterConnectionStatus.AUTH_FAILED
                } else {
                    RouterConnectionStatus.UNREACHABLE
                }
                RouterConnectionResult(
                    status = status,
                    model = "",
                    message = ex.message ?: "Unable to connect to MikroTik API."
                )
            }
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
            runCatching {
                openSession(config).use { client ->
                    val res = client.execute("/system/resource/print").firstOrNull().orEmpty()
                    val rb = client.execute("/system/routerboard/print").firstOrNull().orEmpty()
                    val model = rb["model"] ?: res["board-name"] ?: config.routerName
                    val version = res["version"].orEmpty()
                    queryRadioStatus(client, model, version, res["uptime"].orEmpty(), config.routerIp)
                }
            }.getOrElse { ex ->
                RouterRadioStatus(
                    reachable = ex is MikroTikAuthException,
                    authenticated = false,
                    routerModel = config.routerName,
                    errorMessage = ex.message ?: "MikroTik unreachable"
                )
            }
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
        runCatching {
            openSession(config).use { client ->
                val targets = discoverWirelessInterfaces(client)
                    .filter { it.band in bands }
                if (targets.isEmpty()) {
                    return@use RouterOperationResult(
                        success = false,
                        routerStatusSummary = "No matching WiFi interfaces",
                        errorMessage = "No MikroTik wireless interfaces found for selected bands."
                    )
                }

                val disabledArg = if (enabled) "no" else "yes"
                for (iface in targets) {
                    val cmd = if (iface.isWifiWave2) "/interface/wifi/set" else "/interface/wireless/set"
                    client.execute(cmd, listOf("=numbers=${iface.id}", "=disabled=$disabledArg"))
                }

                delay(700)
                val postStatus = queryRadioStatus(client, config.routerName, "", "", config.routerIp)
                val matchingPost = postStatus.bands.filter { it.band in bands }
                val confirmed = matchingPost.isNotEmpty() && matchingPost.all { it.enabled == enabled }

                if (confirmed) {
                    RouterOperationResult(
                        success = true,
                        verifiedStateEnabled = enabled,
                        routerStatusSummary = if (enabled) "WiFi Radio ON (Verified)" else "WiFi Radio OFF (Verified)"
                    )
                } else {
                    RouterOperationResult(
                        success = false,
                        verifiedStateEnabled = postStatus.isAnyWifiEnabled,
                        routerStatusSummary = "Verification mismatch",
                        errorMessage = "RouterOS did not confirm expected wireless disabled=$disabledArg state."
                    )
                }
            }
        }.getOrElse { ex ->
            RouterOperationResult(
                success = false,
                routerStatusSummary = "Operation failed",
                errorMessage = ex.message ?: "MikroTik command failed"
            )
        }
    }

    override suspend fun checkCompatibility(config: RouterConfig): CompatibilityReport =
        withContext(Dispatchers.IO) {
            val port = config.port.takeIf { it > 0 } ?: if (config.useHttps) 8729 else 8728
            val checks = mutableListOf<CompatibilityCheckItem>()
            val portOpen = networkDiscovery.probeTcpPort(
                config.routerIp,
                port,
                allowRemote = config.allowRemoteManagement
            )
            checks += CompatibilityCheckItem(
                label = "RouterOS API Port ($port)",
                passed = portOpen,
                detail = if (portOpen) "TCP port $port open" else "TCP port $port closed or filtered"
            )
            if (!portOpen) {
                return@withContext CompatibilityReport(
                    integrationType = type,
                    isCompatible = false,
                    detectedModel = "Unreachable",
                    supports24GhzControl = false,
                    supports5GhzControl = false,
                    supportsGuestWifiControl = false,
                    supportsNativeScheduling = false,
                    summary = "MikroTik API port $port is not reachable on ${config.routerIp}.",
                    unsupportedExplanation = "Enable /ip service api (port 8728) on your MikroTik router.",
                    checks = checks
                )
            }

            val conn = testConnection(config)
            val authed = conn.status == RouterConnectionStatus.CONNECTED
            checks += CompatibilityCheckItem(
                label = "RouterOS Authentication",
                passed = authed,
                detail = conn.message
            )

            val bands = conn.radioStatus?.bands.orEmpty()
            val has24 = bands.any { it.band == WifiBand.BAND_2_4_GHZ }
            val has5 = bands.any { it.band == WifiBand.BAND_5_GHZ }
            val hasGuest = bands.any { it.band == WifiBand.GUEST_WIFI }
            checks += CompatibilityCheckItem(
                label = "Wireless Interface Discovery",
                passed = bands.isNotEmpty(),
                detail = if (bands.isNotEmpty()) {
                    "Interfaces: ${bands.joinToString { "${it.interfaceName} (${it.band.name})" }}"
                } else {
                    "No wireless/wifi interfaces found"
                }
            )
            checks += CompatibilityCheckItem(
                label = "Native /system/scheduler Support",
                passed = authed,
                detail = if (authed) {
                    "RouterOS supports autonomous daily ON/OFF schedules even when phone is offline"
                } else {
                    "Requires valid login to verify scheduler access"
                }
            )

            CompatibilityReport(
                integrationType = type,
                isCompatible = authed && bands.isNotEmpty(),
                detectedModel = conn.model.ifBlank { "MikroTik Router" },
                supports24GhzControl = has24,
                supports5GhzControl = has5,
                supportsGuestWifiControl = hasGuest,
                supportsNativeScheduling = authed,
                summary = if (authed && bands.isNotEmpty()) {
                    "Full MikroTik compatibility + Native Router Scheduling"
                } else {
                    "MikroTik check failed: ${conn.message}"
                },
                unsupportedExplanation = if (!authed || bands.isEmpty()) {
                    "Verify RouterOS API user policy includes 'read,write,api' and wireless package is active."
                } else null,
                checks = checks
            )
        }

    override suspend fun installNativeSchedule(
        config: RouterConfig,
        windows: List<PrayerWifiWindowSpec>
    ): NativeScheduleResult = withContext(Dispatchers.IO) {
        runCatching {
            openSession(config).use { client ->
                val ifaces = discoverWirelessInterfaces(client)
                if (ifaces.isEmpty()) {
                    return@use NativeScheduleResult(
                        installed = false,
                        verified = false,
                        installedJobCount = 0,
                        message = "No MikroTik wireless interfaces found to schedule."
                    )
                }

                // Remove previously installed WiFi Killer scheduler jobs
                val existing = client.execute("/system/scheduler/print")
                existing.filter { it["name"]?.startsWith("wifikiller_") == true }
                    .forEach { row ->
                        row[".id"]?.let { id ->
                            client.execute("/system/scheduler/remove", listOf("=numbers=$id"))
                        }
                    }

                var added = 0
                for (w in windows) {
                    val matching = ifaces.filter { it.band in w.bands }.ifEmpty { ifaces }
                    val offScript = matching.joinToString("; ") { iface ->
                        val base = if (iface.isWifiWave2) "/interface wifi" else "/interface wireless"
                        "$base set [find name=\"${iface.name}\"] disabled=yes"
                    }
                    val onScript = matching.joinToString("; ") { iface ->
                        val base = if (iface.isWifiWave2) "/interface wifi" else "/interface wireless"
                        "$base set [find name=\"${iface.name}\"] disabled=no"
                    }
                    val offTime = String.format("%02d:%02d:00", w.offHour, w.offMinute)
                    val onTime = String.format("%02d:%02d:00", w.onHour, w.onMinute)

                    client.execute(
                        "/system/scheduler/add",
                        listOf(
                            "=name=wifikiller_${w.prayerName.name.lowercase()}_off",
                            "=start-time=$offTime",
                            "=interval=1d",
                            "=on-event=$offScript",
                            "=comment=WiFi Killer Prayer Schedule"
                        )
                    )
                    added++

                    client.execute(
                        "/system/scheduler/add",
                        listOf(
                            "=name=wifikiller_${w.prayerName.name.lowercase()}_on",
                            "=start-time=$onTime",
                            "=interval=1d",
                            "=on-event=$onScript",
                            "=comment=WiFi Killer Prayer Schedule"
                        )
                    )
                    added++
                }

                // Verify installed scheduler items directly from RouterOS
                val verifiedCount = client.execute("/system/scheduler/print")
                    .count { it["name"]?.startsWith("wifikiller_") == true }

                NativeScheduleResult(
                    installed = verifiedCount > 0,
                    verified = verifiedCount == added,
                    installedJobCount = verifiedCount,
                    message = "Verified $verifiedCount native /system/scheduler jobs installed on MikroTik."
                )
            }
        }.getOrElse { ex ->
            NativeScheduleResult(
                installed = false,
                verified = false,
                installedJobCount = 0,
                message = "Failed to install MikroTik native schedule: ${ex.message}"
            )
        }
    }

    private data class MikrotikWifiIface(
        val id: String,
        val name: String,
        val band: WifiBand,
        val enabled: Boolean,
        val ssid: String?,
        val isWifiWave2: Boolean
    )

    private fun discoverWirelessInterfaces(client: RouterOsClient): List<MikrotikWifiIface> {
        val result = mutableListOf<MikrotikWifiIface>()
        val legacy = runCatching { client.execute("/interface/wireless/print") }.getOrDefault(emptyList())
        for (row in legacy) {
            val id = row[".id"] ?: continue
            val name = row["name"] ?: id
            val bandStr = row["band"]?.lowercase().orEmpty()
            val freq = row["frequency"]?.toIntOrNull() ?: 0
            val master = row["master-interface"]
            val ssid = row["ssid"]
            val isGuest = !master.isNullOrBlank() ||
                name.contains("guest", ignoreCase = true) ||
                ssid?.contains("guest", ignoreCase = true) == true
            val band = when {
                isGuest -> WifiBand.GUEST_WIFI
                bandStr.contains("5ghz") || freq >= 4900 -> WifiBand.BAND_5_GHZ
                else -> WifiBand.BAND_2_4_GHZ
            }
            val disabled = row["disabled"] == "true" || row["disabled"] == "yes"
            result += MikrotikWifiIface(
                id = id,
                name = name,
                band = band,
                enabled = !disabled,
                ssid = ssid,
                isWifiWave2 = false
            )
        }

        if (result.isEmpty()) {
            val wifiV7 = runCatching { client.execute("/interface/wifi/print") }.getOrDefault(emptyList())
            for (row in wifiV7) {
                val id = row[".id"] ?: continue
                val name = row["name"] ?: id
                val bandStr = row["configuration.mode"] ?: row["channel.band"].orEmpty()
                val freq = row["channel.frequency"]?.toIntOrNull() ?: 0
                val ssid = row["configuration.ssid"]
                val isGuest = !row["master-interface"].isNullOrBlank() ||
                    name.contains("guest", ignoreCase = true) ||
                    ssid?.contains("guest", ignoreCase = true) == true
                val band = when {
                    isGuest -> WifiBand.GUEST_WIFI
                    bandStr.contains("5g", ignoreCase = true) || freq >= 4900 -> WifiBand.BAND_5_GHZ
                    else -> WifiBand.BAND_2_4_GHZ
                }
                val disabled = row["disabled"] == "true" || row["disabled"] == "yes"
                result += MikrotikWifiIface(
                    id = id,
                    name = name,
                    band = band,
                    enabled = !disabled,
                    ssid = ssid,
                    isWifiWave2 = true
                )
            }
        }
        return result
    }

    private fun queryRadioStatus(
        client: RouterOsClient,
        model: String,
        version: String,
        uptime: String,
        lanIp: String
    ): RouterRadioStatus {
        val bands = discoverWirelessInterfaces(client).map { iface ->
            RouterBandState(
                band = iface.band,
                interfaceName = iface.name,
                enabled = iface.enabled,
                ssid = iface.ssid
            )
        }
        val dns = runCatching { client.execute("/ip/dns/print").firstOrNull() }.getOrNull()
        val dnsList = dns?.get("servers")?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val sysInfo = RouterSystemInfo(
            connectionDuration = uptime,
            lanIpAddress = lanIp.trim(),
            firmwareVersion = version,
            preferredDns = dnsList.getOrNull(0).orEmpty(),
            alternateDns = dnsList.getOrNull(1).orEmpty()
        ).takeIf { it.hasAnyData() }

        return RouterRadioStatus(
            reachable = true,
            authenticated = true,
            routerModel = model,
            firmwareVersion = version,
            bands = bands,
            systemInfo = sysInfo
        )
    }

    private fun openSession(config: RouterConfig): RouterOsClient {
        val port = config.port.takeIf { it > 0 } ?: if (config.useHttps) 8729 else 8728
        val socket = if (config.useHttps) {
            SSLSocketFactory.getDefault().createSocket().apply {
                connect(InetSocketAddress(config.routerIp.trim(), port), 5000)
                soTimeout = 7000
            }
        } else {
            Socket().apply {
                connect(InetSocketAddress(config.routerIp.trim(), port), 5000)
                soTimeout = 7000
            }
        }
        val client = RouterOsClient(socket)
        client.login(config.username, config.password)
        return client
    }

    private class MikroTikAuthException(message: String) : Exception(message)

    /**
     * Minimal binary RouterOS API client supporting length-encoded words and both modern & MD5 login.
     */
    private class RouterOsClient(private val socket: Socket) : AutoCloseable {
        private val input: InputStream = socket.getInputStream()
        private val output: OutputStream = socket.getOutputStream()

        fun login(username: String, password: String) {
            val firstResp = executeRaw("/login", listOf("=name=$username", "=password=$password"))
            val trap = firstResp.firstOrNull { it.type == "!trap" }
            if (trap != null) {
                throw MikroTikAuthException(trap.attrs["message"] ?: "MikroTik login failed")
            }
            val done = firstResp.firstOrNull { it.type == "!done" }
            val challengeHex = done?.attrs?.get("ret")
            if (!challengeHex.isNullOrBlank()) {
                // Legacy RouterOS (<6.43) MD5 challenge-response login
                val challengeBytes = challengeHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                val md5 = MessageDigest.getInstance("MD5").apply {
                    update(0.toByte())
                    update(password.toByteArray(Charsets.UTF_8))
                    update(challengeBytes)
                }.digest().joinToString("") { "%02x".format(it) }
                val legacyResp = executeRaw("/login", listOf("=name=$username", "=response=00$md5"))
                val legacyTrap = legacyResp.firstOrNull { it.type == "!trap" }
                if (legacyTrap != null) {
                    throw MikroTikAuthException(legacyTrap.attrs["message"] ?: "MikroTik authentication failed")
                }
            }
        }

        fun execute(command: String, args: List<String> = emptyList()): List<Map<String, String>> {
            val sentences = executeRaw(command, args)
            val trap = sentences.firstOrNull { it.type == "!trap" }
            if (trap != null) {
                throw IOException(trap.attrs["message"] ?: "RouterOS command $command failed")
            }
            return sentences.filter { it.type == "!re" }.map { it.attrs }
        }

        private data class Sentence(val type: String, val attrs: Map<String, String>)

        private fun executeRaw(command: String, args: List<String>): List<Sentence> {
            writeWord(command)
            for (arg in args) writeWord(arg)
            writeWord("")
            output.flush()

            val result = mutableListOf<Sentence>()
            while (true) {
                val words = mutableListOf<String>()
                while (true) {
                    val word = readWord()
                    if (word.isEmpty()) break
                    words += word
                }
                if (words.isEmpty()) continue
                val type = words.first()
                val attrs = mutableMapOf<String, String>()
                for (w in words.drop(1)) {
                    if (w.startsWith("=")) {
                        val idx = w.indexOf('=', 1)
                        if (idx > 0) {
                            attrs[w.substring(1, idx)] = w.substring(idx + 1)
                        }
                    }
                }
                result += Sentence(type, attrs)
                if (type == "!done") break
            }
            return result
        }

        private fun writeWord(word: String) {
            val bytes = word.toByteArray(Charsets.UTF_8)
            val lenOut = ByteArrayOutputStream()
            val len = bytes.size
            when {
                len < 0x80 -> lenOut.write(len)
                len < 0x4000 -> {
                    val v = len or 0x8000
                    lenOut.write((v shr 8) and 0xFF)
                    lenOut.write(v and 0xFF)
                }
                len < 0x200000 -> {
                    val v = len or 0xC00000
                    lenOut.write((v shr 16) and 0xFF)
                    lenOut.write((v shr 8) and 0xFF)
                    lenOut.write(v and 0xFF)
                }
                len < 0x10000000 -> {
                    val v = len or 0xE0000000.toInt()
                    lenOut.write((v shr 24) and 0xFF)
                    lenOut.write((v shr 16) and 0xFF)
                    lenOut.write((v shr 8) and 0xFF)
                    lenOut.write(v and 0xFF)
                }
                else -> {
                    lenOut.write(0xF0)
                    lenOut.write((len shr 24) and 0xFF)
                    lenOut.write((len shr 16) and 0xFF)
                    lenOut.write((len shr 8) and 0xFF)
                    lenOut.write(len and 0xFF)
                }
            }
            output.write(lenOut.toByteArray())
            if (bytes.isNotEmpty()) output.write(bytes)
        }

        private fun readWord(): String {
            val len = readLength()
            if (len == 0) return ""
            val buf = ByteArray(len)
            var offset = 0
            while (offset < len) {
                val read = input.read(buf, offset, len - offset)
                if (read < 0) throw EOFException("Unexpected end of RouterOS stream")
                offset += read
            }
            return String(buf, Charsets.UTF_8)
        }

        private fun readLength(): Int {
            val b0 = input.read()
            if (b0 < 0) throw EOFException("Unexpected end of RouterOS stream")
            return when {
                (b0 and 0x80) == 0 -> b0
                (b0 and 0xC0) == 0x80 -> ((b0 and 0x3F) shl 8) or readByte()
                (b0 and 0xE0) == 0xC0 -> ((b0 and 0x1F) shl 16) or (readByte() shl 8) or readByte()
                (b0 and 0xF0) == 0xE0 -> ((b0 and 0x0F) shl 24) or (readByte() shl 16) or (readByte() shl 8) or readByte()
                else -> (readByte() shl 24) or (readByte() shl 16) or (readByte() shl 8) or readByte()
            }
        }

        private fun readByte(): Int {
            val b = input.read()
            if (b < 0) throw EOFException("Unexpected end of RouterOS stream")
            return b
        }

        override fun close() {
            runCatching { socket.close() }
        }
    }
}

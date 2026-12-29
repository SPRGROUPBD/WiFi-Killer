package com.example.router

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

data class DiscoveredNetworkInfo(
    val onWifi: Boolean,
    val gatewayIp: String?,
    val localIp: String?,
    val interfaceName: String?
)

class NetworkDiscoveryService(private val context: Context) {

    @Suppress("DEPRECATION")
    fun getWifiNetwork(): Network? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        return cm.allNetworks.firstOrNull { network ->
            cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    @Suppress("DEPRECATION")
    fun getCurrentWifiNetworkInfo(): DiscoveredNetworkInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return DiscoveredNetworkInfo(false, null, null, null)

        val wifiNetwork = getWifiNetwork()
        val activeNetwork = cm.activeNetwork
        val targetNetwork = wifiNetwork ?: activeNetwork
        val capabilities = targetNetwork?.let { cm.getNetworkCapabilities(it) }
        val onWifi = wifiNetwork != null || capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val linkProps = targetNetwork?.let { cm.getLinkProperties(it) }

        val gatewayIp = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
            ?: linkProps?.routes
                ?.firstOrNull { it.gateway is Inet4Address && !it.gateway!!.isAnyLocalAddress }
                ?.gateway?.hostAddress

        val localIp = linkProps?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address }
            ?.address?.hostAddress

        return DiscoveredNetworkInfo(
            onWifi = onWifi,
            gatewayIp = gatewayIp,
            localIp = localIp,
            interfaceName = linkProps?.interfaceName
        )
    }

    fun newOkHttpBuilder(
        host: String,
        connectTimeoutSec: Long = 5,
        readTimeoutSec: Long = 8
    ): OkHttpClient.Builder {
        val builder = OkHttpClient.Builder()
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
        if (shouldBindToWifiSocket(host)) {
            getWifiNetwork()?.let { wifiNet ->
                builder.socketFactory(wifiNet.socketFactory)
            }
        }
        return builder
    }

    suspend fun probeTcpPort(
        host: String,
        port: Int,
        timeoutMs: Int = 1800,
        allowRemote: Boolean = false
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!isHostAllowed(host, allowRemote)) return@withContext false
            if (port !in 1..65535) return@withContext false
            val trimmed = host.trim()
            val socketFactory = if (shouldBindToWifiSocket(trimmed)) getWifiNetwork()?.socketFactory else null
            runCatching {
                val socket = socketFactory?.createSocket() ?: Socket()
                socket.use {
                    it.connect(InetSocketAddress(trimmed, port), timeoutMs)
                    true
                }
            }.getOrElse {
                if (socketFactory != null) {
                    runCatching {
                        Socket().use {
                            it.connect(InetSocketAddress(trimmed, port), timeoutMs)
                            true
                        }
                    }.getOrDefault(false)
                } else {
                    false
                }
            }
        }

    fun isHostAllowed(host: String, allowRemote: Boolean): Boolean {
        return if (allowRemote) {
            isValidRemoteHost(host) || isSafeLocalOrPrivateHost(host)
        } else {
            isSafeLocalOrPrivateHost(host)
        }
    }

    /**
     * Validates an explicit Remote Web-based Management host (public IPv4 or DDNS hostname).
     * Rejects URL schemes, paths, queries, credentials, whitespace, and loopback/metadata hosts.
     */
    fun isValidRemoteHost(host: String): Boolean {
        val trimmed = host.trim()
        if (trimmed.isEmpty() || trimmed.length > 253) return false
        if (trimmed.any { it.isWhitespace() || it in setOf('/', '\\', '?', '#', '@', '%', ':') }) {
            return false
        }
        if (trimmed.equals("localhost", ignoreCase = true) ||
            trimmed == "127.0.0.1" ||
            trimmed.startsWith("169.254.") ||
            trimmed.startsWith("0.")
        ) {
            return false
        }
        val ipv4 = parseIpv4(trimmed)
        if (ipv4 != null) {
            val (a, b) = ipv4[0] to ipv4[1]
            // Must be a valid non-loopback, non-link-local, non-multicast IPv4 address
            if (a == 127 || a == 0 || a >= 224) return false
            if (a == 169 && b == 254) return false
            return true
        }
        // Hostname / DDNS validation (RFC 1123 labels with at least one dot)
        val labelRegex = Regex("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$")
        val labels = trimmed.split(".")
        return labels.size >= 2 && labels.all { labelRegex.matches(it) }
    }

    /**
     * Ensures the app only communicates with a valid local/private LAN IP or local hostname,
     * preventing unintended external network scanning or credential leakage.
     */
    fun isSafeLocalOrPrivateHost(host: String): Boolean {
        val trimmed = host.trim()
        if (trimmed.isEmpty() || trimmed.contains(" ") || trimmed.contains("/")) return false
        if (trimmed.endsWith(".local", ignoreCase = true) || trimmed.endsWith(".lan", ignoreCase = true)) {
            return true
        }
        if (isPrivateIpv4Literal(trimmed)) return true
        return runCatching {
            val addr = InetAddress.getByName(trimmed)
            addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isLoopbackAddress
        }.getOrDefault(false)
    }

    private fun shouldBindToWifiSocket(host: String): Boolean {
        val trimmed = host.trim()
        if (isLoopbackHost(trimmed)) return false
        return isPrivateIpv4Literal(trimmed) ||
            trimmed.endsWith(".local", ignoreCase = true) ||
            trimmed.endsWith(".lan", ignoreCase = true)
    }

    companion object {
        fun isLoopbackHost(host: String): Boolean {
            val t = host.trim().lowercase()
            return t == "127.0.0.1" || t == "localhost" || t == "::1"
        }

        private fun parseIpv4(host: String): List<Int>? {
            val parts = host.trim().split(".")
            if (parts.size != 4) return null
            val octets = parts.map { it.toIntOrNull() ?: return null }
            if (octets.any { it !in 0..255 }) return null
            return octets
        }

        fun isPrivateIpv4Literal(host: String): Boolean {
            val octets = parseIpv4(host) ?: return false
            val (a, b) = octets[0] to octets[1]
            return a == 10 ||
                a == 127 ||
                (a == 192 && b == 168) ||
                (a == 172 && b in 16..31) ||
                (a == 169 && b == 254)
        }
    }
}

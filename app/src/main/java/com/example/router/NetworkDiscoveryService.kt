package com.example.router

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class DiscoveredNetworkInfo(
    val onWifi: Boolean,
    val gatewayIp: String?,
    val localIp: String?,
    val interfaceName: String?
)

class NetworkDiscoveryService(private val context: Context) {

    @Suppress("DEPRECATION")
    fun getCurrentWifiNetworkInfo(): DiscoveredNetworkInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return DiscoveredNetworkInfo(false, null, null, null)

        val wifiNetwork = cm.allNetworks.firstOrNull { network ->
            cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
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

    suspend fun probeTcpPort(host: String, port: Int, timeoutMs: Int = 1800): Boolean =
        withContext(Dispatchers.IO) {
            if (!isSafeLocalOrPrivateHost(host)) return@withContext false
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host.trim(), port), timeoutMs)
                    true
                }
            }.getOrDefault(false)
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

    companion object {
        fun isPrivateIpv4Literal(host: String): Boolean {
            val parts = host.trim().split(".")
            if (parts.size != 4) return false
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            val (a, b) = octets[0] to octets[1]
            return a == 10 ||
                a == 127 ||
                (a == 192 && b == 168) ||
                (a == 172 && b in 16..31) ||
                (a == 169 && b == 254)
        }
    }
}

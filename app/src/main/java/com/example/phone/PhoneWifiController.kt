package com.example.phone

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.StateFlow

data class PhoneWifiResult(
    val success: Boolean,
    val needsVpnConsent: Boolean = false,
    val methodUsed: String,
    val message: String
)

/**
 * Automatically disconnects/pauses and restores the phone's own WiFi / internet access:
 * - On Android 8–9 (API 26–28): toggles the phone WiFi radio directly via WifiManager.
 * - On Android 10+ (API 29+): uses the local on-device PrayerWifiFocusVpnService
 *   (no external servers, zero data leaves the phone) because Android restricts direct
 *   setWifiEnabled() calls from third-party apps.
 */
class PhoneWifiController(private val context: Context) {

    val isFocusVpnActive: StateFlow<Boolean> = PrayerWifiFocusVpnService.isActive
    val activePrayerLabel: StateFlow<String?> = PrayerWifiFocusVpnService.activePrayerLabel

    fun isLegacyDirectWifiSupported(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    fun isVpnPermissionGranted(): Boolean =
        if (isLegacyDirectWifiSupported()) true else VpnService.prepare(context) == null

    fun createVpnPrepareIntent(): Intent? =
        if (isLegacyDirectWifiSupported()) null else VpnService.prepare(context)

    fun isPhoneWifiConnected(): Boolean {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return wm?.isWifiEnabled == true
    }

    fun isCurrentlyPaused(): Boolean {
        return if (isLegacyDirectWifiSupported()) {
            !isPhoneWifiConnected()
        } else {
            PrayerWifiFocusVpnService.isActive.value
        }
    }

    @Suppress("DEPRECATION")
    fun setPhoneWifiEnabled(enabled: Boolean, prayerLabel: String = "Prayer"): PhoneWifiResult {
        if (isLegacyDirectWifiSupported()) {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                ?: return PhoneWifiResult(
                    success = false,
                    methodUsed = "Legacy WifiManager",
                    message = "Unable to access phone WiFi service."
                )
            val changed = runCatching { wm.setWifiEnabled(enabled) }.getOrDefault(false)
            return if (changed) {
                PhoneWifiResult(
                    success = true,
                    methodUsed = "Phone WiFi Radio",
                    message = if (enabled) "Phone WiFi reconnected." else "Phone WiFi turned OFF for $prayerLabel."
                )
            } else {
                PhoneWifiResult(
                    success = false,
                    methodUsed = "Phone WiFi Radio",
                    message = "Android blocked toggling WiFi directly."
                )
            }
        }

        if (!enabled) {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                return PhoneWifiResult(
                    success = false,
                    needsVpnConsent = true,
                    methodUsed = "Local Focus VPN",
                    message = "Tap 'Grant Focus Permission' once to allow automatic prayer-time internet pause."
                )
            }
            val startIntent = Intent(context, PrayerWifiFocusVpnService::class.java).apply {
                action = PrayerWifiFocusVpnService.ACTION_START
                putExtra(PrayerWifiFocusVpnService.EXTRA_PRAYER_LABEL, prayerLabel)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, startIntent)
                PhoneWifiResult(
                    success = true,
                    methodUsed = "Local Focus VPN",
                    message = "Phone internet paused for $prayerLabel. Will restore automatically when prayer ends."
                )
            }.getOrElse { ex ->
                PhoneWifiResult(
                    success = false,
                    methodUsed = "Local Focus VPN",
                    message = "Could not start Focus VPN: ${ex.message}"
                )
            }
        } else {
            val stopIntent = Intent(context, PrayerWifiFocusVpnService::class.java).apply {
                action = PrayerWifiFocusVpnService.ACTION_STOP
            }
            return runCatching {
                context.startService(stopIntent)
                PhoneWifiResult(
                    success = true,
                    methodUsed = "Local Focus VPN",
                    message = "Phone WiFi/internet restored."
                )
            }.getOrElse {
                PhoneWifiResult(
                    success = true,
                    methodUsed = "Local Focus VPN",
                    message = "Phone WiFi/internet is already active."
                )
            }
        }
    }
}

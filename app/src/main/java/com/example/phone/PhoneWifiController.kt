package com.example.phone

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings

data class PhoneWifiResult(
    val success: Boolean,
    val requiresSystemPanel: Boolean = false,
    val methodUsed: String,
    val message: String
)

/**
 * Controls the phone's own Wi-Fi state without any VPN service:
 * - On Android 8–9 (API 26–28): toggles the phone Wi-Fi radio directly via WifiManager.
 * - On Android 10+ (API 29+): Android blocks third-party apps from calling setWifiEnabled().
 *   No VPN is used; instead, this opens the official Android Wi-Fi quick panel and triggers
 *   actionable prayer-time notifications so the user can toggle Wi-Fi in one tap.
 */
class PhoneWifiController(private val context: Context) {

    fun isLegacyDirectWifiSupported(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    @Suppress("DEPRECATION")
    fun isPhoneWifiConnected(): Boolean {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return wm?.isWifiEnabled == true
    }

    fun isCurrentlyPaused(): Boolean = !isPhoneWifiConnected()

    fun createSystemWifiPanelIntent(): Intent {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Settings.Panel.ACTION_WIFI
        } else {
            Settings.ACTION_WIFI_SETTINGS
        }
        return Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openSystemWifiPanel(): Boolean {
        return runCatching {
            context.startActivity(createSystemWifiPanelIntent())
            true
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            }.getOrDefault(false)
        }
    }

    @Suppress("DEPRECATION")
    fun setPhoneWifiEnabled(enabled: Boolean, prayerLabel: String = "Prayer"): PhoneWifiResult {
        if (isLegacyDirectWifiSupported()) {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                ?: return PhoneWifiResult(
                    success = false,
                    methodUsed = "Legacy WifiManager",
                    message = "Unable to access phone Wi-Fi service."
                )
            val changed = runCatching { wm.setWifiEnabled(enabled) }.getOrDefault(false)
            return if (changed) {
                PhoneWifiResult(
                    success = true,
                    methodUsed = "Phone Wi-Fi Radio",
                    message = if (enabled) "Phone Wi-Fi turned ON." else "Phone Wi-Fi turned OFF for $prayerLabel."
                )
            } else {
                PhoneWifiResult(
                    success = false,
                    requiresSystemPanel = true,
                    methodUsed = "Phone Wi-Fi Radio",
                    message = "Android blocked automatic Wi-Fi toggle. Use the Wi-Fi panel to switch it manually."
                )
            }
        }

        val actionText = if (enabled) "turn ON Wi-Fi" else "turn OFF Wi-Fi for $prayerLabel"
        return PhoneWifiResult(
            success = false,
            requiresSystemPanel = true,
            methodUsed = "System Wi-Fi Panel",
            message = "Android 10+ does not allow apps to toggle Wi-Fi directly without a VPN. Tap Open Wi-Fi Panel to $actionText."
        )
    }
}

package com.example.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local, on-device Focus VPN that temporarily drops outbound network packets during prayer time
 * on Android 10+ (where third-party apps can no longer toggle the Wi-Fi radio directly).
 *
 * No external VPN server is used and zero traffic leaves the device or is logged.
 */
class PrayerWifiFocusVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopBlocking()
            stopSelf()
            return START_NOT_STICKY
        }

        val prayerLabel = intent?.getStringExtra(EXTRA_PRAYER_LABEL).orEmpty().ifBlank { "Prayer" }
        startForeground(NOTIFICATION_ID, buildNotification(prayerLabel))
        startBlocking(prayerLabel)
        return START_STICKY
    }

    override fun onRevoke() {
        stopBlocking()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopBlocking()
        super.onDestroy()
    }

    private fun startBlocking(prayerLabel: String) {
        if (vpnInterface != null) {
            _isActive.value = true
            _activePrayerLabel.value = prayerLabel
            return
        }
        runCatching {
            val builder = Builder()
                .setSession("WiFi Killer Focus ($prayerLabel)")
                .setMtu(1500)
                .addAddress("10.215.173.1", 30)
                .addRoute("0.0.0.0", 0)
                .addAddress("fd00:1:fd00:1::1", 128)
                .addRoute("::", 0)
                .addDnsServer("10.215.173.2")
                .setBlocking(false)
            // Keep our own app exempt so alarms and local diagnostics never stall
            runCatching { builder.addDisallowedApplication(packageName) }
            vpnInterface = builder.establish()
        }.onSuccess {
            if (vpnInterface != null) {
                _isActive.value = true
                _activePrayerLabel.value = prayerLabel
            } else {
                _isActive.value = false
                _activePrayerLabel.value = null
                stopSelf()
            }
        }.onFailure {
            _isActive.value = false
            _activePrayerLabel.value = null
            stopSelf()
        }
    }

    private fun stopBlocking() {
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        _isActive.value = false
        _activePrayerLabel.value = null
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun buildNotification(prayerLabel: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager != null && manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Prayer Focus Mode",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active while phone internet is paused during prayer time."
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PrayerWifiFocusVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Phone WiFi Paused — $prayerLabel")
            .setContentText("Internet is paused locally on your phone for prayer time.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Restore Now", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.example.action.FOCUS_VPN_START"
        const val ACTION_STOP = "com.example.action.FOCUS_VPN_STOP"
        const val EXTRA_PRAYER_LABEL = "extra_prayer_label"
        private const val CHANNEL_ID = "prayer_focus_vpn"
        private const val NOTIFICATION_ID = 7001

        private val _isActive = MutableStateFlow(false)
        val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

        private val _activePrayerLabel = MutableStateFlow<String?>(null)
        val activePrayerLabel: StateFlow<String?> = _activePrayerLabel.asStateFlow()
    }
}

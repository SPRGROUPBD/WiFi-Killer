package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.AppLanguage
import com.example.data.db.PrayerName
import com.example.i18n.AppStrings

class NotificationHelper(private val context: Context) {

    fun createChannels() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val prayerChannel = NotificationChannel(
            CHANNEL_PRAYER,
            context.getString(R.string.notification_channel_prayer_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_prayer_desc)
        }

        val wifiChannel = NotificationChannel(
            CHANNEL_WIFI,
            context.getString(R.string.notification_channel_wifi_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_wifi_desc)
        }

        val statusChannel = NotificationChannel(
            CHANNEL_STATUS,
            context.getString(R.string.notification_channel_status_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_status_desc)
        }

        val adhanChannel = NotificationChannel(
            CHANNEL_ADHAN,
            context.getString(R.string.notification_channel_adhan_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_adhan_desc)
            setSound(null, null)
        }

        val quranChannel = NotificationChannel(
            CHANNEL_QURAN,
            context.getString(R.string.notification_channel_quran_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_quran_desc)
            setSound(null, null)
        }

        manager.createNotificationChannels(
            listOf(prayerChannel, wifiChannel, statusChannel, adhanChannel, quranChannel)
        )
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyUpcomingPrayer(prayer: PrayerName, minutesUntilOff: Int, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) {
            "আসন্ন নামাজের সময়: ${AppStrings.prayerName(prayer, lang)}"
        } else {
            "Upcoming Prayer: ${AppStrings.prayerName(prayer, lang)}"
        }
        val body = if (lang == AppLanguage.BENGALI) {
            "${AppStrings.prayerPossessiveBn(prayer)} নামাজের আর $minutesUntilOff মিনিট বাকি। সময় হলে ফোনের Wi-Fi বন্ধ করতে প্রস্তুত থাকুন।"
        } else {
            "${AppStrings.prayerName(prayer, lang)} begins in $minutesUntilOff min. Get ready to disconnect Wi-Fi for Salah."
        }
        post(1000 + prayer.order, CHANNEL_PRAYER, title, body)
    }

    fun notifyWifiDisconnected(prayer: PrayerName, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) "WiFi বন্ধ করা হয়েছে" else "Router WiFi Paused"
        val body = if (lang == AppLanguage.BENGALI) {
            "${AppStrings.prayerPossessiveBn(prayer)} নামাজের সময় হয়েছে। WiFi বন্ধ করা হয়েছে।"
        } else {
            "It is time for ${AppStrings.prayerName(prayer, lang)} prayer. Router WiFi has been turned OFF."
        }
        post(2000 + prayer.order, CHANNEL_WIFI, title, body)
    }

    fun notifyWifiReconnected(prayer: PrayerName, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) "WiFi পুনরায় চালু হয়েছে" else "Router WiFi Restored"
        val body = if (lang == AppLanguage.BENGALI) {
            "নামাজের নির্ধারিত সময় শেষ। WiFi পুনরায় চালু হয়েছে।"
        } else {
            "Prayer duration has ended. Router WiFi is back ON."
        }
        post(3000 + prayer.order, CHANNEL_WIFI, title, body)
    }

    fun notifyPhoneWifiPaused(prayer: PrayerName, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) "ফোনের WiFi / ইন্টারনেট বিরতিতে" else "Phone WiFi Paused"
        val body = if (lang == AppLanguage.BENGALI) {
            "${AppStrings.prayerPossessiveBn(prayer)} নামাজের সময় হয়েছে। সময় শেষ হলে ফোনের সংযোগ নিজে থেকেই চালু হবে।"
        } else {
            "It is time for ${AppStrings.prayerName(prayer, lang)} prayer. Your phone internet is paused and will reconnect automatically when prayer ends."
        }
        post(2100 + prayer.order, CHANNEL_WIFI, title, body)
    }

    fun notifyPhoneWifiRestored(prayer: PrayerName, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) "ফোনের Wi-Fi পুনরায় চালু হয়েছে" else "Phone Wi-Fi Reconnected"
        val body = if (lang == AppLanguage.BENGALI) {
            "${AppStrings.prayerPossessiveBn(prayer)} নামাজের সময় শেষ। ফোনের Wi-Fi আবার চালু হয়েছে।"
        } else {
            "${AppStrings.prayerName(prayer, lang)} duration has ended. Your phone Wi-Fi is back ON."
        }
        post(3100 + prayer.order, CHANNEL_WIFI, title, body)
    }

    fun notifyPhoneWifiPanelReminder(prayer: PrayerName, turnOn: Boolean, lang: AppLanguage) {
        if (!hasNotificationPermission()) return
        val title = if (turnOn) {
            if (lang == AppLanguage.BENGALI) "নামাজ শেষ — Wi-Fi চালু করুন" else "Prayer Ended — Turn Wi-Fi ON"
        } else {
            if (lang == AppLanguage.BENGALI) "${AppStrings.prayerName(prayer, lang)} নামাজের সময় — Wi-Fi বন্ধ করুন" else "${AppStrings.prayerName(prayer, lang)} Prayer Time — Turn Wi-Fi OFF"
        }
        val body = if (turnOn) {
            if (lang == AppLanguage.BENGALI) "নির্ধারিত সময় শেষ হয়েছে। নিচের বাটনে ট্যাপ করে Wi-Fi চালু করুন।" else "Your prayer window is complete. Tap below to open the Wi-Fi panel and reconnect."
        } else {
            if (lang == AppLanguage.BENGALI) "Android 10+ এ অ্যাপ থেকে সরাসরি Wi-Fi বন্ধ করা যায় না। নিচের বাটনে ট্যাপ করে ১ ক্লিকে বন্ধ করুন।" else "Android 10+ requires a quick tap in the system Wi-Fi panel to switch off Wi-Fi."
        }
        val panelIntent = Intent(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val id = (if (turnOn) 3200 else 2200) + prayer.order
        val actionLabel = if (lang == AppLanguage.BENGALI) "Wi-Fi প্যানেল খুলুন" else "Open Wi-Fi Panel"
        val pendingPanel = PendingIntent.getActivity(
            context,
            id,
            panelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_WIFI)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingPanel)
            .addAction(R.drawable.ic_launcher_foreground, actionLabel, pendingPanel)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }

    fun notifyRouterDisconnected(reason: String, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) "রাউটার সংযোগ বিচ্ছিন্ন" else "Router Disconnected"
        val body = if (lang == AppLanguage.BENGALI) {
            "রাউটারের সাথে সংযোগ পাওয়া যায়নি: $reason"
        } else {
            "Could not reach your home router: $reason"
        }
        post(4001, CHANNEL_STATUS, title, body)
    }

    fun notifyUnsupportedRouter(reason: String, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) "অসমর্থিত রাউটার" else "Unsupported Router Detected"
        val body = reason
        post(4002, CHANNEL_STATUS, title, body)
    }

    fun notifyScheduleUpdateSuccess(detail: String, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) "নামাজের সময়সূচি হালনাগাদ" else "Prayer Schedule Updated"
        post(4003, CHANNEL_STATUS, title, detail)
    }

    fun notifyScheduleExecutionFailure(prayer: PrayerName, action: String, error: String, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) {
            "শিডিউল ব্যর্থ (${AppStrings.prayerName(prayer, lang)})"
        } else {
            "Schedule Execution Failed (${AppStrings.prayerName(prayer, lang)})"
        }
        val body = "$action: $error"
        post(4100 + prayer.order, CHANNEL_STATUS, title, body)
    }

    private fun post(id: Int, channelId: String, title: String, body: String) {
        if (!hasNotificationPermission()) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (channelId == CHANNEL_WIFI) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT
            )
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }

    companion object {
        const val CHANNEL_PRAYER = "prayer_alerts"
        const val CHANNEL_WIFI = "wifi_control_events"
        const val CHANNEL_STATUS = "router_status"
        const val CHANNEL_ADHAN = "adhan_playback"
        const val CHANNEL_QURAN = "quran_playback"
    }
}

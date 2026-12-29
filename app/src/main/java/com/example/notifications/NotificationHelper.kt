package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
            listOf(prayerChannel, statusChannel, adhanChannel, quranChannel)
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

    fun notifyUpcomingPrayer(
        prayer: PrayerName,
        minutesUntilAdhan: Int,
        lang: AppLanguage,
        isFridayJumuah: Boolean = false
    ) {
        val name = AppStrings.prayerName(prayer, lang, isFridayJumuah)
        val title = if (lang == AppLanguage.BENGALI) {
            "আসন্ন নামাজের সময়: $name"
        } else {
            "Upcoming Prayer: $name"
        }
        val body = if (lang == AppLanguage.BENGALI) {
            "$name আযানের আর $minutesUntilAdhan মিনিট বাকি। নামাজের জন্য প্রস্তুত হোন।"
        } else {
            "$name Adhan begins in $minutesUntilAdhan min. Please prepare for Salah."
        }
        post(1000 + prayer.order, CHANNEL_PRAYER, title, body)
    }

    fun notifyScheduleUpdateSuccess(detail: String, lang: AppLanguage) {
        val title = if (lang == AppLanguage.BENGALI) "নামাজের সময়সূচি হালনাগাদ" else "Prayer Schedule Updated"
        post(4003, CHANNEL_STATUS, title, detail)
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
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }

    companion object {
        const val CHANNEL_PRAYER = "prayer_alerts"
        const val CHANNEL_STATUS = "schedule_status"
        const val CHANNEL_ADHAN = "adhan_playback"
        const val CHANNEL_QURAN = "quran_playback"
    }
}

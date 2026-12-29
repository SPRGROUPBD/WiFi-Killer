package com.example.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.adhan.AdhanPreferences
import com.example.data.db.PrayerName
import com.example.data.db.WiFiKillerRepository
import com.example.prayer.PrayerTimeEngine
import com.example.prayer.PrayerTimingPreferences
import com.example.prayer.PrayerTimingPrefs
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

enum class ScheduledActionType {
    UPCOMING_ALERT,
    ADHAN_PLAY
}

class PrayerSchedulerManager(
    private val context: Context,
    private val repository: WiFiKillerRepository,
    private val prayerEngine: PrayerTimeEngine,
    private val adhanPreferences: AdhanPreferences? = null,
    private val timingPreferences: PrayerTimingPreferences? = null
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    private val workManager: WorkManager
        get() {
            if (!WorkManager.isInitialized()) {
                runCatching {
                    WorkManager.initialize(
                        context,
                        androidx.work.Configuration.Builder().build()
                    )
                }
            }
            return WorkManager.getInstance(context)
        }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }
    }

    suspend fun rescheduleAll() {
        val settings = repository.getSettings()
        val schedules = repository.getSchedules()
        val zone = runCatching { ZoneId.of(settings.timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }
        val today = LocalDate.now(zone)
        val timingPrefs = timingPreferences?.current() ?: PrayerTimingPrefs()

        val days = repository.getUpcomingWeek(settings.timezoneId)
            .filter { it.date == today.toString() || it.date == today.plusDays(1).toString() }

        cancelKnownAlarms()

        if (settings.masterAutomationEnabled) {
            val now = System.currentTimeMillis()
            val alertMinutes = settings.upcomingAlertMinutes.coerceAtLeast(0)
            val adhanEnabled = adhanPreferences?.isEnabledNow() ?: true

            for (day in days) {
                val windows = prayerEngine.computeWindowsForDay(
                    dailyTimes = day,
                    schedules = schedules,
                    timezoneId = settings.timezoneId,
                    timingPrefs = timingPrefs
                )
                for (w in windows) {
                    val alertAt = w.prayerTimeMillis - alertMinutes * 60_000L
                    if (alertMinutes > 0 && alertAt > now) {
                        scheduleTrigger(
                            triggerAtMillis = alertAt,
                            prayer = w.prayerName,
                            action = ScheduledActionType.UPCOMING_ALERT,
                            dateStr = w.date,
                            isFridayJumuah = w.isFridayJumuah
                        )
                    }
                    if (adhanEnabled && w.prayerTimeMillis > now) {
                        scheduleTrigger(
                            triggerAtMillis = w.prayerTimeMillis,
                            prayer = w.prayerName,
                            action = ScheduledActionType.ADHAN_PLAY,
                            dateStr = w.date,
                            isFridayJumuah = w.isFridayJumuah
                        )
                    }
                }
            }
        }

        ensureDailyRefreshWorkerScheduled()
    }

    private fun ensureDailyRefreshWorkerScheduled() {
        val request = PeriodicWorkRequestBuilder<DailyScheduleRefreshWorker>(
            12,
            TimeUnit.HOURS
        ).build()
        workManager.enqueueUniquePeriodicWork(
            DAILY_REFRESH_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun scheduleTrigger(
        triggerAtMillis: Long,
        prayer: PrayerName,
        action: ScheduledActionType,
        dateStr: String,
        isFridayJumuah: Boolean
    ) {
        val eventKey = "${dateStr}_${prayer.name}_${action.name}"
        val requestCode = requestCodeFor(prayer, action, dateStr)

        if (alarmManager != null && canScheduleExactAlarms()) {
            val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
                putExtra(EXTRA_PRAYER, prayer.name)
                putExtra(EXTRA_ACTION, action.name)
                putExtra(EXTRA_DATE, dateStr)
                putExtra(EXTRA_IS_JUMUAH, isFridayJumuah)
                putExtra(EXTRA_EVENT_KEY, eventKey)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        } else {
            val delayMs = (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            val data = Data.Builder()
                .putString(EXTRA_PRAYER, prayer.name)
                .putString(EXTRA_ACTION, action.name)
                .putString(EXTRA_DATE, dateStr)
                .putBoolean(EXTRA_IS_JUMUAH, isFridayJumuah)
                .putString(EXTRA_EVENT_KEY, eventKey)
                .build()
            val work = OneTimeWorkRequestBuilder<PrayerExecutionWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .addTag(WORK_TAG_SCHEDULED)
                .build()
            workManager.enqueueUniqueWork(eventKey, ExistingWorkPolicy.REPLACE, work)
        }
    }

    private fun cancelKnownAlarms() {
        workManager.cancelAllWorkByTag(WORK_TAG_SCHEDULED)
        val today = LocalDate.now()
        val dates = listOf(today.minusDays(1).toString(), today.toString(), today.plusDays(1).toString())
        for (d in dates) {
            for (p in PrayerName.entries) {
                for (a in ScheduledActionType.entries) {
                    val intent = Intent(context, ScheduleAlarmReceiver::class.java)
                    val pending = PendingIntent.getBroadcast(
                        context,
                        requestCodeFor(p, a, d),
                        intent,
                        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                    )
                    if (pending != null) {
                        alarmManager?.cancel(pending)
                        pending.cancel()
                    }
                }
            }
        }
    }

    private fun requestCodeFor(prayer: PrayerName, action: ScheduledActionType, dateStr: String): Int {
        return "${dateStr}_${prayer.name}_${action.name}".hashCode()
    }

    companion object {
        const val EXTRA_PRAYER = "extra_prayer"
        const val EXTRA_ACTION = "extra_action"
        const val EXTRA_DATE = "extra_date"
        const val EXTRA_IS_JUMUAH = "extra_is_jumuah"
        const val EXTRA_EVENT_KEY = "extra_event_key"
        private const val DAILY_REFRESH_WORK_NAME = "dawat_e_salah_daily_prayer_refresh"
        private const val WORK_TAG_SCHEDULED = "dawat_e_salah_scheduled_trigger"
    }
}

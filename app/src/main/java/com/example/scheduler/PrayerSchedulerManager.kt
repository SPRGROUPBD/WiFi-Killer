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
import com.example.data.db.ExecutionMode
import com.example.data.db.PrayerName
import com.example.data.db.WiFiKillerRepository
import com.example.prayer.PrayerTimeEngine
import com.example.router.NativeScheduleResult
import com.example.router.PrayerWifiWindowSpec
import com.example.router.RouterManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

enum class ScheduledActionType {
    UPCOMING_ALERT,
    ADHAN_PLAY,
    WIFI_OFF,
    WIFI_ON
}

class PrayerSchedulerManager(
    private val context: Context,
    private val repository: WiFiKillerRepository,
    private val prayerEngine: PrayerTimeEngine,
    private val routerManager: RouterManager,
    private val adhanPreferences: AdhanPreferences? = null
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

        val days = repository.getUpcomingWeek(settings.timezoneId)
            .filter { it.date == today.toString() || it.date == today.plusDays(1).toString() }

        cancelKnownAlarms()

        val router = repository.getPrimaryRouter()
        val usingRouterNativeOnly =
            settings.preferredExecutionMode == ExecutionMode.ROUTER_NATIVE_ONLY &&
                router?.nativeSchedulingActive == true

        if (settings.masterAutomationEnabled && !usingRouterNativeOnly) {
            val now = System.currentTimeMillis()
            val alertMinutes = settings.upcomingAlertMinutes.coerceAtLeast(0)

            for (day in days) {
                val windows = prayerEngine.computeWindowsForDay(day, schedules, settings.timezoneId)
                for (w in windows) {
                    if (!w.enabled) continue

                    val alertAt = w.disconnectAtMillis - alertMinutes * 60_000L
                    if (alertMinutes > 0 && alertAt > now) {
                        scheduleTrigger(
                            triggerAtMillis = alertAt,
                            prayer = w.prayerName,
                            action = ScheduledActionType.UPCOMING_ALERT,
                            dateStr = w.date,
                            bandsCsv = w.bands.joinToString(",") { it.name }
                        )
                    }
                    val adhanEnabled = adhanPreferences?.isEnabledNow() ?: true
                    if (adhanEnabled && w.prayerTimeMillis > now) {
                        scheduleTrigger(
                            triggerAtMillis = w.prayerTimeMillis,
                            prayer = w.prayerName,
                            action = ScheduledActionType.ADHAN_PLAY,
                            dateStr = w.date,
                            bandsCsv = w.bands.joinToString(",") { it.name }
                        )
                    }
                    if (w.disconnectAtMillis > now) {
                        scheduleTrigger(
                            triggerAtMillis = w.disconnectAtMillis,
                            prayer = w.prayerName,
                            action = ScheduledActionType.WIFI_OFF,
                            dateStr = w.date,
                            bandsCsv = w.bands.joinToString(",") { it.name }
                        )
                    }
                    if (w.reconnectAtMillis > now) {
                        scheduleTrigger(
                            triggerAtMillis = w.reconnectAtMillis,
                            prayer = w.prayerName,
                            action = ScheduledActionType.WIFI_ON,
                            dateStr = w.date,
                            bandsCsv = w.bands.joinToString(",") { it.name }
                        )
                    }
                }
            }
        }

        ensureDailyRefreshWorkerScheduled()
    }

    suspend fun syncNativeScheduleToRouter(): NativeScheduleResult {
        val router = repository.getPrimaryRouter()
            ?: return NativeScheduleResult(
                installed = false,
                verified = false,
                installedJobCount = 0,
                message = "No router configured."
            )
        val settings = repository.getSettings()
        val schedules = repository.getSchedules()
        val todayTimes = repository.getTodayPrayerTimes(settings.timezoneId)
            ?: return NativeScheduleResult(
                installed = false,
                verified = false,
                installedJobCount = 0,
                message = "Daily prayer times unavailable."
            )

        val zone = runCatching { ZoneId.of(settings.timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }
        val windows = prayerEngine.computeWindowsForDay(todayTimes, schedules, settings.timezoneId)
            .filter { it.enabled }
            .map { w ->
                val offZoned = Instant.ofEpochMilli(w.disconnectAtMillis).atZone(zone)
                val onZoned = Instant.ofEpochMilli(w.reconnectAtMillis).atZone(zone)
                PrayerWifiWindowSpec(
                    prayerName = w.prayerName,
                    offHour = offZoned.hour,
                    offMinute = offZoned.minute,
                    onHour = onZoned.hour,
                    onMinute = onZoned.minute,
                    bands = w.bands
                )
            }

        val result = routerManager.installNativeSchedule(router, windows)
        repository.saveRouter(
            existingId = router.id,
            routerName = router.routerName,
            routerModel = router.routerModel,
            routerIP = router.routerIP,
            port = router.port,
            useHttps = router.useHttps,
            username = router.username,
            rawPassword = "",
            integrationType = router.integrationType,
            connectionStatus = router.connectionStatus,
            supportsNativeScheduling = result.installed || router.supportsNativeScheduling,
            nativeSchedulingActive = result.installed && result.verified,
            customOffEndpoint = router.customOffEndpoint,
            customOnEndpoint = router.customOnEndpoint,
            remoteManagementEnabled = router.remoteManagementEnabled,
            remoteHost = router.remoteHost,
            remotePort = router.remotePort,
            remoteUseHttps = router.remoteUseHttps
        )
        repository.logEvent(
            prayerName = "ALL",
            action = "SYNC_NATIVE_SCHEDULE",
            routerStatus = router.routerIP,
            executionStatus = if (result.installed) "SUCCESS" else "INFO",
            errorMessage = if (result.installed) null else result.message
        )
        return result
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
        bandsCsv: String
    ) {
        val eventKey = "${dateStr}_${prayer.name}_${action.name}"
        val requestCode = requestCodeFor(prayer, action, dateStr)

        if (alarmManager != null && canScheduleExactAlarms()) {
            val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
                putExtra(EXTRA_PRAYER, prayer.name)
                putExtra(EXTRA_ACTION, action.name)
                putExtra(EXTRA_DATE, dateStr)
                putExtra(EXTRA_BANDS, bandsCsv)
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
            // Fallback when exact alarm permission is disabled: WorkManager delayed execution
            val delayMs = (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            val data = Data.Builder()
                .putString(EXTRA_PRAYER, prayer.name)
                .putString(EXTRA_ACTION, action.name)
                .putString(EXTRA_DATE, dateStr)
                .putString(EXTRA_BANDS, bandsCsv)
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
        const val EXTRA_BANDS = "extra_bands"
        const val EXTRA_EVENT_KEY = "extra_event_key"
        private const val DAILY_REFRESH_WORK_NAME = "wifi_killer_daily_prayer_refresh"
        private const val WORK_TAG_SCHEDULED = "wifi_killer_scheduled_trigger"
    }
}

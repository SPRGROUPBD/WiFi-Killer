package com.example.scheduler

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.WiFiKillerApp
import com.example.adhan.AdhanPlaybackService
import com.example.data.db.PrayerName

class PrayerExecutionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as WiFiKillerApp).container
        val repository = container.repository
        val notifier = container.notificationHelper

        val prayerStr = inputData.getString(PrayerSchedulerManager.EXTRA_PRAYER) ?: return Result.failure()
        val actionStr = inputData.getString(PrayerSchedulerManager.EXTRA_ACTION) ?: return Result.failure()
        val isJumuah = inputData.getBoolean(PrayerSchedulerManager.EXTRA_IS_JUMUAH, false)
        val eventKey = inputData.getString(PrayerSchedulerManager.EXTRA_EVENT_KEY).orEmpty()

        val prayer = runCatching { PrayerName.valueOf(prayerStr) }.getOrNull() ?: return Result.failure()
        val action = runCatching { ScheduledActionType.valueOf(actionStr) }.getOrNull() ?: return Result.failure()

        if (repository.wasEventAlreadyExecuted(eventKey)) {
            return Result.success()
        }

        val settings = repository.getSettings()
        val lang = settings.language

        if (!settings.masterAutomationEnabled || settings.automationPausedUntil > System.currentTimeMillis()) {
            return Result.success()
        }

        return when (action) {
            ScheduledActionType.UPCOMING_ALERT -> {
                if (settings.notificationsEnabled) {
                    notifier.notifyUpcomingPrayer(prayer, settings.upcomingAlertMinutes, lang, isJumuah)
                }
                repository.logEvent(
                    prayerName = if (isJumuah) "JUMUAH" else prayer.name,
                    action = "UPCOMING_ALERT",
                    routerStatus = "Notified",
                    executionStatus = "SUCCESS",
                    eventKey = eventKey
                )
                Result.success()
            }
            ScheduledActionType.ADHAN_PLAY -> {
                if (container.adhanPreferences.isEnabledNow()) {
                    AdhanPlaybackService.play(applicationContext, prayer.name, lang)
                    repository.logEvent(
                        prayerName = if (isJumuah) "JUMUAH" else prayer.name,
                        action = "ADHAN_PLAY",
                        routerStatus = AdhanPlaybackService.audioLabelForPrayer(prayer.name),
                        executionStatus = "SUCCESS",
                        eventKey = eventKey
                    )
                }
                Result.success()
            }
        }
    }
}

class DailyScheduleRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as WiFiKillerApp).container
        val repository = container.repository
        val scheduler = container.schedulerManager
        val notifier = container.notificationHelper

        repository.ensureInitialized()
        val settings = repository.getSettings()
        repository.refreshSevenDayPrayerTimes(settings)
        scheduler.rescheduleAll()

        if (settings.notificationsEnabled) {
            notifier.notifyScheduleUpdateSuccess(
                detail = "${settings.locationName} — ৭ দিনের নামাজের সময়সূচি হালনাগাদ হয়েছে।",
                lang = settings.language
            )
        }
        return Result.success()
    }
}

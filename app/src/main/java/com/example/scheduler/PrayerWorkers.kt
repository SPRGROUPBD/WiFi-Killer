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
        val eventKey = inputData.getString(PrayerSchedulerManager.EXTRA_EVENT_KEY).orEmpty()

        val prayer = runCatching { PrayerName.valueOf(prayerStr) }.getOrNull() ?: return Result.failure()
        val action = runCatching { ScheduledActionType.valueOf(actionStr) }.getOrNull() ?: return Result.failure()

        // Deduplicate identical scheduled executions
        if (repository.wasEventAlreadyExecuted(eventKey)) {
            return Result.success()
        }

        val settings = repository.getSettings()
        val lang = settings.language
        val schedule = repository.getSchedules().firstOrNull { it.prayerName == prayer }

        if (!settings.masterAutomationEnabled) {
            repository.logEvent(
                prayerName = prayer.name,
                action = action.name,
                routerStatus = "Automation Disabled",
                executionStatus = "SKIPPED",
                errorMessage = "Master automation is disabled",
                eventKey = eventKey
            )
            return Result.success()
        }

        val now = System.currentTimeMillis()
        if (settings.automationPausedUntil > now) {
            repository.logEvent(
                prayerName = prayer.name,
                action = action.name,
                routerStatus = "Automation Paused",
                executionStatus = "SKIPPED",
                errorMessage = "Automation is paused by user",
                eventKey = eventKey
            )
            return Result.success()
        }

        if (schedule != null && !schedule.enabled) {
            repository.logEvent(
                prayerName = prayer.name,
                action = action.name,
                routerStatus = "Disabled",
                executionStatus = "SKIPPED",
                errorMessage = "Prayer schedule is disabled",
                eventKey = eventKey
            )
            return Result.success()
        }

        if (action == ScheduledActionType.UPCOMING_ALERT) {
            if (settings.notificationsEnabled) {
                notifier.notifyUpcomingPrayer(prayer, settings.upcomingAlertMinutes, lang)
            }
            repository.logEvent(
                prayerName = prayer.name,
                action = "UPCOMING_ALERT",
                routerStatus = "Notified",
                executionStatus = "SUCCESS",
                eventKey = eventKey
            )
            return Result.success()
        }

        if (action == ScheduledActionType.ADHAN_PLAY) {
            if (!container.adhanPreferences.isEnabledNow()) {
                repository.logEvent(
                    prayerName = prayer.name,
                    action = "ADHAN_PLAY",
                    routerStatus = "Adhan Disabled",
                    executionStatus = "SKIPPED",
                    errorMessage = "Adhan audio is disabled in settings",
                    eventKey = eventKey
                )
                return Result.success()
            }
            AdhanPlaybackService.play(applicationContext, prayer.name, lang)
            repository.logEvent(
                prayerName = prayer.name,
                action = "ADHAN_PLAY",
                routerStatus = AdhanPlaybackService.audioLabelForPrayer(prayer.name),
                executionStatus = "SUCCESS",
                eventKey = eventKey
            )
            return Result.success()
        }

        val targetEnabled = action == ScheduledActionType.WIFI_ON
        val phoneResult = container.phoneWifiController.setPhoneWifiEnabled(
            enabled = targetEnabled,
            prayerLabel = prayer.name
        )
        val statusLabel = when {
            phoneResult.success -> "SUCCESS"
            phoneResult.requiresSystemPanel -> "INFO"
            else -> "FAILED"
        }
        repository.logEvent(
            prayerName = prayer.name,
            action = if (targetEnabled) "PHONE_WIFI_ON" else "PHONE_WIFI_OFF",
            routerStatus = phoneResult.methodUsed,
            executionStatus = statusLabel,
            errorMessage = if (phoneResult.success) null else phoneResult.message,
            eventKey = eventKey
        )
        if (settings.notificationsEnabled) {
            when {
                phoneResult.success && targetEnabled -> notifier.notifyPhoneWifiRestored(prayer, lang)
                phoneResult.success && !targetEnabled -> notifier.notifyPhoneWifiPaused(prayer, lang)
                phoneResult.requiresSystemPanel -> notifier.notifyPhoneWifiPanelReminder(prayer, targetEnabled, lang)
                else -> notifier.notifyScheduleExecutionFailure(prayer, action.name, phoneResult.message, lang)
            }
        }
        return if (phoneResult.success || phoneResult.requiresSystemPanel) Result.success() else Result.failure()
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
                detail = "${settings.locationName} — 7-day prayer schedule refreshed.",
                lang = settings.language
            )
        }
        return Result.success()
    }
}

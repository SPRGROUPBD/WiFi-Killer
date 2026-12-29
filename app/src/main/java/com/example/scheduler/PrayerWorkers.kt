package com.example.scheduler

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.WiFiKillerApp
import com.example.data.db.PrayerName
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.WifiBand

class PrayerExecutionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as WiFiKillerApp).container
        val repository = container.repository
        val routerManager = container.routerManager
        val notifier = container.notificationHelper

        val prayerStr = inputData.getString(PrayerSchedulerManager.EXTRA_PRAYER) ?: return Result.failure()
        val actionStr = inputData.getString(PrayerSchedulerManager.EXTRA_ACTION) ?: return Result.failure()
        val dateStr = inputData.getString(PrayerSchedulerManager.EXTRA_DATE).orEmpty()
        val bandsCsv = inputData.getString(PrayerSchedulerManager.EXTRA_BANDS).orEmpty()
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

        if (schedule != null && (!schedule.enabled || schedule.skippedForDate == dateStr)) {
            repository.logEvent(
                prayerName = prayer.name,
                action = action.name,
                routerStatus = "Skipped",
                executionStatus = "SKIPPED",
                errorMessage = "Prayer schedule skipped or disabled",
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

        val router = repository.getPrimaryRouter()
        if (router == null) {
            repository.logEvent(
                prayerName = prayer.name,
                action = action.name,
                routerStatus = "No Router Configured",
                executionStatus = "FAILED",
                errorMessage = "Please configure your router in Router Setup.",
                eventKey = eventKey
            )
            if (settings.notificationsEnabled) {
                notifier.notifyScheduleExecutionFailure(
                    prayer,
                    action.name,
                    "No router configured",
                    lang
                )
            }
            return Result.failure()
        }

        val targetEnabled = action == ScheduledActionType.WIFI_ON
        val bands = bandsCsv.split(",")
            .mapNotNull { runCatching { WifiBand.valueOf(it.trim()) }.getOrNull() }
            .ifEmpty { schedule?.bandsSet()?.toList() ?: listOf(WifiBand.BAND_2_4_GHZ, WifiBand.BAND_5_GHZ) }
            .toSet()

        val opResult = routerManager.setWifiEnabled(router, targetEnabled, bands)

        if (opResult.success) {
            repository.updateRouterConnectionStatus(router.id, RouterConnectionStatus.CONNECTED)
            repository.logEvent(
                prayerName = prayer.name,
                action = action.name,
                routerStatus = opResult.routerStatusSummary,
                executionStatus = "SUCCESS",
                eventKey = eventKey
            )
            if (settings.notificationsEnabled) {
                if (targetEnabled) {
                    notifier.notifyWifiReconnected(prayer, lang)
                } else {
                    notifier.notifyWifiDisconnected(prayer, lang)
                }
            }
            return Result.success()
        } else {
            val statusToSave = if (opResult.unsupportedReason != null) {
                RouterConnectionStatus.UNSUPPORTED
            } else {
                RouterConnectionStatus.UNREACHABLE
            }
            repository.updateRouterConnectionStatus(router.id, statusToSave)
            val errMsg = opResult.errorMessage ?: "Router command failed"
            repository.logEvent(
                prayerName = prayer.name,
                action = action.name,
                routerStatus = opResult.routerStatusSummary,
                executionStatus = "FAILED",
                errorMessage = errMsg,
                eventKey = eventKey
            )
            if (settings.notificationsEnabled) {
                if (opResult.unsupportedReason != null) {
                    notifier.notifyUnsupportedRouter(opResult.unsupportedReason, lang)
                } else {
                    notifier.notifyScheduleExecutionFailure(prayer, action.name, errMsg, lang)
                }
            }
            return Result.failure()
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

        val router = repository.getPrimaryRouter()
        if (router != null && router.nativeSchedulingActive && settings.masterAutomationEnabled) {
            scheduler.syncNativeScheduleToRouter()
        }

        if (settings.notificationsEnabled) {
            notifier.notifyScheduleUpdateSuccess(
                detail = "${settings.locationName} — 7-day prayer schedule refreshed.",
                lang = settings.language
            )
        }
        return Result.success()
    }
}

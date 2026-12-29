package com.example.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.example.WiFiKillerApp
import com.example.adhan.AdhanPlaybackService
import com.example.data.db.PrayerName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayer = intent.getStringExtra(PrayerSchedulerManager.EXTRA_PRAYER) ?: return
        val action = intent.getStringExtra(PrayerSchedulerManager.EXTRA_ACTION) ?: return
        val dateStr = intent.getStringExtra(PrayerSchedulerManager.EXTRA_DATE).orEmpty()
        val bands = intent.getStringExtra(PrayerSchedulerManager.EXTRA_BANDS).orEmpty()
        val eventKey = intent.getStringExtra(PrayerSchedulerManager.EXTRA_EVENT_KEY)
            ?: "${dateStr}_${prayer}_${action}"

        if (action == ScheduledActionType.ADHAN_PLAY.name) {
            val app = context.applicationContext as? WiFiKillerApp
            if (app != null) {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val container = app.container
                        val repository = container.repository
                        if (!repository.wasEventAlreadyExecuted(eventKey) &&
                            container.adhanPreferences.isEnabledNow()
                        ) {
                            val settings = repository.getSettings()
                            val prayerEnum = runCatching { PrayerName.valueOf(prayer) }.getOrNull()
                            val schedule = prayerEnum?.let { p ->
                                repository.getSchedules().firstOrNull { it.prayerName == p }
                            }
                            val now = System.currentTimeMillis()
                            val allowed = settings.masterAutomationEnabled &&
                                settings.automationPausedUntil <= now &&
                                (schedule?.enabled != false)
                            if (allowed) {
                                AdhanPlaybackService.play(context.applicationContext, prayer, settings.language)
                                repository.logEvent(
                                    prayerName = prayer,
                                    action = "ADHAN_PLAY",
                                    routerStatus = AdhanPlaybackService.audioLabelForPrayer(prayer),
                                    executionStatus = "SUCCESS",
                                    eventKey = eventKey
                                )
                            } else {
                                repository.logEvent(
                                    prayerName = prayer,
                                    action = "ADHAN_PLAY",
                                    routerStatus = "Skipped",
                                    executionStatus = "SKIPPED",
                                    errorMessage = "Automation paused or prayer disabled",
                                    eventKey = eventKey
                                )
                            }
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
                return
            }
        }

        val data = Data.Builder()
            .putString(PrayerSchedulerManager.EXTRA_PRAYER, prayer)
            .putString(PrayerSchedulerManager.EXTRA_ACTION, action)
            .putString(PrayerSchedulerManager.EXTRA_DATE, dateStr)
            .putString(PrayerSchedulerManager.EXTRA_BANDS, bands)
            .putString(PrayerSchedulerManager.EXTRA_EVENT_KEY, eventKey)
            .build()

        val request = OneTimeWorkRequestBuilder<PrayerExecutionWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "exec_$eventKey",
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? WiFiKillerApp
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.repository.ensureInitialized()
                app.container.repository.refreshSevenDayPrayerTimes()
                app.container.schedulerManager.rescheduleAll()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

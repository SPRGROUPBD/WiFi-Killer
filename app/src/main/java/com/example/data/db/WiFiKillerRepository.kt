package com.example.data.db

import com.example.prayer.PrayerTimeEngine
import com.example.prayer.PrayerTimingPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

class WiFiKillerRepository(
    private val db: WiFiKillerDatabase,
    private val prayerEngine: PrayerTimeEngine,
    private val timingPreferences: PrayerTimingPreferences? = null
) {
    private val scheduleDao = db.prayerScheduleDao()
    private val prayerTimesDao = db.dailyPrayerTimesDao()
    private val logDao = db.automationLogDao()
    private val settingsDao = db.appSettingsDao()
    private val settingsMutex = Mutex()

    val prayerSchedules: Flow<List<PrayerScheduleEntity>> = scheduleDao.observeSchedules().map { rows ->
        rows.map { it.copy(enabled = true) }
    }
    val automationLogs: Flow<List<AutomationLogEntity>> = logDao.observeLogs()
    val appSettings: Flow<AppSettingsEntity> = settingsDao.observeSettings().map {
        it ?: AppSettingsEntity(language = AppLanguage.BENGALI)
    }

    fun observeUpcomingPrayerWeek(timezoneId: String): Flow<List<DailyPrayerTimesEntity>> {
        val today = LocalDate.now(safeZone(timezoneId)).toString()
        return prayerTimesDao.observeUpcomingWeek(today)
    }

    suspend fun ensureInitialized() {
        val activeSettings = settingsMutex.withLock {
            val settings = settingsDao.getSettings()
            if (settings == null) {
                val defaults = AppSettingsEntity(language = AppLanguage.BENGALI)
                settingsDao.upsertSettings(defaults)
                timingPreferences?.markMigratedDefaultBangla()
                defaults
            } else {
                var updated = settings
                if (timingPreferences != null && !timingPreferences.hasMigratedDefaultBangla()) {
                    updated = updated.copy(language = AppLanguage.BENGALI)
                    timingPreferences.markMigratedDefaultBangla()
                }
                if (updated != settings) {
                    settingsDao.upsertSettings(updated)
                }
                updated
            }
        }

        val schedules = scheduleDao.getAllSchedules()
        if (schedules.isEmpty()) {
            scheduleDao.insertAll(defaultSchedules())
        } else {
            // Ensure all 5 daily prayers stay permanently enabled and clear one-off skips.
            schedules.filter { !it.enabled || it.skippedForDate != null }.forEach {
                scheduleDao.updateSchedule(it.copy(enabled = true, skippedForDate = null))
            }
        }

        val today = LocalDate.now(safeZone(activeSettings.timezoneId)).toString()
        if (prayerTimesDao.getByDate(today) == null) {
            refreshSevenDayPrayerTimes(activeSettings)
        }
    }

    suspend fun refreshSevenDayPrayerTimes(settings: AppSettingsEntity? = null): List<DailyPrayerTimesEntity> {
        val active = settings ?: getSettings()
        val zone = safeZone(active.timezoneId)
        val today = LocalDate.now(zone)
        val week = prayerEngine.calculateRange(
            startDate = today,
            days = 7,
            latitude = active.latitude,
            longitude = active.longitude,
            timezoneId = active.timezoneId,
            locationLabel = active.locationName,
            calculationMethod = active.calculationMethod,
            asrMethod = active.asrMethod
        )
        prayerTimesDao.insertAll(week)
        prayerTimesDao.deleteOlderThan(today.minusDays(2).toString())
        return week
    }

    suspend fun getSettings(): AppSettingsEntity {
        return settingsDao.getSettings() ?: AppSettingsEntity(language = AppLanguage.BENGALI).also {
            settingsDao.upsertSettings(it)
        }
    }

    suspend fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity): AppSettingsEntity =
        settingsMutex.withLock {
            val updated = transform(getSettings())
            settingsDao.upsertSettings(updated)
            updated
        }

    suspend fun getSchedules(): List<PrayerScheduleEntity> {
        val current = scheduleDao.getAllSchedules()
        if (current.isEmpty()) {
            val defaults = defaultSchedules()
            scheduleDao.insertAll(defaults)
            return defaults
        }
        return current.map { it.copy(enabled = true) }
    }

    suspend fun updatePrayerSchedule(schedule: PrayerScheduleEntity) {
        scheduleDao.updateSchedule(schedule.copy(enabled = true))
    }

    suspend fun savePrayerTimeOverride(prayerName: PrayerName, hour: Int, minute: Int): PrayerScheduleEntity {
        val existing = getSchedules().firstOrNull { it.prayerName == prayerName }
            ?: PrayerScheduleEntity(id = prayerName.order, prayerName = prayerName)
        val updated = existing.copy(
            enabled = true,
            overrideHour = hour.coerceIn(0, 23),
            overrideMinute = minute.coerceIn(0, 59),
            manualTimeAdjustment = 0
        )
        scheduleDao.updateSchedule(updated)
        return updated
    }

    suspend fun resetPrayerTimeToAuto(prayerName: PrayerName): PrayerScheduleEntity {
        val existing = getSchedules().firstOrNull { it.prayerName == prayerName }
            ?: PrayerScheduleEntity(id = prayerName.order, prayerName = prayerName)
        val updated = existing.copy(
            enabled = true,
            overrideHour = null,
            overrideMinute = null,
            manualTimeAdjustment = 0
        )
        scheduleDao.updateSchedule(updated)
        return updated
    }

    suspend fun getTodayPrayerTimes(timezoneId: String): DailyPrayerTimesEntity? {
        val today = LocalDate.now(safeZone(timezoneId)).toString()
        return prayerTimesDao.getByDate(today) ?: refreshSevenDayPrayerTimes().firstOrNull()
    }

    suspend fun getUpcomingWeek(timezoneId: String): List<DailyPrayerTimesEntity> {
        val today = LocalDate.now(safeZone(timezoneId)).toString()
        val cached = prayerTimesDao.getUpcomingWeek(today)
        return if (cached.size >= 7) cached else refreshSevenDayPrayerTimes()
    }

    suspend fun wasEventAlreadyExecuted(eventKey: String): Boolean {
        if (eventKey.isBlank()) return false
        return logDao.findSuccessfulEvent(eventKey) != null
    }

    suspend fun logEvent(
        prayerName: String,
        action: String,
        routerStatus: String,
        executionStatus: String,
        errorMessage: String? = null,
        eventKey: String = ""
    ) {
        logDao.insertLog(
            AutomationLogEntity(
                timestamp = System.currentTimeMillis(),
                prayerName = prayerName,
                action = action,
                routerStatus = routerStatus,
                executionStatus = executionStatus,
                errorMessage = errorMessage,
                eventKey = eventKey
            )
        )
    }

    suspend fun clearLogs() {
        logDao.clearLogs()
    }

    private fun safeZone(timezoneId: String): ZoneId =
        runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }

    companion object {
        fun defaultSchedules(): List<PrayerScheduleEntity> =
            PrayerName.entries.sortedBy { it.order }.map { prayer ->
                PrayerScheduleEntity(
                    id = prayer.order,
                    prayerName = prayer,
                    enabled = true
                )
            }
    }
}

package com.example.data.db

import com.example.prayer.PrayerTimeEngine
import com.example.security.SecretCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

class WiFiKillerRepository(
    private val db: WiFiKillerDatabase,
    private val cipher: SecretCipher,
    private val prayerEngine: PrayerTimeEngine
) {
    private val routerDao = db.routerDao()
    private val scheduleDao = db.prayerScheduleDao()
    private val prayerTimesDao = db.dailyPrayerTimesDao()
    private val logDao = db.automationLogDao()
    private val settingsDao = db.appSettingsDao()
    private val settingsMutex = Mutex()

    val primaryRouter: Flow<RouterEntity?> = routerDao.observePrimaryRouter()
    val prayerSchedules: Flow<List<PrayerScheduleEntity>> = scheduleDao.observeSchedules()
    val automationLogs: Flow<List<AutomationLogEntity>> = logDao.observeLogs()
    val appSettings: Flow<AppSettingsEntity> = settingsDao.observeSettings().map {
        it ?: AppSettingsEntity()
    }

    fun observeUpcomingPrayerWeek(timezoneId: String): Flow<List<DailyPrayerTimesEntity>> {
        val today = LocalDate.now(safeZone(timezoneId)).toString()
        return prayerTimesDao.observeUpcomingWeek(today)
    }

    suspend fun ensureInitialized() {
        val activeSettings = settingsMutex.withLock {
            val settings = settingsDao.getSettings()
            if (settings == null) {
                val defaults = AppSettingsEntity(preferredExecutionMode = ExecutionMode.PHONE_WIFI_CONTROL)
                settingsDao.upsertSettings(defaults)
                defaults
            } else if (settings.preferredExecutionMode != ExecutionMode.PHONE_WIFI_CONTROL) {
                val migrated = settings.copy(preferredExecutionMode = ExecutionMode.PHONE_WIFI_CONTROL)
                settingsDao.upsertSettings(migrated)
                migrated
            } else {
                settings
            }
        }

        val schedules = scheduleDao.getAllSchedules()
        if (schedules.isEmpty()) {
            scheduleDao.insertAll(defaultSchedules())
        } else {
            schedules.filter { it.skippedForDate != null }.forEach {
                scheduleDao.updateSchedule(it.copy(skippedForDate = null))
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
        return settingsDao.getSettings() ?: AppSettingsEntity().also {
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
        return current
    }

    suspend fun updatePrayerSchedule(schedule: PrayerScheduleEntity) {
        scheduleDao.updateSchedule(schedule)
    }

    suspend fun savePrayerTimeOverride(prayerName: PrayerName, hour: Int, minute: Int): PrayerScheduleEntity {
        val existing = getSchedules().firstOrNull { it.prayerName == prayerName }
            ?: PrayerScheduleEntity(id = prayerName.order, prayerName = prayerName)
        val updated = existing.copy(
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
            overrideHour = null,
            overrideMinute = null,
            manualTimeAdjustment = 0
        )
        scheduleDao.updateSchedule(updated)
        return updated
    }

    suspend fun saveRouter(
        existingId: Int = 0,
        routerName: String,
        routerModel: String,
        routerIP: String,
        port: Int,
        useHttps: Boolean,
        username: String,
        rawPassword: String,
        integrationType: RouterIntegrationType,
        connectionStatus: RouterConnectionStatus,
        supportsNativeScheduling: Boolean,
        nativeSchedulingActive: Boolean,
        customOffEndpoint: String = "",
        customOnEndpoint: String = "",
        remoteManagementEnabled: Boolean = false,
        remoteHost: String = "",
        remotePort: Int = 8888,
        remoteUseHttps: Boolean = false
    ): RouterEntity {
        val encrypted = if (rawPassword.isNotEmpty()) {
            cipher.encrypt(rawPassword)
        } else {
            routerDao.getPrimaryRouter()?.encryptedCredentials ?: ""
        }
        val entity = RouterEntity(
            id = existingId,
            routerName = routerName,
            routerModel = routerModel,
            routerIP = routerIP,
            port = port,
            useHttps = useHttps,
            username = username,
            encryptedCredentials = encrypted,
            integrationType = integrationType,
            connectionStatus = connectionStatus,
            supportsNativeScheduling = supportsNativeScheduling,
            nativeSchedulingActive = nativeSchedulingActive,
            customOffEndpoint = customOffEndpoint,
            customOnEndpoint = customOnEndpoint,
            remoteManagementEnabled = remoteManagementEnabled,
            remoteHost = remoteHost,
            remotePort = remotePort,
            remoteUseHttps = remoteUseHttps,
            lastCheckedAt = System.currentTimeMillis()
        )
        val rowId = routerDao.upsertRouter(entity)
        return entity.copy(id = if (existingId > 0) existingId else rowId.toInt())
    }

    suspend fun getPrimaryRouter(): RouterEntity? = routerDao.getPrimaryRouter()

    fun decryptRouterPassword(router: RouterEntity): String {
        if (router.encryptedCredentials.isEmpty()) return ""
        return runCatching { cipher.decrypt(router.encryptedCredentials) }.getOrDefault("")
    }

    suspend fun updateRouterConnectionStatus(id: Int, status: RouterConnectionStatus) {
        routerDao.updateConnectionStatus(id, status, System.currentTimeMillis())
    }

    suspend fun deleteRouterCredentials() {
        routerDao.deleteAll()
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
        fun defaultSchedules(): List<PrayerScheduleEntity> = listOf(
            PrayerScheduleEntity(
                id = PrayerName.FAJR.order,
                prayerName = PrayerName.FAJR,
                enabled = true,
                disconnectOffset = 0,
                reconnectDuration = 20,
                selectedWifiBands = "BAND_2_4_GHZ,BAND_5_GHZ"
            ),
            PrayerScheduleEntity(
                id = PrayerName.DHUHR.order,
                prayerName = PrayerName.DHUHR,
                enabled = true,
                disconnectOffset = 0,
                reconnectDuration = 20,
                selectedWifiBands = "BAND_2_4_GHZ,BAND_5_GHZ"
            ),
            PrayerScheduleEntity(
                id = PrayerName.ASR.order,
                prayerName = PrayerName.ASR,
                enabled = true,
                disconnectOffset = 0,
                reconnectDuration = 20,
                selectedWifiBands = "BAND_2_4_GHZ,BAND_5_GHZ"
            ),
            PrayerScheduleEntity(
                id = PrayerName.MAGHRIB.order,
                prayerName = PrayerName.MAGHRIB,
                enabled = true,
                disconnectOffset = 0,
                reconnectDuration = 15,
                selectedWifiBands = "BAND_2_4_GHZ,BAND_5_GHZ"
            ),
            PrayerScheduleEntity(
                id = PrayerName.ISHA.order,
                prayerName = PrayerName.ISHA,
                enabled = true,
                disconnectOffset = 0,
                reconnectDuration = 25,
                selectedWifiBands = "BAND_2_4_GHZ,BAND_5_GHZ"
            )
        )
    }
}

package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PrayerName(val order: Int) {
    FAJR(0),
    DHUHR(1),
    ASR(2),
    MAGHRIB(3),
    ISHA(4)
}

enum class RouterIntegrationType {
    OPENWRT_UBUS,
    MIKROTIK_API,
    TENDA_LOCAL,
    TPLINK_LOCAL,
    CUSTOM_HTTP_API
}

enum class RouterConnectionStatus {
    NOT_CONFIGURED,
    CONNECTED,
    AUTH_FAILED,
    UNREACHABLE,
    UNSUPPORTED,
    UNKNOWN
}

enum class WifiBand {
    BAND_2_4_GHZ,
    BAND_5_GHZ,
    GUEST_WIFI
}

enum class AppLanguage(val code: String) {
    ENGLISH("en"),
    BENGALI("bn")
}

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

enum class ExecutionMode {
    AUTO_PREFER_ROUTER,
    ANDROID_BACKGROUND_ONLY,
    ROUTER_NATIVE_ONLY,
    PHONE_WIFI_CONTROL
}

enum class CalculationMethodOption {
    KARACHI,
    MWL,
    ISNA,
    EGYPTIAN,
    UMM_AL_QURA,
    SINGAPORE,
    DUBAI,
    TURKEY,
    TEHRAN
}

enum class AsrMethodOption {
    HANAFI,
    SHAFI
}

@Entity(tableName = "routers")
data class RouterEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val routerName: String,
    val routerModel: String,
    val routerIP: String,
    val port: Int = 80,
    val useHttps: Boolean = false,
    val username: String,
    val encryptedCredentials: String,
    val integrationType: RouterIntegrationType,
    val connectionStatus: RouterConnectionStatus = RouterConnectionStatus.UNKNOWN,
    val supportsNativeScheduling: Boolean = false,
    val nativeSchedulingActive: Boolean = false,
    val customOffEndpoint: String = "",
    val customOnEndpoint: String = "",
    val remoteManagementEnabled: Boolean = false,
    val remoteHost: String = "",
    val remotePort: Int = 8888,
    val remoteUseHttps: Boolean = false,
    val lastCheckedAt: Long = 0L
)

@Entity(tableName = "prayer_schedules")
data class PrayerScheduleEntity(
    @PrimaryKey val id: Int, // Matches PrayerName.order
    val prayerName: PrayerName,
    val enabled: Boolean = true,
    val disconnectOffset: Int = 0, // Negative = before prayer, 0 = exact, Positive = after
    val reconnectDuration: Int = 20, // Minutes WiFi stays OFF
    val selectedWifiBands: String = "BAND_2_4_GHZ,BAND_5_GHZ",
    val manualTimeAdjustment: Int = 0, // +/- minutes fine-tuning on prayer time
    val overrideHour: Int? = null, // Exact 24h manual override hour (0..23) when user edits prayer time
    val overrideMinute: Int? = null, // Exact manual override minute (0..59)
    val skippedForDate: String? = null // ISO yyyy-MM-dd if skipped once
) {
    fun bandsSet(): Set<WifiBand> =
        selectedWifiBands.split(",")
            .mapNotNull { token -> runCatching { WifiBand.valueOf(token.trim()) }.getOrNull() }
            .ifEmpty { setOf(WifiBand.BAND_2_4_GHZ, WifiBand.BAND_5_GHZ) }
            .toSet()
}

@Entity(tableName = "daily_prayer_times")
data class DailyPrayerTimesEntity(
    @PrimaryKey val date: String, // ISO yyyy-MM-dd
    val fajr: Long, // Epoch millis
    val sunrise: Long,
    val dhuhr: Long,
    val asr: Long,
    val maghrib: Long,
    val isha: Long,
    val locationLabel: String,
    val calculationMethod: CalculationMethodOption,
    val asrMethod: AsrMethodOption
) {
    fun timeFor(prayer: PrayerName): Long = when (prayer) {
        PrayerName.FAJR -> fajr
        PrayerName.DHUHR -> dhuhr
        PrayerName.ASR -> asr
        PrayerName.MAGHRIB -> maghrib
        PrayerName.ISHA -> isha
    }
}

@Entity(tableName = "automation_logs")
data class AutomationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val prayerName: String,
    val action: String,
    val routerStatus: String,
    val executionStatus: String, // SUCCESS, FAILED, SKIPPED, INFO
    val errorMessage: String? = null,
    val eventKey: String = ""
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val language: AppLanguage = AppLanguage.BENGALI,
    val locationName: String = "Kushtia, Bangladesh",
    val latitude: Double = 23.9013,
    val longitude: Double = 89.1204,
    val timezoneId: String = "Asia/Dhaka",
    val calculationMethod: CalculationMethodOption = CalculationMethodOption.KARACHI,
    val asrMethod: AsrMethodOption = AsrMethodOption.HANAFI,
    val masterAutomationEnabled: Boolean = true,
    val automationPausedUntil: Long = 0L, // 0 = not paused, Long.MAX_VALUE = indefinite
    val previousMasterAutomationEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemePreference = ThemePreference.SYSTEM,
    val preferredExecutionMode: ExecutionMode = ExecutionMode.PHONE_WIFI_CONTROL,
    val notificationsEnabled: Boolean = true,
    val upcomingAlertMinutes: Int = 5
)

package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.adhan.AdhanPlaybackService
import com.example.adhan.AdhanPreferences
import com.example.data.db.AppLanguage
import com.example.data.db.AppSettingsEntity
import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.DailyPrayerTimesEntity
import com.example.data.db.PrayerName
import com.example.data.db.PrayerScheduleEntity
import com.example.data.db.ThemePreference
import com.example.data.db.WiFiKillerRepository
import com.example.di.AppContainer
import com.example.prayer.CityPreset
import com.example.prayer.ComputedPrayerWindow
import com.example.prayer.LocationService
import com.example.prayer.PrayerTimeEngine
import com.example.prayer.PrayerTimingPreferences
import com.example.prayer.PrayerTimingPrefs
import com.example.scheduler.PrayerSchedulerManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class MainUiState(
    val isReady: Boolean = false,
    val settings: AppSettingsEntity = AppSettingsEntity(language = AppLanguage.BENGALI),
    val schedules: List<PrayerScheduleEntity> = emptyList(),
    val upcomingWeek: List<DailyPrayerTimesEntity> = emptyList(),
    val timingPrefs: PrayerTimingPrefs = PrayerTimingPrefs(),
    val todayWindows: List<ComputedPrayerWindow> = emptyList(),
    val nextWindow: ComputedPrayerWindow? = null,
    val activeWindow: ComputedPrayerWindow? = null,
    val countdownMillis: Long = 0L,
    val feedbackMessage: String? = null,
    val isLocationBusy: Boolean = false,
    val canScheduleExactAlarms: Boolean = true,
    val isAdhanEnabled: Boolean = true,
    val isAdhanPlaying: Boolean = false,
    val activeAdhanPrayer: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val appContext: Context,
    private val repository: WiFiKillerRepository,
    private val prayerEngine: PrayerTimeEngine,
    private val locationService: LocationService,
    private val adhanPreferences: AdhanPreferences,
    private val timingPreferences: PrayerTimingPreferences,
    private val schedulerManager: PrayerSchedulerManager
) : ViewModel() {

    private val tickerNow = MutableStateFlow(System.currentTimeMillis())
    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val locationBusyFlow = MutableStateFlow(false)
    private val startupFlow = MutableStateFlow(StartupState())

    private val weekFlow = repository.appSettings
        .map { it.timezoneId }
        .distinctUntilChanged()
        .flatMapLatest { tz -> repository.observeUpcomingPrayerWeek(tz) }

    private val baseDataFlow = combine(
        repository.appSettings,
        repository.prayerSchedules,
        weekFlow,
        timingPreferences.state
    ) { settings, schedules, week, timingPrefs ->
        BaseData(settings, schedules, week, timingPrefs)
    }

    private val transientFlow = combine(
        tickerNow,
        feedbackFlow,
        locationBusyFlow,
        startupFlow
    ) { now, feedback, locBusy, startup ->
        TransientData(now, feedback, locBusy, startup)
    }

    private val adhanFlow = combine(
        adhanPreferences.isAdhanEnabled,
        AdhanPlaybackService.isPlaying,
        AdhanPlaybackService.activePrayer
    ) { enabled, playing, activePrayer ->
        AdhanUiData(enabled, playing, activePrayer)
    }

    val uiState: StateFlow<MainUiState> = combine(
        baseDataFlow,
        transientFlow,
        adhanFlow
    ) { base, tr, adhan ->
        val todayStr = LocalDate.now(safeZone(base.settings.timezoneId)).toString()
        val todayTimes = base.week.firstOrNull { it.date == todayStr } ?: base.week.firstOrNull()
        val tomorrowTimes = base.week.firstOrNull { it.date > todayStr }

        val todayWindows = if (todayTimes != null) {
            prayerEngine.computeWindowsForDay(
                dailyTimes = todayTimes,
                schedules = base.schedules,
                timezoneId = base.settings.timezoneId,
                timingPrefs = base.timingPrefs
            )
        } else {
            emptyList()
        }
        val tomorrowWindows = if (tomorrowTimes != null) {
            prayerEngine.computeWindowsForDay(
                dailyTimes = tomorrowTimes,
                schedules = base.schedules,
                timezoneId = base.settings.timezoneId,
                timingPrefs = base.timingPrefs
            )
        } else {
            emptyList()
        }

        // Highlight active window between Adhan and Salat (or +2 min after Salat)
        val activeWindow = todayWindows.firstOrNull {
            val end = maxOf(it.salatTimeMillis, it.prayerTimeMillis + 15 * 60_000L)
            tr.now in it.prayerTimeMillis until end
        }

        val nextWindow = (todayWindows + tomorrowWindows)
            .filter { it.prayerTimeMillis > tr.now }
            .minByOrNull { it.prayerTimeMillis }

        val countdownMillis = when {
            activeWindow != null && activeWindow.salatTimeMillis > tr.now ->
                (activeWindow.salatTimeMillis - tr.now).coerceAtLeast(0L)
            nextWindow != null -> (nextWindow.prayerTimeMillis - tr.now).coerceAtLeast(0L)
            else -> 0L
        }

        val effectiveSettings = if (base.settings.onboardingCompleted) {
            base.settings
        } else {
            base.settings.copy(onboardingCompleted = tr.startup.onboardingCompleted)
        }

        MainUiState(
            isReady = tr.startup.isReady,
            settings = effectiveSettings,
            schedules = base.schedules,
            upcomingWeek = base.week,
            timingPrefs = base.timingPrefs,
            todayWindows = todayWindows,
            nextWindow = nextWindow,
            activeWindow = activeWindow,
            countdownMillis = countdownMillis,
            feedbackMessage = tr.feedback,
            isLocationBusy = tr.locBusy,
            canScheduleExactAlarms = schedulerManager.canScheduleExactAlarms(),
            isAdhanEnabled = adhan.enabled,
            isAdhanPlaying = adhan.playing,
            activeAdhanPrayer = adhan.activePrayer
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            val savedSettings = repository.getSettings()
            schedulerManager.rescheduleAll()
            startupFlow.value = StartupState(
                isReady = true,
                onboardingCompleted = savedSettings.onboardingCompleted
            )
        }
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                tickerNow.value = System.currentTimeMillis()
            }
        }
    }

    fun clearFeedback() {
        feedbackFlow.value = null
    }

    fun setAdhanEnabled(enabled: Boolean) {
        viewModelScope.launch {
            adhanPreferences.setAdhanEnabled(enabled)
            if (!enabled) {
                AdhanPlaybackService.stop(appContext)
            }
            schedulerManager.rescheduleAll()
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (enabled) {
                if (isBn) "৫ ওয়াক্তে অটো আযান চালু হয়েছে।" else "Adhan audio enabled for all 5 prayers."
            } else {
                if (isBn) "আযান অডিও বন্ধ করা হয়েছে।" else "Adhan audio turned off."
            }
        }
    }

    fun testAdhan(prayerLabel: String = AdhanPlaybackService.TEST_REGULAR) {
        viewModelScope.launch {
            val lang = repository.getSettings().language
            AdhanPlaybackService.play(appContext, prayerLabel, lang)
        }
    }

    fun testFajrAdhan() = testAdhan(AdhanPlaybackService.TEST_FAJR)

    fun stopAdhan() {
        AdhanPlaybackService.stop(appContext)
    }

    fun finishOnboarding() {
        startupFlow.value = startupFlow.value.copy(onboardingCompleted = true)
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    onboardingCompleted = true,
                    masterAutomationEnabled = true,
                    automationPausedUntil = 0L
                )
            }
            schedulerManager.rescheduleAll()
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) {
                "নামাজের সময়সূচি ও আযান অ্যালার্ম প্রস্তুত।"
            } else {
                "Prayer times and Adhan alarms are ready."
            }
        }
    }

    fun setPrayerTimeOverride(prayerName: PrayerName, hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.savePrayerTimeOverride(prayerName, hour, minute)
            schedulerManager.rescheduleAll()
            val formatted = PrayerTimeEngine.formatHourMinute(hour, minute)
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) {
                "আযানের সময় সংরক্ষণ হয়েছে: $formatted"
            } else {
                "Adhan time saved: $formatted"
            }
        }
    }

    fun resetPrayerTimeToAuto(prayerName: PrayerName) {
        viewModelScope.launch {
            repository.resetPrayerTimeToAuto(prayerName)
            schedulerManager.rescheduleAll()
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) {
                "আযানের সময় অটো হিসাবে ফিরিয়ে আনা হয়েছে।"
            } else {
                "Adhan time reset to automatic calculation."
            }
        }
    }

    fun setPrayerSalatTime(prayerName: PrayerName, hour: Int, minute: Int) {
        viewModelScope.launch {
            timingPreferences.setSalatTime(prayerName, hour, minute)
            val formatted = PrayerTimeEngine.formatHourMinute(hour, minute)
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) {
                "সালাতের সময় সংরক্ষণ হয়েছে: $formatted"
            } else {
                "Salat time saved: $formatted"
            }
        }
    }

    fun resetPrayerSalatTime(prayerName: PrayerName) {
        viewModelScope.launch {
            timingPreferences.resetSalatTime(prayerName)
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) {
                "সালাতের সময় অটো হিসাবে ফিরিয়ে আনা হয়েছে।"
            } else {
                "Salat time reset to automatic offset."
            }
        }
    }

    fun setFridayJumuahAdhan(hour: Int, minute: Int) {
        viewModelScope.launch {
            timingPreferences.setFridayJumuahAdhan(hour, minute)
            schedulerManager.rescheduleAll()
            val formatted = PrayerTimeEngine.formatHourMinute(hour, minute)
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) {
                "শুক্রবার জুমুআ আযানের সময়: $formatted"
            } else {
                "Friday Jumu'ah Adhan set to $formatted"
            }
        }
    }

    fun setFridayJumuahSalat(hour: Int, minute: Int) {
        viewModelScope.launch {
            timingPreferences.setFridayJumuahSalat(hour, minute)
            val formatted = PrayerTimeEngine.formatHourMinute(hour, minute)
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) {
                "শুক্রবার জুমুআ সালাতের সময়: $formatted"
            } else {
                "Friday Jumu'ah Salat set to $formatted"
            }
        }
    }

    fun resetFridayJumuahTimes() {
        viewModelScope.launch {
            timingPreferences.resetFridayJumuahTimes()
            schedulerManager.rescheduleAll()
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) {
                "জুমুআর সময় ডিফল্ট (১২:৩০ PM / ০১:১৫ PM) এ ফিরিয়ে আনা হয়েছে।"
            } else {
                "Friday Jumu'ah reset to default (12:30 PM / 01:15 PM)."
            }
        }
    }

    fun refreshPrayerTimes() {
        viewModelScope.launch {
            repository.refreshSevenDayPrayerTimes()
            schedulerManager.rescheduleAll()
            val isBn = repository.getSettings().language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) {
                "৭ দিনের নামাজের সময়সূচি রিফ্রেশ হয়েছে।"
            } else {
                "7-day prayer schedule refreshed."
            }
        }
    }

    fun selectCity(city: CityPreset) {
        viewModelScope.launch {
            val updated = repository.updateSettings {
                it.copy(
                    locationName = city.name,
                    latitude = city.latitude,
                    longitude = city.longitude,
                    timezoneId = city.timezoneId
                )
            }
            repository.refreshSevenDayPrayerTimes(updated)
            schedulerManager.rescheduleAll()
            val isBn = updated.language == AppLanguage.BENGALI
            feedbackFlow.value = if (isBn) "অবস্থান: ${city.bnName}" else "Location set to ${city.name}"
        }
    }

    fun fetchGpsLocation() {
        viewModelScope.launch {
            locationBusyFlow.value = true
            try {
                val res = locationService.fetchCurrentLocation()
                res.onSuccess { loc ->
                    val updated = repository.updateSettings {
                        it.copy(
                            locationName = loc.label,
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            timezoneId = loc.timezoneId
                        )
                    }
                    repository.refreshSevenDayPrayerTimes(updated)
                    schedulerManager.rescheduleAll()
                    val isBn = updated.language == AppLanguage.BENGALI
                    feedbackFlow.value = if (isBn) {
                        "GPS অবস্থান আপডেট হয়েছে: ${loc.label}"
                    } else {
                        "GPS location updated: ${loc.label}"
                    }
                }.onFailure { err ->
                    feedbackFlow.value = err.message ?: "Unable to fetch GPS location."
                }
            } finally {
                locationBusyFlow.value = false
            }
        }
    }

    fun setCalculationMethod(method: CalculationMethodOption) {
        viewModelScope.launch {
            val updated = repository.updateSettings { it.copy(calculationMethod = method) }
            repository.refreshSevenDayPrayerTimes(updated)
            schedulerManager.rescheduleAll()
        }
    }

    fun setAsrMethod(asr: AsrMethodOption) {
        viewModelScope.launch {
            val updated = repository.updateSettings { it.copy(asrMethod = asr) }
            repository.refreshSevenDayPrayerTimes(updated)
            schedulerManager.rescheduleAll()
        }
    }

    fun setMasterAutomation(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    previousMasterAutomationEnabled = it.masterAutomationEnabled,
                    masterAutomationEnabled = enabled,
                    automationPausedUntil = if (enabled) 0L else it.automationPausedUntil
                )
            }
            schedulerManager.rescheduleAll()
        }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(language = lang) }
        }
    }

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(themeMode = theme) }
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(notificationsEnabled = enabled) }
        }
    }

    fun setUpcomingAlertMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(upcomingAlertMinutes = minutes) }
            schedulerManager.rescheduleAll()
        }
    }

    private fun safeZone(timezoneId: String): ZoneId =
        runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }

    private data class BaseData(
        val settings: AppSettingsEntity,
        val schedules: List<PrayerScheduleEntity>,
        val week: List<DailyPrayerTimesEntity>,
        val timingPrefs: PrayerTimingPrefs
    )

    private data class StartupState(
        val isReady: Boolean = false,
        val onboardingCompleted: Boolean = false
    )

    private data class TransientData(
        val now: Long,
        val feedback: String?,
        val locBusy: Boolean,
        val startup: StartupState
    )

    private data class AdhanUiData(
        val enabled: Boolean,
        val playing: Boolean,
        val activePrayer: String?
    )

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                appContext = container.appContext,
                repository = container.repository,
                prayerEngine = container.prayerEngine,
                locationService = container.locationService,
                adhanPreferences = container.adhanPreferences,
                timingPreferences = container.timingPreferences,
                schedulerManager = container.schedulerManager
            ) as T
        }
    }
}

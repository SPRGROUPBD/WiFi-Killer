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
import com.example.data.db.AutomationLogEntity
import com.example.data.db.CalculationMethodOption
import com.example.data.db.DailyPrayerTimesEntity
import com.example.data.db.ExecutionMode
import com.example.data.db.PrayerName
import com.example.data.db.PrayerScheduleEntity
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterEntity
import com.example.data.db.RouterIntegrationType
import com.example.data.db.ThemePreference
import com.example.data.db.WiFiKillerRepository
import com.example.data.db.WifiBand
import com.example.di.AppContainer
import com.example.phone.PhoneWifiController
import com.example.prayer.CityPreset
import com.example.prayer.ComputedPrayerWindow
import com.example.prayer.LocationService
import com.example.prayer.PrayerTimeEngine
import com.example.router.CompatibilityReport
import com.example.router.DiscoveredNetworkInfo
import com.example.router.NativeScheduleResult
import com.example.router.NetworkDiscoveryService
import com.example.router.RouterBrandProbeResult
import com.example.router.RouterConfig
import com.example.router.RouterManager
import com.example.router.RouterRadioStatus
import com.example.scheduler.PrayerSchedulerManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class MainUiState(
    val isReady: Boolean = false,
    val settings: AppSettingsEntity = AppSettingsEntity(),
    val router: RouterEntity? = null,
    val schedules: List<PrayerScheduleEntity> = emptyList(),
    val upcomingWeek: List<DailyPrayerTimesEntity> = emptyList(),
    val logs: List<AutomationLogEntity> = emptyList(),
    val todayWindows: List<ComputedPrayerWindow> = emptyList(),
    val nextWindow: ComputedPrayerWindow? = null,
    val activeWindow: ComputedPrayerWindow? = null,
    val countdownMillis: Long = 0L,
    val radioStatus: RouterRadioStatus? = null,
    val networkInfo: DiscoveredNetworkInfo = DiscoveredNetworkInfo(false, null, null, null),
    val isRouterBusy: Boolean = false,
    val routerActionFeedback: String? = null,
    val compatibilityReport: CompatibilityReport? = null,
    val detectedRouterProbe: RouterBrandProbeResult? = null,
    val nativeSyncResult: NativeScheduleResult? = null,
    val isLocationBusy: Boolean = false,
    val isKeystoreReady: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val isPhoneWifiPaused: Boolean = false,
    val isLegacyPhoneWifiSupported: Boolean = false,
    val isAdhanEnabled: Boolean = true,
    val isAdhanPlaying: Boolean = false,
    val activeAdhanPrayer: String? = null
)

class MainViewModel(
    private val appContext: Context,
    private val repository: WiFiKillerRepository,
    private val prayerEngine: PrayerTimeEngine,
    private val locationService: LocationService,
    private val networkDiscovery: NetworkDiscoveryService,
    private val routerManager: RouterManager,
    private val phoneWifiController: PhoneWifiController,
    private val adhanPreferences: AdhanPreferences,
    private val schedulerManager: PrayerSchedulerManager,
    private val isKeystoreReady: Boolean
) : ViewModel() {

    private val tickerNow = MutableStateFlow(System.currentTimeMillis())
    private val radioStatusFlow = MutableStateFlow<RouterRadioStatus?>(null)
    private val networkInfoFlow = MutableStateFlow(networkDiscovery.getCurrentWifiNetworkInfo())
    private val routerBusyFlow = MutableStateFlow(false)
    private val routerFeedbackFlow = MutableStateFlow<String?>(null)
    private val compatibilityFlow = MutableStateFlow<CompatibilityReport?>(null)
    private val routerProbeFlow = MutableStateFlow<RouterBrandProbeResult?>(null)
    private val nativeSyncFlow = MutableStateFlow<NativeScheduleResult?>(null)
    private val locationBusyFlow = MutableStateFlow(false)
    private val startupFlow = MutableStateFlow(StartupState())

    private val baseDataFlow = combine(
        repository.appSettings,
        repository.primaryRouter,
        repository.prayerSchedules,
        repository.observeUpcomingPrayerWeek("Asia/Dhaka"),
        repository.automationLogs
    ) { settings, router, schedules, week, logs ->
        BaseData(settings, router, schedules, week, logs)
    }

    private val transientFlow = combine(
        tickerNow,
        radioStatusFlow,
        networkInfoFlow,
        routerBusyFlow,
        routerFeedbackFlow
    ) { now, radio, net, busy, feedback ->
        TransientData(now, radio, net, busy, feedback)
    }

    private val diagnosticsFlow = combine(
        compatibilityFlow,
        routerProbeFlow,
        nativeSyncFlow,
        locationBusyFlow,
        startupFlow
    ) { compat, probe, sync, locBusy, startup ->
        DiagnosticsData(compat, probe, sync, locBusy, startup)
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
        diagnosticsFlow,
        adhanFlow
    ) { base, tr, diag, adhan ->
        val todayStr = LocalDate.now(safeZone(base.settings.timezoneId)).toString()
        val todayTimes = base.week.firstOrNull { it.date == todayStr } ?: base.week.firstOrNull()
        val tomorrowTimes = base.week.firstOrNull { it.date > todayStr }

        val todayWindows = if (todayTimes != null) {
            prayerEngine.computeWindowsForDay(todayTimes, base.schedules, base.settings.timezoneId)
        } else {
            emptyList()
        }
        val tomorrowWindows = if (tomorrowTimes != null) {
            prayerEngine.computeWindowsForDay(tomorrowTimes, base.schedules, base.settings.timezoneId)
        } else {
            emptyList()
        }

        val activeWindow = todayWindows.firstOrNull {
            it.enabled && tr.now in it.disconnectAtMillis until it.reconnectAtMillis
        }

        val nextWindow = (todayWindows + tomorrowWindows)
            .filter { it.enabled && it.disconnectAtMillis > tr.now }
            .minByOrNull { it.disconnectAtMillis }

        val countdownMillis = when {
            activeWindow != null -> (activeWindow.reconnectAtMillis - tr.now).coerceAtLeast(0L)
            nextWindow != null -> (nextWindow.disconnectAtMillis - tr.now).coerceAtLeast(0L)
            else -> 0L
        }

        val phonePaused = !phoneWifiController.isPhoneWifiConnected()

        val effectiveSettings = if (base.settings.onboardingCompleted) {
            base.settings
        } else {
            base.settings.copy(onboardingCompleted = diag.startup.onboardingCompleted)
        }

        MainUiState(
            isReady = diag.startup.isReady,
            settings = effectiveSettings,
            router = base.router,
            schedules = base.schedules,
            upcomingWeek = base.week,
            logs = base.logs,
            todayWindows = todayWindows,
            nextWindow = nextWindow,
            activeWindow = activeWindow,
            countdownMillis = countdownMillis,
            radioStatus = tr.radio,
            networkInfo = tr.net,
            isRouterBusy = tr.busy,
            routerActionFeedback = tr.feedback,
            compatibilityReport = diag.compat,
            detectedRouterProbe = diag.probe,
            nativeSyncResult = diag.sync,
            isLocationBusy = diag.locBusy,
            isKeystoreReady = isKeystoreReady,
            canScheduleExactAlarms = schedulerManager.canScheduleExactAlarms(),
            isPhoneWifiPaused = phonePaused,
            isLegacyPhoneWifiSupported = phoneWifiController.isLegacyDirectWifiSupported(),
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
            refreshNetworkInfo()
            repository.getPrimaryRouter()?.let {
                refreshRouterStatus()
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                tickerNow.value = System.currentTimeMillis()
            }
        }
    }

    fun clearFeedback() {
        routerFeedbackFlow.value = null
    }

    fun refreshNetworkInfo() {
        networkInfoFlow.value = networkDiscovery.getCurrentWifiNetworkInfo()
    }

    fun openSystemWifiPanel() {
        phoneWifiController.openSystemWifiPanel()
    }

    fun setAdhanEnabled(enabled: Boolean) {
        viewModelScope.launch {
            adhanPreferences.setAdhanEnabled(enabled)
            if (!enabled) {
                AdhanPlaybackService.stop(appContext)
            }
            schedulerManager.rescheduleAll()
            routerFeedbackFlow.value = if (enabled) {
                "Adhan audio enabled for all 5 prayers."
            } else {
                "Adhan audio turned off."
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
                    preferredExecutionMode = ExecutionMode.PHONE_WIFI_CONTROL,
                    masterAutomationEnabled = true,
                    automationPausedUntil = 0L
                )
            }
            schedulerManager.rescheduleAll()
            routerFeedbackFlow.value = "Prayer times and Adhan alarms are ready."
        }
    }

    fun enablePhoneAutoDisconnectMode() {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    preferredExecutionMode = ExecutionMode.PHONE_WIFI_CONTROL,
                    masterAutomationEnabled = true,
                    automationPausedUntil = 0L
                )
            }
            schedulerManager.rescheduleAll()
            routerFeedbackFlow.value = if (phoneWifiController.isLegacyDirectWifiSupported()) {
                "Automatic Wi-Fi toggle enabled for all prayer times."
            } else {
                "Prayer Wi-Fi reminders enabled. Android 10+ opens the Wi-Fi panel for 1-tap toggling."
            }
        }
    }

    fun togglePhoneWifi(enabled: Boolean) {
        viewModelScope.launch {
            val res = phoneWifiController.setPhoneWifiEnabled(enabled, prayerLabel = "Manual")
            if (res.requiresSystemPanel) {
                phoneWifiController.openSystemWifiPanel()
            }
            repository.logEvent(
                prayerName = "MANUAL",
                action = if (enabled) "PHONE_WIFI_ON" else "PHONE_WIFI_OFF",
                routerStatus = res.methodUsed,
                executionStatus = if (res.success) "SUCCESS" else if (res.requiresSystemPanel) "INFO" else "FAILED",
                errorMessage = if (res.success) null else res.message
            )
            routerFeedbackFlow.value = res.message
        }
    }

    fun probeRouterBrand(routerIp: String, port: Int, useHttps: Boolean) {
        viewModelScope.launch {
            routerBusyFlow.value = true
            try {
                val net = networkDiscovery.getCurrentWifiNetworkInfo()
                networkInfoFlow.value = net
                val targetIp = routerIp.trim().ifBlank { net.gatewayIp ?: "192.168.0.1" }
                val probe = routerManager.detectRouterBrand(targetIp, port, useHttps)
                routerProbeFlow.value = probe
                routerFeedbackFlow.value = probe.detail
            } finally {
                routerBusyFlow.value = false
            }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.updateSettings { it.copy(onboardingCompleted = true) }
        }
    }

    fun testAndSaveRouter(
        routerName: String,
        routerIp: String,
        port: Int,
        useHttps: Boolean,
        username: String,
        password: String,
        integrationType: RouterIntegrationType,
        customOffEndpoint: String,
        customOnEndpoint: String,
        remoteManagementEnabled: Boolean = false,
        remoteHost: String = "",
        remotePort: Int = 8888,
        remoteUseHttps: Boolean = false
    ) {
        viewModelScope.launch {
            routerBusyFlow.value = true
            routerFeedbackFlow.value = null
            try {
                val existing = repository.getPrimaryRouter()
                val effectivePassword = if (password.isNotEmpty()) {
                    password
                } else {
                    existing?.let { repository.decryptRouterPassword(it) }.orEmpty()
                }
                val cleanRemoteHost = remoteHost.trim()
                val cleanRemotePort = remotePort.takeIf { it in 1..65535 } ?: if (remoteUseHttps) 443 else 8888
                val lanConfig = RouterConfig(
                    id = existing?.id ?: 0,
                    routerName = routerName.ifBlank { "Home Router" },
                    routerIp = routerIp.trim(),
                    port = port,
                    useHttps = useHttps,
                    username = username.trim(),
                    password = effectivePassword,
                    integrationType = integrationType,
                    customOffEndpoint = customOffEndpoint.trim(),
                    customOnEndpoint = customOnEndpoint.trim(),
                    allowRemoteManagement = false
                )
                var result = routerManager.testConnection(lanConfig)
                var viaRemote = false
                if (result.status != RouterConnectionStatus.CONNECTED &&
                    remoteManagementEnabled &&
                    cleanRemoteHost.isNotEmpty()
                ) {
                    val remoteConfig = lanConfig.copy(
                        routerIp = cleanRemoteHost,
                        port = cleanRemotePort,
                        useHttps = remoteUseHttps,
                        allowRemoteManagement = true
                    )
                    val remoteResult = routerManager.testConnection(remoteConfig)
                    if (remoteResult.status == RouterConnectionStatus.CONNECTED ||
                        result.status == RouterConnectionStatus.UNREACHABLE
                    ) {
                        result = remoteResult
                        viaRemote = true
                    }
                }
                radioStatusFlow.value = result.radioStatus

                val saved = repository.saveRouter(
                    existingId = existing?.id ?: 0,
                    routerName = routerName.ifBlank { result.model.ifBlank { "Home Router" } },
                    routerModel = result.model.ifBlank { "Unknown Model" },
                    routerIP = routerIp.trim(),
                    port = port,
                    useHttps = useHttps,
                    username = username.trim(),
                    rawPassword = effectivePassword,
                    integrationType = integrationType,
                    connectionStatus = result.status,
                    supportsNativeScheduling = result.supportsNativeScheduling,
                    nativeSchedulingActive = existing?.nativeSchedulingActive ?: false,
                    customOffEndpoint = customOffEndpoint.trim(),
                    customOnEndpoint = customOnEndpoint.trim(),
                    remoteManagementEnabled = remoteManagementEnabled,
                    remoteHost = cleanRemoteHost,
                    remotePort = cleanRemotePort,
                    remoteUseHttps = remoteUseHttps
                )
                val finalMessage = if (viaRemote) {
                    "Remote Web-based Management: ${result.message}"
                } else {
                    result.message
                }
                repository.logEvent(
                    prayerName = "SYSTEM",
                    action = if (viaRemote) "ROUTER_TEST_AND_SAVE_REMOTE" else "ROUTER_TEST_AND_SAVE",
                    routerStatus = "${if (viaRemote) cleanRemoteHost else saved.routerIP} (${result.status.name})",
                    executionStatus = if (result.status == RouterConnectionStatus.CONNECTED) "SUCCESS" else "INFO",
                    errorMessage = if (result.status == RouterConnectionStatus.CONNECTED) null else finalMessage
                )
                routerFeedbackFlow.value = finalMessage
            } finally {
                routerBusyFlow.value = false
            }
        }
    }

    fun testRemoteConnection(
        remoteHost: String,
        remotePort: Int,
        remoteUseHttps: Boolean,
        username: String,
        password: String,
        integrationType: RouterIntegrationType,
        customOffEndpoint: String,
        customOnEndpoint: String
    ) {
        viewModelScope.launch {
            routerBusyFlow.value = true
            routerFeedbackFlow.value = null
            try {
                val existing = repository.getPrimaryRouter()
                val effectivePassword = if (password.isNotEmpty()) {
                    password
                } else {
                    existing?.let { repository.decryptRouterPassword(it) }.orEmpty()
                }
                val cleanHost = remoteHost.trim()
                val cleanPort = remotePort.takeIf { it in 1..65535 } ?: if (remoteUseHttps) 443 else 8888
                val remoteConfig = RouterConfig(
                    id = existing?.id ?: 0,
                    routerName = existing?.routerName ?: "Remote Router",
                    routerIp = cleanHost,
                    port = cleanPort,
                    useHttps = remoteUseHttps,
                    username = username.trim(),
                    password = effectivePassword,
                    integrationType = integrationType,
                    customOffEndpoint = customOffEndpoint.trim(),
                    customOnEndpoint = customOnEndpoint.trim(),
                    allowRemoteManagement = true
                )
                val result = routerManager.testConnection(remoteConfig)
                if (result.radioStatus != null) {
                    radioStatusFlow.value = result.radioStatus
                }
                routerFeedbackFlow.value = "Remote Web ($cleanHost:$cleanPort): ${result.message}"
            } finally {
                routerBusyFlow.value = false
            }
        }
    }

    fun refreshRouterStatus() {
        viewModelScope.launch {
            val router = repository.getPrimaryRouter() ?: return@launch
            routerBusyFlow.value = true
            try {
                refreshNetworkInfo()
                val status = routerManager.getStatus(router)
                radioStatusFlow.value = status
                val connStatus = when {
                    status.authenticated -> RouterConnectionStatus.CONNECTED
                    status.reachable -> RouterConnectionStatus.AUTH_FAILED
                    else -> RouterConnectionStatus.UNREACHABLE
                }
                repository.updateRouterConnectionStatus(router.id, connStatus)
                routerFeedbackFlow.value = status.errorMessage ?: "Router status updated (${status.routerModel})"
            } finally {
                routerBusyFlow.value = false
            }
        }
    }

    fun runCompatibilityCheck(
        routerIp: String,
        port: Int,
        useHttps: Boolean,
        username: String,
        password: String,
        integrationType: RouterIntegrationType,
        customOffEndpoint: String,
        customOnEndpoint: String
    ) {
        viewModelScope.launch {
            routerBusyFlow.value = true
            try {
                val existing = repository.getPrimaryRouter()
                val effectivePassword = if (password.isNotEmpty()) {
                    password
                } else {
                    existing?.let { repository.decryptRouterPassword(it) }.orEmpty()
                }
                val config = RouterConfig(
                    routerName = existing?.routerName ?: "Router Probe",
                    routerIp = routerIp.trim(),
                    port = port,
                    useHttps = useHttps,
                    username = username.trim(),
                    password = effectivePassword,
                    integrationType = integrationType,
                    customOffEndpoint = customOffEndpoint.trim(),
                    customOnEndpoint = customOnEndpoint.trim()
                )
                compatibilityFlow.value = routerManager.checkCompatibility(config)
            } finally {
                routerBusyFlow.value = false
            }
        }
    }

    fun toggleManualWifi(enabled: Boolean, bands: Set<WifiBand>) {
        viewModelScope.launch {
            val router = repository.getPrimaryRouter()
            if (router == null) {
                routerFeedbackFlow.value = "Please configure your router first in Router Setup."
                return@launch
            }
            routerBusyFlow.value = true
            try {
                val res = routerManager.setWifiEnabled(router, enabled, bands)
                repository.updateRouterConnectionStatus(
                    router.id,
                    when {
                        res.success -> RouterConnectionStatus.CONNECTED
                        res.unsupportedReason != null -> RouterConnectionStatus.UNSUPPORTED
                        else -> RouterConnectionStatus.UNREACHABLE
                    }
                )
                repository.logEvent(
                    prayerName = "MANUAL",
                    action = if (enabled) "MANUAL_WIFI_ON" else "MANUAL_WIFI_OFF",
                    routerStatus = res.routerStatusSummary,
                    executionStatus = if (res.success) "SUCCESS" else "FAILED",
                    errorMessage = res.errorMessage
                )
                if (res.success) {
                    radioStatusFlow.value = routerManager.getStatus(router)
                }
                routerFeedbackFlow.value = res.errorMessage ?: res.routerStatusSummary
            } finally {
                routerBusyFlow.value = false
            }
        }
    }

    fun pauseAutomation(durationMinutes: Long?) {
        viewModelScope.launch {
            val current = repository.getSettings()
            val until = if (durationMinutes == null) {
                Long.MAX_VALUE
            } else {
                System.currentTimeMillis() + durationMinutes * 60_000L
            }
            repository.updateSettings {
                it.copy(
                    previousMasterAutomationEnabled = current.masterAutomationEnabled,
                    automationPausedUntil = until
                )
            }
            repository.logEvent("MANUAL", "PAUSE_AUTOMATION", "Paused", "INFO")
            routerFeedbackFlow.value = "Automation paused."
        }
    }

    fun resumeAutomation() {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(masterAutomationEnabled = true, automationPausedUntil = 0L)
            }
            schedulerManager.rescheduleAll()
            repository.logEvent("MANUAL", "RESUME_AUTOMATION", "Active", "INFO")
            routerFeedbackFlow.value = "Automation resumed."
        }
    }

    fun restorePreviousAutomation() {
        viewModelScope.launch {
            val current = repository.getSettings()
            repository.updateSettings {
                it.copy(
                    masterAutomationEnabled = current.previousMasterAutomationEnabled,
                    automationPausedUntil = 0L
                )
            }
            schedulerManager.rescheduleAll()
            repository.logEvent("MANUAL", "RESTORE_AUTOMATION", "Restored", "INFO")
            routerFeedbackFlow.value = "Previous automation settings restored."
        }
    }

    fun updatePrayerSchedule(updated: PrayerScheduleEntity) {
        viewModelScope.launch {
            repository.updatePrayerSchedule(updated)
            schedulerManager.rescheduleAll()
            routerFeedbackFlow.value = "${updated.prayerName.name} schedule saved."
        }
    }

    fun setPrayerTimeOverride(prayerName: PrayerName, hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.savePrayerTimeOverride(prayerName, hour, minute)
            schedulerManager.rescheduleAll()
            val formatted = String.format("%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
            repository.logEvent(
                prayerName = prayerName.name,
                action = "MANUAL_TIME_EDIT",
                routerStatus = "Time set to $formatted",
                executionStatus = "INFO"
            )
            routerFeedbackFlow.value = "${prayerName.name} time updated to $formatted."
        }
    }

    fun resetPrayerTimeToAuto(prayerName: PrayerName) {
        viewModelScope.launch {
            repository.resetPrayerTimeToAuto(prayerName)
            schedulerManager.rescheduleAll()
            repository.logEvent(
                prayerName = prayerName.name,
                action = "RESET_AUTO_TIME",
                routerStatus = "Restored astronomical time",
                executionStatus = "INFO"
            )
            routerFeedbackFlow.value = "${prayerName.name} reset to automatic time."
        }
    }

    fun refreshPrayerTimes() {
        viewModelScope.launch {
            repository.refreshSevenDayPrayerTimes()
            schedulerManager.rescheduleAll()
            routerFeedbackFlow.value = "7-day prayer schedule refreshed."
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
            routerFeedbackFlow.value = "Location set to ${city.name}"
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
                    routerFeedbackFlow.value = "GPS location updated: ${loc.label}"
                }.onFailure { err ->
                    routerFeedbackFlow.value = err.message ?: "Unable to fetch GPS location."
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

    fun setExecutionMode(mode: ExecutionMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(preferredExecutionMode = mode) }
            schedulerManager.rescheduleAll()
        }
    }

    fun syncNativeScheduleToRouter() {
        viewModelScope.launch {
            routerBusyFlow.value = true
            try {
                val res = schedulerManager.syncNativeScheduleToRouter()
                nativeSyncFlow.value = res
                schedulerManager.rescheduleAll()
                routerFeedbackFlow.value = res.message
            } finally {
                routerBusyFlow.value = false
            }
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

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }

    fun deleteRouterCredentials() {
        viewModelScope.launch {
            repository.deleteRouterCredentials()
            radioStatusFlow.value = null
            routerFeedbackFlow.value = "Stored router credentials removed."
        }
    }

    private fun safeZone(timezoneId: String): ZoneId =
        runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }

    private data class BaseData(
        val settings: AppSettingsEntity,
        val router: RouterEntity?,
        val schedules: List<PrayerScheduleEntity>,
        val week: List<DailyPrayerTimesEntity>,
        val logs: List<AutomationLogEntity>
    )

    private data class TransientData(
        val now: Long,
        val radio: RouterRadioStatus?,
        val net: DiscoveredNetworkInfo,
        val busy: Boolean,
        val feedback: String?
    )

    private data class StartupState(
        val isReady: Boolean = false,
        val onboardingCompleted: Boolean = false
    )

    private data class DiagnosticsData(
        val compat: CompatibilityReport?,
        val probe: RouterBrandProbeResult?,
        val sync: NativeScheduleResult?,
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
                networkDiscovery = container.networkDiscovery,
                routerManager = container.routerManager,
                phoneWifiController = container.phoneWifiController,
                adhanPreferences = container.adhanPreferences,
                schedulerManager = container.schedulerManager,
                isKeystoreReady = container.cipher.isHardwareBackedOrKeystoreReady()
            ) as T
        }
    }
}

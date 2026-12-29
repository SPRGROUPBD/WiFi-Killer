package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.db.AppLanguage
import com.example.i18n.UiText
import com.example.ui.navigation.AboutRoute
import com.example.ui.navigation.AppSettingsRoute
import com.example.ui.navigation.AutomationSettingsRoute
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.EventHistoryRoute
import com.example.ui.navigation.ManualControlRoute
import com.example.ui.navigation.OnboardingRoute
import com.example.ui.navigation.PrayerScheduleSettingsRoute
import com.example.ui.navigation.PrayerTimesRoute
import com.example.ui.navigation.RouterCompatibilityRoute
import com.example.ui.navigation.RouterSetupRoute
import com.example.ui.navigation.SchedulePreviewRoute
import com.example.ui.navigation.SplashRoute
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AppSettingsScreen
import com.example.ui.screens.AutomationSettingsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EventHistoryScreen
import com.example.ui.screens.ManualControlScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PrayerScheduleSettingsScreen
import com.example.ui.screens.PrayerTimesScreen
import com.example.ui.screens.RouterCompatibilityScreen
import com.example.ui.screens.RouterSetupScreen
import com.example.ui.screens.SchedulePreviewScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.WiFiKillerTheme

private data class TopTab(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun MainShell(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(state.settings.onboardingCompleted) {
        if (state.settings.onboardingCompleted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(state.routerActionFeedback) {
        val msg = state.routerActionFeedback
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    val strings = UiText.of(state.settings.language)
    val tabs = remember(strings) {
        listOf(
            TopTab(DashboardRoute, strings.navDashboard, Icons.Filled.Home, Icons.Outlined.Home, "nav_dashboard"),
            TopTab(PrayerTimesRoute, strings.navPrayers, Icons.Filled.Mosque, Icons.Outlined.Mosque, "nav_prayers"),
            TopTab(ManualControlRoute, strings.navControl, Icons.Filled.Tune, Icons.Outlined.Tune, "nav_control"),
            TopTab(EventHistoryRoute, strings.navHistory, Icons.Filled.History, Icons.Outlined.History, "nav_history"),
            TopTab(AppSettingsRoute, strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val showChrome = currentDest != null && (
        currentDest.hasRoute<DashboardRoute>() ||
            currentDest.hasRoute<PrayerTimesRoute>() ||
            currentDest.hasRoute<ManualControlRoute>() ||
            currentDest.hasRoute<EventHistoryRoute>() ||
            currentDest.hasRoute<AppSettingsRoute>()
        )

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo(DashboardRoute) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    WiFiKillerTheme(
        themePreference = state.settings.themeMode,
        language = state.settings.language
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showChrome && !useRail) {
                        NavigationBar {
                            tabs.forEach { tab ->
                                val selected = currentDest?.hasRoute(tab.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showChrome && useRail) {
                        NavigationRail {
                            tabs.forEach { tab ->
                                val selected = currentDest?.hasRoute(tab.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = SplashRoute,
                        modifier = Modifier.weight(1f)
                    ) {
                        // 1. Splash Screen
                        composable<SplashRoute> {
                            SplashScreen(
                                language = state.settings.language,
                                isReady = state.isReady,
                                onboardingCompleted = state.settings.onboardingCompleted,
                                onNavigateNext = { goToOnboarding ->
                                    val dest: Any = if (goToOnboarding) OnboardingRoute else DashboardRoute
                                    navController.navigate(dest) {
                                        popUpTo(SplashRoute) { inclusive = true }
                                    }
                                }
                            )
                        }

                        // 2. Onboarding
                        composable<OnboardingRoute> {
                            OnboardingScreen(
                                language = state.settings.language,
                                onSelectLanguage = viewModel::setLanguage,
                                onFinishToDashboard = {
                                    viewModel.completeOnboarding()
                                    navController.navigate(DashboardRoute) {
                                        popUpTo(OnboardingRoute) { inclusive = true }
                                    }
                                },
                                onFinishToRouterSetup = {
                                    viewModel.completeOnboarding()
                                    navController.navigate(DashboardRoute) {
                                        popUpTo(OnboardingRoute) { inclusive = true }
                                    }
                                    navController.navigate(RouterSetupRoute)
                                }
                            )
                        }

                        // 3. Dashboard
                        composable<DashboardRoute> {
                            DashboardScreen(
                                state = state,
                                onToggleLanguage = {
                                    val next = if (state.settings.language == AppLanguage.ENGLISH) {
                                        AppLanguage.BENGALI
                                    } else {
                                        AppLanguage.ENGLISH
                                    }
                                    viewModel.setLanguage(next)
                                },
                                onRefreshRouter = viewModel::refreshRouterStatus,
                                onOpenRouterSetup = { navController.navigate(RouterSetupRoute) },
                                onOpenCompatibility = { navController.navigate(RouterCompatibilityRoute) },
                                onOpenAutomationSettings = { navController.navigate(AutomationSettingsRoute) },
                                onOpenSchedulePreview = { navController.navigate(SchedulePreviewRoute) },
                                onOpenPrayerSchedule = { prayer ->
                                    navController.navigate(PrayerScheduleSettingsRoute(prayer.order))
                                },
                                onTogglePrayerEnabled = { schedule, enabled ->
                                    viewModel.updatePrayerSchedule(schedule.copy(enabled = enabled))
                                },
                                onManualWifiToggle = viewModel::toggleManualWifi,
                                onOpenManualControl = { navigateTopTab(ManualControlRoute) }
                            )
                        }

                        // 4. Router Setup
                        composable<RouterSetupRoute> {
                            RouterSetupScreen(
                                state = state,
                                onBack = { navController.popBackStack() },
                                onDetectGateway = viewModel::refreshNetworkInfo,
                                onAutoDetectBrand = viewModel::probeRouterBrand,
                                onRefreshStatus = viewModel::refreshRouterStatus,
                                onTestRemote = viewModel::testRemoteConnection,
                                onTestAndSave = viewModel::testAndSaveRouter,
                                onOpenCompatibility = { navController.navigate(RouterCompatibilityRoute) }
                            )
                        }

                        // 5. Router Compatibility
                        composable<RouterCompatibilityRoute> {
                            RouterCompatibilityScreen(
                                state = state,
                                onBack = { navController.popBackStack() },
                                onDetectGateway = viewModel::refreshNetworkInfo,
                                onAutoDetectBrand = viewModel::probeRouterBrand,
                                onRunCheck = viewModel::runCompatibilityCheck
                            )
                        }

                        // 6. Prayer Times
                        composable<PrayerTimesRoute> {
                            PrayerTimesScreen(
                                state = state,
                                onSelectCity = viewModel::selectCity,
                                onFetchGps = viewModel::fetchGpsLocation,
                                onChangeCalculationMethod = viewModel::setCalculationMethod,
                                onChangeAsrMethod = viewModel::setAsrMethod,
                                onRefreshTimes = viewModel::refreshPrayerTimes,
                                onOpenSchedulePreview = { navController.navigate(SchedulePreviewRoute) },
                                onOpenPrayerConfig = { prayer ->
                                    navController.navigate(PrayerScheduleSettingsRoute(prayer.order))
                                },
                                onEditPrayerTime = viewModel::setPrayerTimeOverride,
                                onResetPrayerTime = viewModel::resetPrayerTimeToAuto
                            )
                        }

                        // 7. Prayer Schedule Settings
                        composable<PrayerScheduleSettingsRoute> { backStackEntry ->
                            val args = backStackEntry.toRoute<PrayerScheduleSettingsRoute>()
                            PrayerScheduleSettingsScreen(
                                state = state,
                                initialPrayerOrder = args.prayerOrder,
                                onBack = { navController.popBackStack() },
                                onSaveSchedule = viewModel::updatePrayerSchedule
                            )
                        }

                        // 8. Automation Settings
                        composable<AutomationSettingsRoute> {
                            AutomationSettingsScreen(
                                state = state,
                                onBack = { navController.popBackStack() },
                                onToggleMaster = viewModel::setMasterAutomation,
                                onChangeExecutionMode = viewModel::setExecutionMode,
                                onSyncNativeSchedule = viewModel::syncNativeScheduleToRouter
                            )
                        }

                        // 9. Manual WiFi Control
                        composable<ManualControlRoute> {
                            ManualControlScreen(
                                state = state,
                                onManualWifiToggle = viewModel::toggleManualWifi,
                                onPauseAutomation = viewModel::pauseAutomation,
                                onResumeAutomation = viewModel::resumeAutomation,
                                onRestorePrevious = viewModel::restorePreviousAutomation,
                                onOpenRouterSetup = { navController.navigate(RouterSetupRoute) }
                            )
                        }

                        // 10. Schedule Preview
                        composable<SchedulePreviewRoute> {
                            SchedulePreviewScreen(
                                state = state,
                                onBack = { navController.popBackStack() },
                                onRefresh = viewModel::refreshPrayerTimes
                            )
                        }

                        // 11. Event History
                        composable<EventHistoryRoute> {
                            EventHistoryScreen(
                                state = state,
                                onClearLogs = viewModel::clearLogs
                            )
                        }

                        // 12. App Settings
                        composable<AppSettingsRoute> {
                            AppSettingsScreen(
                                state = state,
                                onSetLanguage = viewModel::setLanguage,
                                onSetTheme = viewModel::setTheme,
                                onSetNotifications = viewModel::setNotificationsEnabled,
                                onSetAlertMinutes = viewModel::setUpcomingAlertMinutes,
                                onOpenAutomationSettings = { navController.navigate(AutomationSettingsRoute) },
                                onOpenRouterSetup = { navController.navigate(RouterSetupRoute) },
                                onOpenAbout = { navController.navigate(AboutRoute) },
                                onClearCredentials = viewModel::deleteRouterCredentials
                            )
                        }

                        // 13. About Application
                        composable<AboutRoute> {
                            AboutScreen(
                                state = state,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}

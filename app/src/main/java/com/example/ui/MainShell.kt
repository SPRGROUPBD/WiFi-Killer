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
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.db.AppLanguage
import com.example.i18n.UiText
import com.example.quran.QuranPlaybackService
import com.example.ui.navigation.AboutRoute
import com.example.ui.navigation.AppSettingsRoute
import com.example.ui.navigation.AutomationSettingsRoute
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.NamazRakatRoute
import com.example.ui.navigation.OnboardingRoute
import com.example.ui.navigation.PrayerScheduleSettingsRoute
import com.example.ui.navigation.PrayerTimesRoute
import com.example.ui.navigation.QiblaRoute
import com.example.ui.navigation.QuranRoute
import com.example.ui.navigation.SchedulePreviewRoute
import com.example.ui.navigation.SplashRoute
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AppSettingsScreen
import com.example.ui.screens.AutomationSettingsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.NamazRakatScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PrayerScheduleSettingsScreen
import com.example.ui.screens.PrayerTimesScreen
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.QuranScreen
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

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    val quranState by QuranPlaybackService.state.collectAsStateWithLifecycle()

    val strings = UiText.of(state.settings.language)
    val tabs = remember(strings) {
        listOf(
            TopTab(DashboardRoute, strings.navDashboard, Icons.Filled.Home, Icons.Outlined.Home, "nav_dashboard"),
            TopTab(QiblaRoute, strings.navQibla, Icons.Filled.Explore, Icons.Outlined.Explore, "nav_qibla"),
            TopTab(QuranRoute, strings.navQuran, Icons.Filled.MenuBook, Icons.Outlined.MenuBook, "nav_quran"),
            TopTab(NamazRakatRoute, strings.navRakats, Icons.Filled.FormatListNumbered, Icons.Outlined.FormatListNumbered, "nav_rakats"),
            TopTab(AppSettingsRoute, strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val showChrome = currentDest != null && (
        currentDest.hasRoute<DashboardRoute>() ||
            currentDest.hasRoute<QiblaRoute>() ||
            currentDest.hasRoute<QuranRoute>() ||
            currentDest.hasRoute<NamazRakatRoute>() ||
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

                        composable<OnboardingRoute> {
                            OnboardingScreen(
                                language = state.settings.language,
                                onSelectLanguage = viewModel::setLanguage,
                                onFinishToDashboard = {
                                    viewModel.finishOnboarding()
                                    navController.navigate(DashboardRoute) {
                                        popUpTo(OnboardingRoute) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<DashboardRoute> {
                            DashboardScreen(
                                state = state,
                                onToggleLanguage = {
                                    val next = if (state.settings.language == AppLanguage.BENGALI) {
                                        AppLanguage.ENGLISH
                                    } else {
                                        AppLanguage.BENGALI
                                    }
                                    viewModel.setLanguage(next)
                                },
                                onOpenAutomationSettings = { navController.navigate(AutomationSettingsRoute) },
                                onOpenSchedulePreview = { navController.navigate(SchedulePreviewRoute) },
                                onOpenPrayerSchedule = { prayer ->
                                    navController.navigate(PrayerScheduleSettingsRoute(prayer.order))
                                },
                                onStopAdhan = viewModel::stopAdhan
                            )
                        }

                        composable<QiblaRoute> {
                            QiblaScreen(
                                state = state,
                                onSelectCity = viewModel::selectCity,
                                onFetchGps = viewModel::fetchGpsLocation
                            )
                        }

                        composable<PrayerTimesRoute> {
                            PrayerTimesScreen(
                                state = state,
                                onBack = { navController.popBackStack() },
                                onSelectCity = viewModel::selectCity,
                                onFetchGps = viewModel::fetchGpsLocation,
                                onRefreshTimes = viewModel::refreshPrayerTimes,
                                onOpenSchedulePreview = { navController.navigate(SchedulePreviewRoute) },
                                onOpenPrayerConfig = { prayer ->
                                    navController.navigate(PrayerScheduleSettingsRoute(prayer.order))
                                },
                                onEditAdhanTime = viewModel::setPrayerTimeOverride,
                                onResetAdhanTime = viewModel::resetPrayerTimeToAuto,
                                onEditSalatTime = viewModel::setPrayerSalatTime,
                                onResetSalatTime = viewModel::resetPrayerSalatTime,
                                onEditFridayAdhan = viewModel::setFridayJumuahAdhan,
                                onEditFridaySalat = viewModel::setFridayJumuahSalat,
                                onResetFridayTimes = viewModel::resetFridayJumuahTimes
                            )
                        }

                        composable<PrayerScheduleSettingsRoute> { backStackEntry ->
                            val args = backStackEntry.toRoute<PrayerScheduleSettingsRoute>()
                            PrayerScheduleSettingsScreen(
                                state = state,
                                initialPrayerOrder = args.prayerOrder,
                                onBack = { navController.popBackStack() },
                                onEditAdhanTime = viewModel::setPrayerTimeOverride,
                                onResetAdhanTime = viewModel::resetPrayerTimeToAuto,
                                onEditSalatTime = viewModel::setPrayerSalatTime,
                                onResetSalatTime = viewModel::resetPrayerSalatTime,
                                onEditFridayAdhan = viewModel::setFridayJumuahAdhan,
                                onEditFridaySalat = viewModel::setFridayJumuahSalat,
                                onResetFridayTimes = viewModel::resetFridayJumuahTimes
                            )
                        }

                        composable<AutomationSettingsRoute> {
                            AutomationSettingsScreen(
                                state = state,
                                onBack = { navController.popBackStack() },
                                onToggleMaster = viewModel::setMasterAutomation
                            )
                        }

                        composable<QuranRoute> {
                            QuranScreen(
                                language = state.settings.language,
                                playback = quranState,
                                onPlayPara = { para, reciterId ->
                                    QuranPlaybackService.playPara(
                                        context = context,
                                        paraNumber = para,
                                        reciterId = reciterId,
                                        language = state.settings.language
                                    )
                                },
                                onPlaySurah = { surah, reciterId ->
                                    QuranPlaybackService.playSurah(
                                        context = context,
                                        surahNumber = surah,
                                        reciterId = reciterId,
                                        language = state.settings.language
                                    )
                                },
                                onTogglePause = {
                                    QuranPlaybackService.togglePause(context, state.settings.language)
                                },
                                onNextItem = {
                                    QuranPlaybackService.next(context, state.settings.language)
                                },
                                onPrevItem = {
                                    QuranPlaybackService.previous(context, state.settings.language)
                                },
                                onSeekTo = { targetMs ->
                                    QuranPlaybackService.seekTo(context, targetMs, state.settings.language)
                                },
                                onToggleRepeat = {
                                    QuranPlaybackService.toggleRepeat(context, state.settings.language)
                                },
                                onStop = {
                                    QuranPlaybackService.stop(context)
                                }
                            )
                        }

                        composable<NamazRakatRoute> {
                            NamazRakatScreen(language = state.settings.language)
                        }

                        composable<SchedulePreviewRoute> {
                            SchedulePreviewScreen(
                                state = state,
                                onBack = { navController.popBackStack() },
                                onRefresh = viewModel::refreshPrayerTimes
                            )
                        }

                        composable<AppSettingsRoute> {
                            AppSettingsScreen(
                                state = state,
                                onOpenPrayerTimeForm = { navController.navigate(PrayerTimesRoute) },
                                onChangeCalculationMethod = viewModel::setCalculationMethod,
                                onChangeAsrMethod = viewModel::setAsrMethod,
                                onSetLanguage = viewModel::setLanguage,
                                onSetTheme = viewModel::setTheme,
                                onSetNotifications = viewModel::setNotificationsEnabled,
                                onSetAlertMinutes = viewModel::setUpcomingAlertMinutes,
                                onToggleAdhan = viewModel::setAdhanEnabled,
                                onTestFajrAdhan = viewModel::testFajrAdhan,
                                onTestAdhan = { viewModel.testAdhan() },
                                onStopAdhan = viewModel::stopAdhan,
                                onOpenAutomationSettings = { navController.navigate(AutomationSettingsRoute) },
                                onOpenAbout = { navController.navigate(AboutRoute) }
                            )
                        }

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

package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object SplashRoute

@Serializable
data object OnboardingRoute

@Serializable
data object DashboardRoute

@Serializable
data object RouterSetupRoute

@Serializable
data object RouterCompatibilityRoute

@Serializable
data object PrayerTimesRoute

@Serializable
data class PrayerScheduleSettingsRoute(val prayerOrder: Int = 0)

@Serializable
data object AutomationSettingsRoute

@Serializable
data object ManualControlRoute

@Serializable
data object SchedulePreviewRoute

@Serializable
data object EventHistoryRoute

@Serializable
data object AppSettingsRoute

@Serializable
data object AboutRoute

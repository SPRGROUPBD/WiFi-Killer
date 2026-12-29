package com.example.di

import android.content.Context
import com.example.adhan.AdhanPreferences
import com.example.data.db.WiFiKillerDatabase
import com.example.data.db.WiFiKillerRepository
import com.example.notifications.NotificationHelper
import com.example.prayer.LocationService
import com.example.prayer.PrayerTimeEngine
import com.example.prayer.PrayerTimingPreferences
import com.example.scheduler.PrayerSchedulerManager

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: WiFiKillerDatabase = WiFiKillerDatabase.build(context)
    val prayerEngine: PrayerTimeEngine = PrayerTimeEngine()
    val locationService: LocationService = LocationService(context)
    val timingPreferences: PrayerTimingPreferences = PrayerTimingPreferences(context)
    val repository: WiFiKillerRepository = WiFiKillerRepository(database, prayerEngine, timingPreferences)
    val adhanPreferences: AdhanPreferences = AdhanPreferences(context)
    val notificationHelper: NotificationHelper = NotificationHelper(context)
    val schedulerManager: PrayerSchedulerManager = PrayerSchedulerManager(
        context = context,
        repository = repository,
        prayerEngine = prayerEngine,
        adhanPreferences = adhanPreferences,
        timingPreferences = timingPreferences
    )
}

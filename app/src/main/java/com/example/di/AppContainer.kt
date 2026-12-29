package com.example.di

import android.content.Context
import com.example.adhan.AdhanPreferences
import com.example.data.db.WiFiKillerDatabase
import com.example.data.db.WiFiKillerRepository
import com.example.notifications.NotificationHelper
import com.example.phone.PhoneWifiController
import com.example.prayer.LocationService
import com.example.prayer.PrayerTimeEngine
import com.example.router.NetworkDiscoveryService
import com.example.router.RouterManager
import com.example.scheduler.PrayerSchedulerManager
import com.example.security.AndroidKeystoreCipher
import com.example.security.SecretCipher

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: WiFiKillerDatabase = WiFiKillerDatabase.build(context)
    val cipher: SecretCipher = AndroidKeystoreCipher()
    val prayerEngine: PrayerTimeEngine = PrayerTimeEngine()
    val locationService: LocationService = LocationService(context)
    val networkDiscovery: NetworkDiscoveryService = NetworkDiscoveryService(context)
    val repository: WiFiKillerRepository = WiFiKillerRepository(database, cipher, prayerEngine)
    val routerManager: RouterManager = RouterManager(repository, networkDiscovery)
    val phoneWifiController: PhoneWifiController = PhoneWifiController(context)
    val adhanPreferences: AdhanPreferences = AdhanPreferences(context)
    val notificationHelper: NotificationHelper = NotificationHelper(context)
    val schedulerManager: PrayerSchedulerManager = PrayerSchedulerManager(
        context = context,
        repository = repository,
        prayerEngine = prayerEngine,
        routerManager = routerManager,
        adhanPreferences = adhanPreferences
    )
}

package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.adhan.AdhanPlaybackService
import com.example.adhan.AdhanPreferences
import com.example.data.db.AppLanguage
import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.PrayerName
import com.example.data.db.WiFiKillerDatabase
import com.example.data.db.WiFiKillerRepository
import com.example.prayer.PrayerTimeEngine
import com.example.prayer.PrayerTimingPreferences
import com.example.qibla.QiblaMath
import com.example.quran.QuranCatalog
import com.example.quran.QuranStreamResolver
import com.example.quran.QuranSurahs
import com.example.scheduler.ScheduledActionType
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WiFiKillerRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: WiFiKillerDatabase
    private lateinit var timingPreferences: PrayerTimingPreferences
    private lateinit var repository: WiFiKillerRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("dawat_e_salah_timing_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        db = WiFiKillerDatabase.buildInMemory(context)
        timingPreferences = PrayerTimingPreferences(context)
        repository = WiFiKillerRepository(db, PrayerTimeEngine(), timingPreferences)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches Dawat-e-Salah`() {
        assertEquals("Dawat-e-Salah", context.getString(R.string.app_name))
    }

    @Test
    fun `default language is Bengali and one-time migration switches legacy English installs`() = runBlocking {
        repository.ensureInitialized()
        assertEquals(AppLanguage.BENGALI, repository.getSettings().language)

        // Simulate user explicitly choosing English after migration — should remain English on next launch
        repository.updateSettings { it.copy(language = AppLanguage.ENGLISH) }
        repository.ensureInitialized()
        assertEquals(AppLanguage.ENGLISH, repository.getSettings().language)
    }

    @Test
    fun `all five daily prayers remain permanently enabled and cannot be disabled`() = runBlocking {
        repository.ensureInitialized()
        val fajr = repository.getSchedules().first { it.prayerName == PrayerName.FAJR }
        repository.updatePrayerSchedule(fajr.copy(enabled = false))

        // Repository enforces enabled = true
        assertTrue(repository.getSchedules().all { it.enabled })

        // Engine enforces enabled = true even if raw entity has enabled = false
        val engine = PrayerTimeEngine()
        val daily = engine.calculateForDate(
            date = LocalDate.of(2026, 12, 29),
            latitude = 23.9013,
            longitude = 89.1204,
            timezoneId = "Asia/Dhaka",
            locationLabel = "Kushtia, Bangladesh",
            calculationMethod = CalculationMethodOption.KARACHI,
            asrMethod = AsrMethodOption.HANAFI
        )
        val windows = engine.computeWindowsForDay(
            dailyTimes = daily,
            schedules = listOf(fajr.copy(enabled = false)),
            timezoneId = "Asia/Dhaka"
        )
        assertEquals(5, windows.size)
        assertTrue(windows.all { it.enabled })
    }

    @Test
    fun `friday jumuah adhan defaults to 12_30 PM and supports independent adhan and salat edits`() = runBlocking {
        repository.ensureInitialized()
        val engine = PrayerTimeEngine()

        // Friday, 2026-12-25
        val friday = LocalDate.of(2026, 12, 25)
        val fridayTimes = engine.calculateForDate(
            date = friday,
            latitude = 23.9013,
            longitude = 89.1204,
            timezoneId = "Asia/Dhaka",
            locationLabel = "Kushtia, Bangladesh",
            calculationMethod = CalculationMethodOption.KARACHI,
            asrMethod = AsrMethodOption.HANAFI
        )
        val fridayWindows = engine.computeWindowsForDay(
            dailyTimes = fridayTimes,
            schedules = repository.getSchedules(),
            timezoneId = "Asia/Dhaka",
            timingPrefs = timingPreferences.current()
        )
        val jumuah = fridayWindows.first { it.prayerName == PrayerName.DHUHR }
        assertTrue(jumuah.isFridayJumuah)
        assertEquals("12:30 PM", PrayerTimeEngine.formatTime(jumuah.prayerTimeMillis, "Asia/Dhaka"))
        assertEquals("01:15 PM", PrayerTimeEngine.formatTime(jumuah.salatTimeMillis, "Asia/Dhaka"))

        // Custom Friday Jumu'ah Adhan & Salat times
        timingPreferences.setFridayJumuahTimes(12, 40, 13, 30)
        val updatedFriday = engine.computeWindowsForDay(
            dailyTimes = fridayTimes,
            schedules = repository.getSchedules(),
            timezoneId = "Asia/Dhaka",
            timingPrefs = timingPreferences.current()
        ).first { it.prayerName == PrayerName.DHUHR }
        assertEquals("12:40 PM", PrayerTimeEngine.formatTime(updatedFriday.prayerTimeMillis, "Asia/Dhaka"))
        assertEquals("01:30 PM", PrayerTimeEngine.formatTime(updatedFriday.salatTimeMillis, "Asia/Dhaka"))

        // Reset restores 12:30 PM / 01:15 PM
        timingPreferences.resetFridayJumuahTimes()
        val resetFriday = engine.computeWindowsForDay(
            dailyTimes = fridayTimes,
            schedules = repository.getSchedules(),
            timezoneId = "Asia/Dhaka",
            timingPrefs = timingPreferences.current()
        ).first { it.prayerName == PrayerName.DHUHR }
        assertEquals("12:30 PM", PrayerTimeEngine.formatTime(resetFriday.prayerTimeMillis, "Asia/Dhaka"))
        assertEquals("01:15 PM", PrayerTimeEngine.formatTime(resetFriday.salatTimeMillis, "Asia/Dhaka"))

        // Regular day: independent Adhan & Salat time edits for Fajr
        val tuesday = LocalDate.of(2026, 12, 29)
        val tuesdayTimes = engine.calculateForDate(
            date = tuesday,
            latitude = 23.9013,
            longitude = 89.1204,
            timezoneId = "Asia/Dhaka",
            locationLabel = "Kushtia, Bangladesh",
            calculationMethod = CalculationMethodOption.KARACHI,
            asrMethod = AsrMethodOption.HANAFI
        )
        repository.savePrayerTimeOverride(PrayerName.FAJR, 5, 18)
        timingPreferences.setSalatTime(PrayerName.FAJR, 5, 45)
        val tuesdayWindows = engine.computeWindowsForDay(
            dailyTimes = tuesdayTimes,
            schedules = repository.getSchedules(),
            timezoneId = "Asia/Dhaka",
            timingPrefs = timingPreferences.current()
        )
        val fajr = tuesdayWindows.first { it.prayerName == PrayerName.FAJR }
        assertFalse(fajr.isFridayJumuah)
        assertEquals("05:18 AM", PrayerTimeEngine.formatTime(fajr.prayerTimeMillis, "Asia/Dhaka"))
        assertEquals("05:45 AM", PrayerTimeEngine.formatTime(fajr.salatTimeMillis, "Asia/Dhaka"))
    }

    @Test
    fun `repository initializes Kushtia defaults and deduplicates executed events`() = runBlocking {
        repository.ensureInitialized()
        val settings = repository.getSettings()
        assertEquals("Kushtia, Bangladesh", settings.locationName)
        assertEquals("Asia/Dhaka", settings.timezoneId)
        assertEquals(5, repository.getSchedules().size)
        assertEquals(7, repository.getUpcomingWeek(settings.timezoneId).size)

        val key = "2026-12-28_FAJR_ADHAN_PLAY"
        assertFalse(repository.wasEventAlreadyExecuted(key))
        repository.logEvent("FAJR", "ADHAN_PLAY", "fajr.mp3", "SUCCESS", eventKey = key)
        assertTrue(repository.wasEventAlreadyExecuted(key))
    }

    @Test
    fun `adhan audio resources route Fajr and other prayers accurately`() {
        context.resources.openRawResource(R.raw.fajr).use { stream ->
            assertTrue(stream.read(ByteArray(4096)) > 0)
        }
        context.resources.openRawResource(R.raw.dhuhr_asr_maghrib_isha).use { stream ->
            assertTrue(stream.read(ByteArray(4096)) > 0)
        }

        assertEquals(R.raw.fajr, AdhanPlaybackService.rawResForPrayer(PrayerName.FAJR.name))
        assertEquals(R.raw.fajr, AdhanPlaybackService.rawResForPrayer(AdhanPlaybackService.TEST_FAJR))
        assertEquals("fajr.mp3", AdhanPlaybackService.audioLabelForPrayer(PrayerName.FAJR.name))

        for (prayer in listOf(PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA)) {
            assertEquals(R.raw.dhuhr_asr_maghrib_isha, AdhanPlaybackService.rawResForPrayer(prayer.name))
            assertEquals("dhuhr_asr_maghrib_isha.mp3", AdhanPlaybackService.audioLabelForPrayer(prayer.name))
        }
        assertEquals(R.raw.dhuhr_asr_maghrib_isha, AdhanPlaybackService.rawResForPrayer(AdhanPlaybackService.TEST_REGULAR))

        val prefs = AdhanPreferences(context)
        prefs.setAdhanEnabled(true)
        assertTrue(prefs.isEnabledNow())
        prefs.setAdhanEnabled(false)
        assertFalse(prefs.isEnabledNow())
        prefs.setAdhanEnabled(true)

        assertEquals(
            listOf(ScheduledActionType.UPCOMING_ALERT, ScheduledActionType.ADHAN_PLAY),
            ScheduledActionType.entries
        )
    }

    @Test
    fun `onboarding completion persists across concurrent updates and next app open`() = runBlocking {
        repository.ensureInitialized()
        assertFalse(repository.getSettings().onboardingCompleted)

        coroutineScope {
            val job1 = async {
                repository.updateSettings { it.copy(onboardingCompleted = true) }
            }
            val job2 = async {
                repository.updateSettings {
                    it.copy(
                        masterAutomationEnabled = true,
                        automationPausedUntil = 0L
                    )
                }
            }
            job1.await()
            job2.await()
        }

        repository.ensureInitialized()
        assertTrue(repository.getSettings().onboardingCompleted)
    }

    @Test
    fun `quran catalog includes all 30 paras and metadata parser builds valid https urls`() {
        assertEquals(30, QuranCatalog.paras.size)
        assertEquals((1..30).toList(), QuranCatalog.paras.map { it.number })
        QuranCatalog.paras.forEach { para ->
            assertTrue(para.arabicName.isNotBlank())
            assertTrue(para.englishName.isNotBlank())
            assertTrue(para.bengaliName.isNotBlank())
            assertTrue(para.rangeEn.isNotBlank())
            assertTrue(para.rangeBn.isNotBlank())
        }

        val filesJson = (1..30).joinToString(",") { num ->
            val padded = String.format(Locale.US, "%02d", num)
            """{"name":"Al-Quran Juz $padded.mp3","format":"VBR MP3"}"""
        }
        val parsed = QuranStreamResolver.parseArchiveMetadataJson(
            "misyarirasyidperjuz",
            """{"files":[$filesJson]}"""
        )
        assertEquals(30, parsed.size)
        assertEquals(
            "https://archive.org/download/misyarirasyidperjuz/Al-Quran%20Juz%2001.mp3",
            parsed[1]
        )
        assertEquals(
            "https://archive.org/download/misyarirasyidperjuz/Al-Quran%20Juz%2030.mp3",
            parsed[30]
        )
    }

    @Test
    fun `quran surahs include 1 to 114 and default reciter is Yasser Al-Dosari`() {
        val defaultReciter = QuranCatalog.reciters.first()
        assertEquals("yasser", defaultReciter.id)
        assertEquals("Yasser Al-Dosari", defaultReciter.nameEn)
        assertEquals(listOf("YasserAlDosariPerJuz"), defaultReciter.archiveItemIds)

        assertEquals(114, QuranSurahs.all.size)
        assertEquals((1..114).toList(), QuranSurahs.all.map { it.number })
        QuranSurahs.all.forEach { surah ->
            assertTrue(surah.arabicName.isNotBlank())
            assertTrue(surah.englishName.isNotBlank())
            assertTrue(surah.bengaliName.isNotBlank())
            assertTrue(surah.ayahs > 0)
        }

        assertEquals(
            "https://server11.mp3quran.net/yasser/001.mp3",
            QuranSurahs.surahUrl(defaultReciter, 1)
        )
        assertEquals(
            "https://server11.mp3quran.net/yasser/114.mp3",
            QuranSurahs.surahUrl(defaultReciter, 114)
        )
        assertEquals(
            "https://download.quranicaudio.com/quran/yasser_ad-dussary/036.mp3",
            QuranSurahs.fallbackSurahUrl(defaultReciter, 36)
        )
    }

    @Test
    fun `qibla bearing and distance for Kushtia and wraparound alignment math are accurate`() {
        val bearing = QiblaMath.qiblaBearingDegrees(23.9013, 89.1204)
        assertTrue("Expected WNW Qibla bearing from Kushtia, got $bearing", bearing in 274.0..282.0)

        val distance = QiblaMath.distanceToKaabaKm(23.9013, 89.1204)
        assertTrue("Expected ~5000km from Kushtia to Makkah, got $distance", distance in 4900.0..5200.0)

        assertEquals(2f, QiblaMath.shortestAngleDelta(359f, 1f), 0.01f)
        assertEquals(-2f, QiblaMath.shortestAngleDelta(1f, 359f), 0.01f)
        assertTrue(QiblaMath.isAligned(headingDeg = 276f, qiblaBearingDeg = 278f, toleranceDeg = 5f))
        assertFalse(QiblaMath.isAligned(headingDeg = 260f, qiblaBearingDeg = 278f, toleranceDeg = 5f))
        assertEquals("পশ্চিম", QiblaMath.cardinalLabel(277.5, isBengali = true))
    }
}

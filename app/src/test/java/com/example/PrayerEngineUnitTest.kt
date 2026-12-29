package com.example

import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.PrayerName
import com.example.data.db.PrayerScheduleEntity
import com.example.prayer.PrayerTimeEngine
import com.example.prayer.PrayerTimingPrefs
import com.example.prayer.TimeOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PrayerEngineUnitTest {

    private val engine = PrayerTimeEngine()

    @Test
    fun `calculates seven days for Kushtia Bangladesh in chronological order`() {
        val start = LocalDate.of(2026, 12, 28)
        val week = engine.calculateRange(
            startDate = start,
            days = 7,
            latitude = 23.9013,
            longitude = 89.1204,
            timezoneId = "Asia/Dhaka",
            locationLabel = "Kushtia, Bangladesh",
            calculationMethod = CalculationMethodOption.KARACHI,
            asrMethod = AsrMethodOption.HANAFI
        )

        assertEquals(7, week.size)
        for (day in week) {
            assertTrue(day.fajr < day.sunrise)
            assertTrue(day.sunrise < day.dhuhr)
            assertTrue(day.dhuhr < day.asr)
            assertTrue(day.asr < day.maghrib)
            assertTrue(day.maghrib < day.isha)
        }
    }

    @Test
    fun `hanafi asr is later than shafi asr`() {
        val date = LocalDate.of(2026, 6, 15)
        val shafi = engine.calculateForDate(
            date, 23.9013, 89.1204, "Asia/Dhaka", "Kushtia",
            CalculationMethodOption.KARACHI, AsrMethodOption.SHAFI
        )
        val hanafi = engine.calculateForDate(
            date, 23.9013, 89.1204, "Asia/Dhaka", "Kushtia",
            CalculationMethodOption.KARACHI, AsrMethodOption.HANAFI
        )
        assertTrue(hanafi.asr > shafi.asr)
    }

    @Test
    fun `computes default salat offsets and keeps all prayers permanently enabled`() {
        val monday = LocalDate.of(2026, 12, 28)
        val daily = engine.calculateForDate(
            monday, 23.9013, 89.1204, "Asia/Dhaka", "Kushtia",
            CalculationMethodOption.KARACHI, AsrMethodOption.HANAFI
        )
        val schedules = listOf(
            PrayerScheduleEntity(
                id = PrayerName.FAJR.order,
                prayerName = PrayerName.FAJR,
                enabled = false,
                manualTimeAdjustment = 2
            ),
            PrayerScheduleEntity(
                id = PrayerName.DHUHR.order,
                prayerName = PrayerName.DHUHR,
                enabled = false
            )
        )

        val windows = engine.computeWindowsForDay(daily, schedules)
        val fajr = windows.first { it.prayerName == PrayerName.FAJR }
        val dhuhr = windows.first { it.prayerName == PrayerName.DHUHR }

        assertTrue(fajr.enabled)
        assertTrue(dhuhr.enabled)
        assertFalse(dhuhr.isFridayJumuah)
        assertEquals(daily.fajr + 2 * 60_000L, fajr.prayerTimeMillis)
        assertEquals(fajr.prayerTimeMillis + 20 * 60_000L, fajr.salatTimeMillis)
        assertEquals(daily.dhuhr, dhuhr.prayerTimeMillis)
        assertEquals(daily.dhuhr + 15 * 60_000L, dhuhr.salatTimeMillis)
    }

    @Test
    fun `exact manual adhan and salat overrides replace defaults while preserving friday 12_30 PM jumuah`() {
        val monday = LocalDate.of(2026, 12, 28)
        val daily = engine.calculateForDate(
            monday, 23.9013, 89.1204, "Asia/Dhaka", "Kushtia",
            CalculationMethodOption.KARACHI, AsrMethodOption.HANAFI
        )
        val schedules = listOf(
            PrayerScheduleEntity(
                id = PrayerName.MAGHRIB.order,
                prayerName = PrayerName.MAGHRIB,
                enabled = true,
                overrideHour = 17,
                overrideMinute = 35
            )
        )
        val prefs = PrayerTimingPrefs(
            salatOverrides = mapOf(PrayerName.MAGHRIB to TimeOfDay(17, 42))
        )

        val maghrib = engine.computeWindowsForDay(daily, schedules, "Asia/Dhaka", prefs)
            .first { it.prayerName == PrayerName.MAGHRIB }

        assertTrue(maghrib.isManuallyEdited)
        assertTrue(maghrib.isSalatManuallyEdited)
        assertEquals(daily.maghrib, maghrib.autoPrayerTimeMillis)
        assertEquals("05:35 PM", PrayerTimeEngine.formatTime(maghrib.prayerTimeMillis, "Asia/Dhaka"))
        assertEquals("05:42 PM", PrayerTimeEngine.formatTime(maghrib.salatTimeMillis, "Asia/Dhaka"))

        val friday = LocalDate.of(2027, 1, 1)
        val fridayDaily = engine.calculateForDate(
            friday, 23.9013, 89.1204, "Asia/Dhaka", "Kushtia",
            CalculationMethodOption.KARACHI, AsrMethodOption.HANAFI
        )
        val jumuah = engine.computeWindowsForDay(fridayDaily, emptyList(), "Asia/Dhaka", prefs)
            .first { it.prayerName == PrayerName.DHUHR }
        assertTrue(jumuah.isFridayJumuah)
        assertEquals("12:30 PM", PrayerTimeEngine.formatTime(jumuah.prayerTimeMillis, "Asia/Dhaka"))
        assertEquals("01:15 PM", PrayerTimeEngine.formatTime(jumuah.salatTimeMillis, "Asia/Dhaka"))
    }
}

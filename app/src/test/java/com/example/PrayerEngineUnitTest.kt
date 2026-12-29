package com.example

import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.PrayerName
import com.example.data.db.PrayerScheduleEntity
import com.example.prayer.PrayerTimeEngine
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
    fun `computes disconnect offset, duration, and skipped state accurately`() {
        val date = LocalDate.of(2026, 12, 28)
        val daily = engine.calculateForDate(
            date, 23.9013, 89.1204, "Asia/Dhaka", "Kushtia",
            CalculationMethodOption.KARACHI, AsrMethodOption.HANAFI
        )
        val schedules = listOf(
            PrayerScheduleEntity(
                id = PrayerName.FAJR.order,
                prayerName = PrayerName.FAJR,
                enabled = true,
                disconnectOffset = -5,
                reconnectDuration = 25,
                manualTimeAdjustment = 2
            ),
            PrayerScheduleEntity(
                id = PrayerName.DHUHR.order,
                prayerName = PrayerName.DHUHR,
                enabled = true,
                disconnectOffset = 0,
                reconnectDuration = 20,
                skippedForDate = daily.date
            )
        )

        val windows = engine.computeWindowsForDay(daily, schedules)
        val fajr = windows.first { it.prayerName == PrayerName.FAJR }
        val dhuhr = windows.first { it.prayerName == PrayerName.DHUHR }

        assertEquals(daily.fajr + 2 * 60_000L, fajr.prayerTimeMillis)
        assertEquals(fajr.prayerTimeMillis - 5 * 60_000L, fajr.disconnectAtMillis)
        assertEquals(fajr.disconnectAtMillis + 25 * 60_000L, fajr.reconnectAtMillis)
        assertFalse(fajr.skipped)
        assertTrue(dhuhr.skipped)
    }

    @Test
    fun `exact manual prayer time override replaces calculated time while preserving auto time`() {
        val date = LocalDate.of(2026, 12, 28)
        val daily = engine.calculateForDate(
            date, 23.9013, 89.1204, "Asia/Dhaka", "Kushtia",
            CalculationMethodOption.KARACHI, AsrMethodOption.HANAFI
        )
        val schedules = listOf(
            PrayerScheduleEntity(
                id = PrayerName.MAGHRIB.order,
                prayerName = PrayerName.MAGHRIB,
                enabled = true,
                disconnectOffset = 2,
                reconnectDuration = 15,
                overrideHour = 17,
                overrideMinute = 35
            )
        )

        val windows = engine.computeWindowsForDay(daily, schedules, "Asia/Dhaka")
        val maghrib = windows.first { it.prayerName == PrayerName.MAGHRIB }

        assertTrue(maghrib.isManuallyEdited)
        assertEquals(daily.maghrib, maghrib.autoPrayerTimeMillis)
        assertEquals("05:35 PM", PrayerTimeEngine.formatTime(maghrib.prayerTimeMillis, "Asia/Dhaka"))
        assertEquals(maghrib.prayerTimeMillis + 2 * 60_000L, maghrib.disconnectAtMillis)
        assertEquals(maghrib.disconnectAtMillis + 15 * 60_000L, maghrib.reconnectAtMillis)
    }
}

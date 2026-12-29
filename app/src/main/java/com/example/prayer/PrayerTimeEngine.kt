package com.example.prayer

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.CalculationParameters
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.DailyPrayerTimesEntity
import com.example.data.db.PrayerName
import com.example.data.db.PrayerScheduleEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

data class CityPreset(
    val name: String,
    val bnName: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val timezoneId: String
)

data class ComputedPrayerWindow(
    val date: String,
    val prayerName: PrayerName,
    /** Adhan time (epoch millis) — when Adhan audio plays automatically. */
    val prayerTimeMillis: Long,
    /** Calculated astronomical time (epoch millis) before user override. */
    val autoPrayerTimeMillis: Long = prayerTimeMillis,
    /** Salat / Jamaat congregation time (epoch millis). */
    val salatTimeMillis: Long = prayerTimeMillis,
    val isManuallyEdited: Boolean = false,
    val isSalatManuallyEdited: Boolean = false,
    val isFridayJumuah: Boolean = false,
    /** Always true: daily prayer schedules remain active and cannot be turned off. */
    val enabled: Boolean = true
)

class PrayerTimeEngine {

    fun calculateForDate(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        timezoneId: String,
        locationLabel: String,
        calculationMethod: CalculationMethodOption,
        asrMethod: AsrMethodOption
    ): DailyPrayerTimesEntity {
        val coordinates = Coordinates(latitude, longitude)
        val dateComponents = DateComponents(date.year, date.monthValue, date.dayOfMonth)
        val params = buildCalculationParameters(calculationMethod, asrMethod)
        val prayerTimes = PrayerTimes(coordinates, dateComponents, params)

        return DailyPrayerTimesEntity(
            date = date.toString(),
            fajr = prayerTimes.fajr.time,
            sunrise = prayerTimes.sunrise.time,
            dhuhr = prayerTimes.dhuhr.time,
            asr = prayerTimes.asr.time,
            maghrib = prayerTimes.maghrib.time,
            isha = prayerTimes.isha.time,
            locationLabel = locationLabel,
            calculationMethod = calculationMethod,
            asrMethod = asrMethod
        )
    }

    fun calculateRange(
        startDate: LocalDate,
        days: Int,
        latitude: Double,
        longitude: Double,
        timezoneId: String,
        locationLabel: String,
        calculationMethod: CalculationMethodOption,
        asrMethod: AsrMethodOption
    ): List<DailyPrayerTimesEntity> {
        return (0 until days).map { offset ->
            calculateForDate(
                date = startDate.plusDays(offset.toLong()),
                latitude = latitude,
                longitude = longitude,
                timezoneId = timezoneId,
                locationLabel = locationLabel,
                calculationMethod = calculationMethod,
                asrMethod = asrMethod
            )
        }
    }

    fun computeWindowsForDay(
        dailyTimes: DailyPrayerTimesEntity,
        schedules: List<PrayerScheduleEntity>,
        timezoneId: String = "Asia/Dhaka",
        timingPrefs: PrayerTimingPrefs = PrayerTimingPrefs()
    ): List<ComputedPrayerWindow> {
        val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }
        val localDate = runCatching { LocalDate.parse(dailyTimes.date) }.getOrElse { LocalDate.now(zone) }
        val isFriday = localDate.dayOfWeek == DayOfWeek.FRIDAY
        val scheduleMap = schedules.associateBy { it.prayerName }

        return PrayerName.entries.sortedBy { it.order }.map { prayer ->
            val schedule = scheduleMap[prayer] ?: PrayerScheduleEntity(
                id = prayer.order,
                prayerName = prayer
            )
            val autoTime = dailyTimes.timeFor(prayer)
            val isFridayJumuah = isFriday && prayer == PrayerName.DHUHR

            val adhanTimeMillis: Long
            val salatTimeMillis: Long
            val isAdhanEdited: Boolean
            val isSalatEdited: Boolean

            if (isFridayJumuah) {
                adhanTimeMillis = epochMillisFor(
                    localDate,
                    timingPrefs.fridayAdhanHour,
                    timingPrefs.fridayAdhanMinute,
                    zone
                )
                salatTimeMillis = epochMillisFor(
                    localDate,
                    timingPrefs.fridaySalatHour,
                    timingPrefs.fridaySalatMinute,
                    zone
                )
                isAdhanEdited = timingPrefs.fridayAdhanHour != PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_HOUR ||
                    timingPrefs.fridayAdhanMinute != PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_MINUTE
                isSalatEdited = timingPrefs.fridaySalatHour != PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_HOUR ||
                    timingPrefs.fridaySalatMinute != PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_MINUTE
            } else {
                val hasExactOverride = schedule.overrideHour != null && schedule.overrideMinute != null
                adhanTimeMillis = if (hasExactOverride) {
                    epochMillisFor(localDate, schedule.overrideHour!!, schedule.overrideMinute!!, zone)
                } else {
                    autoTime + schedule.manualTimeAdjustment * 60_000L
                }
                isAdhanEdited = hasExactOverride || schedule.manualTimeAdjustment != 0

                val salatOverride = timingPrefs.salatOverrides[prayer]
                if (salatOverride != null) {
                    salatTimeMillis = epochMillisFor(localDate, salatOverride.hour, salatOverride.minute, zone)
                    isSalatEdited = true
                } else {
                    salatTimeMillis = adhanTimeMillis + PrayerTimingPrefs.defaultSalatOffsetMinutes(prayer) * 60_000L
                    isSalatEdited = false
                }
            }

            ComputedPrayerWindow(
                date = dailyTimes.date,
                prayerName = prayer,
                prayerTimeMillis = adhanTimeMillis,
                autoPrayerTimeMillis = autoTime,
                salatTimeMillis = salatTimeMillis,
                isManuallyEdited = isAdhanEdited,
                isSalatManuallyEdited = isSalatEdited,
                isFridayJumuah = isFridayJumuah,
                enabled = true
            )
        }
    }

    private fun epochMillisFor(date: LocalDate, hour: Int, minute: Int, zone: ZoneId): Long {
        return ZonedDateTime.of(
            date,
            LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)),
            zone
        ).toInstant().toEpochMilli()
    }

    private fun buildCalculationParameters(
        method: CalculationMethodOption,
        asrMethod: AsrMethodOption
    ): CalculationParameters {
        val params = when (method) {
            CalculationMethodOption.KARACHI -> CalculationMethod.KARACHI.parameters
            CalculationMethodOption.MWL -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
            CalculationMethodOption.ISNA -> CalculationMethod.NORTH_AMERICA.parameters
            CalculationMethodOption.EGYPTIAN -> CalculationMethod.EGYPTIAN.parameters
            CalculationMethodOption.UMM_AL_QURA -> CalculationMethod.UMM_AL_QURA.parameters
            CalculationMethodOption.SINGAPORE -> CalculationMethod.SINGAPORE.parameters
            CalculationMethodOption.DUBAI -> CalculationMethod.DUBAI.parameters
            CalculationMethodOption.TURKEY -> CalculationParameters(18.0, 17.0)
            CalculationMethodOption.TEHRAN -> CalculationParameters(17.7, 14.0)
        }
        params.madhab = when (asrMethod) {
            AsrMethodOption.HANAFI -> Madhab.HANAFI
            AsrMethodOption.SHAFI -> Madhab.SHAFI
        }
        return params
    }

    companion object {
        val PRESET_CITIES: List<CityPreset> = listOf(
            CityPreset("Kushtia, Bangladesh", "কুষ্টিয়া, বাংলাদেশ", "Bangladesh", 23.9013, 89.1204, "Asia/Dhaka"),
            CityPreset("Dhaka, Bangladesh", "ঢাকা, বাংলাদেশ", "Bangladesh", 23.8103, 90.4125, "Asia/Dhaka"),
            CityPreset("Chattogram, Bangladesh", "চট্টগ্রাম, বাংলাদেশ", "Bangladesh", 22.3569, 91.7832, "Asia/Dhaka"),
            CityPreset("Rajshahi, Bangladesh", "রাজশাহী, বাংলাদেশ", "Bangladesh", 24.3745, 88.6042, "Asia/Dhaka"),
            CityPreset("Khulna, Bangladesh", "খুলনা, বাংলাদেশ", "Bangladesh", 22.8456, 89.5403, "Asia/Dhaka"),
            CityPreset("Sylhet, Bangladesh", "সিলেট, বাংলাদেশ", "Bangladesh", 24.8949, 91.8687, "Asia/Dhaka"),
            CityPreset("Barishal, Bangladesh", "বরিশাল, বাংলাদেশ", "Bangladesh", 22.7010, 90.3535, "Asia/Dhaka"),
            CityPreset("Rangpur, Bangladesh", "রংপুর, বাংলাদেশ", "Bangladesh", 25.7439, 89.2752, "Asia/Dhaka"),
            CityPreset("Mymensingh, Bangladesh", "ময়মনসিংহ, বাংলাদেশ", "Bangladesh", 24.7471, 90.4203, "Asia/Dhaka"),
            CityPreset("Cumilla, Bangladesh", "কুমিল্লা, বাংলাদেশ", "Bangladesh", 23.4607, 91.1809, "Asia/Dhaka"),
            CityPreset("Makkah, Saudi Arabia", "মক্কা, সৌদি আরব", "Saudi Arabia", 21.4225, 39.8262, "Asia/Riyadh"),
            CityPreset("Madinah, Saudi Arabia", "মদিনা, সৌদি আরব", "Saudi Arabia", 24.5247, 39.5692, "Asia/Riyadh"),
            CityPreset("Kuala Lumpur, Malaysia", "কুয়ালালামপুর, মালয়েশিয়া", "Malaysia", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
            CityPreset("Jakarta, Indonesia", "জাকার্তা, ইন্দোনেশিয়া", "Indonesia", -6.2088, 106.8456, "Asia/Jakarta"),
            CityPreset("Istanbul, Turkey", "ইস্তাম্বুল, তুরস্ক", "Turkey", 41.0082, 28.9784, "Europe/Istanbul"),
            CityPreset("Cairo, Egypt", "কায়রো, মিশর", "Egypt", 30.0444, 31.2357, "Africa/Cairo"),
            CityPreset("London, UK", "লন্ডন, যুক্তরাজ্য", "United Kingdom", 51.5072, -0.1276, "Europe/London"),
            CityPreset("New York, USA", "নিউ ইয়র্ক, যুক্তরাষ্ট্র", "United States", 40.7128, -74.0060, "America/New_York")
        )

        fun formatTime(epochMillis: Long, timezoneId: String): String {
            val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }
            val formatter = DateTimeFormatter.ofPattern("hh:mm a")
            return Instant.ofEpochMilli(epochMillis).atZone(zone).format(formatter)
        }

        fun formatHourMinute(hour: Int, minute: Int): String {
            val formatter = DateTimeFormatter.ofPattern("hh:mm a")
            return LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)).format(formatter)
        }
    }
}

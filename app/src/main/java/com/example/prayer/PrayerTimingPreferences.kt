package com.example.prayer

import android.content.Context
import com.example.data.db.PrayerName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TimeOfDay(val hour: Int, val minute: Int)

data class PrayerTimingPrefs(
    val fridayAdhanHour: Int = DEFAULT_FRIDAY_ADHAN_HOUR,
    val fridayAdhanMinute: Int = DEFAULT_FRIDAY_ADHAN_MINUTE,
    val fridaySalatHour: Int = DEFAULT_FRIDAY_SALAT_HOUR,
    val fridaySalatMinute: Int = DEFAULT_FRIDAY_SALAT_MINUTE,
    val salatOverrides: Map<PrayerName, TimeOfDay> = emptyMap()
) {
    companion object {
        const val DEFAULT_FRIDAY_ADHAN_HOUR = 12
        const val DEFAULT_FRIDAY_ADHAN_MINUTE = 30
        const val DEFAULT_FRIDAY_SALAT_HOUR = 13
        const val DEFAULT_FRIDAY_SALAT_MINUTE = 15

        fun defaultSalatOffsetMinutes(prayer: PrayerName): Int = when (prayer) {
            PrayerName.FAJR -> 20
            PrayerName.DHUHR -> 15
            PrayerName.ASR -> 15
            PrayerName.MAGHRIB -> 5
            PrayerName.ISHA -> 15
        }
    }
}

class PrayerTimingPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<PrayerTimingPrefs> = _state.asStateFlow()

    fun current(): PrayerTimingPrefs = _state.value

    fun setFridayJumuahAdhan(hour: Int, minute: Int) {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        prefs.edit()
            .putInt(KEY_FRIDAY_ADHAN_HOUR, h)
            .putInt(KEY_FRIDAY_ADHAN_MINUTE, m)
            .apply()
        _state.value = _state.value.copy(fridayAdhanHour = h, fridayAdhanMinute = m)
    }

    fun setFridayJumuahSalat(hour: Int, minute: Int) {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        prefs.edit()
            .putInt(KEY_FRIDAY_SALAT_HOUR, h)
            .putInt(KEY_FRIDAY_SALAT_MINUTE, m)
            .apply()
        _state.value = _state.value.copy(fridaySalatHour = h, fridaySalatMinute = m)
    }

    fun setFridayJumuahTimes(adhanHour: Int, adhanMinute: Int, salatHour: Int, salatMinute: Int) {
        val ah = adhanHour.coerceIn(0, 23)
        val am = adhanMinute.coerceIn(0, 59)
        val sh = salatHour.coerceIn(0, 23)
        val sm = salatMinute.coerceIn(0, 59)
        prefs.edit()
            .putInt(KEY_FRIDAY_ADHAN_HOUR, ah)
            .putInt(KEY_FRIDAY_ADHAN_MINUTE, am)
            .putInt(KEY_FRIDAY_SALAT_HOUR, sh)
            .putInt(KEY_FRIDAY_SALAT_MINUTE, sm)
            .apply()
        _state.value = _state.value.copy(
            fridayAdhanHour = ah,
            fridayAdhanMinute = am,
            fridaySalatHour = sh,
            fridaySalatMinute = sm
        )
    }

    fun resetFridayJumuahTimes() {
        prefs.edit()
            .remove(KEY_FRIDAY_ADHAN_HOUR)
            .remove(KEY_FRIDAY_ADHAN_MINUTE)
            .remove(KEY_FRIDAY_SALAT_HOUR)
            .remove(KEY_FRIDAY_SALAT_MINUTE)
            .apply()
        _state.value = _state.value.copy(
            fridayAdhanHour = PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_HOUR,
            fridayAdhanMinute = PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_MINUTE,
            fridaySalatHour = PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_HOUR,
            fridaySalatMinute = PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_MINUTE
        )
    }

    fun setSalatTime(prayer: PrayerName, hour: Int, minute: Int) {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        prefs.edit()
            .putInt(salatHourKey(prayer), h)
            .putInt(salatMinuteKey(prayer), m)
            .apply()
        val updated = _state.value.salatOverrides.toMutableMap()
        updated[prayer] = TimeOfDay(h, m)
        _state.value = _state.value.copy(salatOverrides = updated)
    }

    fun resetSalatTime(prayer: PrayerName) {
        prefs.edit()
            .remove(salatHourKey(prayer))
            .remove(salatMinuteKey(prayer))
            .apply()
        val updated = _state.value.salatOverrides.toMutableMap()
        updated.remove(prayer)
        _state.value = _state.value.copy(salatOverrides = updated)
    }

    fun hasMigratedDefaultBangla(): Boolean = prefs.getBoolean(KEY_MIGRATED_BN_V1, false)

    fun markMigratedDefaultBangla() {
        prefs.edit().putBoolean(KEY_MIGRATED_BN_V1, true).apply()
    }

    private fun load(): PrayerTimingPrefs {
        val fridayAdhanHour = prefs.getInt(KEY_FRIDAY_ADHAN_HOUR, PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_HOUR)
            .coerceIn(0, 23)
        val fridayAdhanMinute = prefs.getInt(KEY_FRIDAY_ADHAN_MINUTE, PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_MINUTE)
            .coerceIn(0, 59)
        val fridaySalatHour = prefs.getInt(KEY_FRIDAY_SALAT_HOUR, PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_HOUR)
            .coerceIn(0, 23)
        val fridaySalatMinute = prefs.getInt(KEY_FRIDAY_SALAT_MINUTE, PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_MINUTE)
            .coerceIn(0, 59)
        val overrides = buildMap {
            PrayerName.entries.forEach { prayer ->
                val hKey = salatHourKey(prayer)
                val mKey = salatMinuteKey(prayer)
                if (prefs.contains(hKey) && prefs.contains(mKey)) {
                    put(
                        prayer,
                        TimeOfDay(
                            hour = prefs.getInt(hKey, 0).coerceIn(0, 23),
                            minute = prefs.getInt(mKey, 0).coerceIn(0, 59)
                        )
                    )
                }
            }
        }
        return PrayerTimingPrefs(
            fridayAdhanHour = fridayAdhanHour,
            fridayAdhanMinute = fridayAdhanMinute,
            fridaySalatHour = fridaySalatHour,
            fridaySalatMinute = fridaySalatMinute,
            salatOverrides = overrides
        )
    }

    companion object {
        private const val PREFS_NAME = "dawat_e_salah_timing_prefs"
        private const val KEY_FRIDAY_ADHAN_HOUR = "friday_adhan_hour"
        private const val KEY_FRIDAY_ADHAN_MINUTE = "friday_adhan_minute"
        private const val KEY_FRIDAY_SALAT_HOUR = "friday_salat_hour"
        private const val KEY_FRIDAY_SALAT_MINUTE = "friday_salat_minute"
        private const val KEY_MIGRATED_BN_V1 = "migrated_default_bn_v1"

        private fun salatHourKey(prayer: PrayerName) = "salat_hour_${prayer.name}"
        private fun salatMinuteKey(prayer: PrayerName) = "salat_minute_${prayer.name}"
    }
}

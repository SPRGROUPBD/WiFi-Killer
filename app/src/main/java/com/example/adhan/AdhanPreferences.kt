package com.example.adhan

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight local preference storage for Adhan playback across all 5 daily prayers.
 * Uses SharedPreferences to avoid changing the Room database schema.
 */
class AdhanPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _isAdhanEnabled = MutableStateFlow(prefs.getBoolean(KEY_ADHAN_ENABLED, true))
    val isAdhanEnabled: StateFlow<Boolean> = _isAdhanEnabled.asStateFlow()

    fun isEnabledNow(): Boolean = prefs.getBoolean(KEY_ADHAN_ENABLED, true)

    fun setAdhanEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADHAN_ENABLED, enabled).apply()
        _isAdhanEnabled.value = enabled
    }

    companion object {
        private const val PREFS_NAME = "wifi_killer_adhan_prefs"
        private const val KEY_ADHAN_ENABLED = "adhan_enabled"
    }
}

package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.AppLanguage
import com.example.data.db.ThemePreference
import com.example.i18n.UiText
import com.example.prayer.PrayerTimeEngine
import com.example.ui.MainUiState
import com.example.ui.components.LocalDrawableImage
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WiFiKillerTopBar
import com.example.ui.theme.JetBrainsMono

/**
 * Screen 11: Event History
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventHistoryScreen(
    state: MainUiState,
    onClearLogs: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    var filter by remember { mutableStateOf("ALL") }

    val filteredLogs = remember(state.logs, filter) {
        when (filter) {
            "SUCCESS" -> state.logs.filter { it.executionStatus == "SUCCESS" }
            "FAILED" -> state.logs.filter { it.executionStatus == "FAILED" }
            "SKIPPED" -> state.logs.filter { it.executionStatus == "SKIPPED" }
            else -> state.logs
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.historyTitle, style = MaterialTheme.typography.headlineSmall)
                if (state.logs.isNotEmpty()) {
                    IconButton(
                        onClick = onClearLogs,
                        modifier = Modifier.testTag("history_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Clear history"
                        )
                    }
                }
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL", "SUCCESS", "FAILED", "SKIPPED").forEach { key ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(key) }
                    )
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item {
                SectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (isBn) "এখনো কোনো ইভেন্ট রেকর্ড হয়নি।" else "No prayer focus events recorded yet.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredLogs, key = { it.id }) { log ->
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${log.prayerName} • ${log.action}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                label = log.executionStatus,
                                containerColor = when (log.executionStatus) {
                                    "SUCCESS" -> MaterialTheme.colorScheme.primaryContainer
                                    "FAILED" -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = when (log.executionStatus) {
                                    "SUCCESS" -> MaterialTheme.colorScheme.onPrimaryContainer
                                    "FAILED" -> MaterialTheme.colorScheme.onErrorContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = "${PrayerTimeEngine.formatTime(log.timestamp, state.settings.timezoneId)} • ${log.routerStatus}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!log.errorMessage.isNullOrBlank()) {
                            Text(
                                text = log.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Screen 12: App Settings
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppSettingsScreen(
    state: MainUiState,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetTheme: (ThemePreference) -> Unit,
    onSetNotifications: (Boolean) -> Unit,
    onSetAlertMinutes: (Int) -> Unit,
    onToggleAdhan: (Boolean) -> Unit,
    onTestFajrAdhan: () -> Unit,
    onTestAdhan: () -> Unit,
    onStopAdhan: () -> Unit,
    onOpenAutomationSettings: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(strings.appSettingsTitle, style = MaterialTheme.typography.headlineSmall)
        }

        // Language & Theme
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = lang == AppLanguage.ENGLISH,
                            onClick = { onSetLanguage(AppLanguage.ENGLISH) },
                            label = { Text("English") },
                            modifier = Modifier.testTag("settings_lang_en")
                        )
                        FilterChip(
                            selected = lang == AppLanguage.BENGALI,
                            onClick = { onSetLanguage(AppLanguage.BENGALI) },
                            label = { Text("বাংলা (Bengali)") },
                            modifier = Modifier.testTag("settings_lang_bn")
                        )
                    }

                    HorizontalDivider()

                    Text(strings.themeLabel, style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { theme ->
                            FilterChip(
                                selected = state.settings.themeMode == theme,
                                onClick = { onSetTheme(theme) },
                                label = { Text(theme.name) },
                                modifier = Modifier.testTag("settings_theme_${theme.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // Notifications
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.notificationsLabel, style = MaterialTheme.typography.titleMedium)
                        }
                        Switch(
                            checked = state.settings.notificationsEnabled,
                            onCheckedChange = onSetNotifications,
                            modifier = Modifier.testTag("settings_notifications_switch")
                        )
                    }
                    Text(
                        text = if (isBn) "নামাজের কত মিনিট আগে সতর্কতা:" else "Upcoming Prayer Reminder Lead Time:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 5, 10, 15).forEach { mins ->
                            FilterChip(
                                selected = state.settings.upcomingAlertMinutes == mins,
                                onClick = { onSetAlertMinutes(mins) },
                                label = { Text(if (mins == 0) "Off" else "$mins m") }
                            )
                        }
                    }
                }
            }
        }

        // Adhan Audio Playback (All 5 Prayers)
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isBn) "৫ ওয়াক্তে আযান" else "Adhan Audio (All 5 Prayers)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isBn) {
                                        "ফজরে fajr.mp3 এবং যোহর, আসর, মাগরিব ও ইশায় Dhuhr, Asr, Maghrib, and Isha.mp3 বাজবে"
                                    } else {
                                        "Plays fajr.mp3 only for Fajr, and Dhuhr, Asr, Maghrib, and Isha.mp3 for the other 4 prayers"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.isAdhanEnabled,
                            onCheckedChange = onToggleAdhan,
                            modifier = Modifier.testTag("settings_adhan_switch")
                        )
                    }
                    if (state.isAdhanPlaying) {
                        OutlinedButton(
                            onClick = onStopAdhan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_test_adhan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.StopCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBn) "আযান বন্ধ করুন" else "Stop Adhan")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onTestFajrAdhan,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_test_fajr_adhan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isBn) "ফজর টেস্ট" else "Test Fajr")
                            }
                            OutlinedButton(
                                onClick = onTestAdhan,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_test_adhan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isBn) "যোহর–ইশা টেস্ট" else "Test Dhuhr–Isha")
                            }
                        }
                    }
                }
            }
        }

        // Security & Quick Links
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isBn) "অন-ডিভাইস প্রাইভেসি" else "On-Device Privacy",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (isBn) {
                                    "কোনো বাইরের সার্ভার বা পাসওয়ার্ড সংরক্ষণ নেই"
                                } else {
                                    "Runs locally on your phone with zero external servers"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(onClick = onOpenAutomationSettings, modifier = Modifier.fillMaxWidth()) {
                        Text(strings.automationSettingsTitle)
                    }
                    OutlinedButton(
                        onClick = onOpenAbout,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_about_button")
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.aboutTitle)
                    }
                }
            }
        }
    }
}

/**
 * Screen 13: About Application
 */
@Composable
fun AboutScreen(
    state: MainUiState,
    onBack: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)

    Scaffold(
        topBar = {
            WiFiKillerTopBar(title = strings.aboutTitle, onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LocalDrawableImage(
                            drawableRes = R.drawable.icon_wifi_killer_fg,
                            contentDescription = strings.appName,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                        Text(strings.appName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = strings.tagline,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Version 1.0 • Automatic Namaz Phone WiFi Scheduler",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Privacy & On-Device Focus", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "• Complete 5 daily Salah schedules powered offline by Batoulapps Adhan.\n" +
                                "• Plays bundled fajr.mp3 automatically at Fajr only, and Dhuhr, Asr, Maghrib, and Isha.mp3 at the other 4 prayers.\n" +
                                "• Streams all 30 Para (Juz 1–30) and 114 Surahs of the Holy Quran recited by Yasser Al-Dosari, Mishary Alafasy & As-Sudais.\n" +
                                "• Built-in Namaz Rakat guide covering Fard, Wajib, Sunnah, Nafl, Jumu'ah, Tarawih, Eid & Janazah.\n" +
                                "• Zero accounts, VPNs, or tracking.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

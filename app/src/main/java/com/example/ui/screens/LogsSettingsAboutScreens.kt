package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.ThemePreference
import com.example.i18n.AppStrings
import com.example.i18n.UiText
import com.example.ui.MainUiState
import com.example.ui.components.LocalDrawableImage
import com.example.ui.components.SectionCard
import com.example.ui.components.WiFiKillerTopBar

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    state: MainUiState,
    onOpenPrayerTimeForm: () -> Unit,
    onChangeCalculationMethod: (CalculationMethodOption) -> Unit,
    onChangeAsrMethod: (AsrMethodOption) -> Unit,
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
    var calcExpanded by remember { mutableStateOf(false) }
    var asrExpanded by remember { mutableStateOf(false) }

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

        // 1. Prayer Time Settings Form Entry (Fajr, Dhuhr, Asr, Maghrib, Isha, Jumu'ah)
        item {
            SectionCard(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenPrayerTimeForm)
                    .testTag("settings_prayer_time_form_button"),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = strings.prayerTimesTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isBn) {
                                    "ফজর, যোহর, আসর, মাগরিব, ইশা ও জুমুআর সময় সেট করুন"
                                } else {
                                    "Set Fajr, Dhuhr, Asr, Maghrib, Isha & Jumu'ah times"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 2. Calculation Method & Asr Method (হিসাব পদ্ধতি)
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Calculate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isBn) "হিসাব পদ্ধতি" else "Calculation Method",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    ExposedDropdownMenuBox(
                        expanded = calcExpanded,
                        onExpandedChange = { calcExpanded = !calcExpanded }
                    ) {
                        OutlinedTextField(
                            value = AppStrings.calcMethodLabel(state.settings.calculationMethod),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(if (isBn) "গণনা পদ্ধতি" else "Calculation Method") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = calcExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("settings_calc_method_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = calcExpanded,
                            onDismissRequest = { calcExpanded = false }
                        ) {
                            CalculationMethodOption.entries.forEach { method ->
                                DropdownMenuItem(
                                    text = { Text(AppStrings.calcMethodLabel(method)) },
                                    onClick = {
                                        onChangeCalculationMethod(method)
                                        calcExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = asrExpanded,
                        onExpandedChange = { asrExpanded = !asrExpanded }
                    ) {
                        OutlinedTextField(
                            value = AppStrings.asrMethodLabel(state.settings.asrMethod, lang),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(if (isBn) "আসর পদ্ধতি" else "Asr Juristic Method") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = asrExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("settings_asr_method_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = asrExpanded,
                            onDismissRequest = { asrExpanded = false }
                        ) {
                            AsrMethodOption.entries.forEach { asr ->
                                DropdownMenuItem(
                                    text = { Text(AppStrings.asrMethodLabel(asr, lang)) },
                                    onClick = {
                                        onChangeAsrMethod(asr)
                                        asrExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. 5-Prayer Adhan Audio Playback (৫ ওয়াক্তে আযান অডিও)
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
                                    text = if (isBn) "৫ ওয়াক্তে আযান অডিও" else "Adhan Audio (All 5 Prayers)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isBn) {
                                        "ফজরে আলাদা আযান এবং যোহর, জুমুআ (১২:৩০ PM), আসর, মাগরিব ও ইশায় নিয়মিত আযান বাজবে।"
                                    } else {
                                        "Dedicated Fajr Adhan and regular Adhan for Dhuhr, Jumu'ah (12:30 PM), Asr, Maghrib & Isha."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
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
                            Icon(Icons.Default.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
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
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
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
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isBn) "যোহর–ইশা টেস্ট" else "Test Dhuhr–Isha")
                            }
                        }
                    }
                }
            }
        }

        // 4. Language & Theme
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = lang == AppLanguage.BENGALI,
                            onClick = { onSetLanguage(AppLanguage.BENGALI) },
                            label = { Text("বাংলা") },
                            modifier = Modifier.testTag("settings_lang_bn")
                        )
                        FilterChip(
                            selected = lang == AppLanguage.ENGLISH,
                            onClick = { onSetLanguage(AppLanguage.ENGLISH) },
                            label = { Text("English") },
                            modifier = Modifier.testTag("settings_lang_en")
                        )
                    }

                    HorizontalDivider()

                    Text(strings.themeLabel, style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { theme ->
                            val label = if (isBn) {
                                when (theme) {
                                    ThemePreference.SYSTEM -> "সিস্টেম"
                                    ThemePreference.LIGHT -> "হালকা"
                                    ThemePreference.DARK -> "ডার্ক"
                                }
                            } else {
                                theme.name
                            }
                            FilterChip(
                                selected = state.settings.themeMode == theme,
                                onClick = { onSetTheme(theme) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("settings_theme_${theme.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // 5. Notifications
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
                                label = {
                                    Text(
                                        when {
                                            mins == 0 && isBn -> "বন্ধ"
                                            mins == 0 -> "Off"
                                            isBn -> "$mins মি."
                                            else -> "$mins m"
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // 6. Privacy & About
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
                                    "কোনো বাইরের সার্ভার বা অ্যাকাউন্ট ছাড়াই চলে"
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

@Composable
fun AboutScreen(
    state: MainUiState,
    onBack: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI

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
                            text = if (isBn) "সংস্করণ ১.০ • নামাজের সময়সূচি, কিবলা, আযান ও কুরআন" else "Version 1.0 • Prayer Times, Qibla, Adhan & Quran",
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
                            Text(
                                text = if (isBn) "বৈশিষ্ট্যসমূহ" else "Features & Privacy",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = if (isBn) {
                                "• ৫ ওয়াক্ত নামাজের সময়সূচি ও শুক্রবার জুমুআ (১২:৩০ PM) অটো আযান।\n" +
                                    "• সেটিংস থেকে ফজর, যোহর, আসর, মাগরিব, ইশা ও জুমুআর আযান ও সালাতের সময় সেট করার সুবিধা।\n" +
                                    "• ডিভাইস সেন্সর ব্যবহার করে সঠিক কিবলা দিক নির্দেশক কম্পাস।\n" +
                                    "• ফজরে আলাদা আযান এবং বাকি ৪ ওয়াক্ত ও জুমুআয় নিয়মিত আযান।\n" +
                                    "• ইয়াসির আল-দাওসারীর কণ্ঠে ৩০ পারা ও ১১৪ সূরা কুরআন অডিও প্লেয়ার।\n" +
                                    "• ফরজ, ওয়াজিব, সুন্নাত, নফল, জুমুআ, তারাবিহ, ঈদ ও জানাজার রাকাত গাইড।"
                            } else {
                                "• Complete 5 daily Salah schedules with Friday Jumu'ah auto Adhan at 12:30 PM.\n" +
                                    "• Configure Fajr, Dhuhr, Asr, Maghrib, Isha & Jumu'ah Adhan and Salat times from Settings.\n" +
                                    "• Sensor-backed Qibla compass with True North correction and alignment feedback.\n" +
                                    "• Dedicated Fajr Adhan and regular Adhan for Dhuhr, Jumu'ah, Asr, Maghrib & Isha.\n" +
                                    "• Complete 30 Para and 114 Surah Quran audio player (Yasser Al-Dosari default).\n" +
                                    "• Built-in Namaz Rakat guide covering Fard, Wajib, Sunnah, Nafl, Jumu'ah, Tarawih, Eid & Janazah."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

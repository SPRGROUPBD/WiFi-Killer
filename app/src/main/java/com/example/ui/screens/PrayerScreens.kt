package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.AppLanguage
import com.example.data.db.PrayerName
import com.example.i18n.AppStrings
import com.example.i18n.UiText
import com.example.prayer.CityPreset
import com.example.prayer.PrayerTimeEngine
import com.example.prayer.PrayerTimingPrefs
import com.example.ui.MainUiState
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WiFiKillerTopBar
import com.example.ui.theme.JetBrainsMono
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private enum class TimeEditTarget {
    ADHAN,
    SALAT,
    FRIDAY_ADHAN,
    FRIDAY_SALAT
}

private data class ActiveTimeDialog(
    val title: String,
    val subtitle: String,
    val initialHour: Int,
    val initialMinute: Int,
    val canReset: Boolean,
    val target: TimeEditTarget,
    val prayerName: PrayerName? = null
)

/**
 * Prayer Time Settings Form — opened from Settings tab.
 * Lets users configure Fajr, Dhuhr, Asr, Maghrib, Isha, and Friday Jumu'ah times
 * (both Adhan and Salat), plus location and 7-day preview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerTimesScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSelectCity: (CityPreset) -> Unit,
    onFetchGps: () -> Unit,
    onRefreshTimes: () -> Unit,
    onOpenSchedulePreview: () -> Unit,
    onOpenPrayerConfig: (PrayerName) -> Unit,
    onEditAdhanTime: (PrayerName, Int, Int) -> Unit,
    onResetAdhanTime: (PrayerName) -> Unit,
    onEditSalatTime: (PrayerName, Int, Int) -> Unit,
    onResetSalatTime: (PrayerName) -> Unit,
    onEditFridayAdhan: (Int, Int) -> Unit,
    onEditFridaySalat: (Int, Int) -> Unit,
    onResetFridayTimes: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val zone = remember(state.settings.timezoneId) {
        runCatching { ZoneId.of(state.settings.timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }
    }

    var showCityPicker by remember { mutableStateOf(false) }
    var citySearch by remember { mutableStateOf("") }
    var activeDialog by remember { mutableStateOf<ActiveTimeDialog?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onFetchGps()
    }

    val fridayPrefs = state.timingPrefs
    val fridayCustomized =
        fridayPrefs.fridayAdhanHour != PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_HOUR ||
            fridayPrefs.fridayAdhanMinute != PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_MINUTE ||
            fridayPrefs.fridaySalatHour != PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_HOUR ||
            fridayPrefs.fridaySalatMinute != PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_MINUTE

    Scaffold(
        topBar = {
            WiFiKillerTopBar(
                title = strings.prayerTimesTitle,
                onBack = onBack,
                actions = {
                    TextButton(
                        onClick = onOpenSchedulePreview,
                        modifier = Modifier.testTag("prayers_preview_button")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isBn) "৭ দিন" else "7-Day")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.isLocationBusy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            // Location Card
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
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = state.settings.locationName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${String.format("%.4f", state.settings.latitude)}, ${String.format("%.4f", state.settings.longitude)} • ${state.settings.timezoneId}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = onRefreshTimes) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isBn) "রিফ্রেশ" else "Refresh")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                },
                                enabled = !state.isLocationBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("prayers_gps_button")
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.useGpsLocation)
                            }
                            OutlinedButton(
                                onClick = { showCityPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("prayers_city_picker_button")
                            ) {
                                Text(strings.selectCity)
                            }
                        }
                    }
                }
            }

            // Form Header
            item {
                Text(
                    text = if (isBn) {
                        "ফজর, যোহর, আসর, মাগরিব, ইশা ও জুমুআর সময়"
                    } else {
                        "Fajr, Dhuhr, Asr, Maghrib, Isha & Jumu'ah"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            // All 5 daily prayers (always on, independent Adhan + Salat time editors)
            items(state.todayWindows, key = { it.prayerName.name }) { w ->
                val prayerLabel = if (w.prayerName == PrayerName.DHUHR) {
                    AppStrings.prayerName(PrayerName.DHUHR, lang, isFridayJumuah = false)
                } else {
                    AppStrings.prayerName(w.prayerName, lang)
                }
                val adhanZdt = Instant.ofEpochMilli(w.prayerTimeMillis).atZone(zone)
                val salatZdt = Instant.ofEpochMilli(w.salatTimeMillis).atZone(zone)

                SectionCard(
                    modifier = Modifier.clickable { onOpenPrayerConfig(w.prayerName) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = prayerLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                label = strings.alwaysOnLabel,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                icon = Icons.Default.CheckCircle
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    activeDialog = if (w.isFridayJumuah) {
                                        ActiveTimeDialog(
                                            title = if (isBn) "জুমুআ আযানের সময়" else "Jumu'ah Adhan Time",
                                            subtitle = if (isBn) "ডিফল্ট: ১২:৩০ PM" else "Default: 12:30 PM",
                                            initialHour = fridayPrefs.fridayAdhanHour,
                                            initialMinute = fridayPrefs.fridayAdhanMinute,
                                            canReset = fridayCustomized,
                                            target = TimeEditTarget.FRIDAY_ADHAN
                                        )
                                    } else {
                                        ActiveTimeDialog(
                                            title = if (isBn) "$prayerLabel আযানের সময়" else "$prayerLabel Adhan Time",
                                            subtitle = "${if (isBn) "অটো হিসাব:" else "Calculated:"} ${PrayerTimeEngine.formatTime(w.autoPrayerTimeMillis, state.settings.timezoneId)}",
                                            initialHour = adhanZdt.hour,
                                            initialMinute = adhanZdt.minute,
                                            canReset = w.isManuallyEdited,
                                            target = TimeEditTarget.ADHAN,
                                            prayerName = w.prayerName
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("edit_adhan_time_${w.prayerName.name.lowercase()}")
                            ) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${strings.adhanLabel}: ${PrayerTimeEngine.formatTime(w.prayerTimeMillis, state.settings.timezoneId)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    activeDialog = if (w.isFridayJumuah) {
                                        ActiveTimeDialog(
                                            title = if (isBn) "জুমুআ সালাতের সময়" else "Jumu'ah Salat Time",
                                            subtitle = if (isBn) "ডিফল্ট: ০১:১৫ PM" else "Default: 01:15 PM",
                                            initialHour = fridayPrefs.fridaySalatHour,
                                            initialMinute = fridayPrefs.fridaySalatMinute,
                                            canReset = fridayCustomized,
                                            target = TimeEditTarget.FRIDAY_SALAT
                                        )
                                    } else {
                                        ActiveTimeDialog(
                                            title = if (isBn) "$prayerLabel সালাতের সময়" else "$prayerLabel Salat Time",
                                            subtitle = if (isBn) "জামাত বা নামাজের সময় সেট করুন" else "Set congregation/Salat time",
                                            initialHour = salatZdt.hour,
                                            initialMinute = salatZdt.minute,
                                            canReset = w.isSalatManuallyEdited,
                                            target = TimeEditTarget.SALAT,
                                            prayerName = w.prayerName
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("edit_salat_time_${w.prayerName.name.lowercase()}")
                            ) {
                                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${strings.salatLabel}: ${PrayerTimeEngine.formatTime(w.salatTimeMillis, state.settings.timezoneId)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 6th form item: Friday Jumu'ah Adhan & Salat (default 12:30 PM / 01:15 PM)
            item {
                FridayJumuahCard(
                    timingPrefs = fridayPrefs,
                    lang = lang,
                    canReset = fridayCustomized,
                    onEditAdhan = {
                        activeDialog = ActiveTimeDialog(
                            title = if (isBn) "জুমুআ আযানের সময়" else "Friday Jumu'ah Adhan Time",
                            subtitle = if (isBn) "ডিফল্ট: ১২:৩০ PM (শুক্রবার)" else "Default: 12:30 PM (Fridays)",
                            initialHour = fridayPrefs.fridayAdhanHour,
                            initialMinute = fridayPrefs.fridayAdhanMinute,
                            canReset = fridayCustomized,
                            target = TimeEditTarget.FRIDAY_ADHAN
                        )
                    },
                    onEditSalat = {
                        activeDialog = ActiveTimeDialog(
                            title = if (isBn) "জুমুআ সালাতের সময়" else "Friday Jumu'ah Salat Time",
                            subtitle = if (isBn) "ডিফল্ট: ০১:১৫ PM (শুক্রবার)" else "Default: 01:15 PM (Fridays)",
                            initialHour = fridayPrefs.fridaySalatHour,
                            initialMinute = fridayPrefs.fridaySalatMinute,
                            canReset = fridayCustomized,
                            target = TimeEditTarget.FRIDAY_SALAT
                        )
                    },
                    onReset = onResetFridayTimes
                )
            }
        }
    }

    if (showCityPicker) {
        val filtered = remember(citySearch) {
            PrayerTimeEngine.PRESET_CITIES.filter {
                citySearch.isBlank() ||
                    it.name.contains(citySearch, ignoreCase = true) ||
                    it.bnName.contains(citySearch, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showCityPicker = false },
            title = { Text(strings.selectCity) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = citySearch,
                        onValueChange = { citySearch = it },
                        label = { Text(if (isBn) "শহর খুঁজুন" else "Search city") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(filtered) { city ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectCity(city)
                                        showCityPicker = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isBn) city.bnName else city.name,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCityPicker = false }) {
                    Text(if (isBn) "বন্ধ" else "Close")
                }
            }
        )
    }

    activeDialog?.let { dlg ->
        GenericTimeEditDialog(
            dialog = dlg,
            language = lang,
            onDismiss = { activeDialog = null },
            onSave = { h, m ->
                when (dlg.target) {
                    TimeEditTarget.ADHAN -> dlg.prayerName?.let { onEditAdhanTime(it, h, m) }
                    TimeEditTarget.SALAT -> dlg.prayerName?.let { onEditSalatTime(it, h, m) }
                    TimeEditTarget.FRIDAY_ADHAN -> onEditFridayAdhan(h, m)
                    TimeEditTarget.FRIDAY_SALAT -> onEditFridaySalat(h, m)
                }
                activeDialog = null
            },
            onReset = {
                when (dlg.target) {
                    TimeEditTarget.ADHAN -> dlg.prayerName?.let { onResetAdhanTime(it) }
                    TimeEditTarget.SALAT -> dlg.prayerName?.let { onResetSalatTime(it) }
                    TimeEditTarget.FRIDAY_ADHAN, TimeEditTarget.FRIDAY_SALAT -> onResetFridayTimes()
                }
                activeDialog = null
            }
        )
    }
}

@Composable
private fun FridayJumuahCard(
    timingPrefs: PrayerTimingPrefs,
    lang: AppLanguage,
    canReset: Boolean,
    onEditAdhan: () -> Unit,
    onEditSalat: () -> Unit,
    onReset: () -> Unit
) {
    val isBn = lang == AppLanguage.BENGALI
    val strings = UiText.of(lang)
    val adhanStr = PrayerTimeEngine.formatHourMinute(timingPrefs.fridayAdhanHour, timingPrefs.fridayAdhanMinute)
    val salatStr = PrayerTimeEngine.formatHourMinute(timingPrefs.fridaySalatHour, timingPrefs.fridaySalatMinute)

    SectionCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)) {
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
                    Icon(
                        imageVector = Icons.Default.Mosque,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isBn) "জুমুআ (শুক্রবার)" else "Jumu'ah (Friday)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isBn) {
                                "প্রতি শুক্রবার দুপুর ১২:৩০ মিনিটে অটো আযান বাজবে"
                            } else {
                                "Plays Adhan automatically every Friday at 12:30 PM by default"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (canReset) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("friday_reset_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text(if (isBn) "ডিফল্ট" else "Reset")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEditAdhan,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("friday_edit_adhan_button")
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${strings.adhanLabel}: $adhanStr",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onEditSalat,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("friday_edit_salat_button")
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${strings.salatLabel}: $salatStr",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerScheduleSettingsScreen(
    state: MainUiState,
    initialPrayerOrder: Int,
    onBack: () -> Unit,
    onEditAdhanTime: (PrayerName, Int, Int) -> Unit,
    onResetAdhanTime: (PrayerName) -> Unit,
    onEditSalatTime: (PrayerName, Int, Int) -> Unit,
    onResetSalatTime: (PrayerName) -> Unit,
    onEditFridayAdhan: (Int, Int) -> Unit,
    onEditFridaySalat: (Int, Int) -> Unit,
    onResetFridayTimes: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val zone = remember(state.settings.timezoneId) {
        runCatching { ZoneId.of(state.settings.timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }
    }

    var selectedPrayer by remember {
        mutableStateOf(PrayerName.entries.firstOrNull { it.order == initialPrayerOrder } ?: PrayerName.FAJR)
    }
    var activeDialog by remember { mutableStateOf<ActiveTimeDialog?>(null) }

    val selectedWindow = state.todayWindows.firstOrNull { it.prayerName == selectedPrayer }
    val fridayPrefs = state.timingPrefs
    val fridayCustomized =
        fridayPrefs.fridayAdhanHour != PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_HOUR ||
            fridayPrefs.fridayAdhanMinute != PrayerTimingPrefs.DEFAULT_FRIDAY_ADHAN_MINUTE ||
            fridayPrefs.fridaySalatHour != PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_HOUR ||
            fridayPrefs.fridaySalatMinute != PrayerTimingPrefs.DEFAULT_FRIDAY_SALAT_MINUTE

    Scaffold(
        topBar = {
            WiFiKillerTopBar(title = strings.scheduleSettingsTitle, onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrayerName.entries.forEach { prayer ->
                        FilterChip(
                            selected = selectedPrayer == prayer,
                            onClick = { selectedPrayer = prayer },
                            label = { Text(AppStrings.prayerName(prayer, lang)) },
                            modifier = Modifier.testTag("schedule_tab_${prayer.name.lowercase()}")
                        )
                    }
                }
            }

            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppStrings.prayerName(selectedPrayer, lang),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isBn) {
                                    "দৈনিক নামাজের সময়সূচি সর্বদা চালু থাকবে"
                                } else {
                                    "Daily prayer schedule stays permanently active"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = strings.alwaysOnLabel,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            icon = Icons.Default.CheckCircle
                        )
                    }
                }
            }

            if (selectedWindow != null) {
                val adhanZdt = Instant.ofEpochMilli(selectedWindow.prayerTimeMillis).atZone(zone)
                val salatZdt = Instant.ofEpochMilli(selectedWindow.salatTimeMillis).atZone(zone)
                val prayerLabel = AppStrings.prayerName(selectedPrayer, lang, selectedWindow.isFridayJumuah)

                item {
                    SectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isBn) "আযানের সময়" else "Adhan Time",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (isBn) {
                                            "এই সময়ে স্বয়ংক্রিয়ভাবে আযান বাজবে"
                                        } else {
                                            "Adhan audio plays automatically at this time"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = PrayerTimeEngine.formatTime(selectedWindow.prayerTimeMillis, state.settings.timezoneId),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        activeDialog = if (selectedWindow.isFridayJumuah) {
                                            ActiveTimeDialog(
                                                title = if (isBn) "জুমুআ আযানের সময়" else "Jumu'ah Adhan Time",
                                                subtitle = if (isBn) "ডিফল্ট: ১২:৩০ PM" else "Default: 12:30 PM",
                                                initialHour = fridayPrefs.fridayAdhanHour,
                                                initialMinute = fridayPrefs.fridayAdhanMinute,
                                                canReset = fridayCustomized,
                                                target = TimeEditTarget.FRIDAY_ADHAN
                                            )
                                        } else {
                                            ActiveTimeDialog(
                                                title = if (isBn) "$prayerLabel আযানের সময়" else "$prayerLabel Adhan Time",
                                                subtitle = "${if (isBn) "অটো হিসাব:" else "Calculated:"} ${PrayerTimeEngine.formatTime(selectedWindow.autoPrayerTimeMillis, state.settings.timezoneId)}",
                                                initialHour = adhanZdt.hour,
                                                initialMinute = adhanZdt.minute,
                                                canReset = selectedWindow.isManuallyEdited,
                                                target = TimeEditTarget.ADHAN,
                                                prayerName = selectedPrayer
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("schedule_edit_adhan_button")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isBn) "আযান সময় সেট" else "Set Adhan Time")
                                }
                                if (selectedWindow.isManuallyEdited) {
                                    OutlinedButton(
                                        onClick = {
                                            if (selectedWindow.isFridayJumuah) onResetFridayTimes()
                                            else onResetAdhanTime(selectedPrayer)
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("schedule_reset_adhan_button")
                                    ) {
                                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isBn) "অটো" else "Auto")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isBn) "সালাতের সময় (জামাত)" else "Salat Time (Jamaat)",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (isBn) {
                                            "আপনার মসজিদ অনুযায়ী সালাতের সময় সেট করুন"
                                        } else {
                                            "Set your congregation / Salat start time"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = PrayerTimeEngine.formatTime(selectedWindow.salatTimeMillis, state.settings.timezoneId),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        activeDialog = if (selectedWindow.isFridayJumuah) {
                                            ActiveTimeDialog(
                                                title = if (isBn) "জুমুআ সালাতের সময়" else "Jumu'ah Salat Time",
                                                subtitle = if (isBn) "ডিফল্ট: ০১:১৫ PM" else "Default: 01:15 PM",
                                                initialHour = fridayPrefs.fridaySalatHour,
                                                initialMinute = fridayPrefs.fridaySalatMinute,
                                                canReset = fridayCustomized,
                                                target = TimeEditTarget.FRIDAY_SALAT
                                            )
                                        } else {
                                            ActiveTimeDialog(
                                                title = if (isBn) "$prayerLabel সালাতের সময়" else "$prayerLabel Salat Time",
                                                subtitle = if (isBn) "আযানের পর সালাতের সময় নির্ধারণ করুন" else "Set Salat start time after Adhan",
                                                initialHour = salatZdt.hour,
                                                initialMinute = salatZdt.minute,
                                                canReset = selectedWindow.isSalatManuallyEdited,
                                                target = TimeEditTarget.SALAT,
                                                prayerName = selectedPrayer
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("schedule_edit_salat_button")
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isBn) "সালাত সময় সেট" else "Set Salat Time")
                                }
                                if (selectedWindow.isSalatManuallyEdited) {
                                    OutlinedButton(
                                        onClick = {
                                            if (selectedWindow.isFridayJumuah) onResetFridayTimes()
                                            else onResetSalatTime(selectedPrayer)
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("schedule_reset_salat_button")
                                    ) {
                                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isBn) "অটো" else "Auto")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (selectedPrayer == PrayerName.DHUHR) {
                item {
                    FridayJumuahCard(
                        timingPrefs = fridayPrefs,
                        lang = lang,
                        canReset = fridayCustomized,
                        onEditAdhan = {
                            activeDialog = ActiveTimeDialog(
                                title = if (isBn) "জুমুআ আযানের সময়" else "Friday Jumu'ah Adhan Time",
                                subtitle = if (isBn) "ডিফল্ট: ১২:৩০ PM (শুক্রবার)" else "Default: 12:30 PM (Fridays)",
                                initialHour = fridayPrefs.fridayAdhanHour,
                                initialMinute = fridayPrefs.fridayAdhanMinute,
                                canReset = fridayCustomized,
                                target = TimeEditTarget.FRIDAY_ADHAN
                            )
                        },
                        onEditSalat = {
                            activeDialog = ActiveTimeDialog(
                                title = if (isBn) "জুমুআ সালাতের সময়" else "Friday Jumu'ah Salat Time",
                                subtitle = if (isBn) "ডিফল্ট: ০১:১৫ PM (শুক্রবার)" else "Default: 01:15 PM (Fridays)",
                                initialHour = fridayPrefs.fridaySalatHour,
                                initialMinute = fridayPrefs.fridaySalatMinute,
                                canReset = fridayCustomized,
                                target = TimeEditTarget.FRIDAY_SALAT
                            )
                        },
                        onReset = onResetFridayTimes
                    )
                }
            }
        }
    }

    activeDialog?.let { dlg ->
        GenericTimeEditDialog(
            dialog = dlg,
            language = lang,
            onDismiss = { activeDialog = null },
            onSave = { h, m ->
                when (dlg.target) {
                    TimeEditTarget.ADHAN -> dlg.prayerName?.let { onEditAdhanTime(it, h, m) }
                    TimeEditTarget.SALAT -> dlg.prayerName?.let { onEditSalatTime(it, h, m) }
                    TimeEditTarget.FRIDAY_ADHAN -> onEditFridayAdhan(h, m)
                    TimeEditTarget.FRIDAY_SALAT -> onEditFridaySalat(h, m)
                }
                activeDialog = null
            },
            onReset = {
                when (dlg.target) {
                    TimeEditTarget.ADHAN -> dlg.prayerName?.let { onResetAdhanTime(it) }
                    TimeEditTarget.SALAT -> dlg.prayerName?.let { onResetSalatTime(it) }
                    TimeEditTarget.FRIDAY_ADHAN, TimeEditTarget.FRIDAY_SALAT -> onResetFridayTimes()
                }
                activeDialog = null
            }
        )
    }
}

@Composable
fun SchedulePreviewScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val engine = remember { PrayerTimeEngine() }

    Scaffold(
        topBar = {
            WiFiKillerTopBar(
                title = strings.schedulePreviewTitle,
                onBack = onBack,
                actions = {
                    TextButton(onClick = onRefresh) {
                        Text(if (isBn) "রিফ্রেশ" else "Refresh")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.upcomingWeek, key = { it.date }) { day ->
                val isFriday = runCatching { LocalDate.parse(day.date).dayOfWeek == DayOfWeek.FRIDAY }.getOrDefault(false)
                val windows = engine.computeWindowsForDay(
                    dailyTimes = day,
                    schedules = state.schedules,
                    timezoneId = state.settings.timezoneId,
                    timingPrefs = state.timingPrefs
                )
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${day.date} • ${day.locationLabel}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (isFriday) {
                                StatusPill(
                                    label = if (isBn) "জুমুআ" else "Friday",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        HorizontalDivider()
                        windows.forEach { w ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = AppStrings.prayerName(w.prayerName, lang, w.isFridayJumuah),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "${strings.adhanLabel} ${PrayerTimeEngine.formatTime(w.prayerTimeMillis, state.settings.timezoneId)} • ${strings.salatLabel} ${PrayerTimeEngine.formatTime(w.salatTimeMillis, state.settings.timezoneId)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GenericTimeEditDialog(
    dialog: ActiveTimeDialog,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (hour: Int, minute: Int) -> Unit,
    onReset: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val pickerState = rememberTimePickerState(
        initialHour = dialog.initialHour,
        initialMinute = dialog.initialMinute,
        is24Hour = false
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialog.title) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = dialog.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TimePicker(state = pickerState)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(pickerState.hour, pickerState.minute) },
                modifier = Modifier.testTag("time_picker_save_button")
            ) {
                Text(if (isBn) "সংরক্ষণ" else "Save")
            }
        },
        dismissButton = {
            Row {
                if (dialog.canReset) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("time_picker_reset_button")
                    ) {
                        Text(if (isBn) "অটোতে ফিরুন" else "Reset")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isBn) "বাতিল" else "Cancel")
                }
            }
        }
    )
}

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.AppLanguage
import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.PrayerName
import com.example.data.db.PrayerScheduleEntity
import com.example.data.db.WifiBand
import com.example.i18n.AppStrings
import com.example.i18n.UiText
import com.example.prayer.CityPreset
import com.example.prayer.ComputedPrayerWindow
import com.example.prayer.PrayerTimeEngine
import com.example.ui.MainUiState
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WiFiKillerTopBar
import com.example.ui.theme.JetBrainsMono
import java.time.Instant
import java.time.ZoneId

/**
 * Screen 6: Prayer Times
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerTimesScreen(
    state: MainUiState,
    onSelectCity: (CityPreset) -> Unit,
    onFetchGps: () -> Unit,
    onChangeCalculationMethod: (CalculationMethodOption) -> Unit,
    onChangeAsrMethod: (AsrMethodOption) -> Unit,
    onRefreshTimes: () -> Unit,
    onOpenSchedulePreview: () -> Unit,
    onOpenPrayerConfig: (PrayerName) -> Unit,
    onEditPrayerTime: (PrayerName, Int, Int) -> Unit,
    onResetPrayerTime: (PrayerName) -> Unit,
    onToggleAdhan: (Boolean) -> Unit,
    onTestFajrAdhan: () -> Unit,
    onTestAdhan: () -> Unit,
    onStopAdhan: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI

    var showCityPicker by remember { mutableStateOf(false) }
    var citySearch by remember { mutableStateOf("") }
    var calcExpanded by remember { mutableStateOf(false) }
    var asrExpanded by remember { mutableStateOf(false) }
    var editingWindow by remember { mutableStateOf<ComputedPrayerWindow?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onFetchGps()
    }

    val todayTimes = state.upcomingWeek.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.prayerTimesTitle, style = MaterialTheme.typography.headlineSmall)
                OutlinedButton(
                    onClick = onOpenSchedulePreview,
                    modifier = Modifier.testTag("prayers_preview_button")
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.sevenDayPreview)
                }
            }
        }

        if (state.isLocationBusy) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        // Location Card (Default Kushtia, Bangladesh)
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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

        // Today's Calculated Prayer Times
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBn) "আজকের নামাজের সময় (${todayTimes?.date ?: ""})" else "Today's Times (${todayTimes?.date ?: ""})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        TextButton(onClick = onRefreshTimes) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.refreshSchedule)
                        }
                    }

                    if (todayTimes != null) {
                        Text(
                            text = "${if (isBn) "সূর্যোদয়" else "Sunrise"}: ${PrayerTimeEngine.formatTime(todayTimes.sunrise, state.settings.timezoneId)} • ${if (isBn) "Adhan গণনা" else "Calculated by Adhan"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        state.todayWindows.forEach { w ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPrayerConfig(w.prayerName) }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = AppStrings.prayerName(w.prayerName, lang),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (w.prayerName == PrayerName.FAJR) {
                                            if (isBn) "ফজর আযান (fajr.mp3)" else "Fajr Adhan (fajr.mp3)"
                                        } else {
                                            if (isBn) "আযান অ্যালার্ম সক্রিয়" else "Adhan alert enabled"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = PrayerTimeEngine.formatTime(w.prayerTimeMillis, state.settings.timezoneId),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(
                                        onClick = { editingWindow = w },
                                        modifier = Modifier.testTag("edit_prayer_time_${w.prayerName.name.lowercase()}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = if (isBn) "নামাজের সময় এডিট করুন" else "Edit prayer time",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Adhan Audio Card (Fajr uses fajr.mp3; Dhuhr/Asr/Maghrib/Isha use dhuhr_asr_maghrib_isha.mp3)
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
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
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
                            modifier = Modifier.testTag("prayers_adhan_switch")
                        )
                    }
                    if (state.isAdhanPlaying) {
                        OutlinedButton(
                            onClick = onStopAdhan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("prayers_test_adhan_button")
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
                                    .testTag("prayers_test_fajr_adhan_button")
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
                                    .testTag("prayers_test_adhan_button")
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

        // Calculation Method & Asr Method
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isBn) "হিসাব পদ্ধতি" else "Astronomical Calculation Rules",
                        style = MaterialTheme.typography.titleMedium
                    )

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

    editingWindow?.let { target ->
        PrayerTimeEditDialog(
            window = target,
            timezoneId = state.settings.timezoneId,
            language = lang,
            onDismiss = { editingWindow = null },
            onSave = { hour, minute ->
                onEditPrayerTime(target.prayerName, hour, minute)
                editingWindow = null
            },
            onResetAuto = {
                onResetPrayerTime(target.prayerName)
                editingWindow = null
            }
        )
    }
}

/**
 * Screen 7: Prayer Schedule Settings (Per-Prayer Configuration)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerScheduleSettingsScreen(
    state: MainUiState,
    initialPrayerOrder: Int,
    onBack: () -> Unit,
    onSaveSchedule: (PrayerScheduleEntity) -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI

    var selectedPrayer by remember {
        mutableStateOf(PrayerName.entries.firstOrNull { it.order == initialPrayerOrder } ?: PrayerName.FAJR)
    }

    val currentSchedule = state.schedules.firstOrNull { it.prayerName == selectedPrayer }
        ?: PrayerScheduleEntity(id = selectedPrayer.order, prayerName = selectedPrayer)

    var enabled by remember(currentSchedule) { mutableStateOf(currentSchedule.enabled) }
    var offsetMinutes by remember(currentSchedule) { mutableIntStateOf(currentSchedule.disconnectOffset) }
    var customOffsetText by remember(currentSchedule) { mutableStateOf(currentSchedule.disconnectOffset.toString()) }
    var durationMinutes by remember(currentSchedule) { mutableIntStateOf(currentSchedule.reconnectDuration) }
    var customDurationText by remember(currentSchedule) { mutableStateOf(currentSchedule.reconnectDuration.toString()) }
    var adjustmentMinutes by remember(currentSchedule) { mutableIntStateOf(currentSchedule.manualTimeAdjustment) }
    var overrideHour by remember(currentSchedule) { mutableStateOf(currentSchedule.overrideHour) }
    var overrideMinute by remember(currentSchedule) { mutableStateOf(currentSchedule.overrideMinute) }
    var selectedBands by remember(currentSchedule) { mutableStateOf(currentSchedule.bandsSet()) }
    var showTimePicker by remember { mutableStateOf(false) }

    val selectedWindow = state.todayWindows.firstOrNull { it.prayerName == selectedPrayer }
    val zone = remember(state.settings.timezoneId) {
        runCatching { ZoneId.of(state.settings.timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }
    }

    val durationPresets = listOf(5, 10, 15, 20, 25, 30, 45, 60)
    val offsetPresets = listOf(-10, -5, 0, 5, 10)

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
            // Prayer Selector Chips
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

            // Enable Toggle
            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${AppStrings.prayerName(selectedPrayer, lang)} Adhan & Alert",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (isBn) "এই ওয়াক্তে স্বয়ংক্রিয়ভাবে আযান ও রিমাইন্ডার চলবে" else "Play Adhan and send reminder for this prayer",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { enabled = it },
                            modifier = Modifier.testTag("schedule_enabled_switch")
                        )
                    }
                }
            }

            // Direct Prayer Time Edit / Override
            item {
                val hasExact = overrideHour != null && overrideMinute != null
                val effectiveLabel = when {
                    hasExact -> {
                        val date = selectedWindow?.date?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
                            ?: java.time.LocalDate.now(zone)
                        val millis = java.time.ZonedDateTime.of(
                            date,
                            java.time.LocalTime.of(overrideHour!!, overrideMinute!!),
                            zone
                        ).toInstant().toEpochMilli()
                        PrayerTimeEngine.formatTime(millis, state.settings.timezoneId)
                    }
                    selectedWindow != null -> PrayerTimeEngine.formatTime(
                        selectedWindow.autoPrayerTimeMillis + adjustmentMinutes * 60_000L,
                        state.settings.timezoneId
                    )
                    else -> "--:--"
                }

                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBn) "নামাজের সময়" else "Prayer Time",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (selectedWindow != null && (hasExact || adjustmentMinutes != 0)) {
                                    Text(
                                        text = "${if (isBn) "হিসাব সময়:" else "Calculated:"} ${PrayerTimeEngine.formatTime(selectedWindow.autoPrayerTimeMillis, state.settings.timezoneId)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = effectiveLabel,
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showTimePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("schedule_edit_time_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isBn) "সময় এডিট করুন" else "Edit Time")
                            }
                            if (hasExact || adjustmentMinutes != 0) {
                                TextButton(
                                    onClick = {
                                        overrideHour = null
                                        overrideMinute = null
                                        adjustmentMinutes = 0
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("schedule_reset_time_button")
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isBn) "অটো" else "Reset")
                                }
                            }
                        }
                    }
                }
            }

            // Disconnect Timing Offset (Before / Exact / After / Custom)
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isBn) "কখন WiFi বন্ধ হবে?" else "Disconnect Timing",
                            style = MaterialTheme.typography.titleMedium
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            offsetPresets.forEach { off ->
                                val label = when {
                                    off < 0 -> "${-off}m Before"
                                    off == 0 -> "At Prayer Time"
                                    else -> "+${off}m After"
                                }
                                FilterChip(
                                    selected = offsetMinutes == off,
                                    onClick = {
                                        offsetMinutes = off
                                        customOffsetText = off.toString()
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customOffsetText,
                            onValueChange = { txt ->
                                customOffsetText = txt
                                txt.toIntOrNull()?.let { offsetMinutes = it.coerceIn(-60, 60) }
                            },
                            label = { Text("Custom Offset (minutes, negative = before prayer)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Reconnect Duration (5, 10, 15, 20, 25, 30, 45, 60 + Custom)
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isBn) "কতক্ষণ পর WiFi চালু হবে?" else "Reconnect Duration",
                            style = MaterialTheme.typography.titleMedium
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            durationPresets.forEach { mins ->
                                FilterChip(
                                    selected = durationMinutes == mins,
                                    onClick = {
                                        durationMinutes = mins
                                        customDurationText = mins.toString()
                                    },
                                    label = { Text("$mins ${strings.minutesShort}") }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customDurationText,
                            onValueChange = { txt ->
                                val clean = txt.filter(Char::isDigit)
                                customDurationText = clean
                                clean.toIntOrNull()?.let { durationMinutes = it.coerceIn(1, 180) }
                            },
                            label = { Text("Custom Duration (minutes)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Manual Time Adjustment
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (overrideHour != null && overrideMinute != null) {
                                    if (isBn) "নামাজের সময় সেট করা আছে" else "Time adjustment"
                                } else {
                                    if (isBn) {
                                        "সময় সমন্বয়: ${if (adjustmentMinutes >= 0) "+$adjustmentMinutes" else "$adjustmentMinutes"} মি."
                                    } else {
                                        "Time Adjustment: ${if (adjustmentMinutes >= 0) "+$adjustmentMinutes" else "$adjustmentMinutes"} min"
                                    }
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    overrideHour = null
                                    overrideMinute = null
                                    adjustmentMinutes = (adjustmentMinutes - 1).coerceAtLeast(-30)
                                }) {
                                    Text("-1m")
                                }
                                OutlinedButton(onClick = {
                                    overrideHour = null
                                    overrideMinute = null
                                    adjustmentMinutes = (adjustmentMinutes + 1).coerceAtMost(30)
                                }) {
                                    Text("+1m")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        onSaveSchedule(
                            currentSchedule.copy(
                                enabled = enabled,
                                disconnectOffset = offsetMinutes,
                                reconnectDuration = durationMinutes.coerceAtLeast(1),
                                selectedWifiBands = selectedBands.joinToString(",") { it.name },
                                manualTimeAdjustment = adjustmentMinutes,
                                overrideHour = overrideHour,
                                overrideMinute = overrideMinute
                            )
                        )
                        onBack()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("schedule_save_button")
                ) {
                    Text(if (isBn) "শিডিউল সংরক্ষণ করুন" else "Save Prayer Schedule")
                }
            }
        }
    }

    if (showTimePicker && selectedWindow != null) {
        val currentWindow = selectedWindow.let { w ->
            if (overrideHour != null && overrideMinute != null) {
                val date = runCatching { java.time.LocalDate.parse(w.date) }.getOrElse { java.time.LocalDate.now(zone) }
                val millis = java.time.ZonedDateTime.of(
                    date,
                    java.time.LocalTime.of(overrideHour!!, overrideMinute!!),
                    zone
                ).toInstant().toEpochMilli()
                w.copy(prayerTimeMillis = millis, isManuallyEdited = true)
            } else {
                w.copy(
                    prayerTimeMillis = w.autoPrayerTimeMillis + adjustmentMinutes * 60_000L,
                    isManuallyEdited = adjustmentMinutes != 0
                )
            }
        }
        PrayerTimeEditDialog(
            window = currentWindow,
            timezoneId = state.settings.timezoneId,
            language = lang,
            onDismiss = { showTimePicker = false },
            onSave = { h, m ->
                overrideHour = h
                overrideMinute = m
                adjustmentMinutes = 0
                showTimePicker = false
            },
            onResetAuto = {
                overrideHour = null
                overrideMinute = null
                adjustmentMinutes = 0
                showTimePicker = false
            }
        )
    }
}

/**
 * Screen 10: Schedule Preview (7-Day Forecast)
 */
@Composable
fun SchedulePreviewScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val engine = remember { PrayerTimeEngine() }

    Scaffold(
        topBar = {
            WiFiKillerTopBar(
                title = strings.schedulePreviewTitle,
                onBack = onBack,
                actions = {
                    TextButton(onClick = onRefresh) {
                        Text(if (lang == AppLanguage.BENGALI) "রিফ্রেশ" else "Refresh")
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
                val windows = engine.computeWindowsForDay(day, state.schedules, state.settings.timezoneId)
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${day.date} • ${day.locationLabel}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        HorizontalDivider()
                        windows.forEach { w ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = AppStrings.prayerName(w.prayerName, lang),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                val statusText = when {
                                    !w.enabled -> if (lang == AppLanguage.BENGALI) "বন্ধ" else "Disabled"
                                    else -> PrayerTimeEngine.formatTime(w.prayerTimeMillis, state.settings.timezoneId)
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                    color = if (w.enabled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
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
private fun PrayerTimeEditDialog(
    window: ComputedPrayerWindow,
    timezoneId: String,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (hour: Int, minute: Int) -> Unit,
    onResetAuto: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val zone = remember(timezoneId) {
        runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.of("Asia/Dhaka") }
    }
    val initialZdt = remember(window.prayerTimeMillis, zone) {
        Instant.ofEpochMilli(window.prayerTimeMillis).atZone(zone)
    }
    val pickerState = rememberTimePickerState(
        initialHour = initialZdt.hour,
        initialMinute = initialZdt.minute,
        is24Hour = false
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isBn) {
                    "${AppStrings.prayerName(window.prayerName, language)} নামাজের সময় এডিট"
                } else {
                    "Edit ${AppStrings.prayerName(window.prayerName, language)} Time"
                }
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${if (isBn) "অটো হিসাব:" else "Calculated auto time:"} ${PrayerTimeEngine.formatTime(window.autoPrayerTimeMillis, timezoneId)}",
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
                if (window.isManuallyEdited) {
                    TextButton(
                        onClick = onResetAuto,
                        modifier = Modifier.testTag("time_picker_reset_button")
                    ) {
                        Text(if (isBn) "অটোতে ফিরুন" else "Reset Auto")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isBn) "বাতিল" else "Cancel")
                }
            }
        }
    )
}

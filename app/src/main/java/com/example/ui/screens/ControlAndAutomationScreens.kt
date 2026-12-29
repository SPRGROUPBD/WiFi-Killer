package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.AppLanguage
import com.example.data.db.ExecutionMode
import com.example.data.db.PrayerName
import com.example.data.db.WifiBand
import com.example.i18n.AppStrings
import com.example.i18n.UiText
import com.example.ui.MainUiState
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WiFiKillerTopBar

/**
 * Screen 8: Automation Settings
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationSettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onChangeExecutionMode: (ExecutionMode) -> Unit,
    onSyncNativeSchedule: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val context = LocalContext.current
    val router = state.router

    Scaffold(
        topBar = {
            WiFiKillerTopBar(title = strings.automationSettingsTitle, onBack = onBack)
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
            if (state.isRouterBusy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.masterAutomation, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (isBn) "সব ওয়াক্তের অটোমেটিক WiFi শিডিউল চালু/বন্ধ করুন" else "Master switch for all automated prayer WiFi schedules",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.settings.masterAutomationEnabled,
                            onCheckedChange = onToggleMaster,
                            modifier = Modifier.testTag("automation_master_switch")
                        )
                    }
                }
            }

            // Execution Strategy (Native Router vs Android Background)
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isBn) "শিডিউল পরিচালনার মাধ্যম" else "Execution Architecture",
                            style = MaterialTheme.typography.titleMedium
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExecutionMode.entries.forEach { mode ->
                                val label = when (mode) {
                                    ExecutionMode.AUTO_PREFER_ROUTER -> "Auto (Router Native + Phone)"
                                    ExecutionMode.ANDROID_BACKGROUND_ONLY -> "Android Background Controller"
                                    ExecutionMode.ROUTER_NATIVE_ONLY -> "Router Native Only"
                                }
                                FilterChip(
                                    selected = state.settings.preferredExecutionMode == mode,
                                    onClick = { onChangeExecutionMode(mode) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Button(
                            onClick = onSyncNativeSchedule,
                            enabled = !state.isRouterBusy && router != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("automation_sync_native_button")
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.syncRouterSchedule)
                        }

                        state.nativeSyncResult?.let { res ->
                            Text(
                                text = res.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (res.installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Exact Alarm & Background Execution Guarantees
            item {
                SectionCard(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (state.canScheduleExactAlarms) Icons.Default.Alarm else Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isBn) "নির্ভরযোগ্যতা ও সীমাবদ্ধতা" else "Reliability & Execution Guarantees",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = if (router?.nativeSchedulingActive == true) {
                                "Native router scheduling is active and verified on your router. Prayer ON/OFF commands execute directly on the router even if your phone is powered off."
                            } else {
                                "Your current router uses Android Background Execution (AlarmManager + WorkManager). For reliable execution when the app is closed, keep your phone connected to your home WiFi and disable aggressive battery optimization."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !state.canScheduleExactAlarms) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Allow Exact Prayer Alarms in System Settings")
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Screen 9: Manual WiFi Control
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualControlScreen(
    state: MainUiState,
    onManualWifiToggle: (Boolean, Set<WifiBand>) -> Unit,
    onPauseAutomation: (Long?) -> Unit,
    onResumeAutomation: () -> Unit,
    onSkipPrayerOnce: (PrayerName, String) -> Unit,
    onRestorePrevious: () -> Unit,
    onOpenRouterSetup: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    var selectedBands by remember {
        mutableStateOf(setOf(WifiBand.BAND_2_4_GHZ, WifiBand.BAND_5_GHZ))
    }
    val isPaused = state.settings.automationPausedUntil > System.currentTimeMillis()
    val nextWindow = state.nextWindow

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(strings.manualControlTitle, style = MaterialTheme.typography.headlineSmall)
        }

        if (state.isRouterBusy) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        if (state.router == null) {
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.notConfiguredHint, style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = onOpenRouterSetup, modifier = Modifier.fillMaxWidth()) {
                            Text(strings.setupRouter)
                        }
                    }
                }
            }
        }

        // Band Target & Direct Radio Controls
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isBn) "সরাসরি রাউটার WiFi নিয়ন্ত্রণ" else "Direct Router WiFi Radio Control",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WifiBand.entries.forEach { band ->
                            val selected = band in selectedBands
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedBands = if (selected && selectedBands.size > 1) {
                                        selectedBands - band
                                    } else {
                                        selectedBands + band
                                    }
                                },
                                label = { Text(AppStrings.bandLabel(band, lang)) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onManualWifiToggle(false, selectedBands) },
                            enabled = !state.isRouterBusy && state.router != null,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("manual_wifi_off_button")
                        ) {
                            Icon(Icons.Default.WifiOff, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.manualWifiOff)
                        }
                        Button(
                            onClick = { onManualWifiToggle(true, selectedBands) },
                            enabled = !state.isRouterBusy && state.router != null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("manual_wifi_on_button")
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.manualWifiOn)
                        }
                    }

                    if (!state.routerActionFeedback.isNullOrBlank()) {
                        Text(
                            text = state.routerActionFeedback,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Pause / Resume / Skip / Restore Automation
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBn) "অটোমেশন ওভাররাইড" else "Automation Override",
                            style = MaterialTheme.typography.titleMedium
                        )
                        StatusPill(
                            label = if (isPaused) "Paused" else "Active",
                            containerColor = if (isPaused) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = if (isPaused) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onPauseAutomation(30L) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pause 30m")
                        }
                        OutlinedButton(
                            onClick = { onPauseAutomation(null) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Pause All")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onResumeAutomation,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manual_resume_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.resumeAutomation)
                        }
                        OutlinedButton(
                            onClick = onRestorePrevious,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore")
                        }
                    }

                    if (nextWindow != null) {
                        OutlinedButton(
                            onClick = { onSkipPrayerOnce(nextWindow.prayerName, nextWindow.date) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("manual_skip_next_button")
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("${strings.skipNextPrayer}: ${AppStrings.prayerName(nextWindow.prayerName, lang)}")
                        }
                    }
                }
            }
        }
    }
}

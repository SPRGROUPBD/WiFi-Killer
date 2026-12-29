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
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
    onOpenWifiPanel: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val context = LocalContext.current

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
                                text = if (isBn) "সব ওয়াক্তের অটোমেটিক ফোন WiFi বিরতি চালু/বন্ধ করুন" else "Master switch for all automated prayer pause schedules",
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

            // Phone Auto-Disconnect Mode
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Default.Smartphone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (state.isLegacyPhoneWifiSupported) {
                                        if (isBn) "সরাসরি ফোন Wi-Fi টগল" else "Direct Phone Wi-Fi Toggle"
                                    } else {
                                        if (isBn) "Wi-Fi প্যানেল রিমাইন্ডার মোড" else "Wi-Fi Panel Reminder Mode"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            StatusPill(
                                label = if (state.isLegacyPhoneWifiSupported) {
                                    if (isBn) "অটো টগল" else "Auto"
                                } else {
                                    if (isBn) "১-ট্যাপ" else "1-Tap"
                                },
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = if (state.isLegacyPhoneWifiSupported) {
                                if (isBn) "Android 8–9 এ নামাজের সময় ফোনের Wi-Fi সরাসরি বন্ধ হবে এবং সময় শেষে আবার চালু হবে।" else "On Android 8–9, your phone's Wi-Fi radio toggles OFF at prayer time and ON automatically when prayer finishes."
                            } else {
                                if (isBn) "Android 10+ এ VPN ছাড়া কোনো অ্যাপ সরাসরি Wi-Fi বন্ধ করতে পারে না। তাই নামাজ শুরু ও শেষে নোটিফিকেশন আসবে, যেখান থেকে ১ ট্যাপে Wi-Fi প্যানেল খুলে বন্ধ/চালু করতে পারবেন।" else "Without a VPN, Android 10+ blocks apps from switching Wi-Fi off automatically. At prayer start and end, you'll receive an alert with a 1-tap button to open the system Wi-Fi panel."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!state.isLegacyPhoneWifiSupported) {
                            FilledTonalButton(
                                onClick = onOpenWifiPanel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("automation_open_wifi_panel_button")
                            ) {
                                Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isBn) "ফোনের Wi-Fi প্যানেল খুলুন" else "Open System Wi-Fi Panel")
                            }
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
                            text = if (state.isLegacyPhoneWifiSupported) {
                                if (isBn) {
                                    "নামাজের সময় হলেই ফোনের Wi-Fi সরাসরি বন্ধ হবে এবং নির্ধারিত সময় শেষে আবার চালু হবে। অ্যালার্ম ঠিকমতো কাজ করতে ব্যাটারি অপ্টিমাইজেশন বন্ধ রাখুন।"
                                } else {
                                    "On Android 8–9, Wi-Fi toggles automatically at prayer time and reconnects when prayer finishes. Keep exact alarms enabled for accurate timing."
                                }
                            } else {
                                if (isBn) {
                                    "Android 10+ এ অ্যাপ থেকে সরাসরি Wi-Fi বন্ধ করা যায় না (কোনো VPN ব্যবহার করা হচ্ছে না)। সঠিক সময়ে নোটিফিকেশন পেতে exact alarms ও নোটিফিকেশন অনুমতি চালু রাখুন।"
                                } else {
                                    "No VPN service is used. On Android 10+, prayer-time notifications open the official Android Wi-Fi panel so you can toggle Wi-Fi in one tap. Keep exact alarms enabled for accurate timing."
                                }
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
    onOpenWifiPanel: () -> Unit,
    onTogglePhoneWifi: (Boolean) -> Unit,
    onPauseAutomation: (Long?) -> Unit,
    onResumeAutomation: () -> Unit,
    onRestorePrevious: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val isPaused = state.settings.automationPausedUntil > System.currentTimeMillis()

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

        // Dedicated Phone Wi-Fi Control Card
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Smartphone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isBn) "ফোন Wi-Fi নিয়ন্ত্রণ" else "Phone Wi-Fi Control",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        StatusPill(
                            label = if (state.isPhoneWifiPaused) {
                                if (isBn) "বন্ধ আছে" else "OFF"
                            } else {
                                if (isBn) "চালু আছে" else "ON"
                            },
                            containerColor = if (state.isPhoneWifiPaused) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (state.isPhoneWifiPaused) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }

                    Text(
                        text = if (state.isLegacyPhoneWifiSupported) {
                            if (isBn) "Android 8–9 এ সরাসরি ফোনের Wi-Fi বন্ধ/চালু হবে।" else "Toggles phone Wi-Fi directly on Android 8–9."
                        } else {
                            if (isBn) "কোনো VPN নেই। Android 10+ এ নিচের বাটনে ট্যাপ করে ১ ক্লিকে সিস্টেম Wi-Fi প্যানেল থেকে বন্ধ/চালু করুন।" else "No VPN service used. On Android 10+, use the buttons below to open the system Wi-Fi panel and toggle in one tap."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!state.isLegacyPhoneWifiSupported) {
                        FilledTonalButton(
                            onClick = onOpenWifiPanel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("manual_open_wifi_panel_button")
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isBn) "ফোনের Wi-Fi প্যানেল খুলুন" else "Open System Wi-Fi Panel")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onTogglePhoneWifi(false) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("phone_wifi_off_button")
                        ) {
                            Icon(Icons.Default.WifiOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBn) "ফোন বন্ধ করুন" else "Pause Phone Now", maxLines = 1)
                        }
                        Button(
                            onClick = { onTogglePhoneWifi(true) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("phone_wifi_on_button")
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBn) "আবার চালু করুন" else "Restore Now", maxLines = 1)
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

        // Pause / Resume / Restore Automation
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
                }
            }
        }
    }
}

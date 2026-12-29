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
    onRequestVpnConsent: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val context = LocalContext.current
    val needsVpnPermission = !state.isLegacyPhoneWifiSupported && !state.isPhoneVpnGranted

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
                                        if (isBn) "সরাসরি ফোন WiFi টগল" else "Direct Phone WiFi Toggle"
                                    } else {
                                        if (isBn) "লোকাল Focus VPN মোড" else "Local Focus VPN Mode"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            StatusPill(
                                label = if (needsVpnPermission) {
                                    if (isBn) "অনুমতি প্রয়োজন" else "Permission Needed"
                                } else {
                                    if (isBn) "অনুমোদিত" else "Granted"
                                },
                                containerColor = if (needsVpnPermission) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                                contentColor = if (needsVpnPermission) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = if (state.isLegacyPhoneWifiSupported) {
                                if (isBn) "Android 8–9 এ নামাজের সময় ফোনের WiFi সরাসরি বন্ধ হবে এবং সময় শেষে আবার চালু হবে।" else "On Android 8–9, your phone's WiFi radio toggles OFF at prayer time and ON automatically when prayer finishes."
                            } else {
                                if (isBn) "Android 10+ এ গুগলের নিয়মে সরাসরি WiFi বন্ধ করা যায় না। তাই কোনো সার্ভার ছাড়াই এই লোকাল Focus VPN দিয়ে নামাজের সময় ফোনের ইন্টারনেট বন্ধ ও সময় শেষে অটো চালু হবে।" else "Android 10+ blocks third-party apps from turning off the WiFi radio directly. This on-device Focus VPN pauses all internet at prayer time and restores it automatically when prayer ends—zero external servers."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (needsVpnPermission) {
                            Button(
                                onClick = onRequestVpnConsent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("automation_vpn_grant_button")
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isBn) "Focus VPN অনুমতি দিন" else "Grant Focus Permission")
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
                            text = if (isBn) {
                                "ফোন অটো-বন্ধ মোড চালু আছে। নামাজের সময় হলেই ফোনের WiFi/ইন্টারনেট স্বয়ংক্রিয়ভাবে বন্ধ হবে এবং নির্ধারিত সময় শেষে আবার চালু হবে। অ্যালার্ম ঠিকমতো কাজ করতে ব্যাটারি অপ্টিমাইজেশন বন্ধ রাখুন।"
                            } else {
                                "Phone Auto-Disconnect is active. Your phone pauses internet automatically at prayer time and restores it when the prayer window finishes. Keep exact alarms enabled and disable aggressive battery optimization."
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
    onRequestVpnConsent: () -> Unit,
    onTogglePhoneWifi: (Boolean) -> Unit,
    onPauseAutomation: (Long?) -> Unit,
    onResumeAutomation: () -> Unit,
    onRestorePrevious: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val isPaused = state.settings.automationPausedUntil > System.currentTimeMillis()
    val needsVpnPermission = !state.isLegacyPhoneWifiSupported && !state.isPhoneVpnGranted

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

        // Dedicated Phone Auto-Disconnect Card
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
                                text = if (isBn) "ফোন WiFi অটো-বন্ধ" else "Phone WiFi Auto-Pause",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        StatusPill(
                            label = when {
                                needsVpnPermission -> if (isBn) "অনুমতি দিন" else "Permission"
                                state.isPhoneWifiPaused -> if (isBn) "বন্ধ আছে" else "Paused"
                                else -> if (isBn) "চালু আছে" else "Connected"
                            },
                            containerColor = when {
                                needsVpnPermission -> MaterialTheme.colorScheme.errorContainer
                                state.isPhoneWifiPaused -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = when {
                                needsVpnPermission -> MaterialTheme.colorScheme.onErrorContainer
                                state.isPhoneWifiPaused -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }

                    Text(
                        text = if (state.isLegacyPhoneWifiSupported) {
                            if (isBn) "Android 8–9 এ সরাসরি ফোনের WiFi বন্ধ/চালু হবে।" else "Toggles phone WiFi directly on Android 8–9."
                        } else {
                            if (isBn) "Android 10+ এ লোকাল Focus VPN দিয়ে ইন্টারনেট বন্ধ ও নামাজ শেষে অটো চালু হবে (একবার অনুমতি দিন)।" else "On Android 10+, uses a local on-device Focus VPN to pause internet at prayer time and reconnect automatically."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (needsVpnPermission) {
                        Button(
                            onClick = onRequestVpnConsent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("phone_vpn_grant_button")
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isBn) "Focus VPN অনুমতি দিন (একবার)" else "Grant Focus Permission")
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

package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.AppLanguage
import com.example.i18n.UiText
import com.example.ui.MainUiState
import com.example.ui.components.SectionCard
import com.example.ui.components.WiFiKillerTopBar

@Composable
fun AutomationSettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onToggleMaster: (Boolean) -> Unit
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
                                text = if (isBn) {
                                    "সব ওয়াক্ত ও শুক্রবার জুমুআর (১২:৩০ PM) আযান অ্যালার্ম চালু/বন্ধ করুন"
                                } else {
                                    "Master switch for all prayer and Friday Jumu'ah (12:30 PM) Adhan alarms"
                                },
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
                                text = if (isBn) "সঠিক সময়ে আযান ও অ্যালার্ম" else "Exact Prayer & Adhan Alarms",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = if (isBn) {
                                "সঠিক সময়ে ফজর, জুমুআ এবং বাকি ওয়াক্তের আযান বাজাতে exact alarms এবং নোটিফিকেশন অনুমতি চালু রাখুন।"
                            } else {
                                "Keep exact alarms and notifications enabled so Adhan plays accurately at every prayer time."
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
                                Text(
                                    if (isBn) "সিস্টেম সেটিংসে Exact Alarm অনুমতি দিন"
                                    else "Allow Exact Prayer Alarms in System Settings"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

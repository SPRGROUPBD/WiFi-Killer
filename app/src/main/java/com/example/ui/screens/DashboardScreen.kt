package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.adhan.AdhanPlaybackService
import com.example.data.db.AppLanguage
import com.example.data.db.ExecutionMode
import com.example.data.db.PrayerName
import com.example.data.db.PrayerScheduleEntity
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.WifiBand
import com.example.i18n.AppStrings
import com.example.i18n.UiText
import com.example.prayer.ComputedPrayerWindow
import com.example.prayer.PrayerTimeEngine
import com.example.ui.MainUiState
import com.example.ui.components.LocalDrawableImage
import com.example.ui.components.MonoMetricText
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCountdownHms
import com.example.ui.theme.JetBrainsMono

/**
 * Screen 3: Dashboard
 */
@Composable
fun DashboardScreen(
    state: MainUiState,
    onToggleLanguage: () -> Unit,
    onOpenAutomationSettings: () -> Unit,
    onOpenSchedulePreview: () -> Unit,
    onOpenPrayerSchedule: (PrayerName) -> Unit,
    onTogglePrayerEnabled: (PrayerScheduleEntity, Boolean) -> Unit,
    onStopAdhan: () -> Unit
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
        // Brand Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LocalDrawableImage(
                        drawableRes = R.drawable.icon_wifi_killer_fg,
                        contentDescription = strings.appName,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.tagline,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleLanguage,
                        modifier = Modifier.testTag("dashboard_language_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = strings.languageLabel
                        )
                    }
                    IconButton(
                        onClick = onOpenAutomationSettings,
                        modifier = Modifier.testTag("dashboard_automation_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = strings.automationSettingsTitle
                        )
                    }
                }
            }
        }

        // Hero Banner + Next Prayer Countdown Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Box {
                    LocalDrawableImage(
                        drawableRes = R.drawable.img_dashboard_banner,
                        contentDescription = null,
                        modifier = Modifier
                            .matchParentSize(),
                        contentScale = ContentScale.Crop
                    )
                    Surface(
                        color = Color(0xFF032B20).copy(alpha = 0.78f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            val active = state.activeWindow
                            val next = state.nextWindow
                            if (active != null) {
                                StatusPill(
                                    label = if (isBn) "নামাজের সময় চলছে" else "Prayer Time Active",
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = Color(0xFF1F1300),
                                    icon = Icons.Default.Mosque
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = AppStrings.prayerName(active.prayerName, lang),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = PrayerTimeEngine.formatTime(active.prayerTimeMillis, state.settings.timezoneId),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFD1FAE5)
                                )
                                Spacer(Modifier.height(4.dp))
                                MonoMetricText(
                                    text = formatCountdownHms(state.countdownMillis),
                                    color = Color(0xFFFBBF24),
                                    modifier = Modifier.testTag("dashboard_countdown_text")
                                )
                            } else if (next != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = "${strings.nextPrayer} • ${state.settings.locationName}",
                                        containerColor = Color.White.copy(alpha = 0.16f),
                                        contentColor = Color(0xFFD1FAE5),
                                        icon = Icons.Default.Mosque
                                    )
                                    Text(
                                        text = PrayerTimeEngine.formatTime(next.prayerTimeMillis, state.settings.timezoneId),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                        color = Color(0xFFFBBF24)
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = AppStrings.prayerName(next.prayerName, lang),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${if (isBn) "আযান শুরু হতে বাকি" else "Adhan in"} • ${PrayerTimeEngine.formatTime(next.prayerTimeMillis, state.settings.timezoneId)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFD1FAE5)
                                )
                                Spacer(Modifier.height(6.dp))
                                MonoMetricText(
                                    text = formatCountdownHms(state.countdownMillis),
                                    color = Color.White,
                                    modifier = Modifier.testTag("dashboard_countdown_text")
                                )
                            } else {
                                Text(
                                    text = strings.tagline,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Adhan Playback Banner (shown while Fajr or Dhuhr–Isha Adhan is playing)
        if (state.isAdhanPlaying) {
            item {
                val label = state.activeAdhanPrayer?.let { raw ->
                    AdhanPlaybackService.displayPrayerLabel(raw, lang)
                }.orEmpty()
                SectionCard {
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
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isBn) "আযান চলছে ($label)" else "Adhan Playing ($label)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isBn) "বন্ধ করতে স্টপ ট্যাপ করুন" else "Tap Stop to silence playback",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = onStopAdhan,
                            modifier = Modifier.testTag("dashboard_stop_adhan_button")
                        ) {
                            Icon(Icons.Default.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isBn) "বন্ধ" else "Stop")
                        }
                    }
                }
            }
        }

        // Section Header: 5 Daily Prayer Cards + 7-day Preview CTA
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.dailyPrayerCards,
                    style = MaterialTheme.typography.titleLarge
                )
                FilledTonalButton(
                    onClick = onOpenSchedulePreview,
                    modifier = Modifier.testTag("dashboard_preview_button")
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.sevenDayPreview)
                }
            }
        }

        items(state.todayWindows, key = { it.prayerName.name }) { window ->
            val schedule = state.schedules.firstOrNull { it.prayerName == window.prayerName }
            PrayerScheduleCard(
                window = window,
                schedule = schedule,
                timezoneId = state.settings.timezoneId,
                lang = lang,
                isNext = state.nextWindow?.prayerName == window.prayerName,
                isActive = state.activeWindow?.prayerName == window.prayerName,
                onClick = { onOpenPrayerSchedule(window.prayerName) },
                onToggle = { enabled ->
                    if (schedule != null) onTogglePrayerEnabled(schedule, enabled)
                }
            )
        }
    }
}

@Composable
private fun PrayerScheduleCard(
    window: ComputedPrayerWindow,
    schedule: PrayerScheduleEntity?,
    timezoneId: String,
    lang: AppLanguage,
    isNext: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val isBn = lang == AppLanguage.BENGALI
    val borderColor = when {
        isActive -> MaterialTheme.colorScheme.tertiary
        isNext -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("prayer_card_${window.prayerName.name.lowercase()}"),
        shape = RoundedCornerShape(18.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(if (isNext || isActive) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = AppStrings.prayerName(window.prayerName, lang),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = PrayerTimeEngine.formatTime(window.prayerTimeMillis, timezoneId),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    val adhanLabel = if (window.prayerName == PrayerName.FAJR) {
                        if (isBn) "ফজর আযান ও রিমাইন্ডার" else "Fajr Adhan & Alert"
                    } else {
                        if (isBn) "আযান ও রিমাইন্ডার" else "Adhan & Alert"
                    }
                    Text(
                        text = adhanLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = window.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("prayer_switch_${window.prayerName.name.lowercase()}")
            )
        }
    }
}

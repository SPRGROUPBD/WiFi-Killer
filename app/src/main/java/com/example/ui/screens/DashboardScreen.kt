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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.adhan.AdhanPlaybackService
import com.example.data.db.AppLanguage
import com.example.data.db.PrayerName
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

@Composable
fun DashboardScreen(
    state: MainUiState,
    onToggleLanguage: () -> Unit,
    onOpenAutomationSettings: () -> Unit,
    onOpenSchedulePreview: () -> Unit,
    onOpenPrayerSchedule: (PrayerName) -> Unit,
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
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop
                    )
                    Surface(
                        color = Color(0xFF032B20).copy(alpha = 0.80f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            val active = state.activeWindow
                            val next = state.nextWindow
                            val target = active ?: next
                            if (target != null) {
                                val targetLabel = AppStrings.prayerName(target.prayerName, lang, target.isFridayJumuah)
                                val adhanText = PrayerTimeEngine.formatTime(target.prayerTimeMillis, state.settings.timezoneId)
                                val salatText = PrayerTimeEngine.formatTime(target.salatTimeMillis, state.settings.timezoneId)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = if (active != null) {
                                            if (isBn) "নামাজের সময় চলছে" else "Prayer Time Active"
                                        } else {
                                            "${strings.nextPrayer} • ${state.settings.locationName}"
                                        },
                                        containerColor = if (active != null) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            Color.White.copy(alpha = 0.16f)
                                        },
                                        contentColor = if (active != null) Color(0xFF1F1300) else Color(0xFFD1FAE5),
                                        icon = Icons.Default.Mosque
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = targetLabel,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${strings.adhanLabel}: $adhanText",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                        color = Color(0xFFFBBF24)
                                    )
                                    Text(
                                        text = "${strings.salatLabel}: $salatText",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                        color = Color(0xFFD1FAE5)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (active != null) {
                                        if (isBn) "সালাত শুরু হতে বাকি" else "Salat starts in"
                                    } else {
                                        if (isBn) "আযান শুরু হতে বাকি" else "Adhan in"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFD1FAE5)
                                )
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

        // Live Adhan Playback Banner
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

        // Section Header: Today's 5 Daily Prayer Cards (Always ON)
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
            PrayerScheduleCard(
                window = window,
                timezoneId = state.settings.timezoneId,
                lang = lang,
                isNext = state.nextWindow?.prayerName == window.prayerName,
                isActive = state.activeWindow?.prayerName == window.prayerName,
                onClick = { onOpenPrayerSchedule(window.prayerName) }
            )
        }
    }
}

@Composable
private fun PrayerScheduleCard(
    window: ComputedPrayerWindow,
    timezoneId: String,
    lang: AppLanguage,
    isNext: Boolean,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val strings = UiText.of(lang)
    val borderColor = when {
        isActive -> MaterialTheme.colorScheme.tertiary
        isNext -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }

    val adhanTime = PrayerTimeEngine.formatTime(window.prayerTimeMillis, timezoneId)
    val salatTime = PrayerTimeEngine.formatTime(window.salatTimeMillis, timezoneId)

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
                Text(
                    text = AppStrings.prayerName(window.prayerName, lang, window.isFridayJumuah),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${strings.adhanLabel}: $adhanTime",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${strings.salatLabel}: $salatTime",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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

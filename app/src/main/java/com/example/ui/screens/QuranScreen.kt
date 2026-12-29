package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.AppLanguage
import com.example.quran.QuranCatalog
import com.example.quran.QuranPara
import com.example.quran.QuranPlayMode
import com.example.quran.QuranPlaybackState
import com.example.quran.QuranSurah
import com.example.quran.QuranSurahs
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuranScreen(
    language: AppLanguage,
    playback: QuranPlaybackState,
    onPlayPara: (Int, String) -> Unit,
    onPlaySurah: (Int, String) -> Unit,
    onTogglePause: () -> Unit,
    onNextItem: () -> Unit,
    onPrevItem: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleRepeat: () -> Unit,
    onStop: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    var selectedTab by remember { mutableStateOf(playback.mode) }
    var selectedReciterId by remember(playback.activeReciterId) {
        mutableStateOf(playback.activeReciterId)
    }
    var searchQuery by remember { mutableStateOf("") }

    val filteredParas = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            QuranCatalog.paras
        } else {
            QuranCatalog.paras.filter { para ->
                para.number.toString() == q ||
                    "para ${para.number}".contains(q, ignoreCase = true) ||
                    "juz ${para.number}".contains(q, ignoreCase = true) ||
                    para.englishName.contains(q, ignoreCase = true) ||
                    para.bengaliName.contains(q, ignoreCase = true) ||
                    para.arabicName.contains(q) ||
                    para.rangeEn.contains(q, ignoreCase = true) ||
                    para.rangeBn.contains(q, ignoreCase = true)
            }
        }
    }

    val filteredSurahs = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            QuranSurahs.all
        } else {
            QuranSurahs.all.filter { surah ->
                surah.number.toString() == q ||
                    "surah ${surah.number}".contains(q, ignoreCase = true) ||
                    surah.englishName.contains(q, ignoreCase = true) ||
                    surah.bengaliName.contains(q, ignoreCase = true) ||
                    surah.arabicName.contains(q)
            }
        }
    }

    val hasActiveItem = playback.activePara != null || playback.activeSurah != null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isBn) "আল-কুরআন অডিও" else "Holy Quran Audio",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isBn) "৩০ পারা ও ১১৪ সূরা তিলাওয়াত" else "30 Para & 114 Surah Recitation",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    label = if (selectedTab == QuranPlayMode.SURAH) {
                        if (isBn) "১১৪ সূরা" else "114 Surah"
                    } else {
                        if (isBn) "৩০ পারা" else "30 Para"
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // Top Menu Tabs: 30 Para | 114 Surah
        item {
            PrimaryTabRow(
                selectedTabIndex = if (selectedTab == QuranPlayMode.PARA) 0 else 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
            ) {
                Tab(
                    selected = selectedTab == QuranPlayMode.PARA,
                    onClick = {
                        selectedTab = QuranPlayMode.PARA
                        searchQuery = ""
                    },
                    text = {
                        Text(
                            text = if (isBn) "৩০ পারা" else "30 Para",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("quran_tab_para")
                )
                Tab(
                    selected = selectedTab == QuranPlayMode.SURAH,
                    onClick = {
                        selectedTab = QuranPlayMode.SURAH
                        searchQuery = ""
                    },
                    text = {
                        Text(
                            text = if (isBn) "১১৪ সূরা" else "114 Surah",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("quran_tab_surah")
                )
            }
        }

        // Reciter Selector (Default: Yasser Al-Dosari)
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuranCatalog.reciters.forEach { reciter ->
                    FilterChip(
                        selected = selectedReciterId == reciter.id,
                        onClick = {
                            selectedReciterId = reciter.id
                            if (playback.isPlaying || playback.isBuffering) {
                                if (playback.mode == QuranPlayMode.SURAH && playback.activeSurah != null) {
                                    onPlaySurah(playback.activeSurah, reciter.id)
                                } else if (playback.activePara != null) {
                                    onPlayPara(playback.activePara, reciter.id)
                                }
                            }
                        },
                        label = { Text(reciter.localizedName(language)) },
                        modifier = Modifier.testTag("quran_reciter_${reciter.id}")
                    )
                }
            }
        }

        // Now Playing Hero Card
        if (hasActiveItem) {
            item {
                val activeReciter = QuranCatalog.reciterById(playback.activeReciterId)
                val isSurahMode = playback.mode == QuranPlayMode.SURAH && playback.activeSurah != null
                val titleText: String
                val subtitleText: String
                val arabicTitle: String

                if (isSurahMode) {
                    val s = QuranSurahs.byNumber(playback.activeSurah!!)
                    titleText = if (isBn) "${s.number}. সূরা ${s.bengaliName}" else "${s.number}. Surah ${s.englishName}"
                    subtitleText = "${activeReciter.localizedName(language)} • ${s.revelationLabel(language)} • ${s.ayahs} ${if (isBn) "আয়াত" else "ayahs"}"
                    arabicTitle = s.arabicName
                } else {
                    val p = QuranCatalog.paraByNumber(playback.activePara ?: 1)
                    titleText = if (isBn) "পারা ${p.number} • ${p.bengaliName}" else "Para ${p.number} • ${p.englishName}"
                    subtitleText = "${activeReciter.localizedName(language)} • ${p.localizedRange(language)}"
                    arabicTitle = p.arabicName
                }

                val sliderMax = playback.durationMs.coerceAtLeast(1L).toFloat()
                val sliderValue = playback.positionMs.coerceIn(0L, playback.durationMs.coerceAtLeast(0L)).toFloat()

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = titleText,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = arabicTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (playback.isBuffering) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = if (isBn) "তিলাওয়াত লোড হচ্ছে..." else "Buffering recitation...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }

                        if (!playback.errorMessage.isNullOrBlank()) {
                            Text(
                                text = playback.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Column {
                            Slider(
                                value = sliderValue,
                                onValueChange = { onSeekTo(it.toLong()) },
                                valueRange = 0f..sliderMax,
                                enabled = playback.durationMs > 0L,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quran_seek_slider")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatAudioTime(playback.positionMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = formatAudioTime(playback.durationMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onToggleRepeat,
                                modifier = Modifier.testTag("quran_repeat_button")
                            ) {
                                Icon(
                                    imageVector = if (playback.repeatCurrent) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                    contentDescription = if (isBn) "পুনরায় চালান" else "Repeat",
                                    tint = if (playback.repeatCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                    }
                                )
                            }
                            IconButton(
                                onClick = onPrevItem,
                                modifier = Modifier.testTag("quran_prev_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipPrevious,
                                    contentDescription = if (isBn) "আগের" else "Previous",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .clickable { onTogglePause() }
                                    .testTag("quran_play_pause_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (playback.isBuffering) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(26.dp),
                                            color = Color.White,
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                            tint = Color.White,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = onNextItem,
                                modifier = Modifier.testTag("quran_next_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = if (isBn) "পরের" else "Next",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            IconButton(
                                onClick = onStop,
                                modifier = Modifier.testTag("quran_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = if (isBn) "বন্ধ করুন" else "Stop",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        // Search bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        if (selectedTab == QuranPlayMode.SURAH) {
                            if (isBn) "সূরা নম্বর বা নাম খুঁজুন (১–১১৪)" else "Search Surah number or name (1–114)"
                        } else {
                            if (isBn) "পারা নম্বর বা নাম খুঁজুন (১–৩০)" else "Search Para number or name (1–30)"
                        }
                    )
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quran_search_input")
            )
        }

        if (selectedTab == QuranPlayMode.PARA) {
            if (filteredParas.isEmpty()) {
                item {
                    SectionCard {
                        Text(
                            text = if (isBn) "কোনো পারা পাওয়া যায়নি।" else "No matching Para found.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filteredParas, key = { "para_${it.number}" }) { para ->
                    val isSelected = playback.mode == QuranPlayMode.PARA && playback.activePara == para.number
                    QuranListRow(
                        numberLabel = String.format(Locale.US, "%02d", para.number),
                        title = if (isBn) "পারা ${para.number} — ${para.bengaliName}" else "Para ${para.number} — ${para.englishName}",
                        arabicName = para.arabicName,
                        subtitle = para.localizedRange(language),
                        isSelected = isSelected,
                        isPlaying = isSelected && playback.isPlaying,
                        isBuffering = isSelected && playback.isBuffering,
                        rowTag = "quran_para_row_${para.number}",
                        buttonTag = "quran_para_play_${para.number}",
                        language = language,
                        onClick = {
                            if (isSelected && playback.activeReciterId == selectedReciterId) {
                                onTogglePause()
                            } else {
                                onPlayPara(para.number, selectedReciterId)
                            }
                        }
                    )
                }
            }
        } else {
            if (filteredSurahs.isEmpty()) {
                item {
                    SectionCard {
                        Text(
                            text = if (isBn) "কোনো সূরা পাওয়া যায়নি।" else "No matching Surah found.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filteredSurahs, key = { "surah_${it.number}" }) { surah ->
                    val isSelected = playback.mode == QuranPlayMode.SURAH && playback.activeSurah == surah.number
                    QuranListRow(
                        numberLabel = String.format(Locale.US, "%03d", surah.number),
                        title = if (isBn) "সূরা ${surah.bengaliName}" else surah.englishName,
                        arabicName = surah.arabicName,
                        subtitle = "${surah.revelationLabel(language)} • ${surah.ayahs} ${if (isBn) "আয়াত" else "ayahs"}",
                        isSelected = isSelected,
                        isPlaying = isSelected && playback.isPlaying,
                        isBuffering = isSelected && playback.isBuffering,
                        rowTag = "quran_surah_row_${surah.number}",
                        buttonTag = "quran_surah_play_${surah.number}",
                        language = language,
                        onClick = {
                            if (isSelected && playback.activeReciterId == selectedReciterId) {
                                onTogglePause()
                            } else {
                                onPlaySurah(surah.number, selectedReciterId)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuranListRow(
    numberLabel: String,
    title: String,
    arabicName: String,
    subtitle: String,
    isSelected: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    rowTag: String,
    buttonTag: String,
    language: AppLanguage,
    onClick: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(rowTag),
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = numberLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = arabicName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onClick,
                modifier = Modifier.testTag(buttonTag)
            ) {
                when {
                    isBuffering -> CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                    isPlaying -> Icon(
                        imageVector = Icons.Default.Pause,
                        contentDescription = if (isBn) "বিরতি দিন" else "Pause",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    else -> Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = if (isBn) "চালান" else "Play",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun formatAudioTime(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

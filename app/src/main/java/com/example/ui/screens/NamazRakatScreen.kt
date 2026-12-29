package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.AppLanguage
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono

enum class RakatType {
    FARD,
    WAJIB,
    SUNNAH_MUAKKADAH,
    SUNNAH_GHAIR_MUAKKADAH,
    NAFL,
    SPECIAL
}

data class RakatStep(
    val countLabelEn: String,
    val countLabelBn: String,
    val labelEn: String,
    val labelBn: String,
    val type: RakatType
)

data class PrayerRakatInfo(
    val id: String,
    val nameEn: String,
    val nameBn: String,
    val arabicName: String,
    val totalLabelEn: String,
    val totalLabelBn: String,
    val isDailyFive: Boolean,
    val steps: List<RakatStep>,
    val noteEn: String? = null,
    val noteBn: String? = null
)

private object NamazRakatData {
    val allPrayers: List<PrayerRakatInfo> = listOf(
        PrayerRakatInfo(
            id = "fajr",
            nameEn = "Fajr",
            nameBn = "ফজর",
            arabicName = "الفجر",
            totalLabelEn = "4 Rakats",
            totalLabelBn = "৪ রাকাত",
            isDailyFive = true,
            steps = listOf(
                RakatStep("2", "২", "Sunnah Muakkadah", "সুন্নাতে মুয়াক্কাদাহ", RakatType.SUNNAH_MUAKKADAH),
                RakatStep("2", "২", "Fard", "ফরজ", RakatType.FARD)
            )
        ),
        PrayerRakatInfo(
            id = "dhuhr",
            nameEn = "Dhuhr",
            nameBn = "যোহর",
            arabicName = "الظهر",
            totalLabelEn = "12 Rakats",
            totalLabelBn = "১২ রাকাত",
            isDailyFive = true,
            steps = listOf(
                RakatStep("4", "৪", "Sunnah Muakkadah (before)", "সুন্নাতে মুয়াক্কাদাহ (পূর্বে)", RakatType.SUNNAH_MUAKKADAH),
                RakatStep("4", "৪", "Fard", "ফরজ", RakatType.FARD),
                RakatStep("2", "২", "Sunnah Muakkadah (after)", "সুন্নাতে মুয়াক্কাদাহ (পরে)", RakatType.SUNNAH_MUAKKADAH),
                RakatStep("2", "২", "Nafl", "নফল", RakatType.NAFL)
            )
        ),
        PrayerRakatInfo(
            id = "asr",
            nameEn = "Asr",
            nameBn = "আসর",
            arabicName = "العصر",
            totalLabelEn = "8 Rakats",
            totalLabelBn = "৮ রাকাত",
            isDailyFive = true,
            steps = listOf(
                RakatStep("4", "৪", "Sunnah Ghair Muakkadah", "সুন্নাতে গাইরে মুয়াক্কাদাহ", RakatType.SUNNAH_GHAIR_MUAKKADAH),
                RakatStep("4", "৪", "Fard", "ফরজ", RakatType.FARD)
            )
        ),
        PrayerRakatInfo(
            id = "maghrib",
            nameEn = "Maghrib",
            nameBn = "মাগরিব",
            arabicName = "المغرب",
            totalLabelEn = "7 Rakats",
            totalLabelBn = "৭ রাকাত",
            isDailyFive = true,
            steps = listOf(
                RakatStep("3", "৩", "Fard", "ফরজ", RakatType.FARD),
                RakatStep("2", "২", "Sunnah Muakkadah", "সুন্নাতে মুয়াক্কাদাহ", RakatType.SUNNAH_MUAKKADAH),
                RakatStep("2", "২", "Nafl", "নফল", RakatType.NAFL)
            )
        ),
        PrayerRakatInfo(
            id = "isha",
            nameEn = "Isha",
            nameBn = "ইশা",
            arabicName = "العشاء",
            totalLabelEn = "17 Rakats",
            totalLabelBn = "১৭ রাকাত",
            isDailyFive = true,
            steps = listOf(
                RakatStep("4", "৪", "Sunnah Ghair Muakkadah (before)", "সুন্নাতে গাইরে মুয়াক্কাদাহ (পূর্বে)", RakatType.SUNNAH_GHAIR_MUAKKADAH),
                RakatStep("4", "৪", "Fard", "ফরজ", RakatType.FARD),
                RakatStep("2", "২", "Sunnah Muakkadah (after)", "সুন্নাতে মুয়াক্কাদাহ (পরে)", RakatType.SUNNAH_MUAKKADAH),
                RakatStep("2", "২", "Nafl", "নফল", RakatType.NAFL),
                RakatStep("3", "৩", "Witr (Wajib)", "বিতর (ওয়াজিব)", RakatType.WAJIB),
                RakatStep("2", "২", "Nafl (after Witr)", "নফল (বিতরের পর)", RakatType.NAFL)
            )
        ),
        PrayerRakatInfo(
            id = "jumuah",
            nameEn = "Jumu'ah (Friday)",
            nameBn = "জুমুআ (শুক্রবার)",
            arabicName = "الجمعة",
            totalLabelEn = "14 Rakats",
            totalLabelBn = "১৪ রাকাত",
            isDailyFive = false,
            steps = listOf(
                RakatStep("4", "৪", "Sunnah Muakkadah (before Khutbah)", "সুন্নাতে মুয়াক্কাদাহ (খুতবার আগে)", RakatType.SUNNAH_MUAKKADAH),
                RakatStep("2", "২", "Fard (in congregation)", "ফরজ (জামাতে)", RakatType.FARD),
                RakatStep("4", "৪", "Sunnah Muakkadah (after)", "সুন্নাতে মুয়াক্কাদাহ (পরে)", RakatType.SUNNAH_MUAKKADAH),
                RakatStep("2", "২", "Sunnah (after)", "সুন্নাত (পরে)", RakatType.SUNNAH_GHAIR_MUAKKADAH),
                RakatStep("2", "২", "Nafl", "নফল", RakatType.NAFL)
            ),
            noteEn = "Replaces Dhuhr prayer on Fridays.",
            noteBn = "শুক্রবারে যোহরের পরিবর্তে জুমুআ আদায় করতে হয়।"
        ),
        PrayerRakatInfo(
            id = "tarawih",
            nameEn = "Tarawih (Ramadan)",
            nameBn = "তারাবীহ (রমজান)",
            arabicName = "التراويح",
            totalLabelEn = "20 Rakats",
            totalLabelBn = "২০ রাকাত",
            isDailyFive = false,
            steps = listOf(
                RakatStep("20", "২০", "Sunnah Muakkadah (2×10)", "সুন্নাতে মুয়াক্কাদাহ (২×১০)", RakatType.SUNNAH_MUAKKADAH)
            ),
            noteEn = "Prayed after Isha Sunnah/Nafl and before Witr during Ramadan.",
            noteBn = "রমজানে ইশার সুন্নাত/নফলের পর এবং বিতরের আগে ২ রাকাত করে আদায় করা হয়।"
        ),
        PrayerRakatInfo(
            id = "tahajjud",
            nameEn = "Tahajjud",
            nameBn = "তাহাজ্জুদ",
            arabicName = "التهجد",
            totalLabelEn = "2–8+ Rakats",
            totalLabelBn = "২–৮+ রাকাত",
            isDailyFive = false,
            steps = listOf(
                RakatStep("2–8+", "২–৮+", "Nafl (in sets of 2)", "নফল (২ রাকাত করে)", RakatType.NAFL)
            ),
            noteEn = "Best offered in the last third of the night before Fajr.",
            noteBn = "রাতের শেষ তৃতীয়াংশে ফজরের আগে আদায় করা উত্তম।"
        ),
        PrayerRakatInfo(
            id = "ishraq_chasht",
            nameEn = "Ishraq & Chasht (Duha)",
            nameBn = "ইশরাক ও চাশত (দুহা)",
            arabicName = "الضحى",
            totalLabelEn = "2–12 Rakats",
            totalLabelBn = "২–১২ রাকাত",
            isDailyFive = false,
            steps = listOf(
                RakatStep("2–4", "২–৪", "Ishraq (Nafl)", "ইশরাক (নফল)", RakatType.NAFL),
                RakatStep("4–8", "৪–৮", "Chasht / Duha (Nafl)", "চাশত / দুহা (নফল)", RakatType.NAFL)
            ),
            noteEn = "Offered about 15–20 minutes after sunrise until shortly before zenith.",
            noteBn = "সূর্যোদয়ের প্রায় ১৫–২০ মিনিট পর থেকে যাওয়ালের আগ পর্যন্ত পড়া যায়।"
        ),
        PrayerRakatInfo(
            id = "eid",
            nameEn = "Eid-ul-Fitr & Eid-ul-Adha",
            nameBn = "ঈদুল ফিতর ও ঈদুল আযহা",
            arabicName = "العيد",
            totalLabelEn = "2 Rakats",
            totalLabelBn = "২ রাকাত",
            isDailyFive = false,
            steps = listOf(
                RakatStep("2", "২", "Wajib (with 6 extra Takbirs)", "ওয়াজিব (৬টি অতিরিক্ত তাকবীরসহ)", RakatType.WAJIB)
            )
        ),
        PrayerRakatInfo(
            id = "janazah",
            nameEn = "Janazah (Funeral)",
            nameBn = "জানাযার নামাজ",
            arabicName = "الجنازة",
            totalLabelEn = "4 Takbirs",
            totalLabelBn = "৪ তাকবীর",
            isDailyFive = false,
            steps = listOf(
                RakatStep("4", "৪", "Fard-e-Kifayah (standing only)", "ফরজে কিফায়া (রুকু-সিজদা নেই)", RakatType.SPECIAL)
            )
        )
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NamazRakatScreen(language: AppLanguage) {
    val isBn = language == AppLanguage.BENGALI
    var filter by remember { mutableStateOf("ALL") }

    val prayers = remember(filter) {
        when (filter) {
            "DAILY" -> NamazRakatData.allPrayers.filter { it.isDailyFive }
            "SPECIAL" -> NamazRakatData.allPrayers.filter { !it.isDailyFive }
            else -> NamazRakatData.allPrayers
        }
    }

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
                        imageVector = Icons.Default.FormatListNumbered,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isBn) "নামাজের রাকাত" else "Namaz Rakats",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isBn) "ফরজ, সুন্নাত, ওয়াজিব ও নফল রাকাত" else "Fard, Sunnah, Wajib & Nafl guide",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    label = if (isBn) "হানাফি" else "Hanafi",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // Daily Totals Summary Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Mosque,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isBn) "দৈনিক ৫ ওয়াক্ত মোট হিসাব (৪৮ রাকাত)" else "Daily 5 Prayers Summary (48 Rakats)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryChip(if (isBn) "১৭ ফরজ" else "17 Fard", RakatType.FARD)
                        SummaryChip(if (isBn) "৩ ওয়াজিব" else "3 Wajib", RakatType.WAJIB)
                        SummaryChip(if (isBn) "১২ সুন্নাতে মুয়াক্কাদাহ" else "12 Sunnah Muakkadah", RakatType.SUNNAH_MUAKKADAH)
                        SummaryChip(if (isBn) "৮ গাইরে মুয়াক্কাদাহ" else "8 Ghair Muakkadah", RakatType.SUNNAH_GHAIR_MUAKKADAH)
                        SummaryChip(if (isBn) "৮ নফল" else "8 Nafl", RakatType.NAFL)
                    }
                }
            }
        }

        // Filter Chips
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == "ALL",
                    onClick = { filter = "ALL" },
                    label = { Text(if (isBn) "সবগুলো" else "All") },
                    modifier = Modifier.testTag("rakat_filter_all")
                )
                FilterChip(
                    selected = filter == "DAILY",
                    onClick = { filter = "DAILY" },
                    label = { Text(if (isBn) "৫ ওয়াক্ত" else "Daily 5") },
                    modifier = Modifier.testTag("rakat_filter_daily")
                )
                FilterChip(
                    selected = filter == "SPECIAL",
                    onClick = { filter = "SPECIAL" },
                    label = { Text(if (isBn) "জুমুআ ও বিশেষ" else "Jumu'ah & Special") },
                    modifier = Modifier.testTag("rakat_filter_special")
                )
            }
        }

        // Prayer Rakat Cards
        items(prayers, key = { it.id }) { info ->
            PrayerRakatCard(info = info, language = language)
        }

        // Legend Footer
        item {
            SectionCard {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isBn) {
                            "নোট: এটি প্রচলিত হানাফি ফিকহ অনুযায়ী রাকাতের তালিকা। অন্য মাযহাবে কিছু সুন্নাত ও বিতরের রাকাত ভিন্ন হতে পারে।"
                        } else {
                            "Note: Listed in order of performance based on the standard Hanafi breakdown. Sunnah and Witr counts may vary slightly by school of thought."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PrayerRakatCard(
    info: PrayerRakatInfo,
    language: AppLanguage
) {
    val isBn = language == AppLanguage.BENGALI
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
                    Text(
                        text = if (isBn) info.nameBn else info.nameEn,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = info.arabicName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusPill(
                    label = if (isBn) info.totalLabelBn else info.totalLabelEn,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            HorizontalDivider()

            info.steps.forEach { step ->
                val (bg, fg) = rakatBadgeColors(step.type)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            modifier = Modifier.size(width = 44.dp, height = 34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (isBn) step.countLabelBn else step.countLabelEn,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = fg
                                )
                            }
                        }
                        Text(
                            text = if (isBn) step.labelBn else step.labelEn,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = bg
                    ) {
                        Text(
                            text = shortTypeLabel(step.type, isBn),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            val note = if (isBn) info.noteBn else info.noteEn
            if (!note.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SummaryChip(label: String, type: RakatType) {
    val (bg, fg) = rakatBadgeColors(type)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun rakatBadgeColors(type: RakatType): Pair<Color, Color> = when (type) {
    RakatType.FARD -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    RakatType.WAJIB -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    RakatType.SUNNAH_MUAKKADAH -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    RakatType.SUNNAH_GHAIR_MUAKKADAH -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    RakatType.NAFL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    RakatType.SPECIAL -> MaterialTheme.colorScheme.inverseSurface to MaterialTheme.colorScheme.inverseOnSurface
}

private fun shortTypeLabel(type: RakatType, isBn: Boolean): String = when (type) {
    RakatType.FARD -> if (isBn) "ফরজ" else "Fard"
    RakatType.WAJIB -> if (isBn) "ওয়াজিব" else "Wajib"
    RakatType.SUNNAH_MUAKKADAH -> if (isBn) "সুন্নাত (মু.)" else "Sunnah"
    RakatType.SUNNAH_GHAIR_MUAKKADAH -> if (isBn) "গাইরে মু." else "Optional"
    RakatType.NAFL -> if (isBn) "নফল" else "Nafl"
    RakatType.SPECIAL -> if (isBn) "বিশেষ" else "Special"
}

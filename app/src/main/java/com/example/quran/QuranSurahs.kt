package com.example.quran

import com.example.data.db.AppLanguage
import java.util.Locale

data class QuranSurah(
    val number: Int,
    val arabicName: String,
    val englishName: String,
    val bengaliName: String,
    val ayahs: Int,
    val isMakki: Boolean
) {
    fun localizedName(lang: AppLanguage): String =
        if (lang == AppLanguage.BENGALI) bengaliName else englishName

    fun revelationLabel(lang: AppLanguage): String = when {
        lang == AppLanguage.BENGALI && isMakki -> "মাক্কী"
        lang == AppLanguage.BENGALI -> "মাদানী"
        isMakki -> "Makki"
        else -> "Madani"
    }
}

object QuranSurahs {
    val all: List<QuranSurah> = listOf(
        QuranSurah(1, "الفاتحة", "Al-Fatihah", "আল-ফাতিহা", 7, true),
        QuranSurah(2, "البقرة", "Al-Baqarah", "আল-বাকারা", 286, false),
        QuranSurah(3, "آل عمران", "Ali 'Imran", "আলে ইমরান", 200, false),
        QuranSurah(4, "النساء", "An-Nisa", "আন-নিসা", 176, false),
        QuranSurah(5, "المائدة", "Al-Ma'idah", "আল-মায়িদা", 120, false),
        QuranSurah(6, "الأنعام", "Al-An'am", "আল-আনআম", 165, true),
        QuranSurah(7, "الأعراف", "Al-A'raf", "আল-আরাফ", 206, true),
        QuranSurah(8, "الأنفال", "Al-Anfal", "আল-আনফাল", 75, false),
        QuranSurah(9, "التوبة", "At-Tawbah", "আত-তাওবাহ", 129, false),
        QuranSurah(10, "يونس", "Yunus", "ইউনুস", 109, true),
        QuranSurah(11, "هود", "Hud", "হুদ", 123, true),
        QuranSurah(12, "يوسف", "Yusuf", "ইউসুফ", 111, true),
        QuranSurah(13, "الرعد", "Ar-Ra'd", "আর-রাদ", 43, false),
        QuranSurah(14, "ابراهيم", "Ibrahim", "ইবরাহীম", 52, true),
        QuranSurah(15, "الحجر", "Al-Hijr", "আল-হিজর", 99, true),
        QuranSurah(16, "النحل", "An-Nahl", "আন-নাহল", 128, true),
        QuranSurah(17, "الإسراء", "Al-Isra", "আল-ইসরা", 111, true),
        QuranSurah(18, "الكهف", "Al-Kahf", "আল-কাহফ", 110, true),
        QuranSurah(19, "مريم", "Maryam", "মারইয়াম", 98, true),
        QuranSurah(20, "طه", "Ta-Ha", "ত্বোয়াহা", 135, true),
        QuranSurah(21, "الأنبياء", "Al-Anbiya", "আল-আম্বিয়া", 112, true),
        QuranSurah(22, "الحج", "Al-Hajj", "আল-হাজ্জ", 78, false),
        QuranSurah(23, "المؤمنون", "Al-Mu'minun", "আল-মুমিনুন", 118, true),
        QuranSurah(24, "النور", "An-Nur", "আন-নূর", 64, false),
        QuranSurah(25, "الفرقان", "Al-Furqan", "আল-ফুরকান", 77, true),
        QuranSurah(26, "الشعراء", "Ash-Shu'ara", "আশ-শুআরা", 227, true),
        QuranSurah(27, "النمل", "An-Naml", "আন-নামল", 93, true),
        QuranSurah(28, "القصص", "Al-Qasas", "আল-কাসাস", 88, true),
        QuranSurah(29, "العنكبوت", "Al-'Ankabut", "আল-আনকাবুত", 69, true),
        QuranSurah(30, "الروم", "Ar-Rum", "আর-রূম", 60, true),
        QuranSurah(31, "لقمان", "Luqman", "লুকমান", 34, true),
        QuranSurah(32, "السجدة", "As-Sajdah", "আস-সাজদাহ", 30, true),
        QuranSurah(33, "الأحزاب", "Al-Ahzab", "আল-আহযাব", 73, false),
        QuranSurah(34, "سبإ", "Saba", "সাবা", 54, true),
        QuranSurah(35, "فاطر", "Fatir", "ফাতির", 45, true),
        QuranSurah(36, "يس", "Ya-Sin", "ইয়াসীন", 83, true),
        QuranSurah(37, "الصافات", "As-Saffat", "আস-সাফফাত", 182, true),
        QuranSurah(38, "ص", "Sad", "সোয়াদ", 88, true),
        QuranSurah(39, "الزمر", "Az-Zumar", "আয-যুমার", 75, true),
        QuranSurah(40, "غافر", "Ghafir", "গাফির", 85, true),
        QuranSurah(41, "فصلت", "Fussilat", "ফুসসিলাত", 54, true),
        QuranSurah(42, "الشورى", "Ash-Shura", "আশ-শূরা", 53, true),
        QuranSurah(43, "الزخرف", "Az-Zukhruf", "আয-যুখরুফ", 89, true),
        QuranSurah(44, "الدخان", "Ad-Dukhan", "আদ-দুখান", 59, true),
        QuranSurah(45, "الجاثية", "Al-Jathiyah", "আল-জাসিয়া", 37, true),
        QuranSurah(46, "الأحقاف", "Al-Ahqaf", "আল-আহকাফ", 35, true),
        QuranSurah(47, "محمد", "Muhammad", "মুহাম্মাদ", 38, false),
        QuranSurah(48, "الفتح", "Al-Fath", "আল-ফাতহ", 29, false),
        QuranSurah(49, "الحجرات", "Al-Hujurat", "আল-হুজুরাত", 18, false),
        QuranSurah(50, "ق", "Qaf", "ক্বাফ", 45, true),
        QuranSurah(51, "الذاريات", "Adh-Dhariyat", "আয-যারিয়াত", 60, true),
        QuranSurah(52, "الطور", "At-Tur", "আত-তূর", 49, true),
        QuranSurah(53, "النجم", "An-Najm", "আন-নাজম", 62, true),
        QuranSurah(54, "القمر", "Al-Qamar", "আল-ক্বামার", 55, true),
        QuranSurah(55, "الرحمن", "Ar-Rahman", "আর-রাহমান", 78, false),
        QuranSurah(56, "الواقعة", "Al-Waqi'ah", "আল-ওয়াকিয়াহ", 96, true),
        QuranSurah(57, "الحديد", "Al-Hadid", "আল-হাদীদ", 29, false),
        QuranSurah(58, "المجادلة", "Al-Mujadila", "আল-মুজাদালা", 22, false),
        QuranSurah(59, "الحشر", "Al-Hashr", "আল-হাশর", 24, false),
        QuranSurah(60, "الممتحنة", "Al-Mumtahanah", "আল-মুমতাহিনা", 13, false),
        QuranSurah(61, "الصف", "As-Saff", "আস-সাফ", 14, false),
        QuranSurah(62, "الجمعة", "Al-Jumu'ah", "আল-জুমুআহ", 11, false),
        QuranSurah(63, "المنافقون", "Al-Munafiqun", "আল-মুনাফিকুন", 11, false),
        QuranSurah(64, "التغابن", "At-Taghabun", "আত-তাগাবুন", 18, false),
        QuranSurah(65, "الطلاق", "At-Talaq", "আত-ত্বালাক", 12, false),
        QuranSurah(66, "التحريم", "At-Tahrim", "আত-তাহরীম", 12, false),
        QuranSurah(67, "الملك", "Al-Mulk", "আল-মুলক", 30, true),
        QuranSurah(68, "القلم", "Al-Qalam", "আল-ক্বালাম", 52, true),
        QuranSurah(69, "الحاقة", "Al-Haqqah", "আল-হাক্কাহ", 52, true),
        QuranSurah(70, "المعارج", "Al-Ma'arij", "আল-মাআরিজ", 44, true),
        QuranSurah(71, "نوح", "Nuh", "নূহ", 28, true),
        QuranSurah(72, "الجن", "Al-Jinn", "আল-জিন", 28, true),
        QuranSurah(73, "المزمل", "Al-Muzzammil", "আল-মুযযাম্মিল", 20, true),
        QuranSurah(74, "المدثر", "Al-Muddaththir", "আল-মুদ্দাসসির", 56, true),
        QuranSurah(75, "القيامة", "Al-Qiyamah", "আল-ক্বিয়ামাহ", 40, true),
        QuranSurah(76, "الانسان", "Al-Insan", "আল-ইনসান", 31, false),
        QuranSurah(77, "المرسلات", "Al-Mursalat", "আল-মুরসালাত", 50, true),
        QuranSurah(78, "النبإ", "An-Naba", "আন-নাবা", 40, true),
        QuranSurah(79, "النازعات", "An-Nazi'at", "আন-নাযিয়াত", 46, true),
        QuranSurah(80, "عبس", "'Abasa", "আবাসা", 42, true),
        QuranSurah(81, "التكوير", "At-Takwir", "আত-তাকভীর", 29, true),
        QuranSurah(82, "الإنفطار", "Al-Infitar", "আল-ইনফিতার", 19, true),
        QuranSurah(83, "المطففين", "Al-Mutaffifin", "আল-মুতাফফিফীন", 36, true),
        QuranSurah(84, "الإنشقاق", "Al-Inshiqaq", "আল-ইনশিকাক", 25, true),
        QuranSurah(85, "البروج", "Al-Buruj", "আল-বুরুজ", 22, true),
        QuranSurah(86, "الطارق", "At-Tariq", "আত-তারিক", 17, true),
        QuranSurah(87, "الأعلى", "Al-A'la", "আল-আলা", 19, true),
        QuranSurah(88, "الغاشية", "Al-Ghashiyah", "আল-গাশিয়াহ", 26, true),
        QuranSurah(89, "الفجر", "Al-Fajr", "আল-ফজর", 30, true),
        QuranSurah(90, "البلد", "Al-Balad", "আল-বালাদ", 20, true),
        QuranSurah(91, "الشمس", "Ash-Shams", "আশ-শামস", 15, true),
        QuranSurah(92, "الليل", "Al-Layl", "আল-লাইল", 21, true),
        QuranSurah(93, "الضحى", "Ad-Duhaa", "আদ-দুহা", 11, true),
        QuranSurah(94, "الشرح", "Ash-Sharh", "আশ-শারহ", 8, true),
        QuranSurah(95, "التين", "At-Tin", "আত-তীন", 8, true),
        QuranSurah(96, "العلق", "Al-'Alaq", "আল-আলাক", 19, true),
        QuranSurah(97, "القدر", "Al-Qadr", "আল-ক্বাদর", 5, true),
        QuranSurah(98, "البينة", "Al-Bayyinah", "আল-বাইয়্যিনাহ", 8, false),
        QuranSurah(99, "الزلزلة", "Az-Zalzalah", "আয-যালযালাহ", 8, false),
        QuranSurah(100, "العاديات", "Al-'Adiyat", "আল-আদিয়াত", 11, true),
        QuranSurah(101, "القارعة", "Al-Qari'ah", "আল-ক্বারিআহ", 11, true),
        QuranSurah(102, "التكاثر", "At-Takathur", "আত-তাকাসুর", 8, true),
        QuranSurah(103, "العصر", "Al-'Asr", "আল-আসর", 3, true),
        QuranSurah(104, "الهمزة", "Al-Humazah", "আল-হুমাযাহ", 9, true),
        QuranSurah(105, "الفيل", "Al-Fil", "আল-ফীল", 5, true),
        QuranSurah(106, "قريش", "Quraysh", "কুরাইশ", 4, true),
        QuranSurah(107, "الماعون", "Al-Ma'un", "আল-মাউন", 7, true),
        QuranSurah(108, "الكوثر", "Al-Kawthar", "আল-কাউসার", 3, true),
        QuranSurah(109, "الكافرون", "Al-Kafirun", "আল-কাফিরুন", 6, true),
        QuranSurah(110, "النصر", "An-Nasr", "আন-নাসর", 3, false),
        QuranSurah(111, "المسد", "Al-Masad", "আল-মাসাদ", 5, true),
        QuranSurah(112, "الإخلاص", "Al-Ikhlas", "আল-ইখলাস", 4, true),
        QuranSurah(113, "الفلق", "Al-Falaq", "আল-ফালাক", 5, true),
        QuranSurah(114, "الناس", "An-Nas", "আন-নাস", 6, true)
    )

    fun byNumber(number: Int): QuranSurah =
        all.firstOrNull { it.number == number } ?: all.first()

    fun surahUrl(reciter: QuranReciter, surahNumber: Int): String {
        val padded = String.format(Locale.US, "%03d", surahNumber.coerceIn(1, 114))
        return "${reciter.surahBaseUrl}$padded.mp3"
    }

    fun fallbackSurahUrl(reciter: QuranReciter, surahNumber: Int): String {
        val padded = String.format(Locale.US, "%03d", surahNumber.coerceIn(1, 114))
        return "${reciter.surahFallbackBaseUrl}$padded.mp3"
    }
}

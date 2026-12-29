package com.example.quran

import android.content.Context
import com.example.data.db.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class QuranPara(
    val number: Int,
    val arabicName: String,
    val englishName: String,
    val bengaliName: String,
    val rangeEn: String,
    val rangeBn: String
) {
    fun localizedName(lang: AppLanguage): String =
        if (lang == AppLanguage.BENGALI) bengaliName else englishName

    fun localizedRange(lang: AppLanguage): String =
        if (lang == AppLanguage.BENGALI) rangeBn else rangeEn
}

data class QuranReciter(
    val id: String,
    val nameEn: String,
    val nameBn: String,
    val archiveItemIds: List<String>,
    val surahBaseUrl: String,
    val surahFallbackBaseUrl: String
) {
    fun localizedName(lang: AppLanguage): String =
        if (lang == AppLanguage.BENGALI) nameBn else nameEn
}

object QuranCatalog {

    val reciters: List<QuranReciter> = listOf(
        QuranReciter(
            id = "yasser",
            nameEn = "Yasser Al-Dosari",
            nameBn = "ইয়াসির আল-দাওসারী",
            archiveItemIds = listOf("YasserAlDosariPerJuz"),
            surahBaseUrl = "https://server11.mp3quran.net/yasser/",
            surahFallbackBaseUrl = "https://download.quranicaudio.com/quran/yasser_ad-dussary/"
        ),
        QuranReciter(
            id = "alafasy",
            nameEn = "Mishary Alafasy",
            nameBn = "মিশারী আল-আফাসী",
            archiveItemIds = listOf("misyarirasyidperjuz", "MisharyRasyidPerJuz_201611"),
            surahBaseUrl = "https://server8.mp3quran.net/afs/",
            surahFallbackBaseUrl = "https://download.quranicaudio.com/quran/mishaari_raashid_al_3afaasee/"
        ),
        QuranReciter(
            id = "sudais",
            nameEn = "Abdur-Rahman As-Sudais",
            nameBn = "আব্দুর রহমান আস-সুদাইস",
            archiveItemIds = listOf("AbdurrahmanSudaisPerJuz"),
            surahBaseUrl = "https://server11.mp3quran.net/sds/",
            surahFallbackBaseUrl = "https://download.quranicaudio.com/quran/abdurrahmaan_as-sudays/"
        )
    )

    fun reciterById(id: String): QuranReciter =
        reciters.firstOrNull { it.id == id } ?: reciters.first()

    val paras: List<QuranPara> = listOf(
        QuranPara(1, "الم", "Alif Lam Meem", "আলিফ-লাম-মীম", "Al-Fatihah 1:1 – Al-Baqarah 2:141", "আল-ফাতিহা ১:১ – আল-বাকারা ২:১৪১"),
        QuranPara(2, "سَيَقُولُ", "Sayaqool", "সায়াকুলু", "Al-Baqarah 2:142 – Al-Baqarah 2:252", "আল-বাকারা ২:১৪২ – আল-বাকারা ২:২৫২"),
        QuranPara(3, "تِلْكَ الرُّسُلُ", "Tilkal Rusul", "তিলকার রুসুল", "Al-Baqarah 2:253 – Ali 'Imran 3:92", "আল-বাকারা ২:২৫৩ – আলে ইমরান ৩:৯২"),
        QuranPara(4, "لَنْ تَنَالُوا", "Lan Tanaloo", "লান তানালু", "Ali 'Imran 3:93 – An-Nisa 4:23", "আলে ইমরান ৩:৯৩ – আন-নিসা ৪:২৩"),
        QuranPara(5, "وَالْمُحْصَنَاتُ", "Wal Muhsanat", "ওয়াল মুহসানাত", "An-Nisa 4:24 – An-Nisa 4:147", "আন-নিসা ৪:২৪ – আন-নিসা ৪:১৪৭"),
        QuranPara(6, "لَا يُحِبُّ اللَّهُ", "La Yuhibbullah", "লা ইউহিব্বুল্লাহ", "An-Nisa 4:148 – Al-Ma'idah 5:81", "আন-নিসা ৪:১৪৮ – আল-মায়িদা ৫:৮১"),
        QuranPara(7, "وَإِذَا سَمِعُوا", "Wa Iza Sami'oo", "ওয়া ইযা সামিঊ", "Al-Ma'idah 5:82 – Al-An'am 6:110", "আল-মায়িদা ৫:৮২ – আল-আনআম ৬:১১০"),
        QuranPara(8, "وَلَوْ أَنَّنَا", "Wa Lau Annana", "ওয়া লাও আন্নানা", "Al-An'am 6:111 – Al-A'raf 7:87", "আল-আনআম ৬:১১১ – আল-আরাফ ৭:৮৭"),
        QuranPara(9, "قَالَ الْمَلَأُ", "Qalal Mala'u", "ক্বালাল মালাউ", "Al-A'raf 7:88 – Al-Anfal 8:40", "আল-আরাফ ৭:৮৮ – আল-আনফাল ৮:৪০"),
        QuranPara(10, "وَاعْلَمُوا", "Wa A'lamoo", "ওয়ালামু", "Al-Anfal 8:41 – At-Tawbah 9:92", "আল-আনফাল ৮:৪১ – আত-তাওবাহ ৯:৯২"),
        QuranPara(11, "يَعْتَذِرُونَ", "Ya'taziroon", "ইয়াতাযিরুন", "At-Tawbah 9:93 – Hud 11:5", "আত-তাওবাহ ৯:৯৩ – হুদ ১১:৫"),
        QuranPara(12, "وَمَا مِنْ دَابَّةٍ", "Wa Ma Min Dabbah", "ওয়া মা মিন দাব্বাহ", "Hud 11:6 – Yusuf 12:52", "হুদ ১১:৬ – ইউসুফ ১২:৫২"),
        QuranPara(13, "وَمَا أُبَرِّئُ", "Wa Ma Ubarri'u", "ওয়া মা উবাররিউ", "Yusuf 12:53 – Ibrahim 14:52", "ইউসুফ ১২:৫৩ – ইবরাহীম ১৪:৫২"),
        QuranPara(14, "رُبَمَا", "Rubama", "রুবামা", "Al-Hijr 15:1 – An-Nahl 16:128", "আল-হিজর ১৫:১ – আন-নাহল ১৬:১২৮"),
        QuranPara(15, "سُبْحَانَ الَّذِي", "Subhanallazi", "সুবহানাল্লাযী", "Al-Isra 17:1 – Al-Kahf 18:74", "আল-ইসরা ১৭:১ – আল-কাহফ ১৮:৭৪"),
        QuranPara(16, "قَالَ أَلَمْ", "Qal Alam", "ক্বালা আলাম", "Al-Kahf 18:75 – Ta-Ha 20:135", "আল-কাহফ ১৮:৭৫ – ত্বোয়াহা ২০:১৩৫"),
        QuranPara(17, "اقْتَرَبَ لِلنَّاسِ", "Iqtaraba", "ইক্বতারাবা", "Al-Anbiya 21:1 – Al-Hajj 22:78", "আল-আম্বিয়া ২১:১ – আল-হাজ্জ ২২:৭৮"),
        QuranPara(18, "قَدْ أَفْلَحَ", "Qad Aflaha", "ক্বাদ আফলাহা", "Al-Mu'minun 23:1 – Al-Furqan 25:20", "আল-মুমিনুন ২৩:১ – আল-ফুরকান ২৫:২০"),
        QuranPara(19, "وَقَالَ الَّذِينَ", "Wa Qalallazina", "ওয়া ক্বালাল্লাযীনা", "Al-Furqan 25:21 – An-Naml 27:55", "আল-ফুরকান ২৫:২১ – আন-নামল ২৭:৫৫"),
        QuranPara(20, "أَمَّنْ خَلَقَ", "Amman Khalaqa", "আম্মান খালাক্বা", "An-Naml 27:56 – Al-'Ankabut 29:45", "আন-নামল ২৭:৫৬ – আল-আনকাবুত ২৯:৪৫"),
        QuranPara(21, "اتْلُ مَا أُوحِيَ", "Utlu Ma Oohiya", "উতলু মা উহিয়া", "Al-'Ankabut 29:46 – Al-Ahzab 33:30", "আল-আনকাবুত ২৯:৪৬ – আল-আহযাব ৩৩:৩০"),
        QuranPara(22, "وَمَنْ يَقْنُتْ", "Wa Man Yaqnut", "ওয়া মাইঁ ইয়াক্বনুত", "Al-Ahzab 33:31 – Ya-Sin 36:27", "আল-আহযাব ৩৩:৩১ – ইয়াসীন ৩৬:২৭"),
        QuranPara(23, "وَمَا لِيَ", "Wa Mali", "ওয়া মালিয়া", "Ya-Sin 36:28 – Az-Zumar 39:31", "ইয়াসীন ৩৬:২৮ – আয-যুমার ৩৯:৩১"),
        QuranPara(24, "فَمَنْ أَظْلَمُ", "Faman Azlamu", "ফামান আযলামু", "Az-Zumar 39:32 – Fussilat 41:46", "আয-যুমার ৩৯:৩২ – ফুসসিলাত ৪১:৪৬"),
        QuranPara(25, "إِلَيْهِ يُرَدُّ", "Ilaihi Yuraddu", "ইলাইহি ইউরাদ্দু", "Fussilat 41:47 – Al-Jathiyah 45:37", "ফুসসিলাত ৪১:৪৭ – আল-জাসিয়া ৪৫:৩৭"),
        QuranPara(26, "حم", "Ha Meem", "হা-মীম", "Al-Ahqaf 46:1 – Adh-Dhariyat 51:30", "আল-আহকাফ ৪৬:১ – আয-যারিয়াত ৫১:৩০"),
        QuranPara(27, "قَالَ فَمَا خَطْبُكُمْ", "Qala Fama Khatbukum", "ক্বালা ফামা খাত্ববুকুম", "Adh-Dhariyat 51:31 – Al-Hadid 57:29", "আয-যারিয়াত ৫১:৩১ – আল-হাদীদ ৫৭:২৯"),
        QuranPara(28, "قَدْ سَمِعَ اللَّهُ", "Qad Sami'allah", "ক্বাদ সামিআল্লাহ", "Al-Mujadila 58:1 – At-Tahrim 66:12", "আল-মুজাদালা ৫৮:১ – আত-তাহরীম ৬৬:১২"),
        QuranPara(29, "تَبَارَكَ الَّذِي", "Tabarakallazi", "তাবারাকাল্লাযী", "Al-Mulk 67:1 – Al-Mursalat 77:50", "আল-মুলক ৬৭:১ – আল-মুরসালাত ৭৭:৫০"),
        QuranPara(30, "عَمَّ", "Amma Yatasa'aloon", "আম্মা ইয়াতাসায়ালুন", "An-Naba 78:1 – An-Nas 114:6", "আন-নাবা ৭৮:১ – আন-নাস ১১৪:৬")
    )

    fun paraByNumber(number: Int): QuranPara =
        paras.firstOrNull { it.number == number } ?: paras.first()
}

/**
 * Resolves real, verified direct HTTPS MP3 URLs for each of the 30 Paras (Juz 1–30)
 * by querying the public Internet Archive metadata API and caching the map locally.
 */
object QuranStreamResolver {
    private const val PREFS_NAME = "quran_stream_cache"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000

    private val mutex = Mutex()
    private val memoryCache = mutableMapOf<String, Map<Int, String>>()

    suspend fun resolveParaUrl(
        context: Context,
        reciterId: String,
        paraNumber: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        val targetPara = paraNumber.coerceIn(1, 30)
        val reciter = QuranCatalog.reciterById(reciterId)

        val cached = getCachedMap(context, reciter.id)
        cached[targetPara]?.let { return@withContext Result.success(it) }

        val resolved = mutex.withLock {
            getCachedMap(context, reciter.id)[targetPara]?.let { return@withLock it }
            for (itemId in reciter.archiveItemIds) {
                val map = fetchArchiveJuzMap(itemId)
                if (map.isNotEmpty()) {
                    saveCachedMap(context, reciter.id, map)
                    map[targetPara]?.let { return@withLock it }
                }
            }
            null
        }

        if (resolved != null) {
            Result.success(resolved)
        } else {
            Result.failure(
                IllegalStateException("Unable to load Quran Para $targetPara audio. Please check your internet connection.")
            )
        }
    }

    internal fun parseArchiveMetadataJson(itemId: String, jsonBody: String): Map<Int, String> {
        val root = JSONObject(jsonBody)
        val files = root.optJSONArray("files") ?: return emptyMap()

        val mp3Names = mutableListOf<String>()
        for (i in 0 until files.length()) {
            val fileObj = files.optJSONObject(i) ?: continue
            val name = fileObj.optString("name").trim()
            if (name.isEmpty()) continue
            val format = fileObj.optString("format").lowercase(Locale.US)
            val isMp3 = name.lowercase(Locale.US).endsWith(".mp3") &&
                !name.lowercase(Locale.US).contains("64kb") ||
                (name.lowercase(Locale.US).endsWith(".mp3") && format.contains("mp3"))
            if (isMp3) {
                mp3Names.add(name)
            }
        }
        if (mp3Names.isEmpty()) return emptyMap()

        val byNumber = mutableMapOf<Int, String>()
        val numRegex = Regex("""(?:juz|para|juz_?|juz-?|part)?[\s_-]*0*([1-9]|[12]\d|30)(?!\d)""", RegexOption.IGNORE_CASE)

        val sortedNames = mp3Names.sorted()
        for (name in sortedNames) {
            val fileBase = name.substringAfterLast('/').substringBeforeLast('.')
            val match = Regex("""(?:juz|para|part)[\s_-]*0*([1-9]|[12]\d|30)(?!\d)""", RegexOption.IGNORE_CASE)
                .find(fileBase)
                ?: Regex("""^0*([1-9]|[12]\d|30)(?:\D|$)""").find(fileBase)
                ?: numRegex.find(fileBase)
            val num = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (num != null && num in 1..30 && !byNumber.containsKey(num)) {
                byNumber[num] = buildArchiveDownloadUrl(itemId, name)
            }
        }

        // Fallback: if filenames don't clearly embed 1..30 and count is exactly 30, map sequentially
        if (byNumber.size < 30 && sortedNames.size == 30) {
            sortedNames.forEachIndexed { idx, name ->
                val num = idx + 1
                if (!byNumber.containsKey(num)) {
                    byNumber[num] = buildArchiveDownloadUrl(itemId, name)
                }
            }
        }
        return byNumber
    }

    private fun buildArchiveDownloadUrl(itemId: String, fileName: String): String {
        val encodedPath = fileName.split('/').joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        return "https://archive.org/download/$itemId/$encodedPath"
    }

    private fun fetchArchiveJuzMap(itemId: String): Map<Int, String> {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL("https://archive.org/metadata/$itemId")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Dawat-e-Salah/1.0 Android")
            }
            if (connection.responseCode !in 200..299) {
                return emptyMap()
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parseArchiveMetadataJson(itemId, body)
        } catch (_: Exception) {
            emptyMap()
        } finally {
            connection?.disconnect()
        }
    }

    private fun getCachedMap(context: Context, reciterId: String): Map<Int, String> {
        memoryCache[reciterId]?.let { return it }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("map_$reciterId", null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { key ->
                    val para = key.toIntOrNull()
                    val url = json.optString(key)
                    if (para != null && para in 1..30 && url.startsWith("https://")) {
                        put(para, url)
                    }
                }
            }.also { if (it.isNotEmpty()) memoryCache[reciterId] = it }
        }.getOrDefault(emptyMap())
    }

    private fun saveCachedMap(context: Context, reciterId: String, map: Map<Int, String>) {
        if (map.isEmpty()) return
        memoryCache[reciterId] = map
        val json = JSONObject()
        map.forEach { (k, v) -> json.put(k.toString(), v) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("map_$reciterId", json.toString())
            .apply()
    }
}

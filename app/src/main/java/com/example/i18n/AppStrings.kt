package com.example.i18n

import com.example.data.db.AppLanguage
import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.PrayerName

object AppStrings {
    fun prayerName(
        prayer: PrayerName,
        lang: AppLanguage,
        isFridayJumuah: Boolean = false
    ): String = when (lang) {
        AppLanguage.BENGALI -> when {
            isFridayJumuah && prayer == PrayerName.DHUHR -> "জুমুআ"
            prayer == PrayerName.FAJR -> "ফজর"
            prayer == PrayerName.DHUHR -> "যোহর"
            prayer == PrayerName.ASR -> "আসর"
            prayer == PrayerName.MAGHRIB -> "মাগরিব"
            prayer == PrayerName.ISHA -> "ইশা"
            else -> ""
        }
        AppLanguage.ENGLISH -> when {
            isFridayJumuah && prayer == PrayerName.DHUHR -> "Jumu'ah"
            prayer == PrayerName.FAJR -> "Fajr"
            prayer == PrayerName.DHUHR -> "Dhuhr"
            prayer == PrayerName.ASR -> "Asr"
            prayer == PrayerName.MAGHRIB -> "Maghrib"
            prayer == PrayerName.ISHA -> "Isha"
            else -> ""
        }
    }

    fun calcMethodLabel(method: CalculationMethodOption): String = when (method) {
        CalculationMethodOption.KARACHI -> "University of Islamic Sciences, Karachi"
        CalculationMethodOption.MWL -> "Muslim World League (MWL)"
        CalculationMethodOption.ISNA -> "ISNA (North America)"
        CalculationMethodOption.EGYPTIAN -> "Egyptian General Authority"
        CalculationMethodOption.UMM_AL_QURA -> "Umm Al-Qura, Makkah"
        CalculationMethodOption.SINGAPORE -> "MUIS Singapore"
        CalculationMethodOption.DUBAI -> "Dubai / UAE"
        CalculationMethodOption.TURKEY -> "Diyanet, Turkey"
        CalculationMethodOption.TEHRAN -> "Institute of Geophysics, Tehran"
    }

    fun asrMethodLabel(method: AsrMethodOption, lang: AppLanguage): String = when (method) {
        AsrMethodOption.HANAFI -> if (lang == AppLanguage.BENGALI) "হানাফি (২× ছায়া)" else "Hanafi (2x Shadow)"
        AsrMethodOption.SHAFI -> if (lang == AppLanguage.BENGALI) "শাফেয়ী / স্ট্যান্ডার্ড (১× ছায়া)" else "Shafi / Standard (1x Shadow)"
    }
}

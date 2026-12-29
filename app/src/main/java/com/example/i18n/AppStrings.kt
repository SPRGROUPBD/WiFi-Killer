package com.example.i18n

import com.example.data.db.AppLanguage
import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.PrayerName
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WifiBand

object AppStrings {
    fun prayerName(prayer: PrayerName, lang: AppLanguage): String = when (lang) {
        AppLanguage.BENGALI -> when (prayer) {
            PrayerName.FAJR -> "ফজর"
            PrayerName.DHUHR -> "যোহর"
            PrayerName.ASR -> "আসর"
            PrayerName.MAGHRIB -> "মাগরিব"
            PrayerName.ISHA -> "ইশা"
        }
        AppLanguage.ENGLISH -> when (prayer) {
            PrayerName.FAJR -> "Fajr"
            PrayerName.DHUHR -> "Dhuhr"
            PrayerName.ASR -> "Asr"
            PrayerName.MAGHRIB -> "Maghrib"
            PrayerName.ISHA -> "Isha"
        }
    }

    fun prayerPossessiveBn(prayer: PrayerName): String = when (prayer) {
        PrayerName.FAJR -> "ফজরের"
        PrayerName.DHUHR -> "যোহরের"
        PrayerName.ASR -> "আসরের"
        PrayerName.MAGHRIB -> "মাগরিবের"
        PrayerName.ISHA -> "ইশার"
    }

    fun integrationLabel(type: RouterIntegrationType, lang: AppLanguage): String = when (type) {
        RouterIntegrationType.OPENWRT_UBUS -> if (lang == AppLanguage.BENGALI) "OpenWrt (ubus RPC)" else "OpenWrt (ubus RPC)"
        RouterIntegrationType.MIKROTIK_API -> if (lang == AppLanguage.BENGALI) "MikroTik (RouterOS API)" else "MikroTik (RouterOS API)"
        RouterIntegrationType.TPLINK_LOCAL -> if (lang == AppLanguage.BENGALI) "TP-Link (সমর্থিত মডেল)" else "TP-Link (Supported Local API)"
        RouterIntegrationType.CUSTOM_HTTP_API -> if (lang == AppLanguage.BENGALI) "কাস্টম রাউটার API / ব্রিজ" else "Custom Local Router API"
    }

    fun connectionStatusLabel(status: RouterConnectionStatus, lang: AppLanguage): String = when (lang) {
        AppLanguage.BENGALI -> when (status) {
            RouterConnectionStatus.NOT_CONFIGURED -> "সেটআপ বাকি"
            RouterConnectionStatus.CONNECTED -> "সংযুক্ত"
            RouterConnectionStatus.AUTH_FAILED -> "পাসওয়ার্ড ভুল"
            RouterConnectionStatus.UNREACHABLE -> "রাউটার পাওয়া যায়নি"
            RouterConnectionStatus.UNSUPPORTED -> "অসমর্থিত রাউটার"
            RouterConnectionStatus.UNKNOWN -> "অজানা অবস্থা"
        }
        AppLanguage.ENGLISH -> when (status) {
            RouterConnectionStatus.NOT_CONFIGURED -> "Not Configured"
            RouterConnectionStatus.CONNECTED -> "Connected"
            RouterConnectionStatus.AUTH_FAILED -> "Auth Failed"
            RouterConnectionStatus.UNREACHABLE -> "Unreachable"
            RouterConnectionStatus.UNSUPPORTED -> "Unsupported"
            RouterConnectionStatus.UNKNOWN -> "Unknown"
        }
    }

    fun bandLabel(band: WifiBand, lang: AppLanguage): String = when (band) {
        WifiBand.BAND_2_4_GHZ -> "2.4 GHz"
        WifiBand.BAND_5_GHZ -> "5 GHz"
        WifiBand.GUEST_WIFI -> if (lang == AppLanguage.BENGALI) "গেস্ট WiFi" else "Guest WiFi"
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

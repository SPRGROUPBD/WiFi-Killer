# WiFi Killer — Automatic Namaz Scheduler

**"Pray on Time. Stay Focused."**

WiFi Killer is an Android (API 26+) Jetpack Compose application that automatically calculates the five daily Islamic prayer times and turns **OFF** your home Wi-Fi router radio during Salah, then turns it back **ON** after your configured prayer duration.

Unlike phone-only blockers, WiFi Killer communicates directly with your local LAN router's wireless radio interface—without touching WAN connectivity or rebooting the router.

---

## Core Architecture

- **UI & Theme**: Jetpack Compose + Material 3 with Deep Emerald, Teal, and Gold palettes (Light & Dark modes) and full **English & বাংলা (Bengali)** localization.
- **Prayer Time Engine**: Astronomical calculation powered by `com.batoulapps.adhan` (`PrayerTimeEngine`), defaulting to **Kushtia, Bangladesh (`Asia/Dhaka`)**, with GPS (`ACCESS_COARSE_LOCATION`) and city presets, configurable calculation methods (Karachi, MWL, ISNA, Egyptian, Umm Al-Qura, etc.), Asr methods (Hanafi / Shafi), **direct manual prayer time editing** (Material 3 TimePicker with one-tap reset to auto), and 7-day forecast.
- **Modular Router Integration Engine**:
  - `OpenWrtUbusAdapter`: OpenWrt `/ubus` JSON-RPC (`session.login`, `system.board`, `network.wireless.status`, `uci.set`/`commit` + `network.reload`, post-toggle verification, and optional cron check).
  - `MikroTikRouterOsAdapter`: MikroTik RouterOS binary TCP/TLS API (`8728`/`8729`) supporting v6 & v7 wireless/wifi interfaces, verification, and autonomous `/system/scheduler` native scheduling.
  - `TpLinkLocalAdapter`: Documented legacy `userRpm` local HTTP support with honest compatibility checks rejecting unsupported encrypted/Tether-only firmware.
  - `CustomCompatibleApiAdapter`: Local LAN HTTP POST bridge support.
- **Persistence & Security**: Room Database (`routers`, `prayer_schedules`, `daily_prayer_times`, `automation_logs`, `app_settings`) + **Android Keystore AES-256-GCM** (`AndroidKeystoreCipher`) for router credentials.
- **Background Scheduling**: Hybrid architecture supporting **Router-Native Scheduling** (MikroTik `/system/scheduler` or OpenWrt cron when permitted) and **Android Background Scheduling** (`AlarmManager.setExactAndAllowWhileIdle` + `WorkManager` + `BootCompletedReceiver` for reboot, force-stop, and timezone resilience).
- **CI / Automated APK Build**: GitHub Actions workflow at `.github/workflows/build-apk.yml` builds and uploads the Debug APK on every push/manual run, and supports signed Release APKs via repository secrets.

---

## Building & Testing

```bash
# Run unit and Robolectric tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug
```

See `docs/ROUTER_COMPATIBILITY.md` for router setup details and `docs/RELEASE_BUILD.md` for release APK signing instructions.

package com.example.adhan

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.AppLanguage
import com.example.data.db.PrayerName
import com.example.i18n.AppStrings
import com.example.notifications.NotificationHelper
import com.example.quran.QuranPlaybackService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground mediaPlayback service that plays bundled res/raw/fajr.mp3 exclusively
 * for Fajr and res/raw/dhuhr_asr_maghrib_isha.mp3 for Dhuhr, Asr, Maghrib, and Isha,
 * with a notification Stop action.
 */
class AdhanPlaybackService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopPlaybackAndSelf()
                return START_NOT_STICKY
            }
            ACTION_PLAY -> {
                val prayerLabel = intent.getStringExtra(EXTRA_PRAYER_NAME).orEmpty().ifBlank { "Salah" }
                val langName = intent.getStringExtra(EXTRA_LANGUAGE)
                val lang = runCatching { AppLanguage.valueOf(langName.orEmpty()) }.getOrDefault(AppLanguage.BENGALI)
                startAdhanPlayback(prayerLabel, lang)
                return START_NOT_STICKY
            }
            else -> {
                stopPlaybackAndSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun startAdhanPlayback(prayerLabel: String, lang: AppLanguage) {
        QuranPlaybackService.stop(this)
        val displayPrayer = displayPrayerLabel(prayerLabel, lang)

        val title = if (lang == AppLanguage.BENGALI) {
            "আযান চলছে — $displayPrayer"
        } else {
            "Playing Adhan — $displayPrayer"
        }
        val body = if (lang == AppLanguage.BENGALI) {
            "নামাজের সময় হয়েছে। বন্ধ করতে নিচের বাটনে ট্যাপ করুন।"
        } else {
            "It is time for prayer. Tap Stop Adhan to silence playback."
        }
        val stopLabel = if (lang == AppLanguage.BENGALI) "আযান বন্ধ করুন" else "Stop Adhan"

        NotificationHelper(this).createChannels()

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AdhanPlaybackService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, NotificationHelper.CHANNEL_ADHAN)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(openPending)
            .addAction(R.drawable.ic_launcher_foreground, stopLabel, stopPending)
            .build()

        val fgStarted = runCatching {
            startForeground(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)

        if (!fgStarted) {
            stopPlaybackAndSelf()
            return
        }

        releaseMediaPlayer()
        acquireWakeLock()

        val started = runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                val audioRes = rawResForPrayer(prayerLabel)
                resources.openRawResourceFd(audioRes).use { afd ->
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
                setOnCompletionListener {
                    stopPlaybackAndSelf()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlaybackAndSelf()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _isPlaying.value = true
            _activePrayer.value = prayerLabel
            true
        }.getOrDefault(false)

        if (!started) {
            stopPlaybackAndSelf()
        }
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WiFiKiller:AdhanWakeLock").apply {
            setReferenceCounted(false)
            acquire(MAX_WAKELOCK_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun releaseMediaPlayer() {
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        }
        mediaPlayer = null
    }

    private fun stopPlaybackAndSelf() {
        releaseMediaPlayer()
        releaseWakeLock()
        _isPlaying.value = false
        _activePrayer.value = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        releaseMediaPlayer()
        releaseWakeLock()
        _isPlaying.value = false
        _activePrayer.value = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.example.adhan.ACTION_PLAY"
        const val ACTION_STOP = "com.example.adhan.ACTION_STOP"
        const val EXTRA_PRAYER_NAME = "extra_prayer_name"
        const val EXTRA_LANGUAGE = "extra_language"
        private const val NOTIFICATION_ID = 5001
        private const val MAX_WAKELOCK_MS = 5 * 60_000L

        private val _isPlaying = MutableStateFlow(false)
        val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

        private val _activePrayer = MutableStateFlow<String?>(null)
        val activePrayer: StateFlow<String?> = _activePrayer.asStateFlow()

        const val TEST_FAJR = "TEST_FAJR"
        const val TEST_REGULAR = "TEST_REGULAR"

        fun rawResForPrayer(prayerName: String): Int =
            if (prayerName.equals(PrayerName.FAJR.name, ignoreCase = true) ||
                prayerName.equals(TEST_FAJR, ignoreCase = true)
            ) {
                R.raw.fajr
            } else {
                R.raw.dhuhr_asr_maghrib_isha
            }

        fun audioLabelForPrayer(prayerName: String): String =
            if (rawResForPrayer(prayerName) == R.raw.fajr) {
                "fajr.mp3"
            } else {
                "dhuhr_asr_maghrib_isha.mp3"
            }

        fun displayPrayerLabel(prayerLabel: String, lang: AppLanguage): String =
            runCatching {
                AppStrings.prayerName(PrayerName.valueOf(prayerLabel), lang)
            }.getOrElse {
                when (prayerLabel) {
                    TEST_FAJR -> if (lang == AppLanguage.BENGALI) "ফজর টেস্ট" else "Fajr Test"
                    TEST_REGULAR -> if (lang == AppLanguage.BENGALI) "যোহর–ইশা টেস্ট" else "Dhuhr–Isha Test"
                    "TEST" -> if (lang == AppLanguage.BENGALI) "টেস্ট" else "Test"
                    else -> prayerLabel
                }
            }

        fun play(context: Context, prayerName: String, language: AppLanguage) {
            val intent = Intent(context, AdhanPlaybackService::class.java).apply {
                action = ACTION_PLAY
                putExtra(EXTRA_PRAYER_NAME, prayerName)
                putExtra(EXTRA_LANGUAGE, language.name)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AdhanPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }
            _isPlaying.value = false
            _activePrayer.value = null
        }
    }
}

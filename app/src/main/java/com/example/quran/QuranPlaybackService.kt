package com.example.quran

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
import com.example.adhan.AdhanPlaybackService
import com.example.data.db.AppLanguage
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class QuranPlayMode {
    PARA,
    SURAH
}

data class QuranPlaybackState(
    val mode: QuranPlayMode = QuranPlayMode.PARA,
    val activePara: Int? = null,
    val activeSurah: Int? = null,
    val activeReciterId: String = QuranCatalog.reciters.first().id,
    val isBuffering: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatCurrent: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Foreground mediaPlayback service that streams all 30 Paras (Juz 1–30) and all
 * 114 Surahs of the Holy Quran with notification Prev / Play-Pause / Next / Stop controls.
 */
class QuranPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var resolveJob: Job? = null
    private var progressJob: Job? = null
    private var currentLanguage: AppLanguage = AppLanguage.ENGLISH
    private var isPrepared = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_LANGUAGE)?.let { langName ->
            currentLanguage = runCatching { AppLanguage.valueOf(langName) }.getOrDefault(currentLanguage)
        }

        when (intent?.action) {
            ACTION_PLAY_PARA -> {
                val para = intent.getIntExtra(EXTRA_ITEM_NUMBER, 1).coerceIn(1, 30)
                val reciterId = intent.getStringExtra(EXTRA_RECITER_ID) ?: _state.value.activeReciterId
                playPara(para, reciterId)
            }
            ACTION_PLAY_SURAH -> {
                val surah = intent.getIntExtra(EXTRA_ITEM_NUMBER, 1).coerceIn(1, 114)
                val reciterId = intent.getStringExtra(EXTRA_RECITER_ID) ?: _state.value.activeReciterId
                playSurah(surah, reciterId)
            }
            ACTION_TOGGLE_PAUSE -> togglePause()
            ACTION_NEXT -> playRelative(delta = 1)
            ACTION_PREV -> playRelative(delta = -1)
            ACTION_SEEK -> seekTo(intent.getLongExtra(EXTRA_SEEK_MS, 0L))
            ACTION_TOGGLE_REPEAT -> {
                _state.value = _state.value.copy(repeatCurrent = !_state.value.repeatCurrent)
                refreshNotification()
            }
            ACTION_STOP -> stopPlaybackAndSelf()
            else -> stopPlaybackAndSelf()
        }
        return START_NOT_STICKY
    }

    private fun playRelative(delta: Int) {
        val st = _state.value
        if (st.mode == QuranPlayMode.SURAH) {
            val current = st.activeSurah ?: 1
            val target = when {
                current + delta > 114 -> 1
                current + delta < 1 -> 114
                else -> current + delta
            }
            playSurah(target, st.activeReciterId)
        } else {
            val current = st.activePara ?: 1
            val target = when {
                current + delta > 30 -> 1
                current + delta < 1 -> 30
                else -> current + delta
            }
            playPara(target, st.activeReciterId)
        }
    }

    private fun playPara(paraNumber: Int, reciterId: String) {
        AdhanPlaybackService.stop(this)
        resolveJob?.cancel()
        stopProgressTicker()
        releaseMediaPlayer()

        _state.value = _state.value.copy(
            mode = QuranPlayMode.PARA,
            activePara = paraNumber,
            activeSurah = null,
            activeReciterId = reciterId,
            isBuffering = true,
            isPlaying = false,
            positionMs = 0L,
            durationMs = 0L,
            errorMessage = null
        )

        if (!ensureForeground()) return
        acquireWakeLock()

        resolveJob = serviceScope.launch {
            val urlResult = QuranStreamResolver.resolveParaUrl(applicationContext, reciterId, paraNumber)
            urlResult.onSuccess { streamUrl ->
                startStreamingUrl(
                    primaryUrl = streamUrl,
                    fallbackUrl = null,
                    mode = QuranPlayMode.PARA,
                    itemNumber = paraNumber
                )
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = if (currentLanguage == AppLanguage.BENGALI) {
                        "ইন্টারনেট সংযোগ পরীক্ষা করুন। পারা $paraNumber লোড করা যায়নি।"
                    } else {
                        err.message ?: "Unable to stream Para $paraNumber. Check internet connection."
                    }
                )
                releaseWakeLock()
                refreshNotification()
            }
        }
    }

    private fun playSurah(surahNumber: Int, reciterId: String) {
        AdhanPlaybackService.stop(this)
        resolveJob?.cancel()
        stopProgressTicker()
        releaseMediaPlayer()

        val reciter = QuranCatalog.reciterById(reciterId)
        _state.value = _state.value.copy(
            mode = QuranPlayMode.SURAH,
            activePara = null,
            activeSurah = surahNumber,
            activeReciterId = reciter.id,
            isBuffering = true,
            isPlaying = false,
            positionMs = 0L,
            durationMs = 0L,
            errorMessage = null
        )

        if (!ensureForeground()) return
        acquireWakeLock()

        startStreamingUrl(
            primaryUrl = QuranSurahs.surahUrl(reciter, surahNumber),
            fallbackUrl = QuranSurahs.fallbackSurahUrl(reciter, surahNumber),
            mode = QuranPlayMode.SURAH,
            itemNumber = surahNumber
        )
    }

    private fun ensureForeground(): Boolean {
        NotificationHelper(this).createChannels()
        val ok = runCatching {
            startForeground(NOTIFICATION_ID, buildNotification())
            true
        }.getOrDefault(false)
        if (!ok) stopPlaybackAndSelf()
        return ok
    }

    private fun startStreamingUrl(
        primaryUrl: String,
        fallbackUrl: String?,
        mode: QuranPlayMode,
        itemNumber: Int
    ) {
        releaseMediaPlayer()
        val started = runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(primaryUrl)
                setOnPreparedListener { mp ->
                    if (mp !== mediaPlayer) return@setOnPreparedListener
                    isPrepared = true
                    mp.start()
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        isPlaying = true,
                        durationMs = mp.duration.toLong().coerceAtLeast(0L),
                        positionMs = 0L,
                        errorMessage = null
                    )
                    refreshNotification()
                    startProgressTicker()
                }
                setOnInfoListener { _, what, _ ->
                    when (what) {
                        MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                            _state.value = _state.value.copy(isBuffering = true)
                            true
                        }
                        MediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                            _state.value = _state.value.copy(isBuffering = false)
                            true
                        }
                        else -> false
                    }
                }
                setOnCompletionListener { mp ->
                    if (mp !== mediaPlayer) return@setOnCompletionListener
                    val current = _state.value
                    val maxItem = if (mode == QuranPlayMode.SURAH) 114 else 30
                    when {
                        current.repeatCurrent -> {
                            if (mode == QuranPlayMode.SURAH) {
                                playSurah(itemNumber, current.activeReciterId)
                            } else {
                                playPara(itemNumber, current.activeReciterId)
                            }
                        }
                        itemNumber < maxItem -> {
                            if (mode == QuranPlayMode.SURAH) {
                                playSurah(itemNumber + 1, current.activeReciterId)
                            } else {
                                playPara(itemNumber + 1, current.activeReciterId)
                            }
                        }
                        else -> stopPlaybackAndSelf()
                    }
                }
                setOnErrorListener { mp, _, _ ->
                    if (mp !== mediaPlayer) return@setOnErrorListener true
                    if (fallbackUrl != null && fallbackUrl != primaryUrl) {
                        startStreamingUrl(
                            primaryUrl = fallbackUrl,
                            fallbackUrl = null,
                            mode = mode,
                            itemNumber = itemNumber
                        )
                        return@setOnErrorListener true
                    }
                    stopProgressTicker()
                    isPrepared = false
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        isPlaying = false,
                        errorMessage = if (currentLanguage == AppLanguage.BENGALI) {
                            "অডিও চালাতে সমস্যা হয়েছে। ইন্টারনেট সংযোগ দেখে আবার চেষ্টা করুন।"
                        } else {
                            "Audio playback failed. Check your connection and retry."
                        }
                    )
                    releaseWakeLock()
                    refreshNotification()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
            true
        }.getOrDefault(false)

        if (!started) {
            if (fallbackUrl != null && fallbackUrl != primaryUrl) {
                startStreamingUrl(fallbackUrl, null, mode, itemNumber)
                return
            }
            _state.value = _state.value.copy(
                isBuffering = false,
                isPlaying = false,
                errorMessage = if (currentLanguage == AppLanguage.BENGALI) {
                    "অডিও স্ট্রিম শুরু করা যায়নি।"
                } else {
                    "Could not start Quran audio stream."
                }
            )
            releaseWakeLock()
            refreshNotification()
        }
    }

    private fun togglePause() {
        val player = mediaPlayer
        if (player != null && isPrepared) {
            if (player.isPlaying) {
                runCatching { player.pause() }
                stopProgressTicker()
                releaseWakeLock()
                _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
            } else {
                AdhanPlaybackService.stop(this)
                acquireWakeLock()
                runCatching { player.start() }
                _state.value = _state.value.copy(isPlaying = true, errorMessage = null)
                startProgressTicker()
            }
            refreshNotification()
        } else {
            val st = _state.value
            if (st.mode == QuranPlayMode.SURAH) {
                st.activeSurah?.let { playSurah(it, st.activeReciterId) }
            } else {
                st.activePara?.let { playPara(it, st.activeReciterId) }
            }
        }
    }

    private fun seekTo(targetMs: Long) {
        val player = mediaPlayer ?: return
        if (!isPrepared) return
        val clamped = targetMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching { player.seekTo(clamped.toInt()) }
        _state.value = _state.value.copy(positionMs = clamped)
    }

    private fun startProgressTicker() {
        stopProgressTicker()
        progressJob = serviceScope.launch {
            while (isActive) {
                val player = mediaPlayer
                if (player != null && isPrepared && runCatching { player.isPlaying }.getOrDefault(false)) {
                    val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(_state.value.positionMs)
                    val dur = runCatching { player.duration.toLong() }.getOrDefault(_state.value.durationMs)
                    _state.value = _state.value.copy(
                        positionMs = pos.coerceAtLeast(0L),
                        durationMs = dur.coerceAtLeast(0L)
                    )
                }
                delay(500L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun buildNotification(): android.app.Notification {
        val st = _state.value
        val reciter = QuranCatalog.reciterById(st.activeReciterId)
        val isBn = currentLanguage == AppLanguage.BENGALI

        val title: String
        val subtitle: String
        if (st.mode == QuranPlayMode.SURAH && st.activeSurah != null) {
            val surah = QuranSurahs.byNumber(st.activeSurah)
            title = if (isBn) {
                "${surah.number}. সূরা ${surah.bengaliName}"
            } else {
                "${surah.number}. Surah ${surah.englishName}"
            }
            subtitle = "${reciter.localizedName(currentLanguage)} • ${surah.revelationLabel(currentLanguage)} • ${surah.ayahs} ${if (isBn) "আয়াত" else "ayahs"}"
        } else {
            val para = QuranCatalog.paraByNumber(st.activePara ?: 1)
            title = if (isBn) {
                "পারা ${para.number}: ${para.bengaliName}"
            } else {
                "Para ${para.number}: ${para.englishName}"
            }
            subtitle = "${reciter.localizedName(currentLanguage)} • ${para.localizedRange(currentLanguage)}"
        }

        val text = when {
            st.errorMessage != null -> st.errorMessage
            st.isBuffering -> if (isBn) "${reciter.nameBn} • লোড হচ্ছে..." else "${reciter.nameEn} • Loading..."
            st.isPlaying -> subtitle
            else -> if (isBn) "${reciter.nameBn} • বিরতি" else "${reciter.nameEn} • Paused"
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun servicePending(action: String, reqCode: Int): PendingIntent =
            PendingIntent.getService(
                this,
                reqCode,
                Intent(this, QuranPlaybackService::class.java).apply { this.action = action },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_QURAN)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(st.isPlaying || st.isBuffering)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_previous, if (isBn) "আগে" else "Prev", servicePending(ACTION_PREV, 6002))
            .addAction(
                if (st.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (st.isPlaying) (if (isBn) "বিরতি" else "Pause") else (if (isBn) "চালু" else "Play"),
                servicePending(ACTION_TOGGLE_PAUSE, 6003)
            )
            .addAction(android.R.drawable.ic_media_next, if (isBn) "পরের" else "Next", servicePending(ACTION_NEXT, 6004))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, if (isBn) "বন্ধ" else "Stop", servicePending(ACTION_STOP, 6005))
            .build()
    }

    private fun refreshNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager ?: return
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification()) }
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DawatESalah:QuranWakeLock").apply {
            setReferenceCounted(false)
            acquire(MAX_WAKELOCK_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun releaseMediaPlayer() {
        runCatching {
            mediaPlayer?.apply {
                if (isPrepared && isPlaying) stop()
                reset()
                release()
            }
        }
        mediaPlayer = null
        isPrepared = false
    }

    private fun stopPlaybackAndSelf() {
        resolveJob?.cancel()
        stopProgressTicker()
        releaseMediaPlayer()
        releaseWakeLock()
        _state.value = _state.value.copy(
            isBuffering = false,
            isPlaying = false,
            positionMs = 0L,
            durationMs = 0L,
            errorMessage = null
        )
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        resolveJob?.cancel()
        stopProgressTicker()
        releaseMediaPlayer()
        releaseWakeLock()
        serviceScope.cancel()
        _state.value = _state.value.copy(isBuffering = false, isPlaying = false)
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY_PARA = "com.example.quran.ACTION_PLAY_PARA"
        const val ACTION_PLAY_SURAH = "com.example.quran.ACTION_PLAY_SURAH"
        const val ACTION_TOGGLE_PAUSE = "com.example.quran.ACTION_TOGGLE_PAUSE"
        const val ACTION_NEXT = "com.example.quran.ACTION_NEXT"
        const val ACTION_PREV = "com.example.quran.ACTION_PREV"
        const val ACTION_SEEK = "com.example.quran.ACTION_SEEK"
        const val ACTION_TOGGLE_REPEAT = "com.example.quran.ACTION_TOGGLE_REPEAT"
        const val ACTION_STOP = "com.example.quran.ACTION_STOP"

        const val EXTRA_ITEM_NUMBER = "extra_item_number"
        const val EXTRA_RECITER_ID = "extra_reciter_id"
        const val EXTRA_LANGUAGE = "extra_language"
        const val EXTRA_SEEK_MS = "extra_seek_ms"

        private const val NOTIFICATION_ID = 6001
        private const val MAX_WAKELOCK_MS = 2 * 60 * 60_000L

        private val _state = MutableStateFlow(QuranPlaybackState())
        val state: StateFlow<QuranPlaybackState> = _state.asStateFlow()

        fun playPara(context: Context, paraNumber: Int, reciterId: String, language: AppLanguage) {
            val intent = Intent(context, QuranPlaybackService::class.java).apply {
                action = ACTION_PLAY_PARA
                putExtra(EXTRA_ITEM_NUMBER, paraNumber.coerceIn(1, 30))
                putExtra(EXTRA_RECITER_ID, reciterId)
                putExtra(EXTRA_LANGUAGE, language.name)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun playSurah(context: Context, surahNumber: Int, reciterId: String, language: AppLanguage) {
            val intent = Intent(context, QuranPlaybackService::class.java).apply {
                action = ACTION_PLAY_SURAH
                putExtra(EXTRA_ITEM_NUMBER, surahNumber.coerceIn(1, 114))
                putExtra(EXTRA_RECITER_ID, reciterId)
                putExtra(EXTRA_LANGUAGE, language.name)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun togglePause(context: Context, language: AppLanguage) {
            sendAction(context, ACTION_TOGGLE_PAUSE, language)
        }

        fun next(context: Context, language: AppLanguage) {
            sendAction(context, ACTION_NEXT, language)
        }

        fun previous(context: Context, language: AppLanguage) {
            sendAction(context, ACTION_PREV, language)
        }

        fun toggleRepeat(context: Context, language: AppLanguage) {
            sendAction(context, ACTION_TOGGLE_REPEAT, language)
        }

        fun seekTo(context: Context, targetMs: Long, language: AppLanguage) {
            val intent = Intent(context, QuranPlaybackService::class.java).apply {
                action = ACTION_SEEK
                putExtra(EXTRA_SEEK_MS, targetMs)
                putExtra(EXTRA_LANGUAGE, language.name)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, QuranPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
            _state.value = _state.value.copy(
                isBuffering = false,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
        }

        private fun sendAction(context: Context, action: String, language: AppLanguage) {
            val intent = Intent(context, QuranPlaybackService::class.java).apply {
                this.action = action
                putExtra(EXTRA_LANGUAGE, language.name)
            }
            runCatching { context.startService(intent) }
        }
    }
}

package com.harsh.shah.saavnmp3.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.database.ExoDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.palette.graphics.Palette
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.widgets.WidgetCardProvider
import com.harsh.shah.saavnmp3.widgets.WidgetVinylProvider
import com.harsh.shah.saavnmp3.BaseApplicationClass
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.audio.DspEqualizerAudioProcessor
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.services.NotificationReceiver
import com.harsh.shah.saavnmp3.widgets.WidgetPlayerProvider
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import java.io.File

@OptIn(UnstableApi::class)
object MusicPlayerManager {
    private const val TAG = "MusicPlayerManager"

    const val CHANNEL_ID_1: String = "channel_1"
    const val ACTION_NEXT: String = "next"
    const val ACTION_PREV: String = "prev"
    const val ACTION_PLAY: String = "play"
    const val ACTION_STOP: String = "stop"

    /** MediaId prefix for items queued by Android Auto (see AutoMediaLibraryService). */
    const val AUTO_QUEUE_PREFIX: String = "song:"

    var CURRENT_TRACK: SongResponse? = null
    var player: ExoPlayer? = null
    var musicService: com.harsh.shah.saavnmp3.services.MusicService? = null
    private var mediaSession: MediaSessionCompat? = null
    var latestNotification: android.app.Notification? = null

    var TRACK_QUALITY: String? = "320kbps"
    var isTrackDownloaded: Boolean = false
    var trackQueue: MutableList<String?>? = ArrayList()
    var track_position: Int = -1

    var MUSIC_TITLE: String? = ""
    var MUSIC_DESCRIPTION: String? = ""
    var IMAGE_URL: String? = ""
    var MUSIC_ID: String? = ""
    var SONG_URL: String? = ""
    var currentlyPlayingTrackId: String? = null

    var IMAGE_BG_COLOR: Int = Color.argb(255, 25, 20, 20)
    var TEXT_ON_IMAGE_COLOR: Int = IMAGE_BG_COLOR xor 0x00FFFFFF
    var TEXT_ON_IMAGE_COLOR1: Int = IMAGE_BG_COLOR xor 0x00FFFFFF

    private var cachedPaletteUrl: String? = null
    var cachedBitmap: Bitmap? = null

    private var appContext: Context? = null
    private var simpleCache: SimpleCache? = null
    private var sharedPreferenceManager: SharedPreferenceManager? = null

    const val PRESET_OFF = -1
    const val PRESET_BASS_BOOST = -2
    const val PRESET_CUSTOM = DspEqualizerAudioProcessor.Presets.PRESET_CUSTOM
    private const val BASS_BOOST_PRESET_STRENGTH: Short = 850

    @Volatile
    var isTransitioning: Boolean = false
    @Volatile
    private var isPreparingUserSelection: Boolean = false
    @Volatile
    var playbackRequestSeq: Long = 0L

    val dspEqualizerProcessor = DspEqualizerAudioProcessor()

    var eqPresetIndex: Int = PRESET_OFF
    var bassBoostEnabled: Boolean = false
    var dspEnabled: Boolean = false
    var dspBandGainsDb: FloatArray = FloatArray(DspEqualizerAudioProcessor.BAND_COUNT)
    var dspPreampDb: Float = 0f
    var dspBassStrength: Float = 0f
    private var skipSilenceEnabled: Boolean = false
    private var loudnessNormalizationEnabled: Boolean = false
    private var crossfadeSeconds: Int = 0

    private var pendingCrossfadeFadeIn: Boolean = false
    private var crossfadeTriggerLock: Boolean = false
    private var activeFadeAnimator: android.animation.ValueAnimator? = null

    private var activeEqualizer: Equalizer? = null
    private var activeBassBoost: BassBoost? = null
    private var activeFxSessionId: Int = 0
    private var openedEffectSessionId: Int = 0
    private var fxPrefsLoaded: Boolean = false

    private var wakeLock: PowerManager.WakeLock? = null
    private var autoplayRequestId: Long = 0L
    private val shuffleHistory: MutableList<Int> = ArrayList()
    private var shuffleHistoryIndex: Int = -1

    @Volatile
    var pendingResumePositionMs: Long = 0L
    @Volatile
    var restoredDurationMs: Long = 0L
    @Volatile
    private var restoredSessionNeedsUrlRetry: Boolean = false

    private var statsTrackId: String? = null
    private var statsTrackTitle: String? = null
    private var statsTrackArtist: String? = null
    private var statsTrackAlbum: String? = null
    private var statsTrackImage: String? = null
    private var statsStartedPlayingMs: Long = 0L
    private var statsAccumulatedMs: Long = 0L

    private val continuityHandler = Handler(Looper.getMainLooper())
    private val crossfadePollRunnable = object : Runnable {
        override fun run() {
            tickCrossfadeMonitor()
            if (crossfadeSeconds > 0 && isPlayerPlaying()) {
                continuityHandler.postDelayed(this, 100L)
            }
        }
    }
    private val continuityCheckpointRunnable = object : Runnable {
        override fun run() {
            if (isPlayerPlaying()) {
                savePlaybackSession()
                continuityHandler.postDelayed(this, 5000L)
            }
        }
    }

    /** Returns live ExoPlayer or active Cast position, or saved position when idle. */
    fun getDisplayPositionMs(): Long {
        if (com.harsh.shah.saavnmp3.cast.CastManager.isCasting()) {
            return com.harsh.shah.saavnmp3.cast.CastManager.getRemotePositionMs().coerceAtLeast(0L)
        }
        val p = player
        if (p != null && p.playbackState != Player.STATE_IDLE) {
            return p.currentPosition.coerceAtLeast(0L)
        }
        return pendingResumePositionMs.coerceAtLeast(0L)
    }

    /** Returns live ExoPlayer or active Cast duration, or saved duration when idle. */
    fun getDisplayDurationMs(): Long {
        if (com.harsh.shah.saavnmp3.cast.CastManager.isCasting()) {
            val castDur = com.harsh.shah.saavnmp3.cast.CastManager.getRemoteDurationMs()
            if (castDur > 0L) return castDur
        }
        val d = player?.duration ?: 0L
        if (d > 0L) return d
        return restoredDurationMs.coerceAtLeast(0L)
    }

    /** Persists the current track, queue, position, and playback modes for app-restart continuity. */
    fun savePlaybackSession(sync: Boolean = false) {
        val ctx = appContext ?: return
        val id = MUSIC_ID?.takeIf { it.isNotBlank() } ?: return
        val queue = trackQueue?.mapNotNull { it?.takeIf { qId -> qId.isNotBlank() } }.orEmpty()
        val p = player
        val snapshot = PlaybackSnapshot(
            musicId = id,
            title = MUSIC_TITLE.orEmpty(),
            description = MUSIC_DESCRIPTION.orEmpty(),
            imageUrl = IMAGE_URL.orEmpty(),
            songUrl = SONG_URL.orEmpty(),
            queue = queue.ifEmpty { listOf(id) },
            trackPosition = track_position,
            playbackPositionMs = getDisplayPositionMs(),
            durationMs = getDisplayDurationMs(),
            shuffleEnabled = p?.shuffleModeEnabled ?: false,
            repeatMode = p?.repeatMode ?: Player.REPEAT_MODE_OFF,
            imageBgColor = IMAGE_BG_COLOR,
            textOnImageColor = TEXT_ON_IMAGE_COLOR,
            textOnImageColor1 = TEXT_ON_IMAGE_COLOR1,
            savedAtMs = System.currentTimeMillis()
        )
        PlaybackContinuityManager.save(ctx, snapshot, sync = sync)
    }

    private fun restorePlaybackSession() {
        val ctx = appContext ?: return
        val session = PlaybackContinuityManager.load(ctx) ?: return
        MUSIC_ID = session.musicId
        MUSIC_TITLE = session.title
        MUSIC_DESCRIPTION = session.description
        IMAGE_URL = session.imageUrl
        SONG_URL = session.songUrl
        currentlyPlayingTrackId = session.musicId
        trackQueue = ArrayList(session.queue)
        track_position = session.trackPosition
        pendingResumePositionMs = session.playbackPositionMs
        restoredDurationMs = session.durationMs
        restoredSessionNeedsUrlRetry = true

        if (session.imageBgColor != 0) {
            IMAGE_BG_COLOR = session.imageBgColor
            TEXT_ON_IMAGE_COLOR = session.textOnImageColor
            TEXT_ON_IMAGE_COLOR1 = session.textOnImageColor1
        }
        CURRENT_TRACK = sharedPreferenceManager?.getSongResponseById(session.musicId)
        player?.shuffleModeEnabled = session.shuffleEnabled
        player?.repeatMode = session.repeatMode
        Log.i(TAG, "Restored playback continuity: ${session.title} (${session.musicId}) @ ${session.playbackPositionMs}ms, queue=${session.queue.size}")
    }

    fun clearShuffleHistory() {
        shuffleHistory.clear()
        shuffleHistoryIndex = -1
    }

    fun beginUserSelection(
        trackId: String?,
        queue: List<String?>? = null,
        position: Int? = null
    ): Long {
        val seq = ++playbackRequestSeq
        cancelAutoplay()
        clearShuffleHistory()
        isTransitioning = true
        isPreparingUserSelection = true

        val isSwitchingTrack = !trackId.isNullOrBlank() && trackId != currentlyPlayingTrackId
        if (isSwitchingTrack) {
            flushListeningStatsSession()
            cancelCrossfadeFade()
            try {
                player?.playWhenReady = false
            } catch (_: Exception) {
            }
            CURRENT_TRACK = null
            pendingResumePositionMs = 0L
            restoredDurationMs = 0L
            restoredSessionNeedsUrlRetry = false
        }
        MUSIC_ID = trackId

        if (queue != null) {
            trackQueue = ArrayList(queue)
            track_position = position ?: queue.indexOf(trackId).coerceAtLeast(0)
        } else if (position != null) {
            track_position = position
        }
        savePlaybackSession()
        return seq
    }

    /** Clears pending transition flags when a user re-selects the track already loaded in ExoPlayer. */
    fun resumeCurrentSelection() {
        isTransitioning = false
        isPreparingUserSelection = false
        if (!isPlayerPlaying()) {
            player?.play()
            showNotification()
            updateWidget()
        }
    }

    private fun ensureFxPrefsLoaded(context: Context?) {
        if (fxPrefsLoaded || context == null) return
        fxPrefsLoaded = true
        val sp = context.getSharedPreferences("audio_fx_prefs", Context.MODE_PRIVATE)
        eqPresetIndex = sp.getInt("eq_preset", PRESET_OFF)
        bassBoostEnabled = sp.getBoolean("bass_enabled", false)
        skipSilenceEnabled = sp.getBoolean("skip_silence", false)
        loudnessNormalizationEnabled = sp.getBoolean("loudness_normalization", false)
        crossfadeSeconds = sp.getInt("crossfade_seconds", 0).coerceIn(0, 10)
        dspPreampDb = sp.getFloat("dsp_preamp_db", 0f)
        dspBassStrength = sp.getFloat(
            "dsp_bass_strength",
            if (bassBoostEnabled || eqPresetIndex == PRESET_BASS_BOOST) 0.72f else 0f
        )

        val defaultEnabled = eqPresetIndex < -1 || bassBoostEnabled
        dspEnabled = sp.getBoolean("dsp_enabled", defaultEnabled)

        val csv = sp.getString("dsp_bands_csv", null)
        if (!csv.isNullOrBlank()) {
            val parts = csv.split(',')
            dspBandGainsDb = FloatArray(DspEqualizerAudioProcessor.BAND_COUNT) { idx ->
                parts.getOrNull(idx)?.toFloatOrNull()?.coerceIn(
                    DspEqualizerAudioProcessor.MIN_GAIN_DB,
                    DspEqualizerAudioProcessor.MAX_GAIN_DB
                ) ?: 0f
            }
        } else {
            val preset = DspEqualizerAudioProcessor.Presets.byId(eqPresetIndex)
            if (preset != null) {
                dspBandGainsDb = preset.bandGainsDb.copyOf()
                dspPreampDb = preset.preampDb
                dspBassStrength = preset.bassBoostStrength
            }
        }
        pushDspState()
    }

    private fun persistFxPrefs() {
        val sp = appContext?.getSharedPreferences("audio_fx_prefs", Context.MODE_PRIVATE) ?: return
        sp.edit()
            .putInt("eq_preset", eqPresetIndex)
            .putBoolean("bass_enabled", bassBoostEnabled)
            .putBoolean("dsp_enabled", dspEnabled)
            .putFloat("dsp_bass_strength", dspBassStrength)
            .putFloat("dsp_preamp_db", dspPreampDb)
            .putString("dsp_bands_csv", dspBandGainsDb.joinToString(",") { "%.2f".format(java.util.Locale.US, it) })
            .putBoolean("skip_silence", skipSilenceEnabled)
            .putBoolean("loudness_normalization", loudnessNormalizationEnabled)
            .putInt("crossfade_seconds", crossfadeSeconds)
            .apply()
    }

    private fun pushDspState() {
        // Disable DSP EQ curve when a hardware OEM preset (>= 0) is active so effects do not stack.
        val effectiveDspEq = dspEnabled && eqPresetIndex < 0
        dspEqualizerProcessor.updateParameters(
            enabled = effectiveDspEq,
            gainsDb = dspBandGainsDb,
            preampDb = dspPreampDb,
            bassBoostStrength = dspBassStrength,
            loudnessNormalizationEnabled = loudnessNormalizationEnabled
        )
    }

    fun isSkipSilenceEnabled(): Boolean {
        ensureFxPrefsLoaded(appContext)
        return skipSilenceEnabled
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        ensureFxPrefsLoaded(appContext)
        skipSilenceEnabled = enabled
        player?.skipSilenceEnabled = enabled
        persistFxPrefs()
    }

    fun isLoudnessNormalizationEnabled(): Boolean {
        ensureFxPrefsLoaded(appContext)
        return loudnessNormalizationEnabled
    }

    fun setLoudnessNormalizationEnabled(enabled: Boolean) {
        ensureFxPrefsLoaded(appContext)
        loudnessNormalizationEnabled = enabled
        pushDspState()
        persistFxPrefs()
    }

    fun getCrossfadeSeconds(): Int {
        ensureFxPrefsLoaded(appContext)
        return crossfadeSeconds
    }

    fun setCrossfadeSeconds(seconds: Int) {
        ensureFxPrefsLoaded(appContext)
        crossfadeSeconds = seconds.coerceIn(0, 10)
        persistFxPrefs()
        continuityHandler.removeCallbacks(crossfadePollRunnable)
        if (crossfadeSeconds > 0 && isPlayerPlaying()) {
            continuityHandler.postDelayed(crossfadePollRunnable, 100L)
        } else {
            cancelCrossfadeFade()
        }
    }

    private fun cancelCrossfadeFade() {
        pendingCrossfadeFadeIn = false
        crossfadeTriggerLock = false
        activeFadeAnimator?.cancel()
        activeFadeAnimator = null
        player?.let { if (it.volume != 1.0f) it.volume = 1.0f }
    }

    private fun startCrossfadeFadeInIfPending() {
        if (!pendingCrossfadeFadeIn || crossfadeSeconds <= 0) {
            player?.let { if (it.volume < 0.99f && activeFadeAnimator == null) it.volume = 1.0f }
            return
        }
        pendingCrossfadeFadeIn = false
        val p = player ?: return
        activeFadeAnimator?.cancel()
        val durationMs = (crossfadeSeconds * 650L).coerceIn(500L, 2600L)
        p.volume = 0.06f
        activeFadeAnimator = android.animation.ValueAnimator.ofFloat(0.06f, 1.0f).apply {
            duration = durationMs
            addUpdateListener { anim ->
                p.volume = anim.animatedValue as Float
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    activeFadeAnimator = null
                    crossfadeTriggerLock = false
                    p.volume = 1.0f
                }

                override fun onAnimationCancel(animation: android.animation.Animator) {
                    activeFadeAnimator = null
                    crossfadeTriggerLock = false
                    p.volume = 1.0f
                }
            })
            start()
        }
    }

    private fun tickCrossfadeMonitor() {
        val cfSec = crossfadeSeconds
        val p = player ?: return
        if (cfSec <= 0 || !p.isPlaying || isTransitioning || isPreparingUserSelection) return
        if (p.repeatMode == Player.REPEAT_MODE_ONE || isAutoQueueActive(p)) return
        val durationMs = p.duration
        val cfMs = cfSec * 1000L
        if (durationMs <= cfMs + 2000L) return
        val remainingMs = (durationMs - p.currentPosition).coerceAtLeast(0L)
        if (remainingMs in 1..cfMs) {
            val fraction = (remainingMs.toFloat() / cfMs.toFloat()).coerceIn(0.08f, 1.0f)
            if (activeFadeAnimator == null) {
                p.volume = fraction
            }
            if (remainingMs <= 380L && !crossfadeTriggerLock) {
                crossfadeTriggerLock = true
                pendingCrossfadeFadeIn = true
                nextTrack()
            }
        } else if (activeFadeAnimator == null && p.volume < 0.99f && remainingMs > cfMs) {
            p.volume = 1.0f
        }
    }

    private fun releaseAudioEffects() {
        runCatching { activeEqualizer?.release() }
        runCatching { activeBassBoost?.release() }
        activeEqualizer = null
        activeBassBoost = null
        activeFxSessionId = 0
    }

    /** Notifies system/external equalizers of the active playback audio session. */
    private fun syncAudioEffectControlSession(sessionId: Int) {
        val ctx = appContext ?: return
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) {
            closeAudioEffectControlSession()
            return
        }
        if (openedEffectSessionId == sessionId) return
        closeAudioEffectControlSession()
        openedEffectSessionId = sessionId
        runCatching {
            ctx.sendBroadcast(
                Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, ctx.packageName)
                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                }
            )
        }
    }

    /** Closes any previously announced system/external audio effect session. */
    fun closeAudioEffectControlSession() {
        val ctx = appContext ?: return
        val sessionId = openedEffectSessionId
        if (sessionId == 0) return
        openedEffectSessionId = 0
        runCatching {
            ctx.sendBroadcast(
                Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, ctx.packageName)
                }
            )
        }
    }

    private fun createEqualizer(sessionId: Int): Equalizer? =
        runCatching { Equalizer(1, sessionId) }.getOrNull()
            ?: runCatching { Equalizer(0, sessionId) }.getOrNull()

    private fun createBassBoost(sessionId: Int): BassBoost? =
        runCatching { BassBoost(1, sessionId) }.getOrNull()
            ?: runCatching { BassBoost(0, sessionId) }.getOrNull()

    private fun ensureAudioEffectsAttached(forceRecreate: Boolean = false): Pair<Equalizer?, BassBoost?> {
        ensureFxPrefsLoaded(appContext)
        val sessionId = player?.audioSessionId ?: 0
        if (sessionId == 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) return null to null

        val lostControl =
            (activeEqualizer != null && runCatching { !activeEqualizer!!.hasControl() }.getOrDefault(true)) ||
                (activeBassBoost != null && runCatching { !activeBassBoost!!.hasControl() }.getOrDefault(true))

        if (forceRecreate || activeFxSessionId != sessionId || lostControl ||
            (activeEqualizer == null && activeBassBoost == null)
        ) {
            releaseAudioEffects()
            activeFxSessionId = sessionId
            activeEqualizer = createEqualizer(sessionId)
            activeBassBoost = createBassBoost(sessionId)
        }
        return activeEqualizer to activeBassBoost
    }

    fun getEqualizerPresets(): List<String> {
        ensureFxPrefsLoaded(appContext)
        val sessionId = player?.audioSessionId ?: 0
        if (sessionId == 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) return emptyList()
        val existingEq = activeEqualizer?.takeIf {
            activeFxSessionId == sessionId && runCatching { it.numberOfPresets >= 0 }.getOrDefault(false)
        }
        if (existingEq != null) {
            return runCatching {
                (0 until existingEq.numberOfPresets).map { existingEq.getPresetName(it.toShort()) }
            }.getOrDefault(emptyList())
        }
        val tempEq = createEqualizer(sessionId) ?: return emptyList()
        return try {
            (0 until tempEq.numberOfPresets).map { tempEq.getPresetName(it.toShort()) }
        } catch (_: Exception) {
            emptyList()
        } finally {
            runCatching { tempEq.release() }
        }
    }

    fun applyAudioEffects(retryIfNeeded: Boolean = true) {
        ensureFxPrefsLoaded(appContext)
        pushDspState()
        val sessionId = player?.audioSessionId ?: 0
        if (sessionId != 0 && sessionId != C.AUDIO_SESSION_ID_UNSET) {
            syncAudioEffectControlSession(sessionId)
        }

        // In-app software DSP handles all preset IDs < 0; release OEM hardware handles so audio
        // stays glitch-free and consistent across speaker, Bluetooth, and background playback.
        if (eqPresetIndex < 0) {
            releaseAudioEffects()
            return
        }

        val (eq, bass) = ensureAudioEffectsAttached()
        if (eq == null && bass == null) return

        val appliedOk = runCatching {
            runCatching { bass?.enabled = false }
            if (eq != null && eqPresetIndex in 0 until eq.numberOfPresets) {
                eq.enabled = true
                eq.usePreset(eqPresetIndex.toShort())
            }
            eq == null || (eq.hasControl() && eq.enabled)
        }.getOrDefault(false)

        if (!appliedOk && retryIfNeeded) {
            ensureAudioEffectsAttached(forceRecreate = true)
            applyAudioEffects(retryIfNeeded = false)
        }
    }

    fun setEqualizerPreset(index: Int) {
        ensureFxPrefsLoaded(appContext)
        eqPresetIndex = index
        val builtIn = DspEqualizerAudioProcessor.Presets.byId(index)
        if (builtIn != null) {
            dspEnabled = (index != PRESET_OFF)
            dspBandGainsDb = builtIn.bandGainsDb.copyOf()
            dspPreampDb = builtIn.preampDb
            dspBassStrength = builtIn.bassBoostStrength
            bassBoostEnabled = (index == PRESET_BASS_BOOST || builtIn.bassBoostStrength > 0.05f)
        } else {
            // Hardware OEM preset (>= 0)
            dspEnabled = false
            bassBoostEnabled = false
        }
        persistFxPrefs()
        applyAudioEffects()
    }

    fun setDspCustomParameters(
        enabled: Boolean,
        bandGainsDb: FloatArray,
        preampDb: Float,
        bassStrength: Float,
        presetId: Int = PRESET_CUSTOM
    ) {
        ensureFxPrefsLoaded(appContext)
        dspEnabled = enabled
        eqPresetIndex = if (enabled) presetId else PRESET_OFF
        dspBandGainsDb = FloatArray(DspEqualizerAudioProcessor.BAND_COUNT) { idx ->
            bandGainsDb.getOrElse(idx) { 0f }.coerceIn(
                DspEqualizerAudioProcessor.MIN_GAIN_DB,
                DspEqualizerAudioProcessor.MAX_GAIN_DB
            )
        }
        dspPreampDb = preampDb.coerceIn(
            DspEqualizerAudioProcessor.MIN_GAIN_DB,
            DspEqualizerAudioProcessor.MAX_GAIN_DB
        )
        dspBassStrength = bassStrength.coerceIn(0f, 1f)
        bassBoostEnabled = (enabled && dspBassStrength > 0.05f)
        persistFxPrefs()
        applyAudioEffects()
    }

    fun importAutoEqText(rawText: String): DspEqualizerAudioProcessor.AutoEqProfile? {
        val profile = DspEqualizerAudioProcessor.AutoEqParser.parse(rawText) ?: return null
        setDspCustomParameters(
            enabled = true,
            bandGainsDb = profile.bandGainsDb,
            preampDb = profile.preampDb,
            bassStrength = dspBassStrength,
            presetId = PRESET_CUSTOM
        )
        return profile
    }

    fun acquireWakeLock(timeoutMs: Long = 30000L) {
        try {
            if (wakeLock == null && appContext != null) {
                val pm = appContext!!.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Melotune:PlaybackWakeLock")
            }
            if (wakeLock?.isHeld != true) {
                wakeLock?.acquire(timeoutMs)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error acquiring wakeLock: ${e.message}")
        }
    }

    fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing wakeLock: ${e.message}")
        }
    }

    fun cancelAutoplay() {
        autoplayRequestId++
        isFetchingAutoplay = false
    }

    @OptIn(UnstableApi::class)
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        ensureFxPrefsLoaded(appContext)
        sharedPreferenceManager = SharedPreferenceManager.getInstance(appContext!!)
        TRACK_QUALITY = sharedPreferenceManager?.trackQuality ?: "320kbps"

        val cacheDir = File(appContext!!.cacheDir, "audio_cache")
        val databaseProvider = ExoDatabaseProvider(appContext!!)
        val cacheSize = (100 * 1024 * 1024).toLong() // 100 MB
        val cacheEvictor = LeastRecentlyUsedCacheEvictor(cacheSize)
        simpleCache = SimpleCache(cacheDir, cacheEvictor, databaseProvider)

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(Util.getUserAgent(appContext!!, "AudioCachingApp"))
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)
            .setAllowCrossProtocolRedirects(true)

        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(simpleCache!!)
            .setUpstreamDataSourceFactory(httpDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        // DefaultDataSource dispatches file/content/resource URIs to their own
        // data sources and falls back to the cache-backed HTTP source for streams.
        // Without it, offline (file://) playback crashes with a ClassCastException.
        val dataSourceFactory = DefaultDataSource.Factory(appContext!!, cacheDataSourceFactory)

        val renderersFactory = object : DefaultRenderersFactory(appContext!!) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(
                        arrayOf(
                            dspEqualizerProcessor,
                            TeeAudioProcessor(AudioWaveformAnalyzer)
                        )
                    )
                    .build()
            }
        }

        player = ExoPlayer.Builder(appContext!!, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .build().also { exo ->
                exo.skipSilenceEnabled = skipSilenceEnabled
            }

        player?.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                Log.i(TAG, "Player state changed to: ${getStateString(playbackState)}")
                when (playbackState) {
                    Player.STATE_READY -> {
                        isTransitioning = false
                        isPreparingUserSelection = false
                        pendingResumePositionMs = 0L
                        restoredSessionNeedsUrlRetry = false
                        player?.duration?.takeIf { it > 0L }?.let { restoredDurationMs = it }
                        PlaybackLogCollector.log("Player", "Ready: ${MUSIC_TITLE.orEmpty()} (${MUSIC_ID.orEmpty()})")
                        applyAudioEffects()
                        startCrossfadeFadeInIfPending()
                        releaseWakeLock()
                        savePlaybackSession()
                        updateWidget()
                    }
                    Player.STATE_ENDED -> {
                        flushListeningStatsSession()
                        savePlaybackSession()
                        if (!isTransitioning && !isPreparingUserSelection) {
                            nextTrack()
                        }
                    }
                    else -> {
                        updateWidget()
                    }
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                Log.i(TAG, "Player playWhenReady changed to: $playWhenReady (reason: $reason)")
                showNotification()
                updateWidget()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                Log.i(TAG, "Player isPlaying changed to: $isPlaying")
                continuityHandler.removeCallbacks(continuityCheckpointRunnable)
                continuityHandler.removeCallbacks(crossfadePollRunnable)
                if (isPlaying) {
                    if (statsTrackId != MUSIC_ID) {
                        flushListeningStatsSession()
                        statsTrackId = MUSIC_ID
                        statsTrackTitle = MUSIC_TITLE
                        statsTrackArtist = resolveCurrentArtistName()
                        val trackObj = CURRENT_TRACK?.data?.firstOrNull { it?.id == MUSIC_ID }
                            ?: CURRENT_TRACK?.data?.firstOrNull()
                        statsTrackAlbum = trackObj?.album?.name()
                        statsTrackImage = IMAGE_URL
                    }
                    if (statsStartedPlayingMs == 0L) {
                        statsStartedPlayingMs = android.os.SystemClock.elapsedRealtime()
                    }
                    applyAudioEffects()
                    continuityHandler.postDelayed(continuityCheckpointRunnable, 5000L)
                    if (crossfadeSeconds > 0) {
                        continuityHandler.postDelayed(crossfadePollRunnable, 100L)
                    }
                } else {
                    if (statsStartedPlayingMs > 0L) {
                        val elapsed = (android.os.SystemClock.elapsedRealtime() - statsStartedPlayingMs)
                            .coerceIn(0L, 600_000L)
                        statsAccumulatedMs += elapsed
                        statsStartedPlayingMs = 0L
                    }
                    cancelCrossfadeFade()
                }
                savePlaybackSession()
                showNotification()
                updateWidget()
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                Log.i(TAG, "Audio session ID changed to: $audioSessionId")
                syncAudioEffectControlSession(audioSessionId)
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
                    applyAudioEffects()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "Player error: ${error.message}")
                Log.e(TAG, "phonePlayerError: code=${error.errorCode} cause=${error.cause?.message} idx=${player?.currentMediaItemIndex} id=${player?.currentMediaItem?.mediaId}")
                PlaybackLogCollector.log("PlayerError", "code=${error.errorCode}: ${error.message}")
                isTransitioning = false
                isPreparingUserSelection = false
                releaseWakeLock()
                if (restoredSessionNeedsUrlRetry && !MUSIC_ID.isNullOrBlank()) {
                    restoredSessionNeedsUrlRetry = false
                    Log.i(TAG, "Refreshing expired stream URL for restored track: $MUSIC_ID")
                    playTrack()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Playback started from Android Auto: mirror the car queue item into
                // the phone-side display state so the notification, widgets and
                // legacy media session stay correct.
                if (mediaItem != null && mediaItem.mediaId.startsWith(AUTO_QUEUE_PREFIX)) {
                    syncFromAutoQueueItem(mediaItem)
                }
            }
        })

        mediaSession = MediaSessionCompat(appContext!!, TAG).apply {
            setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { togglePlayPause() }
                override fun onPause() { togglePlayPause() }
                override fun onSkipToNext() { nextTrack() }
                override fun onSkipToPrevious() { prevTrack() }
                override fun onSeekTo(pos: Long) {
                    val target = pos.coerceAtLeast(0L)
                    val p = player
                    if (p != null && p.playbackState != Player.STATE_IDLE) {
                        p.seekTo(target)
                    } else {
                        pendingResumePositionMs = target
                    }
                    savePlaybackSession()
                    showNotification()
                }

                /**
                 * Voice search from the car / Assistant. Runs a song search and
                 * starts the first match; the rest of the results become the
                 * queue so next/previous keep working.
                 */
                override fun onPlayFromSearch(query: String?, extras: android.os.Bundle?) {
                    if (query.isNullOrBlank()) {
                        onPlay()
                        return
                    }
                    val ctx = appContext ?: return
                    ApiManager(ctx).searchSongs(query, 0, 10, object : RequestNetwork.RequestListener {
                        override fun onResponse(
                            tag: String?,
                            response: String?,
                            headers: HashMap<String?, Any?>?
                        ) {
                            try {
                                val parsed = Gson().fromJson(response, SongResponse::class.java)
                                val songs = parsed?.data?.filterNotNull().orEmpty()
                                val first = songs.firstOrNull { !it.id.isNullOrEmpty() } ?: return
                                val ids = songs.map { it.id }.toMutableList()
                                trackQueue = ids
                                track_position = ids.indexOf(first.id).coerceAtLeast(0)
                                MUSIC_ID = first.id
                                MUSIC_TITLE = first.name()
                                IMAGE_URL = first.image?.lastOrNull()?.url ?: ""
                                SONG_URL = getDownloadUrl(first.downloadUrl)
                                playTrack()
                            } catch (e: Exception) {
                                Log.e(TAG, "onPlayFromSearch parse failed", e)
                            }
                        }

                        override fun onErrorResponse(tag: String?, message: String?) = Unit
                    })
                }
            })
            isActive = true
        }

        createNotificationChannel()
        restorePlaybackSession()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_1, "Media Controls",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Notifications for media playback" }
            val notificationManager = appContext?.getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }
    }

    fun setTrackQuality(quality: String?, prefs: SharedPreferenceManager? = sharedPreferenceManager) {
        TRACK_QUALITY = "320kbps"
    }

    fun setMusicDetails(image: String?, title: String?, description: String?, id: String?) {
        image?.let { IMAGE_URL = it }
        title?.let { MUSIC_TITLE = it }
        description?.let { MUSIC_DESCRIPTION = it }
        MUSIC_ID = id
        Log.i(TAG, "setMusicDetails: $MUSIC_TITLE - ID: $MUSIC_ID")

        if (!image.isNullOrBlank()) {
            if (cachedPaletteUrl == image && cachedBitmap != null) {
                // already extracted and cached
                updateWidget()
                return
            }
            val ctx = appContext ?: BaseApplicationClass.currentActivity
            if (ctx != null) {
                try {
                    Glide.with(ctx.applicationContext)
                        .asBitmap()
                        .load(image)
                        .into(object : CustomTarget<Bitmap>() {
                            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                                cachedPaletteUrl = image
                                cachedBitmap = resource
                                Palette.from(resource).generate { palette ->
                                    palette?.let {
                                        val swatch = it.darkMutedSwatch ?: it.darkVibrantSwatch ?: it.dominantSwatch
                                        swatch?.let { s ->
                                            IMAGE_BG_COLOR = s.rgb
                                            TEXT_ON_IMAGE_COLOR = s.titleTextColor
                                            TEXT_ON_IMAGE_COLOR1 = s.bodyTextColor
                                        }
                                        savePlaybackSession()
                                        updateWidget()
                                    }
                                }
                            }
                            override fun onLoadCleared(placeholder: Drawable?) {}
                        })
                } catch (e: Exception) {
                    Log.e(TAG, "Palette generation error: ${e.message}")
                }
            }
        }

        savePlaybackSession()
        updateWidget()
    }

    /**
     * Mirrors an Android Auto queue item into the phone-side display state.
     * Called on ExoPlayer item transitions for items whose mediaId carries the
     * Auto prefix; phone-initiated items are left untouched.
     */
    fun syncFromAutoQueueItem(item: MediaItem) {
        Log.d(TAG, "autoTransition: id=${item.mediaId} idx=${player?.currentMediaItemIndex} count=${player?.mediaItemCount}")
        val md = item.mediaMetadata
        item.mediaId.substringAfterLast(":").takeIf { it.isNotEmpty() }?.let { MUSIC_ID = it }
        MUSIC_TITLE = md.title?.toString()?.takeIf { it.isNotEmpty() } ?: MUSIC_TITLE
        MUSIC_DESCRIPTION = md.artist?.toString() ?: ""
        IMAGE_URL = md.artworkUri?.toString() ?: ""
        (item.requestMetadata.mediaUri ?: item.localConfiguration?.uri)
            ?.toString()?.takeIf { it.isNotEmpty() }?.let { SONG_URL = it }
        CURRENT_TRACK = null
        try {
            val p = player
            if (p != null && p.mediaItemCount > 0) {
                trackQueue = (0 until p.mediaItemCount)
                    .map { p.getMediaItemAt(it).mediaId.substringAfterLast(":") }
                    .toMutableList()
                track_position = p.currentMediaItemIndex
            }
        } catch (_: Exception) {
        }
        isTransitioning = false
        releaseWakeLock()
        showNotification(allowNoArtwork = true)
        updateWidget()
    }

    /** True when the shared player currently holds a multi-item car queue. */
    private fun isAutoQueueActive(p: ExoPlayer): Boolean {
        if (p.mediaItemCount <= 1) return false
        return try {
            p.currentMediaItem?.mediaId?.startsWith(AUTO_QUEUE_PREFIX) == true
        } catch (_: Exception) {
            false
        }
    }

    fun cancelNotification() {
        val notificationManager = appContext?.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(1)
    }

    fun stopPlaybackAndService() {
        savePlaybackSession(sync = true)
        try {
            player?.pause()
            player?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping player", e)
        }
        closeAudioEffectControlSession()
        latestNotification = null
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                musicService?.stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                musicService?.stopForeground(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping foreground", e)
        }
        cancelNotification()
        try {
            musicService?.stopSelf()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping service", e)
        }
        updateWidget()
    }

    fun updateWidget() {
        appContext?.let {
            WidgetPlayerProvider.updateAllWidgets(it)
            WidgetCardProvider.updateAllWidgets(it)
            WidgetVinylProvider.updateAllWidgets(it)
        }
    }

    fun getDownloadUrl(downloadUrlList: MutableList<SongResponse.DownloadUrl?>?): String {
        if (downloadUrlList.isNullOrEmpty()) return ""
        // Always pick the highest available bitrate (e.g. 320kbps -> 160kbps -> 96kbps)
        val sortedByBitrateDesc = downloadUrlList
            .filterNotNull()
            .filter { !it.url.isNullOrBlank() }
            .sortedByDescending { it.quality?.filter(Char::isDigit)?.toIntOrNull() ?: 0 }
        val chosen = sortedByBitrateDesc.firstOrNull { it.url!!.startsWith("https:") }
            ?: sortedByBitrateDesc.firstOrNull()
            ?: return ""
        val url = chosen.url!!
        return if (url.startsWith("http:")) url.replace("http:", "https:") else url
    }

    fun showNotification(
        playPauseButton: Int = if (isPlayerPlaying()) R.drawable.baseline_pause_24 else R.drawable.play_arrow_24px,
        allowNoArtwork: Boolean = false
    ) {
        val ctx = appContext ?: return
        if (MUSIC_ID.isNullOrEmpty() || MUSIC_TITLE.isNullOrEmpty()) return

        val position = player?.currentPosition ?: 0
        val state = PlaybackStateCompat.Builder()
            .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_SEEK_TO)
            .setState(if (playPauseButton == R.drawable.play_arrow_24px) PlaybackStateCompat.STATE_PAUSED else PlaybackStateCompat.STATE_PLAYING, position, 1.0f)
            .build()
        mediaSession?.setPlaybackState(state)

        val duration = if (player?.duration != null && player!!.duration > 0) player!!.duration else -1L
        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, MUSIC_TITLE)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, MUSIC_DESCRIPTION)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration)
            .build()
        mediaSession?.setMetadata(metadata)

        val reqCode = MUSIC_ID.hashCode()
        val intent = Intent(ctx, MusicOverviewActivity::class.java).apply {
            putExtra("id", MUSIC_ID)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(ctx, reqCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val prevIntent = PendingIntent.getBroadcast(ctx, 101, Intent(ctx, NotificationReceiver::class.java).setAction(ACTION_PREV), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val playIntent = PendingIntent.getBroadcast(ctx, 102, Intent(ctx, NotificationReceiver::class.java).setAction(ACTION_PLAY), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val nextIntent = PendingIntent.getBroadcast(ctx, 103, Intent(ctx, NotificationReceiver::class.java).setAction(ACTION_NEXT), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stopIntent = PendingIntent.getBroadcast(ctx, 104, Intent(ctx, NotificationReceiver::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val builder = NotificationCompat.Builder(ctx, CHANNEL_ID_1)
            .setSmallIcon(R.drawable.headphone)
            .setContentTitle(MUSIC_TITLE)
            .setOngoing(playPauseButton != R.drawable.play_arrow_24px)
            .setContentText(MUSIC_DESCRIPTION)
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle().setMediaSession(mediaSession?.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .addAction(R.drawable.skip_previous_24px, "prev", prevIntent)
            .addAction(playPauseButton, "play", playIntent)
            .addAction(R.drawable.skip_next_24px, "next", nextIntent)
            .addAction(R.drawable.round_close_24, "Close", stopIntent)
            .setDeleteIntent(stopIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)

        if (cachedBitmap != null && cachedPaletteUrl == IMAGE_URL) {
            val bitmap = cachedBitmap!!
            val metadataWithArt = MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, MUSIC_TITLE)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, MUSIC_DESCRIPTION)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bitmap)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, bitmap)
                .build()
            mediaSession?.setMetadata(metadataWithArt)
            builder.setLargeIcon(bitmap)
            showBasicNotification(builder, playPauseButton != R.drawable.play_arrow_24px)
            return
        }

        if (IMAGE_URL.isNullOrBlank()) {
            showBasicNotification(builder, playPauseButton != R.drawable.play_arrow_24px)
            return
        }

        Glide.with(ctx.applicationContext)
            .asBitmap()
            .load(IMAGE_URL)
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(bitmap: Bitmap, transition: Transition<in Bitmap>?) {
                    try {
                        Palette.from(bitmap).generate { palette ->
                            val textSwatch = palette?.dominantSwatch
                            if (textSwatch != null) {
                                IMAGE_BG_COLOR = textSwatch.rgb
                                TEXT_ON_IMAGE_COLOR = textSwatch.titleTextColor
                                TEXT_ON_IMAGE_COLOR1 = textSwatch.bodyTextColor
                            }
                        }
                        val metadataWithArt = MediaMetadataCompat.Builder()
                            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, MUSIC_TITLE)
                            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, MUSIC_DESCRIPTION)
                            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration)
                            .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bitmap)
                            .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, bitmap)
                            .build()
                        mediaSession?.setMetadata(metadataWithArt)

                        builder.setLargeIcon(bitmap)
                        showBasicNotification(builder, playPauseButton != R.drawable.play_arrow_24px)
                    } catch (e: Exception) {
                        showBasicNotification(builder, playPauseButton != R.drawable.play_arrow_24px)
                    }
                }
                override fun onLoadCleared(placeholder: android.graphics.drawable.Drawable?) {}
                override fun onLoadFailed(errorDrawable: android.graphics.drawable.Drawable?) {
                    showBasicNotification(builder, playPauseButton != R.drawable.play_arrow_24px)
                }
            })
    }

    private fun showBasicNotification(builder: NotificationCompat.Builder, isPlaying: Boolean) {
        val notification = builder.build()
        latestNotification = notification
        if (isPlaying) {
            try {
                val intent = Intent(appContext, com.harsh.shah.saavnmp3.services.MusicService::class.java)
                androidx.core.content.ContextCompat.startForegroundService(
                    appContext!!,
                    intent
                )
                musicService?.startForeground(1, notification)
            } catch (e: Exception) {
                val manager = appContext?.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager?.notify(1, notification)
            }
        } else {
            if (!isTransitioning) {
                try { musicService?.stopForeground(false) } catch (e: Exception) {}
            }
            val manager = appContext?.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(1, notification)
        }
        updateWidget()
    }

    fun isPlayerPlaying(): Boolean {
        if (com.harsh.shah.saavnmp3.cast.CastManager.isCasting()) {
            return com.harsh.shah.saavnmp3.cast.CastManager.isRemotePlaying
        }
        val p = player ?: return false
        return p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playbackState != Player.STATE_IDLE
    }

    fun togglePlayPause() {
        if (com.harsh.shah.saavnmp3.cast.CastManager.isCasting()) {
            com.harsh.shah.saavnmp3.cast.CastManager.togglePlayPause()
            showNotification()
            updateWidget()
            return
        }
        val p = player ?: return
        if (isPlayerPlaying()) {
            p.pause()
        } else {
            if (p.playbackState == Player.STATE_IDLE) {
                if (!SONG_URL.isNullOrBlank() || TrackDownloader.findDownloadedFile(MUSIC_TITLE)?.exists() == true) {
                    prepareMediaPlayer()
                } else if (!MUSIC_ID.isNullOrBlank()) {
                    playTrack()
                }
            } else if (p.playbackState == Player.STATE_ENDED) {
                p.seekTo(0)
                p.play()
            } else {
                p.play()
            }
        }

        showNotification()
        savePlaybackSession()
        updateWidget()
    }

    fun prepareMediaPlayer() {
        val p = player ?: return
        isTransitioning = true
        if (p.isPlaying || p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING) {
            p.stop()
        }
        p.clearMediaItems()
        val localFile = TrackDownloader.findDownloadedFile(MUSIC_TITLE)
        val finalUrl = if (localFile != null && localFile.exists()) {
            isTrackDownloaded = true
            Uri.fromFile(localFile).toString()
        } else {
            if (SONG_URL.isNullOrEmpty()) {
                isTransitioning = false
                isPreparingUserSelection = false
                return
            }
            isTrackDownloaded = false
            var remoteUrl = SONG_URL ?: ""
            if (remoteUrl.startsWith("http:")) remoteUrl = remoteUrl.replace("http:", "https:")
            remoteUrl
        }
        acquireWakeLock(15000L)

        // Carry full metadata on the player item: the Android Auto Now Playing
        // card is rendered from the Media3 session, which reads the current
        // player's MediaItem. Items without metadata show a blank card.
        // (Merged: upstream offline finalUrl above + our Auto metadata here.)
        val mediaItemBuilder = MediaItem.Builder()
            .setUri(finalUrl)
            .setMediaId(MUSIC_ID ?: SONG_URL ?: "")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(MUSIC_TITLE ?: "Unknown")
                    .setArtist(MUSIC_DESCRIPTION ?: "")
                    .setArtworkUri(IMAGE_URL?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build()
            )
        if (!MUSIC_ID.isNullOrBlank() && !finalUrl.startsWith("file://")) {
            mediaItemBuilder.setCustomCacheKey("track_${MUSIC_ID}")
        }
        val mediaItem = mediaItemBuilder.build()
        if (MUSIC_ID != currentlyPlayingTrackId) {
            AudioWaveformAnalyzer.reset()
        }
        currentlyPlayingTrackId = MUSIC_ID
        val qIdx = trackQueue?.indexOf(MUSIC_ID) ?: -1
        if (qIdx >= 0) {
            track_position = qIdx
        }
        val startPosMs = pendingResumePositionMs.coerceAtLeast(0L)
        if (startPosMs > 0L) {
            p.setMediaItem(mediaItem, startPosMs)
        } else {
            p.setMediaItem(mediaItem)
        }
        p.playWhenReady = true
        p.prepare()
        if (com.harsh.shah.saavnmp3.cast.CastManager.isCasting()) {
            p.pause()
            appContext?.let { com.harsh.shah.saavnmp3.cast.CastManager.onTrackChanged(it) }
        }
        isPreparingUserSelection = false
        applyAudioEffects()
        savePlaybackSession()
        showNotification()
        updateWidget()
    }

    fun playNext(trackId: String?) {
        if (trackId.isNullOrEmpty()) return
        cancelAutoplay()
        clearShuffleHistory()
        val queue = trackQueue ?: ArrayList()
        queue.remove(trackId)
        
        val insertPos = if (track_position == -1) 0 else track_position + 1
        if (insertPos >= queue.size) {
            queue.add(trackId)
        } else {
            queue.add(insertPos, trackId)
        }
        trackQueue = queue
        
        if (track_position == -1) {
            track_position = 0
            MUSIC_ID = trackId
            playTrack()
        }
        savePlaybackSession()
        updateWidget()
    }

    fun addToQueue(trackId: String?) {
        if (trackId.isNullOrEmpty()) return
        cancelAutoplay()
        clearShuffleHistory()
        val queue = trackQueue ?: ArrayList()
        if (!queue.contains(trackId)) {
            queue.add(trackId)
        }
        trackQueue = queue
        
        if (track_position == -1) {
            track_position = 0
            MUSIC_ID = trackId
            playTrack()
        }
        savePlaybackSession()
        updateWidget()
    }

    fun playTrack() {
        val targetId = MUSIC_ID
        if (targetId.isNullOrEmpty()) {
            isTransitioning = false
            isPreparingUserSelection = false
            releaseWakeLock()
            return
        }
        val requestSeq = ++playbackRequestSeq
        cancelAutoplay()
        isTransitioning = true
        isPreparingUserSelection = true
        acquireWakeLock(30000L)

        val ctx = BaseApplicationClass.currentActivity ?: appContext ?: return
        ApiManager(ctx).retrieveSongById(targetId, null, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                if (playbackRequestSeq != requestSeq || MUSIC_ID != targetId) {
                    return
                }
                try {
                    val songResponse = Gson().fromJson(response, SongResponse::class.java)
                    if (songResponse?.success == true && !songResponse.data.isNullOrEmpty()) {
                        CURRENT_TRACK = songResponse
                        val firstSong = songResponse.data[0] ?: return
                        MUSIC_TITLE = firstSong.name()
                        MUSIC_DESCRIPTION = "${MusicOverviewActivity.convertPlayCount(firstSong.playCount ?: 0)} plays | ${firstSong.year} | ${firstSong.copyright}"
                        firstSong.image?.lastOrNull()?.url?.let { IMAGE_URL = it }
                        SONG_URL = getDownloadUrl(firstSong.downloadUrl)
                        cacheTrackMetadata(ctx, targetId, MUSIC_TITLE, MUSIC_DESCRIPTION, IMAGE_URL, SONG_URL)
                        setMusicDetails(IMAGE_URL, MUSIC_TITLE, MUSIC_DESCRIPTION, targetId)
                        prepareMediaPlayer()

                        // Record to recently played history
                        val primaryArtist = firstSong.artists?.primary?.firstOrNull()
                        val artistsStr = firstSong.artists?.all?.joinToString(", ") { it?.name() ?: "" } ?: ""
                        sharedPreferenceManager?.addRecentlyPlayed(
                            com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries.Library.Songs(
                                firstSong.id,
                                firstSong.name(),
                                artistsStr,
                                IMAGE_URL
                            ),
                            artistId = primaryArtist?.id,
                            artistName = primaryArtist?.name()
                        )
                    } else if (!tryPlayOfflineTrack(ctx, targetId) && !tryPlayCachedTrack(ctx, targetId)) {
                        isTransitioning = false
                        isPreparingUserSelection = false
                        releaseWakeLock()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error parsing song response in playTrack", e)
                    if (!tryPlayOfflineTrack(ctx, targetId) && !tryPlayCachedTrack(ctx, targetId)) {
                        isTransitioning = false
                        isPreparingUserSelection = false
                        releaseWakeLock()
                    }
                }
            }
            override fun onErrorResponse(tag: String?, message: String?) {
                if (playbackRequestSeq != requestSeq || MUSIC_ID != targetId) return
                if (!tryPlayOfflineTrack(ctx, targetId) && !tryPlayCachedTrack(ctx, targetId)) {
                    isTransitioning = false
                    isPreparingUserSelection = false
                    releaseWakeLock()
                }
            }
        })
    }

    private data class CachedTrackMeta(
        val id: String,
        val title: String?,
        val description: String?,
        val imageUrl: String?,
        val songUrl: String?
    )

    private fun cacheTrackMetadata(
        ctx: Context,
        id: String,
        title: String?,
        description: String?,
        imageUrl: String?,
        songUrl: String?
    ) {
        if (songUrl.isNullOrBlank()) return
        try {
            val prefs = ctx.getSharedPreferences("melotune_track_cache", Context.MODE_PRIVATE)
            val meta = CachedTrackMeta(id, title, description, imageUrl, songUrl)
            prefs.edit().putString("meta_$id", Gson().toJson(meta)).apply()
        } catch (_: Exception) {
        }
    }

    private fun tryPlayCachedTrack(ctx: Context, targetId: String): Boolean {
        return try {
            val prefs = ctx.getSharedPreferences("melotune_track_cache", Context.MODE_PRIVATE)
            val raw = prefs.getString("meta_$targetId", null) ?: return false
            val meta = Gson().fromJson(raw, CachedTrackMeta::class.java) ?: return false
            val url = meta.songUrl?.takeIf { it.isNotBlank() } ?: return false
            val cache = simpleCache ?: return false
            val cachedByKey = cache.getCachedBytes("track_$targetId", 0L, Long.MAX_VALUE)
            val cachedByUrl = cache.getCachedBytes(url, 0L, Long.MAX_VALUE)
            if (cachedByKey <= 0L && cachedByUrl <= 0L) return false

            MUSIC_TITLE = meta.title ?: targetId
            MUSIC_DESCRIPTION = "${meta.description.orEmpty()} (Cached)".trim()
            IMAGE_URL = meta.imageUrl
            SONG_URL = url
            setMusicDetails(IMAGE_URL, MUSIC_TITLE, MUSIC_DESCRIPTION, targetId)
            prepareMediaPlayer()
            true
        } catch (e: Exception) {
            Log.e(TAG, "tryPlayCachedTrack failed", e)
            false
        }
    }

    private fun tryPlayOfflineTrack(ctx: Context, targetId: String): Boolean {
        val localTrack = TrackDownloader.findDownloadedTrack(ctx, targetId) ?: return false
        val file = localTrack.file?.takeIf { it.exists() } ?: return false
        MUSIC_TITLE = localTrack.title ?: targetId
        MUSIC_DESCRIPTION = "${localTrack.artist ?: "Unknown"} | Offline"
        SONG_URL = Uri.fromFile(file).toString()
        setMusicDetails(null, MUSIC_TITLE, MUSIC_DESCRIPTION, targetId)
        prepareMediaPlayer()
        return true
    }

    private var isFetchingAutoplay = false

    private fun fetchAndAppendAutoplayRecommendations(currentSong: SongResponse.Song) {
        if (isFetchingAutoplay) return
        isFetchingAutoplay = true
        val currentRequestId = ++autoplayRequestId
        val reqSeqSnapshot = playbackRequestSeq
        val currentSongId = currentSong.id ?: return
        val currentPosSnapshot = track_position
        val ctx = appContext ?: BaseApplicationClass.currentActivity ?: return

        RecommendationManager.getRecommendationsForSong(ctx, currentSong, limit = 10) { recommendedSongs ->
            isFetchingAutoplay = false
            // Verify that this autoplay callback is still valid and wasn't superseded by user selecting a track
            if (currentRequestId != autoplayRequestId || reqSeqSnapshot != playbackRequestSeq) {
                Log.d(TAG, "Autoplay discarded: newer request or user selection occurred")
                return@getRecommendationsForSong
            }
            if (MUSIC_ID != currentSongId || track_position != currentPosSnapshot) {
                Log.d(TAG, "Autoplay discarded: active track or position changed")
                return@getRecommendationsForSong
            }

            if (recommendedSongs.isNotEmpty()) {
                val queue = trackQueue ?: ArrayList()
                val newIds = recommendedSongs.mapNotNull { it.id }.filter { !queue.contains(it) }
                if (newIds.isNotEmpty()) {
                    queue.addAll(newIds)
                    trackQueue = queue
                    savePlaybackSession()
                    // Only advance if the user is still at the end of the previous queue
                    if (track_position == currentPosSnapshot && track_position < queue.size - 1) {
                        track_position++
                        MUSIC_ID = queue[track_position]
                        playTrack()
                        showNotification()
                        updateWidget()
                        val act = BaseApplicationClass.currentActivity
                        if (act != null) {
                            android.widget.Toast.makeText(act, "Autoplay: Playing recommended tracks", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        player?.playbackParameters = androidx.media3.common.PlaybackParameters(speed)
    }

    fun getPlaybackSpeed(): Float {
        return player?.playbackParameters?.speed ?: 1.0f
    }

    fun nextTrack() {
        acquireWakeLock(30000L)
        isTransitioning = true

        // Car queue active: advance inside it instead of rebuilding playback
        // from the phone queue (which would wipe the Auto queue).
        player?.let { p ->
            if (isAutoQueueActive(p)) {
                if (p.hasNextMediaItem()) p.seekToNextMediaItem()
                else {
                    p.seekTo(0)
                    p.play()
                }
                isTransitioning = false
                releaseWakeLock()
                return
            }
        }

        if (trackQueue.isNullOrEmpty()) {
            if (!MUSIC_ID.isNullOrEmpty()) {
                trackQueue = arrayListOf(MUSIC_ID)
                track_position = 0
            } else {
                isTransitioning = false
                releaseWakeLock()
                return
            }
        }
        val p = player ?: run {
            isTransitioning = false
            releaseWakeLock()
            return
        }

        if (trackQueue!!.isEmpty()) {
            isTransitioning = false
            releaseWakeLock()
            return
        }

        if (p.shuffleModeEnabled && trackQueue!!.size > 1) {
            if (shuffleHistoryIndex >= 0 && shuffleHistoryIndex < shuffleHistory.size - 1) {
                shuffleHistoryIndex++
                track_position = shuffleHistory[shuffleHistoryIndex]
            } else {
                var newPos: Int
                do { newPos = (Math.random() * trackQueue!!.size).toInt() } while (newPos == track_position)
                track_position = newPos
                shuffleHistory.add(track_position)
                shuffleHistoryIndex = shuffleHistory.size - 1
            }
        } else {
            if (track_position >= trackQueue!!.size - 1) {
                when (p.repeatMode) {
                    Player.REPEAT_MODE_ONE -> {
                        p.seekTo(0)
                        p.play()
                        isTransitioning = false
                        releaseWakeLock()
                        return
                    }
                    Player.REPEAT_MODE_ALL -> {
                        track_position = 0
                    }
                    else -> {
                        // Check Autoplay Recommended Music
                        val prefs = sharedPreferenceManager ?: appContext?.let { SharedPreferenceManager.getInstance(it) }
                        if (prefs?.isAutoplayEnabled == true && CURRENT_TRACK?.data?.isNotEmpty() == true) {
                            val currentSong = CURRENT_TRACK!!.data!![0]
                            if (currentSong != null) {
                                fetchAndAppendAutoplayRecommendations(currentSong)
                                return
                            }
                        }
                        // If no autoplay, restart current track or seek to beginning
                        p.seekTo(0)
                        p.play()
                        isTransitioning = false
                        releaseWakeLock()
                        return
                    }
                }
            } else {
                track_position++
            }
        }
        
        try {
            pendingResumePositionMs = 0L
            restoredDurationMs = 0L
            restoredSessionNeedsUrlRetry = false
            MUSIC_ID = trackQueue!![track_position]
            playTrack()
            savePlaybackSession()
            showNotification()
            updateWidget()
        } catch (e: Exception) {
            if (trackQueue!!.isNotEmpty()) {
                pendingResumePositionMs = 0L
                restoredDurationMs = 0L
                restoredSessionNeedsUrlRetry = false
                track_position = 0
                MUSIC_ID = trackQueue!![0]
                playTrack()
                savePlaybackSession()
            } else {
                isTransitioning = false
                releaseWakeLock()
            }
        }
    }

    fun prevTrack() {
        acquireWakeLock(30000L)
        isTransitioning = true

        // Car queue active: move inside it instead of rebuilding playback
        // from the phone queue (which would wipe the Auto queue).
        player?.let { p ->
            if (isAutoQueueActive(p)) {
                if (p.currentPosition > 3000) p.seekTo(0)
                else p.seekToPreviousMediaItem()
                p.play()
                isTransitioning = false
                releaseWakeLock()
                return
            }
        }

        if (trackQueue.isNullOrEmpty()) {
            if (!MUSIC_ID.isNullOrEmpty()) {
                player?.seekTo(0)
                player?.play()
            }
            isTransitioning = false
            releaseWakeLock()
            return
        }
        val p = player ?: run {
            isTransitioning = false
            releaseWakeLock()
            return
        }

        if (p.currentPosition > 3000) {
            p.seekTo(0)
            p.play()
            isTransitioning = false
            releaseWakeLock()
            return
        }

        if (p.shuffleModeEnabled && trackQueue!!.size > 1) {
            if (shuffleHistoryIndex > 0 && shuffleHistoryIndex <= shuffleHistory.size - 1) {
                shuffleHistoryIndex--
                track_position = shuffleHistory[shuffleHistoryIndex]
            } else {
                track_position = (Math.random() * trackQueue!!.size).toInt()
            }
        } else {
            if (track_position <= 0) {
                if (p.repeatMode == Player.REPEAT_MODE_ALL) {
                    track_position = trackQueue!!.size - 1
                } else {
                    p.seekTo(0)
                    p.play()
                    isTransitioning = false
                    releaseWakeLock()
                    return
                }
            } else {
                track_position--
            }
        }
        
        pendingResumePositionMs = 0L
        restoredDurationMs = 0L
        restoredSessionNeedsUrlRetry = false
        MUSIC_ID = trackQueue!![track_position]
        playTrack()
        savePlaybackSession()
        showNotification()
        updateWidget()
    }

    /** Resolves the actual artist name(s) for stats rather than the player subtitle string. */
    fun resolveCurrentArtistName(): String {
        val currentId = MUSIC_ID
        val track = CURRENT_TRACK?.data?.firstOrNull { it?.id == currentId }
            ?: CURRENT_TRACK?.data?.firstOrNull()
        val primary = track?.artists?.primary
            ?.mapNotNull { it?.name()?.trim()?.takeIf { n -> n.isNotBlank() } }
            ?.distinct()
            ?.joinToString(", ")
        if (!primary.isNullOrBlank()) return primary

        val all = track?.artists?.all
            ?.mapNotNull { it?.name()?.trim()?.takeIf { n -> n.isNotBlank() } }
            ?.distinct()
            ?.joinToString(", ")
        if (!all.isNullOrBlank()) return all

        val offlineMatch = MUSIC_DESCRIPTION?.substringBefore(" | Offline", "")?.trim()
        if (!offlineMatch.isNullOrBlank() && MUSIC_DESCRIPTION?.endsWith("| Offline") == true) {
            return offlineMatch
        }

        val recentArtist = currentId?.let { id ->
            sharedPreferenceManager?.getRecentlyPlayed()
                ?.firstOrNull { it.id == id }
                ?.description
                ?.trim()
        }
        if (!recentArtist.isNullOrBlank() && !recentArtist.contains(" plays |", ignoreCase = true)) {
            return recentArtist
        }

        val desc = MUSIC_DESCRIPTION?.trim().orEmpty()
        if (desc.isNotBlank() && !desc.contains(" plays |", ignoreCase = true)) {
            return desc
        }
        return "Unknown Artist"
    }

    private fun flushListeningStatsSession() {
        val ctx = appContext ?: return
        if (statsStartedPlayingMs > 0L) {
            val delta = (android.os.SystemClock.elapsedRealtime() - statsStartedPlayingMs)
                .coerceIn(0L, 600_000L)
            statsAccumulatedMs += delta
            statsStartedPlayingMs = 0L
        }
        val totalMs = statsAccumulatedMs
        val id = statsTrackId
        val title = statsTrackTitle
        if (!id.isNullOrBlank() && !title.isNullOrBlank() && totalMs >= ListeningStatsManager.MIN_VALID_PLAY_MS) {
            ListeningStatsManager.recordPlaySession(
                context = ctx,
                songId = id,
                title = title,
                artistName = statsTrackArtist,
                albumName = statsTrackAlbum,
                imageUrl = statsTrackImage,
                durationPlayedMs = totalMs
            )
            PlaybackLogCollector.log("Stats", "Logged play '${title}' (${totalMs / 1000}s)")
        }
        statsAccumulatedMs = 0L
        statsTrackId = null
        statsTrackTitle = null
        statsTrackArtist = null
        statsTrackAlbum = null
        statsTrackImage = null
    }

    private fun getStateString(state: Int): String = when (state) {
        Player.STATE_IDLE -> "IDLE"
        Player.STATE_BUFFERING -> "BUFFERING"
        Player.STATE_READY -> "READY"
        Player.STATE_ENDED -> "ENDED"
        else -> "UNKNOWN"
    }
}

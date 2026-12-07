package com.example.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.R
import com.example.data.model.EqualizerState
import com.example.data.model.ReverbPresetOption
import com.example.data.model.parseEnumOrDefault
import com.example.data.repository.NexoRepository
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class NexoPlaybackService : MediaSessionService() {

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "nexo_open_now_playing"
        const val CMD_SYNC_EQUALIZER = "nexo.cmd.SYNC_EQUALIZER"
        const val CMD_STOP_SERVICE = "nexo.cmd.STOP_SERVICE"
        const val CMD_GET_EQ_CAPABILITIES = "nexo.cmd.GET_EQ_CAPABILITIES"
        const val CMD_SET_SLEEP_TIMER = "nexo.cmd.SET_SLEEP_TIMER"
        const val CMD_CANCEL_SLEEP_TIMER = "nexo.cmd.CANCEL_SLEEP_TIMER"
        const val CMD_SET_AUDIO_TRANSITIONS = "nexo.cmd.SET_AUDIO_TRANSITIONS"
        const val CMD_SET_AB_LOOP = "nexo.cmd.SET_AB_LOOP"
        const val CMD_SET_DEVICE_AUDIO_BEHAVIOR = "nexo.cmd.SET_DEVICE_AUDIO_BEHAVIOR"
        const val KEY_EQ_ENABLED = "eq_enabled"
        const val KEY_EQ_BANDS = "eq_bands"
        const val KEY_EQ_PRESET_ID = "eq_preset_id"
        const val KEY_BASS_ENABLED = "bass_enabled"
        const val KEY_BASS_STRENGTH = "bass_strength"
        const val KEY_VIRT_ENABLED = "virt_enabled"
        const val KEY_VIRT_STRENGTH = "virt_strength"
        const val KEY_REVERB_ENABLED = "reverb_enabled"
        const val KEY_REVERB_PRESET = "reverb_preset"
        const val KEY_BALANCE = "balance"
        const val KEY_EQ_SUPPORTED = "eq_supported"
        const val KEY_BASS_SUPPORTED = "bass_supported"
        const val KEY_VIRT_SUPPORTED = "virt_supported"
        const val KEY_VIRT_STRENGTH_SUPPORTED = "virt_strength_supported"
        const val KEY_REVERB_SUPPORTED = "reverb_supported"
        const val KEY_HW_ATTACHED = "hw_attached"
        const val KEY_MIN_MB = "min_mb"
        const val KEY_MAX_MB = "max_mb"
        const val KEY_FALLBACK_ART_RES = "nexo_fallback_art_res"
        const val KEY_AUDIO_URI = "nexo_audio_uri"
        const val KEY_SLEEP_DURATION_MS = "nexo_sleep_duration_ms"
        const val KEY_SLEEP_END_OF_TRACK = "nexo_sleep_end_of_track"
        const val KEY_SLEEP_TRACKS_COUNT = "nexo_sleep_tracks_count"
        const val KEY_SLEEP_REMAINING_TRACKS = "nexo_sleep_remaining_tracks"
        const val KEY_SLEEP_FADE_OUT = "nexo_sleep_fade_out"
        const val KEY_SLEEP_REMAINING_MS = "nexo_sleep_remaining_ms"
        const val KEY_CROSSFADE_SECONDS = "nexo_crossfade_seconds"
        const val KEY_GAPLESS_ENABLED = "nexo_gapless_enabled"
        const val KEY_REPLAY_GAIN_ENABLED = "nexo_replay_gain_enabled"
        const val KEY_AB_START_MS = "nexo_ab_start_ms"
        const val KEY_AB_END_MS = "nexo_ab_end_ms"
        const val KEY_PAUSE_ON_UNPLUG = "nexo_pause_on_unplug"
        const val KEY_AUTO_PLAY_ON_CONNECT = "nexo_auto_play_on_connect"

        private const val PREVIOUS_RESTART_THRESHOLD_MS = 3500L
        private const val SLEEP_FADE_WINDOW_MS = 10_000L
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: NexoRepository
    private lateinit var balanceProcessor: BalanceAudioProcessor
    private lateinit var effectsManager: NexoAudioEffectsManager
    private lateinit var normalizationManager: AudioNormalizationManager
    private lateinit var bitmapLoader: NexoBitmapLoader
    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var snapshotJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var crossfadeJob: Job? = null
    private var fadeInJob: Job? = null
    private var normalizationJob: Job? = null
    private var abLoopJob: Job? = null
    private var sleepEndElapsedMs: Long = 0L
    private var sleepEndOfTrack: Boolean = false
    private var sleepRemainingTracks: Int = 0
    private var sleepFadeOut: Boolean = true
    private var crossfadeSeconds: Int = 0
    private var gaplessEnabled: Boolean = true
    private var replayGainEnabled: Boolean = false
    private var abLoopStartMs: Long = -1L
    private var abLoopEndMs: Long = -1L
    private var pauseOnHeadsetDisconnect: Boolean = true
    private var autoPlayOnHeadsetConnect: Boolean = false
    private var audioManager: AudioManager? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var audioCallbackRegisteredAtMs: Long = 0L
    private var lastTrackedTrackId: String? = null
    private var lastTrackedDurationMs: Long = 0L
    private var lastTrackedPositionMs: Long = 0L
    private var lastListenTickElapsedMs: Long = 0L
    private var activeCrossfadeMediaId: String? = null

    override fun onCreate() {
        super.onCreate()
        repository = NexoRepository(applicationContext)
        balanceProcessor = BalanceAudioProcessor()
        effectsManager = NexoAudioEffectsManager(balanceProcessor)
        normalizationManager = AudioNormalizationManager(applicationContext)
        bitmapLoader = NexoBitmapLoader(applicationContext)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(balanceProcessor))
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val extractorsFactory = NexoExtractorsFactory()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, extractorsFactory))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        // Smart Previous behavior for headsets, lock screen, and notification
        val smartPlayer = object : ForwardingPlayer(player) {
            private fun performSmartPrevious(seekSuper: () -> Unit) {
                when {
                    currentPosition > PREVIOUS_RESTART_THRESHOLD_MS -> seekTo(0L)
                    hasPreviousMediaItem() -> seekSuper()
                    else -> seekTo(0L)
                }
            }

            override fun seekToPrevious() = performSmartPrevious { super.seekToPrevious() }

            override fun seekToPreviousMediaItem() = performSmartPrevious { super.seekToPreviousMediaItem() }
        }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                effectsManager.attachToSession(audioSessionId)
                normalizationManager.attachToSession(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                lastTrackedTrackId = player.currentMediaItem?.mediaId
                lastTrackedDurationMs = player.duration.coerceAtLeast(0L)
                lastTrackedPositionMs = player.currentPosition.coerceAtLeast(0L)
                if (isPlaying) {
                    effectsManager.attachToSession(player.audioSessionId)
                    normalizationManager.attachToSession(player.audioSessionId)
                    lastListenTickElapsedMs = SystemClock.elapsedRealtime()
                    startSnapshotLoop()
                    startCrossfadeMonitor(player)
                    startAbLoopMonitor(player)
                } else {
                    flushListenDuration(player)
                    snapshotJob?.cancel()
                    crossfadeJob?.cancel()
                    abLoopJob?.cancel()
                    persistTrackResumePosition(
                        trackId = lastTrackedTrackId,
                        positionMs = lastTrackedPositionMs,
                        durationMs = lastTrackedDurationMs,
                        completedNaturally = false,
                    )
                    saveCurrentSnapshot(player)
                }
                syncHomeWidget(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                flushListenDuration(player)
                persistTrackResumePosition(
                    trackId = lastTrackedTrackId,
                    positionMs = lastTrackedPositionMs,
                    durationMs = lastTrackedDurationMs,
                    completedNaturally = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                )
                lastTrackedTrackId = mediaItem?.mediaId
                lastTrackedDurationMs = player.duration.coerceAtLeast(0L)
                lastTrackedPositionMs = 0L
                lastListenTickElapsedMs = if (player.isPlaying) {
                    SystemClock.elapsedRealtime()
                } else 0L
                effectsManager.attachToSession(player.audioSessionId)
                normalizationManager.attachToSession(player.audioSessionId)
                if (abLoopStartMs >= 0L || abLoopEndMs >= 0L) {
                    abLoopStartMs = -1L
                    abLoopEndMs = -1L
                    abLoopJob?.cancel()
                    publishSessionExtras()
                }
                if (sleepEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    player.pause()
                    player.volume = normalizationManager.getCurrentVolumeScale()
                    clearSleepTimer(player)
                } else if (sleepRemainingTracks > 0 && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    sleepRemainingTracks--
                    if (sleepRemainingTracks <= 0) {
                        player.pause()
                        player.volume = normalizationManager.getCurrentVolumeScale()
                        clearSleepTimer(player)
                    } else {
                        publishSessionExtras()
                    }
                } else if (!gaplessEnabled && crossfadeSeconds == 0 &&
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    player.isPlaying
                ) {
                    serviceScope.launch {
                        player.pause()
                        delay(260L)
                        player.play()
                    }
                }
                activeCrossfadeMediaId = null
                refreshTrackNormalization(player, mediaItem)
                mediaItem?.mediaId?.let { id ->
                    serviceScope.launch(Dispatchers.IO) {
                        repository.recordRecentlyPlayed(id)
                    }
                }
                saveCurrentSnapshot(player)
                syncHomeWidget(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if ((sleepEndOfTrack || sleepRemainingTracks > 0) && playbackState == Player.STATE_ENDED) {
                    player.pause()
                    player.volume = normalizationManager.getCurrentVolumeScale()
                    clearSleepTimer(player)
                }
                if (playbackState == Player.STATE_ENDED) {
                    persistTrackResumePosition(
                        trackId = player.currentMediaItem?.mediaId,
                        positionMs = 0L,
                        durationMs = player.duration.coerceAtLeast(0L),
                        completedNaturally = true,
                    )
                }
            }
        })

        effectsManager.attachToSession(player.audioSessionId)
        normalizationManager.attachToSession(player.audioSessionId)

        serviceScope.launch {
            val savedEq = repository.equalizerFlow.first()
            effectsManager.applyState(savedEq)
            val savedSettings = repository.settingsFlow.first()
            crossfadeSeconds = savedSettings.crossfadeSeconds.coerceIn(0, 10)
            gaplessEnabled = savedSettings.gaplessEnabled
            replayGainEnabled = savedSettings.replayGainEnabled
            pauseOnHeadsetDisconnect = savedSettings.pauseOnHeadsetDisconnect
            autoPlayOnHeadsetConnect = savedSettings.autoPlayOnHeadsetConnect
            player.setHandleAudioBecomingNoisy(pauseOnHeadsetDisconnect)
            refreshTrackNormalization(player, player.currentMediaItem)
        }

        registerHeadsetConnectMonitor(player)

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val isTrustedCaller = controller.packageName == packageName
                val builder = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                if (isTrustedCaller) {
                    builder
                        .add(SessionCommand(CMD_SYNC_EQUALIZER, Bundle.EMPTY))
                        .add(SessionCommand(CMD_STOP_SERVICE, Bundle.EMPTY))
                        .add(SessionCommand(CMD_GET_EQ_CAPABILITIES, Bundle.EMPTY))
                        .add(SessionCommand(CMD_SET_SLEEP_TIMER, Bundle.EMPTY))
                        .add(SessionCommand(CMD_CANCEL_SLEEP_TIMER, Bundle.EMPTY))
                        .add(SessionCommand(CMD_SET_AUDIO_TRANSITIONS, Bundle.EMPTY))
                        .add(SessionCommand(CMD_SET_AB_LOOP, Bundle.EMPTY))
                        .add(SessionCommand(CMD_SET_DEVICE_AUDIO_BEHAVIOR, Bundle.EMPTY))
                }

                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(builder.build())
                    .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                if (controller.packageName != packageName) {
                    return Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_ERROR_PERMISSION_DENIED)
                    )
                }
                when (customCommand.customAction) {
                    CMD_SYNC_EQUALIZER -> {
                        val bands = args.getIntArray(KEY_EQ_BANDS)?.toList() ?: List(10) { 0 }
                        val eqState = EqualizerState(
                            enabled = args.getBoolean(KEY_EQ_ENABLED, false),
                            bandLevelsMb = bands,
                            selectedPresetId = args.getString(KEY_EQ_PRESET_ID, "normal"),
                            bassBoostEnabled = args.getBoolean(KEY_BASS_ENABLED, false),
                            bassBoostStrength = args.getInt(KEY_BASS_STRENGTH, 0),
                            virtualizerEnabled = args.getBoolean(KEY_VIRT_ENABLED, false),
                            virtualizerStrength = args.getInt(KEY_VIRT_STRENGTH, 0),
                            reverbEnabled = args.getBoolean(KEY_REVERB_ENABLED, false),
                            reverbPreset = parseEnumOrDefault(
                                args.getString(KEY_REVERB_PRESET, ReverbPresetOption.NONE.name),
                                ReverbPresetOption.NONE,
                            ),
                            balance = args.getFloat(KEY_BALANCE, 0f),
                        )
                        effectsManager.attachToSession(player.audioSessionId)
                        effectsManager.applyState(eqState)
                        return Futures.immediateFuture(
                            SessionResult(SessionResult.RESULT_SUCCESS, buildCapabilitiesBundle())
                        )
                    }

                    CMD_GET_EQ_CAPABILITIES -> {
                        effectsManager.attachToSession(player.audioSessionId)
                        return Futures.immediateFuture(
                            SessionResult(SessionResult.RESULT_SUCCESS, buildCapabilitiesBundle())
                        )
                    }

                    CMD_SET_SLEEP_TIMER -> {
                        val durationMs = args.getLong(KEY_SLEEP_DURATION_MS, 0L)
                        val endOfTrack = args.getBoolean(KEY_SLEEP_END_OF_TRACK, false)
                        val tracksCount = args.getInt(KEY_SLEEP_TRACKS_COUNT, 0)
                        val fadeOut = args.getBoolean(KEY_SLEEP_FADE_OUT, true)
                        configureSleepTimer(player, durationMs, endOfTrack, tracksCount, fadeOut)
                        return Futures.immediateFuture(
                            SessionResult(SessionResult.RESULT_SUCCESS, buildSessionExtrasBundle())
                        )
                    }

                    CMD_CANCEL_SLEEP_TIMER -> {
                        clearSleepTimer(player)
                        return Futures.immediateFuture(
                            SessionResult(SessionResult.RESULT_SUCCESS, buildSessionExtrasBundle())
                        )
                    }

                    CMD_SET_AUDIO_TRANSITIONS -> {
                        crossfadeSeconds = args.getInt(KEY_CROSSFADE_SECONDS, crossfadeSeconds).coerceIn(0, 10)
                        gaplessEnabled = args.getBoolean(KEY_GAPLESS_ENABLED, gaplessEnabled)
                        replayGainEnabled = args.getBoolean(KEY_REPLAY_GAIN_ENABLED, replayGainEnabled)
                        refreshTrackNormalization(player, player.currentMediaItem)
                        if (player.isPlaying) {
                            startCrossfadeMonitor(player)
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    CMD_SET_AB_LOOP -> {
                        val startMs = args.getLong(KEY_AB_START_MS, -1L)
                        val endMs = args.getLong(KEY_AB_END_MS, -1L)
                        abLoopStartMs = startMs
                        abLoopEndMs = if (startMs >= 0L && endMs > startMs + 300L) endMs else -1L
                        if (player.isPlaying && abLoopStartMs >= 0L && abLoopEndMs > abLoopStartMs) {
                            startAbLoopMonitor(player)
                        } else {
                            abLoopJob?.cancel()
                        }
                        publishSessionExtras()
                        return Futures.immediateFuture(
                            SessionResult(SessionResult.RESULT_SUCCESS, buildSessionExtrasBundle())
                        )
                    }

                    CMD_SET_DEVICE_AUDIO_BEHAVIOR -> {
                        pauseOnHeadsetDisconnect = args.getBoolean(KEY_PAUSE_ON_UNPLUG, pauseOnHeadsetDisconnect)
                        autoPlayOnHeadsetConnect = args.getBoolean(KEY_AUTO_PLAY_ON_CONNECT, autoPlayOnHeadsetConnect)
                        player.setHandleAudioBecomingNoisy(pauseOnHeadsetDisconnect)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    CMD_STOP_SERVICE -> {
                        clearSleepTimer(player)
                        flushListenDuration(player)
                        saveCurrentSnapshot(player)
                        player.stop()
                        syncHomeWidget(player)
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        val session = MediaSession.Builder(this, smartPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(sessionCallback)
            .setBitmapLoader(bitmapLoader)
            .build()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_nexo_notification)
        setMediaNotificationProvider(notificationProvider)

        exoPlayer = player
        mediaSession = session
    }

    private fun buildCapabilitiesBundle(): Bundle {
        val s = effectsManager.stateFlow.value
        return Bundle().apply {
            putBoolean(KEY_EQ_SUPPORTED, s.eqSupported)
            putBoolean(KEY_BASS_SUPPORTED, s.bassBoostSupported)
            putBoolean(KEY_VIRT_SUPPORTED, s.virtualizerSupported)
            putBoolean(KEY_VIRT_STRENGTH_SUPPORTED, s.virtualizerStrengthSupported)
            putBoolean(KEY_REVERB_SUPPORTED, s.reverbSupported)
            putBoolean(KEY_HW_ATTACHED, s.hardwareAttached)
            putInt(KEY_MIN_MB, s.minLevelMb)
            putInt(KEY_MAX_MB, s.maxLevelMb)
        }
    }

    private fun configureSleepTimer(
        player: ExoPlayer,
        durationMs: Long,
        endOfTrack: Boolean,
        trackCount: Int,
        fadeOut: Boolean,
    ) {
        sleepTimerJob?.cancel()
        player.volume = normalizationManager.getCurrentVolumeScale()
        sleepFadeOut = fadeOut
        sleepEndOfTrack = endOfTrack
        sleepRemainingTracks = if (!endOfTrack && durationMs <= 0L) trackCount.coerceAtLeast(0) else 0
        if (endOfTrack || sleepRemainingTracks > 0) {
            sleepEndElapsedMs = 0L
            publishSessionExtras()
            return
        }
        if (durationMs <= 0L) {
            sleepEndElapsedMs = 0L
            publishSessionExtras()
            return
        }
        sleepEndElapsedMs = SystemClock.elapsedRealtime() + durationMs
        publishSessionExtras()
        sleepTimerJob = serviceScope.launch {
            while (isActive && sleepEndElapsedMs > 0L) {
                val remaining = sleepEndElapsedMs - SystemClock.elapsedRealtime()
                if (remaining <= 0L) {
                    player.pause()
                    player.volume = normalizationManager.getCurrentVolumeScale()
                    clearSleepTimer(player)
                    break
                }
                if (sleepFadeOut && remaining <= SLEEP_FADE_WINDOW_MS && player.isPlaying) {
                    val baseVol = normalizationManager.getCurrentVolumeScale()
                    player.volume = baseVol * (remaining.toFloat() / SLEEP_FADE_WINDOW_MS.toFloat()).coerceIn(0.05f, 1f)
                } else if (player.volume != normalizationManager.getCurrentVolumeScale()) {
                    player.volume = normalizationManager.getCurrentVolumeScale()
                }
                publishSessionExtras()
                delay(1000L)
            }
        }
    }

    private fun clearSleepTimer(player: ExoPlayer) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepEndElapsedMs = 0L
        sleepEndOfTrack = false
        sleepRemainingTracks = 0
        player.volume = normalizationManager.getCurrentVolumeScale()
        publishSessionExtras()
    }

    private fun buildSessionExtrasBundle(): Bundle {
        val remaining = if (sleepEndElapsedMs > 0L) {
            (sleepEndElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        } else 0L
        return Bundle().apply {
            putLong(KEY_SLEEP_REMAINING_MS, remaining)
            putBoolean(KEY_SLEEP_END_OF_TRACK, sleepEndOfTrack)
            putInt(KEY_SLEEP_REMAINING_TRACKS, sleepRemainingTracks)
            putBoolean(KEY_SLEEP_FADE_OUT, sleepFadeOut)
            putLong(KEY_AB_START_MS, abLoopStartMs)
            putLong(KEY_AB_END_MS, abLoopEndMs)
        }
    }

    private fun publishSessionExtras() {
        mediaSession?.setSessionExtras(buildSessionExtrasBundle())
    }

    private fun startAbLoopMonitor(player: ExoPlayer) {
        abLoopJob?.cancel()
        val start = abLoopStartMs
        val end = abLoopEndMs
        if (start < 0L || end <= start + 300L) return
        abLoopJob = serviceScope.launch {
            while (isActive && player.isPlaying && abLoopStartMs >= 0L && abLoopEndMs > abLoopStartMs + 300L) {
                if (player.currentPosition >= abLoopEndMs) {
                    player.seekTo(abLoopStartMs)
                }
                delay(120L)
            }
        }
    }

    private fun registerHeadsetConnectMonitor(player: ExoPlayer) {
        val am = audioManager ?: return
        audioCallbackRegisteredAtMs = SystemClock.elapsedRealtime()
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (!autoPlayOnHeadsetConnect) return
                // Ignore the initial callback delivered right after registration
                if (SystemClock.elapsedRealtime() - audioCallbackRegisteredAtMs < 1200L) return
                val hasOutputHeadset = addedDevices.any { dev ->
                    dev.isSink && isExternalHeadsetOrSpeakerType(dev.type)
                }
                if (hasOutputHeadset && !player.isPlaying && player.mediaItemCount > 0) {
                    if (player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                    }
                    player.play()
                }
            }
        }
        audioDeviceCallback = callback
        runCatching {
            am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        }
    }

    private fun isExternalHeadsetOrSpeakerType(type: Int): Boolean {
        if (type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && type == AudioDeviceInfo.TYPE_USB_HEADSET) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        ) {
            return true
        }
        return false
    }

    private fun persistTrackResumePosition(
        trackId: String?,
        positionMs: Long,
        durationMs: Long,
        completedNaturally: Boolean,
    ) {
        if (trackId.isNullOrBlank()) return
        val savePos = when {
            completedNaturally -> 0L
            positionMs < 5_000L -> 0L
            durationMs > 0L && positionMs >= durationMs - 10_000L -> 0L
            else -> positionMs
        }
        serviceScope.launch(Dispatchers.IO) {
            repository.saveTrackLastPosition(trackId, savePos)
        }
    }

    private fun refreshTrackNormalization(player: ExoPlayer, mediaItem: MediaItem?) {
        normalizationJob?.cancel()
        val uriStr = mediaItem?.mediaMetadata?.extras?.getString(KEY_AUDIO_URI)
            ?: mediaItem?.localConfiguration?.uri?.toString()
        if (!replayGainEnabled || uriStr.isNullOrBlank()) {
            val scale = normalizationManager.apply(enabled = false, replayGainDb = null)
            if (sleepTimerJob == null && activeCrossfadeMediaId == null) {
                player.volume = scale
            }
            return
        }
        normalizationJob = serviceScope.launch {
            val gainDb = normalizationManager.inspectTrackReplayGainDb(uriStr)
            val scale = normalizationManager.apply(enabled = true, replayGainDb = gainDb)
            if (sleepTimerJob == null && activeCrossfadeMediaId == null) {
                player.volume = scale
            }
        }
    }

    private fun startCrossfadeMonitor(player: ExoPlayer) {
        crossfadeJob?.cancel()
        if (crossfadeSeconds <= 0) {
            if (sleepTimerJob == null) {
                player.volume = normalizationManager.getCurrentVolumeScale()
            }
            return
        }
        crossfadeJob = serviceScope.launch {
            while (isActive && player.isPlaying) {
                val cfMs = crossfadeSeconds * 1000L
                val dur = player.duration
                val pos = player.currentPosition
                val remaining = dur - pos
                val baseVol = normalizationManager.getCurrentVolumeScale()
                val sleepFading = sleepEndOfTrack || (sleepEndElapsedMs > 0L &&
                    (sleepEndElapsedMs - android.os.SystemClock.elapsedRealtime()) <= SLEEP_FADE_WINDOW_MS)
                val currentId = player.currentMediaItem?.mediaId

                if (!sleepFading && cfMs > 0L && dur > cfMs * 2L &&
                    player.hasNextMediaItem() && remaining in 1L..cfMs
                ) {
                    activeCrossfadeMediaId = currentId
                    val progress = (remaining.toFloat() / cfMs.toFloat()).coerceIn(0.08f, 1f)
                    player.volume = baseVol * progress
                    if (remaining <= 450L) {
                        player.seekToNextMediaItem()
                        runIncomingFade(player, minOf(cfMs / 2L, 1800L))
                    }
                    delay(120L)
                } else {
                    if (activeCrossfadeMediaId != null && activeCrossfadeMediaId == currentId) {
                        activeCrossfadeMediaId = null
                    }
                    if (!sleepFading && fadeInJob?.isActive != true) {
                        player.volume = baseVol
                    }
                    delay(350L)
                }
            }
        }
    }

    private fun runIncomingFade(player: ExoPlayer, fadeDurationMs: Long) {
        fadeInJob?.cancel()
        fadeInJob = serviceScope.launch {
            val steps = 8
            val stepDelay = (fadeDurationMs / steps).coerceAtLeast(40L)
            for (s in 1..steps) {
                if (!player.isPlaying) break
                val baseVol = normalizationManager.getCurrentVolumeScale()
                val frac = (0.22f + 0.78f * (s.toFloat() / steps)).coerceIn(0f, 1f)
                player.volume = baseVol * frac
                delay(stepDelay)
            }
            player.volume = normalizationManager.getCurrentVolumeScale()
        }
    }

    private fun flushListenDuration(player: Player) {
        val prevElapsed = lastListenTickElapsedMs
        val now = android.os.SystemClock.elapsedRealtime()
        lastListenTickElapsedMs = if (player.isPlaying) now else 0L
        if (prevElapsed <= 0L) return
        val deltaMs = (now - prevElapsed).coerceIn(0L, 30_000L)
        val trackId = player.currentMediaItem?.mediaId
        if (!trackId.isNullOrBlank() && deltaMs > 200L) {
            serviceScope.launch(Dispatchers.IO) {
                repository.addListenDuration(trackId, deltaMs)
            }
        }
    }

    private fun syncHomeWidget(player: Player) {
        val item = player.currentMediaItem
        val meta = item?.mediaMetadata
        val title = meta?.title?.toString()
        val artist = meta?.artist?.toString()
        val artUri = meta?.artworkUri?.toString()
        val fallbackRes = meta?.extras?.getInt(KEY_FALLBACK_ART_RES, R.drawable.img_album_cat_headphones)
            ?: R.drawable.img_album_cat_headphones
        com.example.widget.NexoMusicWidgetProvider.requestWidgetUpdate(
            context = applicationContext,
            title = title,
            artist = artist,
            isPlaying = player.isPlaying,
            artworkUri = artUri,
            fallbackResId = fallbackRes,
        )
    }

    private fun startSnapshotLoop() {
        snapshotJob?.cancel()
        snapshotJob = serviceScope.launch {
            while (isActive) {
                delay(4000L)
                exoPlayer?.let {
                    lastTrackedTrackId = it.currentMediaItem?.mediaId
                    lastTrackedDurationMs = it.duration.coerceAtLeast(0L)
                    lastTrackedPositionMs = it.currentPosition.coerceAtLeast(0L)
                    flushListenDuration(it)
                    persistTrackResumePosition(
                        trackId = lastTrackedTrackId,
                        positionMs = lastTrackedPositionMs,
                        durationMs = lastTrackedDurationMs,
                        completedNaturally = false,
                    )
                    saveCurrentSnapshot(it)
                }
            }
        }
    }

    private fun saveCurrentSnapshot(player: Player) {
        val currentId = player.currentMediaItem?.mediaId
        val pos = player.currentPosition
        val queueIds = (0 until player.mediaItemCount).mapNotNull { idx ->
            player.getMediaItemAt(idx).mediaId.takeIf { it.isNotBlank() }
        }
        serviceScope.launch(Dispatchers.IO) {
            repository.savePlaybackSnapshot(currentId, pos, queueIds)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        audioDeviceCallback?.let { cb ->
            runCatching { audioManager?.unregisterAudioDeviceCallback(cb) }
        }
        audioDeviceCallback = null
        sleepTimerJob?.cancel()
        snapshotJob?.cancel()
        crossfadeJob?.cancel()
        fadeInJob?.cancel()
        normalizationJob?.cancel()
        abLoopJob?.cancel()
        exoPlayer?.let {
            flushListenDuration(it)
            persistTrackResumePosition(
                trackId = it.currentMediaItem?.mediaId,
                positionMs = it.currentPosition.coerceAtLeast(0L),
                durationMs = it.duration.coerceAtLeast(0L),
                completedNaturally = false,
            )
            saveCurrentSnapshot(it)
        }
        normalizationManager.release()
        effectsManager.release()
        bitmapLoader.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        exoPlayer = null
        serviceScope.cancel()
        super.onDestroy()
    }
}

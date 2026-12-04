package com.example.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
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
        const val KEY_SLEEP_FADE_OUT = "nexo_sleep_fade_out"
        const val KEY_SLEEP_REMAINING_MS = "nexo_sleep_remaining_ms"

        private const val PREVIOUS_RESTART_THRESHOLD_MS = 3500L
        private const val SLEEP_FADE_WINDOW_MS = 10_000L
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: NexoRepository
    private lateinit var balanceProcessor: BalanceAudioProcessor
    private lateinit var effectsManager: NexoAudioEffectsManager
    private lateinit var bitmapLoader: NexoBitmapLoader
    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var snapshotJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var sleepEndElapsedMs: Long = 0L
    private var sleepEndOfTrack: Boolean = false
    private var sleepFadeOut: Boolean = true

    override fun onCreate() {
        super.onCreate()
        repository = NexoRepository(applicationContext)
        balanceProcessor = BalanceAudioProcessor()
        effectsManager = NexoAudioEffectsManager(balanceProcessor)
        bitmapLoader = NexoBitmapLoader(applicationContext)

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
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    effectsManager.attachToSession(player.audioSessionId)
                    startSnapshotLoop()
                } else {
                    snapshotJob?.cancel()
                    saveCurrentSnapshot(player)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                effectsManager.attachToSession(player.audioSessionId)
                if (sleepEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    player.pause()
                    player.volume = 1f
                    clearSleepTimer(player)
                }
                mediaItem?.mediaId?.let { id ->
                    serviceScope.launch(Dispatchers.IO) {
                        repository.recordRecentlyPlayed(id)
                    }
                }
                saveCurrentSnapshot(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (sleepEndOfTrack && playbackState == Player.STATE_ENDED) {
                    player.pause()
                    player.volume = 1f
                    clearSleepTimer(player)
                }
            }
        })

        effectsManager.attachToSession(player.audioSessionId)

        serviceScope.launch {
            val savedEq = repository.equalizerFlow.first()
            effectsManager.applyState(savedEq)
        }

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
                        val fadeOut = args.getBoolean(KEY_SLEEP_FADE_OUT, true)
                        configureSleepTimer(player, durationMs, endOfTrack, fadeOut)
                        return Futures.immediateFuture(
                            SessionResult(SessionResult.RESULT_SUCCESS, buildSleepTimerBundle())
                        )
                    }

                    CMD_CANCEL_SLEEP_TIMER -> {
                        clearSleepTimer(player)
                        return Futures.immediateFuture(
                            SessionResult(SessionResult.RESULT_SUCCESS, buildSleepTimerBundle())
                        )
                    }

                    CMD_STOP_SERVICE -> {
                        clearSleepTimer(player)
                        saveCurrentSnapshot(player)
                        player.stop()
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

    private fun configureSleepTimer(player: ExoPlayer, durationMs: Long, endOfTrack: Boolean, fadeOut: Boolean) {
        sleepTimerJob?.cancel()
        player.volume = 1f
        sleepFadeOut = fadeOut
        sleepEndOfTrack = endOfTrack
        if (endOfTrack) {
            sleepEndElapsedMs = 0L
            publishSleepTimerExtras()
            return
        }
        if (durationMs <= 0L) {
            sleepEndElapsedMs = 0L
            publishSleepTimerExtras()
            return
        }
        sleepEndElapsedMs = android.os.SystemClock.elapsedRealtime() + durationMs
        publishSleepTimerExtras()
        sleepTimerJob = serviceScope.launch {
            while (isActive && sleepEndElapsedMs > 0L) {
                val remaining = sleepEndElapsedMs - android.os.SystemClock.elapsedRealtime()
                if (remaining <= 0L) {
                    player.pause()
                    player.volume = 1f
                    clearSleepTimer(player)
                    break
                }
                if (sleepFadeOut && remaining <= SLEEP_FADE_WINDOW_MS && player.isPlaying) {
                    player.volume = (remaining.toFloat() / SLEEP_FADE_WINDOW_MS.toFloat()).coerceIn(0.05f, 1f)
                } else if (player.volume != 1f) {
                    player.volume = 1f
                }
                publishSleepTimerExtras()
                delay(1000L)
            }
        }
    }

    private fun clearSleepTimer(player: ExoPlayer) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepEndElapsedMs = 0L
        sleepEndOfTrack = false
        player.volume = 1f
        publishSleepTimerExtras()
    }

    private fun buildSleepTimerBundle(): Bundle {
        val remaining = if (sleepEndElapsedMs > 0L) {
            (sleepEndElapsedMs - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        } else 0L
        return Bundle().apply {
            putLong(KEY_SLEEP_REMAINING_MS, remaining)
            putBoolean(KEY_SLEEP_END_OF_TRACK, sleepEndOfTrack)
            putBoolean(KEY_SLEEP_FADE_OUT, sleepFadeOut)
        }
    }

    private fun publishSleepTimerExtras() {
        mediaSession?.setSessionExtras(buildSleepTimerBundle())
    }

    private fun startSnapshotLoop() {
        snapshotJob?.cancel()
        snapshotJob = serviceScope.launch {
            while (isActive) {
                delay(4000L)
                exoPlayer?.let { saveCurrentSnapshot(it) }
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
        sleepTimerJob?.cancel()
        snapshotJob?.cancel()
        exoPlayer?.let { saveCurrentSnapshot(it) }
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

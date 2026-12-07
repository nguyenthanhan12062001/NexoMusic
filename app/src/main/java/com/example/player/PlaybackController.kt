package com.example.player

import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlin.math.roundToInt
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.model.AudioFormats
import com.example.data.model.EqualizerState
import com.example.data.model.RepeatOption
import com.example.data.model.Track
import com.example.data.model.resolveTrackFallbackArtworkRes
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class PlaybackErrorEvent(
    val trackTitle: String,
    val detail: String,
    val autoSkipped: Boolean,
)

@Immutable
data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = true,
    val repeatOption: RepeatOption = RepeatOption.NONE,
    val systemVolume: Int = 8,
    val maxSystemVolume: Int = 15,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingMs: Long? = null,
    val sleepTimerEndOfTrack: Boolean = false,
    val sleepTimerRemainingTracks: Int? = null,
    val sleepTimerFadeOut: Boolean = true,
    val abLoopStartMs: Long? = null,
    val abLoopEndMs: Long? = null,
    val lastPlaybackError: String? = null,
    val eqCapabilities: EqCapabilities = EqCapabilities(),
)

@Immutable
data class EqCapabilities(
    val eqSupported: Boolean = true,
    val bassSupported: Boolean = true,
    val virtSupported: Boolean = true,
    val virtStrengthSupported: Boolean = true,
    val reverbSupported: Boolean = true,
    val hardwareAttached: Boolean = false,
    val minMb: Int = -1500,
    val maxMb: Int = 1500,
)

@OptIn(UnstableApi::class)
class PlaybackController(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var connectionDeferred = CompletableDeferred<Boolean>()
    private var progressJob: Job? = null
    private var catalogById: Map<String, Track> = emptyMap()
    private var autoSkipOnError: Boolean = true
    private var consecutiveErrorCount: Int = 0

    private val _errors = MutableSharedFlow<PlaybackErrorEvent>(extraBufferCapacity = 4)
    val errors: SharedFlow<PlaybackErrorEvent> = _errors.asSharedFlow()

    private val _state = MutableStateFlow(
        PlaybackUiState(
            systemVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
            maxSystemVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1),
        )
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val volumeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            refreshSystemVolume()
        }
    }

    init {
        runCatching {
            appContext.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver,
            )
        }
    }

    fun connect(initialCatalog: List<Track>) {
        updateCatalog(initialCatalog)
        if (controllerFuture != null) return

        val token = SessionToken(appContext, ComponentName(appContext, NexoPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token)
            .setListener(object : MediaController.Listener {
                override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
                    applySessionExtras(extras)
                }
            })
            .buildAsync()
        controllerFuture = future
        future.addListener({
            val ok = runCatching {
                val controller = future.get()
                mediaController = controller
                attachListener(controller)
                syncFromController(controller)
                fetchEqCapabilities()
                true
            }.getOrDefault(false)
            if (!connectionDeferred.isCompleted) {
                connectionDeferred.complete(ok)
            }
        }, MoreExecutors.directExecutor())
    }

    suspend fun connectAndAwait(initialCatalog: List<Track>, timeoutMs: Long = 1500L): Boolean {
        connect(initialCatalog)
        return withTimeoutOrNull(timeoutMs) {
            connectionDeferred.await()
        } ?: false
    }

    fun updateCatalog(tracks: List<Track>) {
        catalogById = tracks.associateBy { it.id }
        mediaController?.let { syncFromController(it) }
    }

    fun setAutoSkipOnError(enabled: Boolean) {
        autoSkipOnError = enabled
    }

    fun dismissPlaybackError() {
        _state.update { it.copy(lastPlaybackError = null) }
    }

    private fun attachListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    consecutiveErrorCount = 0
                    _state.update { it.copy(lastPlaybackError = null) }
                }
                syncFromController(controller, rebuildQueue = false)
                if (isPlaying) startProgressLoop() else progressJob?.cancel()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncFromController(controller, rebuildQueue = true)
                fetchEqCapabilities()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                syncFromController(controller, rebuildQueue = false)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                syncFromController(controller, rebuildQueue = false)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                syncFromController(controller, rebuildQueue = false)
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                syncFromController(controller, rebuildQueue = false)
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncFromController(controller, rebuildQueue = true)
            }

            override fun onPlayerError(error: PlaybackException) {
                val trackTitle = _state.value.currentTrack?.title
                    ?: controller.currentMediaItem?.mediaMetadata?.title?.toString()
                    ?: "Audio Track"
                val detail = error.localizedMessage?.takeIf { it.isNotBlank() } ?: error.errorCodeName
                val shouldAutoSkip = autoSkipOnError && controller.hasNextMediaItem() && consecutiveErrorCount < 3
                _errors.tryEmit(
                    PlaybackErrorEvent(
                        trackTitle = trackTitle,
                        detail = detail,
                        autoSkipped = shouldAutoSkip,
                    )
                )
                if (shouldAutoSkip) {
                    consecutiveErrorCount++
                    controller.seekToNextMediaItem()
                    controller.prepare()
                    controller.play()
                } else {
                    consecutiveErrorCount = 0
                    _state.update { it.copy(lastPlaybackError = "$trackTitle: $detail") }
                    syncFromController(controller)
                }
            }
        })
        if (controller.isPlaying) startProgressLoop()
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                mediaController?.let { ctrl ->
                    _positionMs.value = ctrl.currentPosition.coerceAtLeast(0L)
                    val resolvedDuration = ctrl.duration.takeIf { d -> d > 0 } ?: (_state.value.currentTrack?.durationMs ?: 0L)
                    if (resolvedDuration != _state.value.durationMs) {
                        _state.update {
                            if (it.durationMs == resolvedDuration) it else it.copy(durationMs = resolvedDuration)
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun syncFromController(controller: MediaController, rebuildQueue: Boolean = true) {
        val count = controller.mediaItemCount
        val existingQueue = _state.value.queue
        val queue = if (!rebuildQueue && existingQueue.size == count) {
            existingQueue
        } else {
            (0 until count).mapNotNull { idx ->
                val item = controller.getMediaItemAt(idx)
                catalogById[item.mediaId] ?: itemToTrack(item)
            }
        }
        val activeIdx = controller.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val current = queue.getOrNull(activeIdx)
        val repeatOpt = when (controller.repeatMode) {
            Player.REPEAT_MODE_ONE -> RepeatOption.ONE
            Player.REPEAT_MODE_ALL -> RepeatOption.ALL
            else -> RepeatOption.NONE
        }
        val extras = parseSessionExtras(controller.sessionExtras)
        _positionMs.value = controller.currentPosition.coerceAtLeast(0L)

        _state.update {
            it.copy(
                currentTrack = current,
                queue = queue,
                currentIndex = activeIdx,
                isPlaying = controller.isPlaying,
                durationMs = controller.duration.takeIf { d -> d > 0 } ?: (current?.durationMs ?: 0L),
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatOption = repeatOpt,
                playbackSpeed = controller.playbackParameters.speed.coerceIn(0.5f, 2.0f),
                sleepTimerRemainingMs = extras.sleepRemainingMs,
                sleepTimerEndOfTrack = extras.sleepEndOfTrack,
                sleepTimerRemainingTracks = extras.sleepRemainingTracks,
                sleepTimerFadeOut = extras.sleepFadeOut,
                abLoopStartMs = extras.abStartMs,
                abLoopEndMs = extras.abEndMs,
                systemVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
                maxSystemVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1),
            )
        }
    }

    private fun itemToTrack(item: MediaItem): Track {
        val meta = item.mediaMetadata
        val uriStr = item.localConfiguration?.uri?.toString().orEmpty()
        val mime = item.localConfiguration?.mimeType
        return Track(
            id = item.mediaId,
            title = meta.title?.toString() ?: "Unknown Track",
            artist = meta.artist?.toString() ?: "Unknown Artist",
            album = meta.albumTitle?.toString() ?: "Single",
            genre = "Offline Audio",
            durationMs = 180_000L,
            uriString = uriStr,
            artworkUri = meta.artworkUri?.toString(),
            mimeType = mime,
            formatLabel = AudioFormats.resolveFormatLabel(mime, uriStr),
        )
    }

    private fun trackToMediaItem(track: Track): MediaItem {
        val fallbackResId = resolveTrackFallbackArtworkRes(track.artworkResName)
        val fallbackUri = Uri.parse("android.resource://${appContext.packageName}/$fallbackResId")
        val artwork = track.artworkUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) } ?: fallbackUri
        val metaExtras = Bundle().apply {
            putInt(NexoPlaybackService.KEY_FALLBACK_ART_RES, fallbackResId)
            putString(NexoPlaybackService.KEY_AUDIO_URI, track.uriString)
        }
        val meta = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(artwork)
            .setExtras(metaExtras)
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.parse(track.uriString))
            .setMediaMetadata(meta)
            .build()
    }

    fun restoreSessionPaused(queue: List<Track>, startTrackId: String?, startPositionMs: Long, shuffle: Boolean, repeat: RepeatOption) {
        val ctrl = mediaController ?: return
        if (ctrl.mediaItemCount > 0 || queue.isEmpty()) return
        val startIndex = queue.indexOfFirst { it.id == startTrackId }.coerceAtLeast(0)
        ctrl.setMediaItems(queue.map(::trackToMediaItem), startIndex, startPositionMs.coerceAtLeast(0L))
        ctrl.shuffleModeEnabled = shuffle
        ctrl.repeatMode = repeat.toPlayerRepeatMode()
        ctrl.prepare()
        ctrl.pause()
        syncFromController(ctrl)
    }

    fun playQueue(queue: List<Track>, startIndex: Int = 0, startPositionMs: Long = 0L) {
        val ctrl = mediaController ?: return
        if (queue.isEmpty()) return
        consecutiveErrorCount = 0
        _state.update { it.copy(lastPlaybackError = null) }
        val safeIdx = startIndex.coerceIn(0, queue.lastIndex)
        ctrl.setMediaItems(queue.map(::trackToMediaItem), safeIdx, startPositionMs.coerceAtLeast(0L))
        ctrl.prepare()
        ctrl.play()
        syncFromController(ctrl)
    }

    fun playFromQueueIndex(index: Int) {
        val ctrl = mediaController ?: return
        if (index in 0 until ctrl.mediaItemCount) {
            consecutiveErrorCount = 0
            _state.update { it.copy(lastPlaybackError = null) }
            ctrl.seekToDefaultPosition(index)
            ctrl.prepare()
            ctrl.play()
        }
    }

    fun playNext(track: Track) {
        val ctrl = mediaController ?: return
        val item = trackToMediaItem(track)
        if (ctrl.mediaItemCount == 0) {
            ctrl.setMediaItems(listOf(item), 0, 0L)
            ctrl.prepare()
            ctrl.play()
            syncFromController(ctrl, rebuildQueue = true)
            return
        }
        val curIdx = ctrl.currentMediaItemIndex.coerceIn(0, ctrl.mediaItemCount - 1)
        val insertIdx = (curIdx + 1).coerceIn(0, ctrl.mediaItemCount)
        ctrl.addMediaItem(insertIdx, item)
        syncFromController(ctrl, rebuildQueue = true)
    }

    fun addToQueueEnd(track: Track) {
        addAllToQueueEnd(listOf(track))
    }

    fun addAllToQueueEnd(tracks: List<Track>) {
        val ctrl = mediaController ?: return
        if (tracks.isEmpty()) return
        val items = tracks.map(::trackToMediaItem)
        if (ctrl.mediaItemCount == 0) {
            ctrl.setMediaItems(items, 0, 0L)
            ctrl.prepare()
            ctrl.play()
        } else {
            ctrl.addMediaItems(items)
        }
        syncFromController(ctrl, rebuildQueue = true)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val ctrl = mediaController ?: return
        val count = ctrl.mediaItemCount
        if (fromIndex !in 0 until count || toIndex !in 0 until count || fromIndex == toIndex) return
        ctrl.moveMediaItem(fromIndex, toIndex)
        syncFromController(ctrl, rebuildQueue = true)
    }

    fun removeQueueItem(index: Int) {
        val ctrl = mediaController ?: return
        val count = ctrl.mediaItemCount
        if (index !in 0 until count) return
        val wasOnly = count == 1
        ctrl.removeMediaItem(index)
        if (wasOnly) {
            ctrl.stop()
        }
        syncFromController(ctrl, rebuildQueue = true)
    }

    fun syncAudioTransitions(crossfadeSeconds: Int, gaplessEnabled: Boolean, replayGainEnabled: Boolean) {
        val args = Bundle().apply {
            putInt(NexoPlaybackService.KEY_CROSSFADE_SECONDS, crossfadeSeconds.coerceIn(0, 10))
            putBoolean(NexoPlaybackService.KEY_GAPLESS_ENABLED, gaplessEnabled)
            putBoolean(NexoPlaybackService.KEY_REPLAY_GAIN_ENABLED, replayGainEnabled)
        }
        sendSessionCommand(NexoPlaybackService.CMD_SET_AUDIO_TRANSITIONS, args) {}
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
            consecutiveErrorCount = 0
            _state.update { it.copy(lastPlaybackError = null) }
            if (ctrl.playbackState == Player.STATE_IDLE) {
                ctrl.prepare()
            }
            ctrl.play()
        }
    }

    fun skipNext() {
        val ctrl = mediaController ?: return
        if (ctrl.hasNextMediaItem()) {
            ctrl.seekToNextMediaItem()
        } else if (ctrl.mediaItemCount > 0) {
            ctrl.seekToDefaultPosition(0)
        }
        if (ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
        ctrl.play()
    }

    fun skipPreviousSmart() {
        val ctrl = mediaController ?: return
        if (ctrl.currentPosition > 3500L) {
            ctrl.seekTo(0L)
        } else if (ctrl.hasPreviousMediaItem()) {
            ctrl.seekToPreviousMediaItem()
        } else if (ctrl.mediaItemCount > 0) {
            ctrl.seekToDefaultPosition(ctrl.mediaItemCount - 1)
        }
    }

    fun seekTo(positionMs: Long) {
        val ctrl = mediaController ?: return
        val maxDur = ctrl.duration.takeIf { it > 0 } ?: (_state.value.currentTrack?.durationMs ?: 0L)
        val clamped = positionMs.coerceIn(0L, maxDur.coerceAtLeast(0L))
        ctrl.seekTo(clamped)
        _positionMs.value = clamped
    }

    fun setShuffle(enabled: Boolean) {
        mediaController?.shuffleModeEnabled = enabled
    }

    fun setRepeat(option: RepeatOption) {
        mediaController?.repeatMode = option.toPlayerRepeatMode()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mediaController?.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun setSleepTimer(minutes: Int, endOfTrack: Boolean, fadeOut: Boolean) {
        val durationMs = if (endOfTrack) 0L else (minutes.coerceAtLeast(1) * 60_000L)
        val args = Bundle().apply {
            putLong(NexoPlaybackService.KEY_SLEEP_DURATION_MS, durationMs)
            putBoolean(NexoPlaybackService.KEY_SLEEP_END_OF_TRACK, endOfTrack)
            putInt(NexoPlaybackService.KEY_SLEEP_TRACKS_COUNT, 0)
            putBoolean(NexoPlaybackService.KEY_SLEEP_FADE_OUT, fadeOut)
        }
        sendSessionCommand(NexoPlaybackService.CMD_SET_SLEEP_TIMER, args, ::applySessionExtras)
    }

    fun setSleepTimerTracks(trackCount: Int, fadeOut: Boolean) {
        val args = Bundle().apply {
            putLong(NexoPlaybackService.KEY_SLEEP_DURATION_MS, 0L)
            putBoolean(NexoPlaybackService.KEY_SLEEP_END_OF_TRACK, false)
            putInt(NexoPlaybackService.KEY_SLEEP_TRACKS_COUNT, trackCount.coerceAtLeast(1))
            putBoolean(NexoPlaybackService.KEY_SLEEP_FADE_OUT, fadeOut)
        }
        sendSessionCommand(NexoPlaybackService.CMD_SET_SLEEP_TIMER, args, ::applySessionExtras)
    }

    fun cancelSleepTimer() {
        sendSessionCommand(NexoPlaybackService.CMD_CANCEL_SLEEP_TIMER, Bundle.EMPTY, ::applySessionExtras)
    }

    fun cycleAbLoop() {
        val ctrl = mediaController ?: return
        val curState = _state.value
        val curPos = ctrl.currentPosition.coerceAtLeast(0L)
        val start = curState.abLoopStartMs
        val end = curState.abLoopEndMs
        when {
            start == null -> {
                sendAbLoopCommand(startMs = curPos, endMs = -1L)
            }
            end == null -> {
                if (curPos > start + 500L) {
                    sendAbLoopCommand(startMs = start, endMs = curPos)
                    ctrl.seekTo(start)
                    _positionMs.value = start
                } else {
                    clearAbLoop()
                }
            }
            else -> {
                clearAbLoop()
            }
        }
    }

    fun clearAbLoop() {
        sendAbLoopCommand(startMs = -1L, endMs = -1L)
    }

    private fun sendAbLoopCommand(startMs: Long, endMs: Long) {
        val args = Bundle().apply {
            putLong(NexoPlaybackService.KEY_AB_START_MS, startMs)
            putLong(NexoPlaybackService.KEY_AB_END_MS, endMs)
        }
        sendSessionCommand(NexoPlaybackService.CMD_SET_AB_LOOP, args, ::applySessionExtras)
    }

    fun syncDeviceAudioBehavior(pauseOnUnplug: Boolean, autoPlayOnConnect: Boolean) {
        val args = Bundle().apply {
            putBoolean(NexoPlaybackService.KEY_PAUSE_ON_UNPLUG, pauseOnUnplug)
            putBoolean(NexoPlaybackService.KEY_AUTO_PLAY_ON_CONNECT, autoPlayOnConnect)
        }
        sendSessionCommand(NexoPlaybackService.CMD_SET_DEVICE_AUDIO_BEHAVIOR, args) {}
    }

    private data class ParsedSessionExtras(
        val sleepRemainingMs: Long?,
        val sleepEndOfTrack: Boolean,
        val sleepRemainingTracks: Int?,
        val sleepFadeOut: Boolean,
        val abStartMs: Long?,
        val abEndMs: Long?,
    )

    private fun parseSessionExtras(extras: Bundle): ParsedSessionExtras {
        val sleepRem = extras.getLong(NexoPlaybackService.KEY_SLEEP_REMAINING_MS, 0L)
        val endTrack = extras.getBoolean(NexoPlaybackService.KEY_SLEEP_END_OF_TRACK, false)
        val tracksRem = extras.getInt(NexoPlaybackService.KEY_SLEEP_REMAINING_TRACKS, 0)
        val fade = extras.getBoolean(NexoPlaybackService.KEY_SLEEP_FADE_OUT, true)
        val abStart = extras.getLong(NexoPlaybackService.KEY_AB_START_MS, -1L)
        val abEnd = extras.getLong(NexoPlaybackService.KEY_AB_END_MS, -1L)
        return ParsedSessionExtras(
            sleepRemainingMs = if (sleepRem > 0L) sleepRem else null,
            sleepEndOfTrack = endTrack,
            sleepRemainingTracks = if (tracksRem > 0) tracksRem else null,
            sleepFadeOut = fade,
            abStartMs = if (abStart >= 0L) abStart else null,
            abEndMs = if (abStart >= 0L && abEnd > abStart + 300L) abEnd else null,
        )
    }

    private fun applySessionExtras(extras: Bundle) {
        val parsed = parseSessionExtras(extras)
        _state.update {
            it.copy(
                sleepTimerRemainingMs = parsed.sleepRemainingMs,
                sleepTimerEndOfTrack = parsed.sleepEndOfTrack,
                sleepTimerRemainingTracks = parsed.sleepRemainingTracks,
                sleepTimerFadeOut = parsed.sleepFadeOut,
                abLoopStartMs = parsed.abStartMs,
                abLoopEndMs = parsed.abEndMs,
            )
        }
    }

    fun setMusicVolumeFraction(fraction: Float) {
        val maxVol = _state.value.maxSystemVolume.coerceAtLeast(1)
        val target = (fraction.coerceIn(0f, 1f) * maxVol).roundToInt().coerceIn(0, maxVol)
        if (_state.value.systemVolume != target) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            updateVolumeState(target, maxVol)
        }
    }

    fun refreshSystemVolume() {
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        updateVolumeState(cur, max)
    }

    private fun updateVolumeState(volume: Int, maxVolume: Int) {
        _state.update {
            if (it.systemVolume == volume && it.maxSystemVolume == maxVolume) it
            else it.copy(systemVolume = volume, maxSystemVolume = maxVolume)
        }
    }

    fun syncEqualizer(eqState: EqualizerState) {
        val bundle = Bundle().apply {
            putBoolean(NexoPlaybackService.KEY_EQ_ENABLED, eqState.enabled)
            putIntArray(NexoPlaybackService.KEY_EQ_BANDS, eqState.bandLevelsMb.toIntArray())
            putString(NexoPlaybackService.KEY_EQ_PRESET_ID, eqState.selectedPresetId)
            putBoolean(NexoPlaybackService.KEY_BASS_ENABLED, eqState.bassBoostEnabled)
            putInt(NexoPlaybackService.KEY_BASS_STRENGTH, eqState.bassBoostStrength)
            putBoolean(NexoPlaybackService.KEY_VIRT_ENABLED, eqState.virtualizerEnabled)
            putInt(NexoPlaybackService.KEY_VIRT_STRENGTH, eqState.virtualizerStrength)
            putBoolean(NexoPlaybackService.KEY_REVERB_ENABLED, eqState.reverbEnabled)
            putString(NexoPlaybackService.KEY_REVERB_PRESET, eqState.reverbPreset.name)
            putFloat(NexoPlaybackService.KEY_BALANCE, eqState.balance)
        }
        sendSessionCommand(NexoPlaybackService.CMD_SYNC_EQUALIZER, bundle, ::updateCapabilitiesFromBundle)
    }

    fun fetchEqCapabilities() {
        sendSessionCommand(NexoPlaybackService.CMD_GET_EQ_CAPABILITIES, Bundle.EMPTY, ::updateCapabilitiesFromBundle)
    }

    private fun sendSessionCommand(
        action: String,
        args: Bundle = Bundle.EMPTY,
        onExtras: (Bundle) -> Unit,
    ) {
        val ctrl = mediaController ?: return
        val future = ctrl.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
        future.addListener({
            runCatching { onExtras(future.get().extras) }
        }, MoreExecutors.directExecutor())
    }

    private fun updateCapabilitiesFromBundle(extras: Bundle) {
        if (extras.isEmpty) return
        _state.update {
            it.copy(
                eqCapabilities = EqCapabilities(
                    eqSupported = extras.getBoolean(NexoPlaybackService.KEY_EQ_SUPPORTED, true),
                    bassSupported = extras.getBoolean(NexoPlaybackService.KEY_BASS_SUPPORTED, true),
                    virtSupported = extras.getBoolean(NexoPlaybackService.KEY_VIRT_SUPPORTED, true),
                    virtStrengthSupported = extras.getBoolean(NexoPlaybackService.KEY_VIRT_STRENGTH_SUPPORTED, true),
                    reverbSupported = extras.getBoolean(NexoPlaybackService.KEY_REVERB_SUPPORTED, true),
                    hardwareAttached = extras.getBoolean(NexoPlaybackService.KEY_HW_ATTACHED, false),
                    minMb = extras.getInt(NexoPlaybackService.KEY_MIN_MB, -1500),
                    maxMb = extras.getInt(NexoPlaybackService.KEY_MAX_MB, 1500),
                )
            )
        }
    }

    fun stopAndDismissService() {
        val ctrl = mediaController ?: return
        ctrl.sendCustomCommand(SessionCommand(NexoPlaybackService.CMD_STOP_SERVICE, Bundle.EMPTY), Bundle.EMPTY)
        _positionMs.value = 0L
        _state.update { it.copy(isPlaying = false) }
    }

    fun release() {
        runCatching { appContext.contentResolver.unregisterContentObserver(volumeObserver) }
        progressJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    private fun RepeatOption.toPlayerRepeatMode(): Int = when (this) {
        RepeatOption.NONE -> Player.REPEAT_MODE_OFF
        RepeatOption.ALL -> Player.REPEAT_MODE_ALL
        RepeatOption.ONE -> Player.REPEAT_MODE_ONE
    }
}

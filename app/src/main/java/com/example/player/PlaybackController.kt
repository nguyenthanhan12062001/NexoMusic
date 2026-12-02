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
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.model.AudioFormats
import com.example.data.model.EqualizerState
import com.example.data.model.RepeatOption
import com.example.data.model.Track
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = true,
    val repeatOption: RepeatOption = RepeatOption.NONE,
    val systemVolume: Int = 8,
    val maxSystemVolume: Int = 15,
    val eqCapabilities: EqCapabilities = EqCapabilities(),
)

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

    private val _state = MutableStateFlow(
        PlaybackUiState(
            systemVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
            maxSystemVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1),
        )
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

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
        val future = MediaController.Builder(appContext, token).buildAsync()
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

    private fun attachListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncFromController(controller)
                if (isPlaying) startProgressLoop() else progressJob?.cancel()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncFromController(controller)
                fetchEqCapabilities()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                syncFromController(controller)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                syncFromController(controller)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                syncFromController(controller)
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncFromController(controller)
            }
        })
        if (controller.isPlaying) startProgressLoop()
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                mediaController?.let { ctrl ->
                    _state.update {
                        it.copy(
                            positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                            durationMs = ctrl.duration.takeIf { d -> d > 0 } ?: (it.currentTrack?.durationMs ?: 0L),
                            systemVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    private fun syncFromController(controller: MediaController) {
        val count = controller.mediaItemCount
        val queue = (0 until count).mapNotNull { idx ->
            val item = controller.getMediaItemAt(idx)
            catalogById[item.mediaId] ?: itemToTrack(item)
        }
        val activeIdx = controller.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val current = queue.getOrNull(activeIdx)
        val repeatOpt = when (controller.repeatMode) {
            Player.REPEAT_MODE_ONE -> RepeatOption.ONE
            Player.REPEAT_MODE_ALL -> RepeatOption.ALL
            else -> RepeatOption.NONE
        }
        _state.update {
            it.copy(
                currentTrack = current,
                queue = queue,
                currentIndex = activeIdx,
                isPlaying = controller.isPlaying,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.takeIf { d -> d > 0 } ?: (current?.durationMs ?: 0L),
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatOption = repeatOpt,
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
        val fallbackResId = when (track.artworkResName) {
            "img_album_sunset_flowers" -> com.example.R.drawable.img_album_sunset_flowers
            "img_album_vinyl_night" -> com.example.R.drawable.img_album_vinyl_night
            "img_album_cat_twilight" -> com.example.R.drawable.img_album_cat_twilight
            else -> com.example.R.drawable.img_album_cat_headphones
        }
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

    fun playQueue(queue: List<Track>, startIndex: Int = 0) {
        val ctrl = mediaController ?: return
        if (queue.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, queue.lastIndex)
        ctrl.setMediaItems(queue.map(::trackToMediaItem), safeIdx, 0L)
        ctrl.prepare()
        ctrl.play()
        syncFromController(ctrl)
    }

    fun playFromQueueIndex(index: Int) {
        val ctrl = mediaController ?: return
        if (index in 0 until ctrl.mediaItemCount) {
            ctrl.seekToDefaultPosition(index)
            ctrl.play()
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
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
        _state.update { it.copy(positionMs = clamped) }
    }

    fun setShuffle(enabled: Boolean) {
        mediaController?.shuffleModeEnabled = enabled
    }

    fun setRepeat(option: RepeatOption) {
        mediaController?.repeatMode = option.toPlayerRepeatMode()
    }

    fun setMusicVolumeFraction(fraction: Float) {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (fraction.coerceIn(0f, 1f) * maxVol).roundToInt().coerceIn(0, maxVol)
        val currentActual = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (currentActual != target) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
        _state.update {
            if (it.systemVolume == target && it.maxSystemVolume == maxVol) it
            else it.copy(systemVolume = target, maxSystemVolume = maxVol)
        }
    }

    fun refreshSystemVolume() {
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        _state.update {
            if (it.systemVolume == cur && it.maxSystemVolume == max) it
            else it.copy(systemVolume = cur, maxSystemVolume = max)
        }
    }

    fun syncEqualizer(eqState: EqualizerState) {
        val ctrl = mediaController ?: return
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
        val future = ctrl.sendCustomCommand(
            SessionCommand(NexoPlaybackService.CMD_SYNC_EQUALIZER, Bundle.EMPTY),
            bundle,
        )
        future.addListener({
            runCatching {
                val res = future.get()
                updateCapabilitiesFromBundle(res.extras)
            }
        }, MoreExecutors.directExecutor())
    }

    fun fetchEqCapabilities() {
        val ctrl = mediaController ?: return
        val future = ctrl.sendCustomCommand(
            SessionCommand(NexoPlaybackService.CMD_GET_EQ_CAPABILITIES, Bundle.EMPTY),
            Bundle.EMPTY,
        )
        future.addListener({
            runCatching {
                val res = future.get()
                updateCapabilitiesFromBundle(res.extras)
            }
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
        _state.update { it.copy(isPlaying = false, positionMs = 0L) }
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

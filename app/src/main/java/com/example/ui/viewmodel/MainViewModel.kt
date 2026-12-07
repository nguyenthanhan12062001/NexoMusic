package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.NexoApplication
import com.example.R
import com.example.data.local.DiscoveryFeature
import com.example.data.local.ListeningSummaryRow
import com.example.data.local.OnboardingDiscoveryState
import com.example.data.local.UserSettingsData
import com.example.data.model.AppThemeMode
import com.example.data.model.AudioQualityOption
import com.example.data.model.BuiltInEqPresets
import com.example.data.model.EqPreset
import com.example.data.model.EqualizerState
import com.example.data.model.LibrarySortOption
import com.example.data.model.Playlist
import com.example.data.model.PlaylistArtworkType
import com.example.data.model.RepeatOption
import com.example.data.model.ReverbPresetOption
import com.example.data.model.Track
import com.example.data.model.filterLibraryTracks
import com.example.data.model.sortTracks
import com.example.localization.AppLanguageOption
import com.example.localization.LanguageManager
import com.example.lyrics.LyricsLoader
import com.example.lyrics.ParsedLyrics
import com.example.player.PlaybackUiState
import com.example.player.WaveformExtractor
import com.example.player.WaveformFallback
import com.example.ui.components.formatDuration
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateUiState
import com.example.update.GitHubReleaseUpdate
import com.example.update.UpdateDownloadResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibraryCategoryFilter {
    ALL_SONGS,
    ARTISTS,
    ALBUMS,
    GENRES,
    FOLDERS,
    RECORDINGS,
    FAVORITES,
    MOST_PLAYED,
    RECENTLY_PLAYED,
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val nexoApp = application as NexoApplication
    private val repository = nexoApp.repository
    private val controller = nexoApp.playbackController
    private val lyricsLoader = LyricsLoader(application)
    private val waveformExtractor = WaveformExtractor(application)
    val updateManager = AppUpdateManager(application)

    private val _selectedCategory = MutableStateFlow<LibraryCategoryFilter?>(null)
    val selectedCategory: StateFlow<LibraryCategoryFilter?> = _selectedCategory.asStateFlow()

    private val _selectedPlaylistId = MutableStateFlow<Long?>(null)
    val selectedPlaylistId: StateFlow<Long?> = _selectedPlaylistId.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _suggestedLanguage = MutableStateFlow<AppLanguageOption?>(null)
    val suggestedLanguage: StateFlow<AppLanguageOption?> = _suggestedLanguage.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

    private val _openNowPlayingRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val openNowPlayingRequests: SharedFlow<Unit> = _openNowPlayingRequests.asSharedFlow()

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _canInstallUnknownApps = MutableStateFlow(updateManager.canInstallUnknownApps())
    val canInstallUnknownApps: StateFlow<Boolean> = _canInstallUnknownApps.asStateFlow()

    private val _installApkRequests = MutableSharedFlow<File>(extraBufferCapacity = 2)
    val installApkRequests: SharedFlow<File> = _installApkRequests.asSharedFlow()

    private var updateJob: Job? = null

    private val repositoryTracks: StateFlow<List<Track>> = repository.allTracksFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val playlists: StateFlow<List<Playlist>> = repository.playlistsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val settings: StateFlow<UserSettingsData> = repository.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserSettingsData(),
    )

    val allTracks: StateFlow<List<Track>> = combine(
        repositoryTracks,
        settings,
    ) { tracks, s ->
        sortTracks(
            tracks = filterLibraryTracks(
                tracks = tracks,
                minDurationSec = s.minTrackDurationSec,
                excludedFolders = s.excludedFolders,
            ),
            sortOption = s.librarySortOption,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val discoveryState: StateFlow<OnboardingDiscoveryState?> = repository.onboardingDiscoveryFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null,
    )

    val customEqPresets: StateFlow<List<EqPreset>> = repository.customEqPresetsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val playbackState: StateFlow<PlaybackUiState> = controller.state
    val playbackPositionMs: StateFlow<Long> = controller.playbackPositionMs

    val equalizerState: StateFlow<EqualizerState> = combine(
        repository.equalizerFlow,
        controller.state.map { it.eqCapabilities }.distinctUntilChanged(),
    ) { saved, eqCaps ->
        saved.copy(
            minLevelMb = eqCaps.minMb,
            maxLevelMb = eqCaps.maxMb,
            eqSupported = eqCaps.eqSupported,
            bassBoostSupported = eqCaps.bassSupported,
            virtualizerSupported = eqCaps.virtSupported,
            virtualizerStrengthSupported = eqCaps.virtStrengthSupported,
            reverbSupported = eqCaps.reverbSupported,
            hardwareAttached = eqCaps.hardwareAttached,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        EqualizerState(),
    )

    val recentlyPlayedTracks: StateFlow<List<Track>> = combine(
        repository.recentTrackIdsFlow,
        allTracks,
    ) { recentIds, tracks ->
        val map = tracks.associateBy { it.id }
        val resolved = recentIds.mapNotNull { map[it] }
        if (resolved.isNotEmpty()) resolved else tracks
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val favoriteTrackIds: StateFlow<Set<String>> = repository.favoriteTrackIdsFlow
        .map { it.toSet() }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptySet(),
        )

    val favoriteTracks: StateFlow<List<Track>> = combine(
        favoriteTrackIds,
        allTracks,
    ) { favIds, tracks ->
        tracks.filter { it.id in favIds }
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val trackPlayCounts: StateFlow<Map<String, Int>> = repository.trackPlayStatsFlow
        .map { rows -> rows.associate { it.trackId to it.playCount } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val mostPlayedTracks: StateFlow<List<Track>> = combine(
        repository.trackPlayStatsFlow,
        allTracks,
    ) { statsRows, tracks ->
        val byId = tracks.associateBy { it.id }
        statsRows.filter { it.playCount > 0 }.mapNotNull { byId[it.trackId] }
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    val listeningSummary: StateFlow<ListeningSummaryRow> = repository.listeningSummaryFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ListeningSummaryRow(),
    )

    val currentLyrics: StateFlow<ParsedLyrics?> = playbackState
        .map { it.currentTrack }
        .distinctUntilChanged { a, b -> a?.id == b?.id && a?.uriString == b?.uriString }
        .flatMapLatest { track ->
            if (track == null) {
                flowOf(null)
            } else {
                repository.observeSavedLyrics(track.id).mapLatest { saved ->
                    lyricsLoader.resolveForTrack(track, saved?.rawLrc)
                }
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val currentWaveform: StateFlow<FloatArray> = playbackState
        .map { it.currentTrack }
        .distinctUntilChanged { a, b -> a?.id == b?.id && a?.uriString == b?.uriString }
        .mapLatest { track ->
            if (track == null) WaveformFallback.generate("nexo_default")
            else waveformExtractor.extractWaveform(track)
        }
        .flowOn(Dispatchers.IO)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            WaveformFallback.generate("nexo_default"),
        )

    private val _isAppReady = MutableStateFlow(false)
    val isAppReady: StateFlow<Boolean> = _isAppReady.asStateFlow()

    private val _splashDismissed = MutableStateFlow(false)
    val splashDismissed: StateFlow<Boolean> = _splashDismissed.asStateFlow()

    private var startupTriggered = false
    private var restoredOnce = false
    private var pendingExternalUri: Uri? = null

    init {
        // Keep PlaybackController catalog synchronized with unfiltered tracks whenever library changes
        viewModelScope.launch {
            repositoryTracks.collect { tracks ->
                if (tracks.isNotEmpty() && _isAppReady.value) {
                    controller.updateCatalog(tracks)
                }
            }
        }
        viewModelScope.launch {
            settings.collect { s ->
                controller.setAutoSkipOnError(s.autoSkipOnError)
                if (_isAppReady.value) {
                    controller.syncAudioTransitions(
                        crossfadeSeconds = s.crossfadeSeconds,
                        gaplessEnabled = s.gaplessEnabled,
                        replayGainEnabled = s.replayGainEnabled,
                    )
                    controller.syncDeviceAudioBehavior(
                        pauseOnUnplug = s.pauseOnHeadsetDisconnect,
                        autoPlayOnConnect = s.autoPlayOnHeadsetConnect,
                    )
                }
            }
        }
        viewModelScope.launch {
            controller.errors.collect { err ->
                val msg = if (err.autoSkipped) {
                    nexoApp.getString(R.string.msg_playback_error_skipped, err.trackTitle, err.detail)
                } else {
                    nexoApp.getString(R.string.msg_playback_error_stopped, err.trackTitle, err.detail)
                }
                _uiMessages.tryEmit(msg)
            }
        }
    }

    /**
     * Runs essential startup initialization off the Main Thread exactly once per ViewModel lifetime.
     * Survives configuration changes without repeating work or re-triggering the Splash Screen.
     */
    fun startStartupIfNeeded(hasAudioPermission: Boolean) {
        if (startupTriggered) return
        startupTriggered = true

        viewModelScope.launch {
            val (initialSettings, initialEq, initialTracks) = withContext(Dispatchers.IO) {
                val settingsDeferred = async { repository.settingsFlow.first() }
                val discoveryDeferred = async { repository.onboardingDiscoveryFlow.first() }
                val eqDeferred = async { repository.equalizerFlow.first() }
                if (hasAudioPermission) {
                    runCatching { repository.refreshDeviceAudio() }
                }
                val tracks = repository.allTracksFlow.first { it.isNotEmpty() }
                val s = settingsDeferred.await()
                discoveryDeferred.await()
                val eq = eqDeferred.await()
                Triple(s, eq, tracks)
            }

            // Ensure saved locale is applied if AppCompat autoStoreLocales hasn't populated it yet
            if (initialSettings.languageTag.isNotEmpty() &&
                androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().isEmpty
            ) {
                LanguageManager.applyLanguageTag(initialSettings.languageTag)
            }

            controller.connectAndAwait(initialTracks, timeoutMs = 1400L)
            if (!restoredOnce) {
                restoredOnce = true
                restoreLastSession(
                    tracks = initialTracks,
                    settings = initialSettings,
                    eqState = initialEq,
                )
            }

            if (!initialSettings.firstLaunchSuggestedShown && initialSettings.languageTag.isEmpty()) {
                val match = LanguageManager.findSupportedMatchForSystem()
                if (match != null && match.tag != "en") {
                    _suggestedLanguage.value = match
                } else {
                    withContext(Dispatchers.IO) { repository.markFirstLaunchSuggestionShown() }
                }
            }

            _isAppReady.value = true
            pendingExternalUri?.let { uri ->
                pendingExternalUri = null
                playExternalUriNow(uri)
            }

            if (BuildConfig.SELF_UPDATE_ENABLED && initialSettings.autoUpdateEnabled) {
                checkForUpdates(manual = false)
            }
        }
    }

    fun markSplashDismissed() {
        _splashDismissed.value = true
    }

    private suspend fun restoreLastSession(
        tracks: List<Track>,
        settings: UserSettingsData,
        eqState: EqualizerState,
    ) {
        val (snap, restoredQueue) = withContext(Dispatchers.IO) {
            val loadedSnap = repository.getPlaybackSnapshot()
            val byId = tracks.associateBy { it.id }
            val filtered = loadedSnap.queueIds.mapNotNull { byId[it] }
                .filter { repository.isTrackPlayable(it) }
                .ifEmpty { tracks }
            loadedSnap to filtered
        }
        val startId = snap.lastTrackId?.takeIf { id -> restoredQueue.any { it.id == id } }
            ?: restoredQueue.firstOrNull()?.id
        controller.restoreSessionPaused(
            queue = restoredQueue,
            startTrackId = startId,
            startPositionMs = snap.lastPositionMs,
            shuffle = settings.shuffleEnabled,
            repeat = settings.repeatOption,
        )
        controller.syncEqualizer(eqState)
        controller.syncAudioTransitions(
            crossfadeSeconds = settings.crossfadeSeconds,
            gaplessEnabled = settings.gaplessEnabled,
            replayGainEnabled = settings.replayGainEnabled,
        )
        controller.syncDeviceAudioBehavior(
            pauseOnUnplug = settings.pauseOnHeadsetDisconnect,
            autoPlayOnConnect = settings.autoPlayOnHeadsetConnect,
        )
    }

    fun scanDeviceLibrary() {
        viewModelScope.launch {
            _isScanning.value = true
            repository.refreshDeviceAudio()
            _isScanning.value = false
        }
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = repository.importAudioUris(uris)
            if (added > 0) {
                _uiMessages.tryEmit(nexoApp.getString(R.string.msg_imported_count, added))
            }
        }
    }

    fun observePlaylistTracks(playlistId: Long) = combine(
        repository.observePlaylistTrackIds(playlistId),
        repositoryTracks,
    ) { ids, tracks ->
        val map = tracks.associateBy { it.id }
        ids.mapNotNull { map[it] }
    }.flowOn(Dispatchers.Default)

    fun playTrack(track: Track, contextQueue: List<Track> = allTracks.value) {
        viewModelScope.launch {
            val playable = repository.isTrackPlayable(track)
            if (!playable) {
                _uiMessages.tryEmit(nexoApp.getString(R.string.msg_track_unreadable))
                val fallbackQueue = withContext(Dispatchers.IO) {
                    contextQueue.filter { it.id != track.id && repository.isTrackPlayable(it) }
                }
                if (fallbackQueue.isNotEmpty()) {
                    controller.playQueue(fallbackQueue, 0)
                }
                return@launch
            }
            val queueToUse = if (contextQueue.any { it.id == track.id }) {
                contextQueue
            } else {
                listOf(track) + contextQueue
            }
            val idx = queueToUse.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            val resumePosMs = if (settings.value.rememberLongTrackPosition && track.durationMs >= 600_000L) {
                val saved = withContext(Dispatchers.IO) { repository.getTrackLastPosition(track.id) }
                if (saved in 5_000L until (track.durationMs - 10_000L)) saved else 0L
            } else {
                0L
            }
            controller.playQueue(queueToUse, idx, startPositionMs = resumePosMs)
            if (resumePosMs > 0L) {
                _uiMessages.tryEmit(
                    nexoApp.getString(R.string.msg_resumed_position, formatDuration(resumePosMs))
                )
            }
        }
    }

    fun playFromQueueIndex(index: Int) = controller.playFromQueueIndex(index)
    fun playNext(track: Track) {
        controller.playNext(track)
        _uiMessages.tryEmit(nexoApp.getString(R.string.msg_playing_next, track.title))
    }
    fun addToQueueEnd(track: Track) {
        controller.addToQueueEnd(track)
        _uiMessages.tryEmit(nexoApp.getString(R.string.msg_added_to_queue, track.title))
    }
    fun addTracksToQueue(tracksToAdd: List<Track>) {
        if (tracksToAdd.isEmpty()) return
        controller.addAllToQueueEnd(tracksToAdd)
        _uiMessages.tryEmit(nexoApp.getString(R.string.msg_batch_added_queue, tracksToAdd.size))
    }
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = controller.moveQueueItem(fromIndex, toIndex)
    fun removeQueueItem(index: Int) = controller.removeQueueItem(index)
    fun togglePlayPause() = controller.togglePlayPause()
    fun skipNext() = controller.skipNext()
    fun skipPrevious() = controller.skipPreviousSmart()
    fun seekTo(positionMs: Long) = controller.seekTo(positionMs)
    fun stopPlayback() = controller.stopAndDismissService()
    fun setMusicVolumeFraction(fraction: Float) = controller.setMusicVolumeFraction(fraction)
    fun refreshSystemVolume() = controller.refreshSystemVolume()
    fun setPlaybackSpeed(speed: Float) = controller.setPlaybackSpeed(speed)
    fun setSleepTimer(minutes: Int, endOfTrack: Boolean, fadeOut: Boolean) =
        controller.setSleepTimer(minutes, endOfTrack, fadeOut)
    fun setSleepTimerTracks(trackCount: Int, fadeOut: Boolean) =
        controller.setSleepTimerTracks(trackCount, fadeOut)
    fun cancelSleepTimer() = controller.cancelSleepTimer()
    fun cycleAbLoop() = controller.cycleAbLoop()
    fun dismissPlaybackError() = controller.dismissPlaybackError()
    fun notifyMessage(resId: Int) {
        _uiMessages.tryEmit(nexoApp.getString(resId))
    }

    fun toggleFavorite(trackId: String) {
        viewModelScope.launch { repository.toggleFavorite(trackId) }
    }

    fun importLyricsUri(trackId: String, uri: Uri) {
        viewModelScope.launch {
            val text = lyricsLoader.readTextFromUri(uri)
            if (text.isNullOrBlank()) {
                _uiMessages.tryEmit(nexoApp.getString(R.string.msg_lyrics_import_failed))
            } else {
                repository.saveCustomLyrics(trackId, text)
                _uiMessages.tryEmit(nexoApp.getString(R.string.msg_lyrics_saved))
            }
        }
    }

    fun saveCustomLyrics(trackId: String, rawText: String) {
        viewModelScope.launch {
            repository.saveCustomLyrics(trackId, rawText)
            _uiMessages.tryEmit(nexoApp.getString(R.string.msg_lyrics_saved))
        }
    }

    fun clearCustomLyrics(trackId: String) {
        viewModelScope.launch {
            repository.clearCustomLyrics(trackId)
            _uiMessages.tryEmit(nexoApp.getString(R.string.msg_lyrics_cleared))
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        viewModelScope.launch { repository.setCrossfadeSeconds(seconds) }
    }

    fun setGaplessEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setGaplessEnabled(enabled) }
    }

    fun setReplayGainEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setReplayGainEnabled(enabled) }
    }

    fun setWaveformSeekbarEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setWaveformSeekbarEnabled(enabled) }
    }

    fun setLibrarySortOption(option: LibrarySortOption) {
        viewModelScope.launch { repository.setLibrarySortOption(option) }
    }

    fun setMinTrackDurationSec(seconds: Int) {
        viewModelScope.launch { repository.setMinTrackDurationSec(seconds) }
    }

    fun excludeFolder(folderName: String) {
        viewModelScope.launch {
            repository.excludeFolder(folderName)
            _uiMessages.tryEmit(nexoApp.getString(R.string.msg_folder_hidden, folderName))
        }
    }

    fun unhideFolder(folderName: String) {
        viewModelScope.launch { repository.unhideFolder(folderName) }
    }

    fun setPauseOnHeadsetDisconnect(enabled: Boolean) {
        viewModelScope.launch { repository.setPauseOnHeadsetDisconnect(enabled) }
    }

    fun setAutoPlayOnHeadsetConnect(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoPlayOnHeadsetConnect(enabled) }
    }

    fun setRememberLongTrackPosition(enabled: Boolean) {
        viewModelScope.launch { repository.setRememberLongTrackPosition(enabled) }
    }

    fun setVisualizerEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setVisualizerEnabled(enabled) }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val result = repository.exportBackup(uri, repositoryTracks.value)
            result.fold(
                onSuccess = {
                    _uiMessages.tryEmit(nexoApp.getString(R.string.msg_backup_exported))
                },
                onFailure = {
                    _uiMessages.tryEmit(nexoApp.getString(R.string.msg_backup_failed))
                },
            )
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val result = repository.importBackup(uri, repositoryTracks.value)
            result.fold(
                onSuccess = { summary ->
                    _uiMessages.tryEmit(
                        nexoApp.getString(
                            R.string.msg_backup_imported,
                            summary.playlistsRestored,
                            summary.favoritesRestored,
                        )
                    )
                },
                onFailure = {
                    _uiMessages.tryEmit(nexoApp.getString(R.string.msg_backup_failed))
                },
            )
        }
    }

    fun handleExternalAudioUri(uri: Uri) {
        if (_isAppReady.value) {
            playExternalUriNow(uri)
        } else {
            pendingExternalUri = uri
        }
    }

    private fun playExternalUriNow(uri: Uri) {
        viewModelScope.launch {
            val track = repository.openExternalAudioUri(uri)
            if (track != null) {
                val baseQueue = repositoryTracks.value.filter { it.id != track.id }
                controller.playQueue(listOf(track) + baseQueue, 0)
                _openNowPlayingRequests.tryEmit(Unit)
            } else {
                _uiMessages.tryEmit(nexoApp.getString(R.string.msg_external_open_failed))
            }
        }
    }

    fun setAutoSkipOnError(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoSkipOnError(enabled) }
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoUpdateEnabled(enabled) }
    }

    fun setIncludeBetaUpdates(enabled: Boolean) {
        viewModelScope.launch { repository.setIncludeBetaUpdates(enabled) }
    }

    fun refreshInstallPermissionState() {
        if (!BuildConfig.SELF_UPDATE_ENABLED) {
            _canInstallUnknownApps.value = false
            return
        }
        val granted = updateManager.canInstallUnknownApps()
        _canInstallUnknownApps.value = granted
        val current = _updateState.value
        if (current is AppUpdateUiState.ReadyToInstall && current.needsUnknownSourcePermission == granted) {
            _updateState.value = current.copy(needsUnknownSourcePermission = !granted)
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (!BuildConfig.SELF_UPDATE_ENABLED) return
        val activeState = _updateState.value
        if (activeState is AppUpdateUiState.Checking || activeState is AppUpdateUiState.Downloading) {
            if (manual) _showUpdateDialog.value = true
            return
        }
        if (activeState is AppUpdateUiState.ReadyToInstall && manual) {
            _showUpdateDialog.value = true
            return
        }

        if (!updateManager.isNetworkConnected()) {
            if (manual) {
                val msg = nexoApp.getString(R.string.msg_update_no_internet)
                _updateState.value = AppUpdateUiState.Error(msg, manual = true)
                _uiMessages.tryEmit(msg)
            }
            return
        }

        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            _updateState.value = AppUpdateUiState.Checking(manual = manual)
            val currentSettings = settings.value
            val result = updateManager.checkForUpdate(
                currentVersionName = BuildConfig.VERSION_NAME,
                includePrerelease = currentSettings.includeBetaUpdates,
            )

            result.fold(
                onSuccess = { release ->
                    if (release == null) {
                        _updateState.value = AppUpdateUiState.UpToDate(BuildConfig.VERSION_NAME)
                        if (manual) {
                            _uiMessages.tryEmit(
                                nexoApp.getString(R.string.msg_update_up_to_date, BuildConfig.VERSION_NAME)
                            )
                        }
                        return@launch
                    }

                    if (!manual && release.tagName == currentSettings.skippedUpdateTag) {
                        _updateState.value = AppUpdateUiState.Idle
                        return@launch
                    }
                    if (manual && currentSettings.skippedUpdateTag == release.tagName) {
                        repository.setSkippedUpdateTag("")
                    }

                    val cachedApk = withContext(Dispatchers.IO) {
                        updateManager.getCachedValidApkIfReady(release)
                    }
                    if (cachedApk != null) {
                        handleApkDownloaded(
                            release = release,
                            apkFile = cachedApk,
                            autoLaunchInstaller = currentSettings.autoUpdateEnabled || manual,
                        )
                    } else if (currentSettings.autoUpdateEnabled || manual) {
                        startApkDownloadInternal(
                            release = release,
                            autoLaunchInstaller = currentSettings.autoUpdateEnabled || manual,
                        )
                    } else {
                        _updateState.value = AppUpdateUiState.UpdateAvailable(release)
                        _showUpdateDialog.value = true
                    }
                },
                onFailure = { err ->
                    if (manual) {
                        val msg = err.localizedMessage
                            ?: nexoApp.getString(R.string.update_status_error)
                        _updateState.value = AppUpdateUiState.Error(msg, manual = true)
                        _uiMessages.tryEmit(msg)
                    } else {
                        _updateState.value = AppUpdateUiState.Idle
                    }
                },
            )
        }
    }

    fun startUpdateDownload(release: GitHubReleaseUpdate) {
        if (!BuildConfig.SELF_UPDATE_ENABLED) return
        if (!updateManager.isNetworkConnected()) {
            val msg = nexoApp.getString(R.string.msg_update_no_internet)
            _updateState.value = AppUpdateUiState.Error(msg, manual = true, release = release)
            _uiMessages.tryEmit(msg)
            return
        }
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            startApkDownloadInternal(release = release, autoLaunchInstaller = true)
        }
    }

    private suspend fun startApkDownloadInternal(
        release: GitHubReleaseUpdate,
        autoLaunchInstaller: Boolean,
    ) {
        _updateState.value = AppUpdateUiState.Downloading(
            release = release,
            progress = 0f,
            downloadedBytes = 0L,
            totalBytes = release.apkAsset.sizeBytes,
        )

        val outcome = updateManager.downloadApk(release) { progress, downloaded, total ->
            _updateState.value = AppUpdateUiState.Downloading(
                release = release,
                progress = progress,
                downloadedBytes = downloaded,
                totalBytes = total,
            )
        }

        when (outcome) {
            is UpdateDownloadResult.Success -> {
                handleApkDownloaded(
                    release = release,
                    apkFile = outcome.apkFile,
                    autoLaunchInstaller = autoLaunchInstaller,
                )
            }
            is UpdateDownloadResult.Failure -> {
                _updateState.value = AppUpdateUiState.Error(
                    message = outcome.message,
                    manual = true,
                    release = release,
                )
                _showUpdateDialog.value = true
            }
        }
    }

    private fun handleApkDownloaded(
        release: GitHubReleaseUpdate,
        apkFile: File,
        autoLaunchInstaller: Boolean,
    ) {
        val canInstall = updateManager.canInstallUnknownApps()
        _canInstallUnknownApps.value = canInstall
        _updateState.value = AppUpdateUiState.ReadyToInstall(
            release = release,
            apkFile = apkFile,
            needsUnknownSourcePermission = !canInstall,
            autoInstallLaunched = autoLaunchInstaller && canInstall,
        )
        // Always keep dialog/fallback UI ready in case Android blocks auto-install or user cancels
        _showUpdateDialog.value = true
        if (autoLaunchInstaller && canInstall) {
            _installApkRequests.tryEmit(apkFile)
        }
    }

    fun installReadyUpdate() {
        if (!BuildConfig.SELF_UPDATE_ENABLED) return
        val state = _updateState.value
        val canInstall = updateManager.canInstallUnknownApps()
        _canInstallUnknownApps.value = canInstall
        if (state is AppUpdateUiState.ReadyToInstall) {
            if (canInstall) {
                _updateState.value = state.copy(
                    needsUnknownSourcePermission = false,
                    autoInstallLaunched = true,
                )
                _installApkRequests.tryEmit(state.apkFile)
            } else {
                _updateState.value = state.copy(needsUnknownSourcePermission = true)
            }
        }
    }

    fun onUnknownSourcesPermissionResult() {
        if (!BuildConfig.SELF_UPDATE_ENABLED) return
        val granted = updateManager.canInstallUnknownApps()
        _canInstallUnknownApps.value = granted
        when (val state = _updateState.value) {
            is AppUpdateUiState.ReadyToInstall -> {
                if (granted) {
                    _uiMessages.tryEmit(nexoApp.getString(R.string.msg_update_permission_granted_installing))
                    _updateState.value = state.copy(
                        needsUnknownSourcePermission = false,
                        autoInstallLaunched = true,
                    )
                    _installApkRequests.tryEmit(state.apkFile)
                } else {
                    _updateState.value = state.copy(needsUnknownSourcePermission = true)
                }
            }
            is AppUpdateUiState.UpdateAvailable -> {
                if (granted) {
                    startUpdateDownload(state.release)
                }
            }
            else -> Unit
        }
    }

    fun onInstallerLaunchFailed() {
        _uiMessages.tryEmit(nexoApp.getString(R.string.msg_update_installer_failed))
        _showUpdateDialog.value = true
    }

    fun openUpdateDialog() {
        _showUpdateDialog.value = true
    }

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = false
    }

    fun skipUpdateVersion(tag: String) {
        _showUpdateDialog.value = false
        viewModelScope.launch {
            repository.setSkippedUpdateTag(tag)
            _updateState.value = AppUpdateUiState.Idle
        }
    }

    fun saveTrackMetadata(
        trackId: String,
        title: String,
        artist: String,
        album: String,
        pickedCoverUri: Uri?,
        keepExistingArtworkUri: String?,
        resetCover: Boolean,
    ) {
        viewModelScope.launch {
            repository.saveCustomTrackMetadata(
                trackId = trackId,
                title = title,
                artist = artist,
                album = album,
                pickedCoverUri = pickedCoverUri,
                keepExistingArtworkUri = keepExistingArtworkUri,
                resetCover = resetCover,
            )
            _uiMessages.tryEmit(nexoApp.getString(R.string.msg_track_metadata_saved))
        }
    }

    fun resetTrackMetadata(trackId: String) {
        viewModelScope.launch {
            repository.resetTrackMetadata(trackId)
            _uiMessages.tryEmit(nexoApp.getString(R.string.msg_track_metadata_reset))
        }
    }

    fun toggleShuffle() {
        viewModelScope.launch {
            val next = !playbackState.value.shuffleEnabled
            controller.setShuffle(next)
            repository.setShuffle(next)
        }
    }

    fun setRepeatOption(option: RepeatOption) {
        viewModelScope.launch {
            controller.setRepeat(option)
            repository.setRepeat(option)
        }
    }

    fun cycleRepeatOption() {
        val next = when (playbackState.value.repeatOption) {
            RepeatOption.NONE -> RepeatOption.ALL
            RepeatOption.ALL -> RepeatOption.ONE
            RepeatOption.ONE -> RepeatOption.NONE
        }
        setRepeatOption(next)
    }

    fun setAudioQuality(option: AudioQualityOption) {
        viewModelScope.launch { repository.setAudioQuality(option) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setUiBrightness(value: Float) {
        viewModelScope.launch { repository.setUiBrightness(value) }
    }

    fun setPlayerBrightness(value: Float) {
        viewModelScope.launch { repository.setPlayerBrightness(value) }
    }

    fun selectLanguage(tag: String) {
        viewModelScope.launch {
            repository.setLanguageTag(tag)
            repository.markFirstLaunchSuggestionShown()
            _suggestedLanguage.value = null
            LanguageManager.applyLanguageTag(tag)
        }
    }

    fun dismissLanguageSuggestion(keepEnglish: Boolean) {
        viewModelScope.launch {
            repository.markFirstLaunchSuggestionShown()
            if (keepEnglish) {
                repository.setLanguageTag("en")
                LanguageManager.applyLanguageTag("en")
            }
            _suggestedLanguage.value = null
        }
    }

    // First-Launch Onboarding & Contextual Feature Discovery actions
    fun completeOnboarding() {
        viewModelScope.launch { repository.completeOnboarding() }
    }

    fun markFeatureDiscovered(feature: DiscoveryFeature) {
        viewModelScope.launch { repository.markFeatureDiscovered(feature) }
    }

    fun skipAllOnboardingAndDiscovery() {
        viewModelScope.launch { repository.skipAllOnboardingAndDiscovery() }
    }

    // Playlist actions
    fun openCategory(filter: LibraryCategoryFilter?) {
        _selectedCategory.value = filter
    }

    fun openPlaylist(playlistId: Long?) {
        _selectedPlaylistId.value = playlistId
    }

    fun createPlaylist(name: String, artworkType: PlaylistArtworkType) {
        viewModelScope.launch {
            if (name.isNotBlank()) {
                repository.createPlaylist(name, artworkType)
                _uiMessages.tryEmit(nexoApp.getString(R.string.msg_playlist_created))
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch { repository.renamePlaylist(playlistId, newName) }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            if (_selectedPlaylistId.value == playlistId) {
                _selectedPlaylistId.value = null
            }
            _uiMessages.tryEmit(nexoApp.getString(R.string.msg_playlist_deleted))
        }
    }

    fun addTrackToPlaylist(playlist: Playlist, trackId: String) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlist.id, trackId)
            _uiMessages.tryEmit(nexoApp.getString(R.string.msg_added_to_playlist, playlist.name))
        }
    }

    fun addTracksToPlaylist(playlist: Playlist, trackIds: Collection<String>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            repository.addTracksToPlaylist(playlist.id, trackIds)
            _uiMessages.tryEmit(
                nexoApp.getString(R.string.msg_batch_added_playlist, trackIds.size, playlist.name)
            )
        }
    }

    fun favoriteTracksBatch(trackIds: Collection<String>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            repository.addFavorites(trackIds)
            _uiMessages.tryEmit(nexoApp.getString(R.string.msg_batch_favorited, trackIds.size))
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch { repository.removeTrackFromPlaylist(playlistId, trackId) }
    }

    // Equalizer actions
    fun refreshEqualizerCapabilities() = controller.fetchEqCapabilities()

    private fun updateAndSyncEq(transform: (EqualizerState) -> EqualizerState) {
        viewModelScope.launch {
            val next = transform(equalizerState.value)
            repository.saveEqualizerState(next)
            controller.syncEqualizer(next)
        }
    }

    fun setEqEnabled(enabled: Boolean) = updateAndSyncEq { it.copy(enabled = enabled) }

    fun setEqBand(bandIndex: Int, levelMb: Int) = updateAndSyncEq { state ->
        val updated = state.bandLevelsMb.toMutableList()
        if (bandIndex in updated.indices) {
            updated[bandIndex] = levelMb.coerceIn(state.minLevelMb, state.maxLevelMb)
        }
        state.copy(
            enabled = true,
            bandLevelsMb = updated,
            selectedPresetId = "custom_unsaved",
        )
    }

    fun applyPreset(preset: EqPreset) = updateAndSyncEq { state ->
        state.copy(
            enabled = true,
            bandLevelsMb = preset.bandLevelsMb.map { it.coerceIn(state.minLevelMb, state.maxLevelMb) },
            selectedPresetId = preset.id,
            bassBoostEnabled = preset.bassBoostStrength > 0,
            bassBoostStrength = preset.bassBoostStrength.coerceIn(0, 900),
            virtualizerEnabled = preset.virtualizerStrength > 0,
            virtualizerStrength = preset.virtualizerStrength.coerceIn(0, 1000),
            reverbEnabled = preset.reverbPreset != ReverbPresetOption.NONE,
            reverbPreset = preset.reverbPreset,
        )
    }

    fun resetEqualizer() {
        val normal = BuiltInEqPresets.all.first()
        updateAndSyncEq { state ->
            state.copy(
                bandLevelsMb = normal.bandLevelsMb,
                selectedPresetId = normal.id,
                bassBoostEnabled = false,
                bassBoostStrength = 0,
                virtualizerEnabled = false,
                virtualizerStrength = 0,
                reverbEnabled = false,
                reverbPreset = ReverbPresetOption.NONE,
                balance = 0f,
            )
        }
    }

    fun setBassBoost(enabled: Boolean, strength: Int) = updateAndSyncEq {
        it.copy(
            enabled = if (enabled) true else it.enabled,
            bassBoostEnabled = enabled,
            bassBoostStrength = strength.coerceIn(0, 900),
        )
    }

    fun setVirtualizer(enabled: Boolean, strength: Int) = updateAndSyncEq {
        it.copy(
            enabled = if (enabled) true else it.enabled,
            virtualizerEnabled = enabled,
            virtualizerStrength = strength.coerceIn(0, 1000),
        )
    }

    fun setReverb(enabled: Boolean, preset: ReverbPresetOption) = updateAndSyncEq {
        it.copy(
            enabled = if (enabled) true else it.enabled,
            reverbEnabled = enabled,
            reverbPreset = preset,
        )
    }

    fun setAudioBalance(balance: Float) = updateAndSyncEq {
        it.copy(
            enabled = true,
            balance = balance.coerceIn(-1f, 1f),
        )
    }

    fun saveCustomPreset(name: String, overwriteId: Long = 0L) {
        viewModelScope.launch {
            val id = repository.saveCustomEqPreset(name, equalizerState.value, overwriteId)
            updateAndSyncEq { it.copy(selectedPresetId = "custom_$id") }
        }
    }

    fun renameCustomPreset(id: Long, newName: String) {
        viewModelScope.launch { repository.renameCustomEqPreset(id, newName) }
    }

    fun deleteCustomPreset(id: Long) {
        viewModelScope.launch { repository.deleteCustomEqPreset(id) }
    }

    fun restoreDefaultPresets() {
        viewModelScope.launch {
            repository.resetCustomEqPresets()
            resetEqualizer()
        }
    }
}

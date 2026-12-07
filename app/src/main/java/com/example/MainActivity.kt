package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AudioFormats
import com.example.data.model.Track
import com.example.display.AdaptiveRefreshRateManager
import com.example.player.NexoPlaybackService
import com.example.ui.components.AlbumArtwork
import com.example.ui.components.AnimatedSplashOverlay
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.FeatureDiscoveryOverlay
import com.example.ui.components.NexoBottomNavigation
import com.example.ui.components.OnboardingOverviewOverlay
import com.example.ui.components.StarryDarkFantasyBackdrop
import com.example.ui.components.TrackEditorDialog
import com.example.ui.components.UpdateReadyFallbackBanner
import com.example.ui.components.formatDuration
import com.example.ui.components.resolveActiveDiscoveryFeature
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.LanguagePickerScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MiniAndNowPlayingContainer
import com.example.ui.screens.PlaylistScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalNexoIsDarkTheme
import com.example.ui.theme.NexoMusicTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.update.AppUpdateConfig
import com.example.update.AppUpdateUiState
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val pendingOpenNowPlaying = mutableStateOf(false)
    private lateinit var adaptiveRefreshRateManager: AdaptiveRefreshRateManager

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_MyApplication)
        super.onCreate(savedInstanceState)
        adaptiveRefreshRateManager = AdaptiveRefreshRateManager(this).also { it.attachTo(this) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                splashScreenView.animate()
                    .alpha(0f)
                    .setDuration(140L)
                    .withEndAction { splashScreenView.remove() }
                    .start()
            }
        }
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val initialAudioGranted =
            ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED
        viewModel.startStartupIfNeeded(initialAudioGranted)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isAppReady by viewModel.isAppReady.collectAsStateWithLifecycle()
            val splashDismissed by viewModel.splashDismissed.collectAsStateWithLifecycle()

            NexoMusicTheme(themeMode = settings.themeMode) {
                val isDark = LocalNexoIsDarkTheme.current
                LaunchedEffect(isDark) {
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                            )
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                            )
                        },
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    if (isAppReady) {
                        NexoRootContent(
                            viewModel = viewModel,
                            openNowPlayingSignal = pendingOpenNowPlaying.value,
                            onConsumeOpenNowPlayingSignal = { pendingOpenNowPlaying.value = false },
                            splashActive = !splashDismissed,
                            onMotionActiveChanged = { adaptiveRefreshRateManager.setMotionActive(it) },
                        )
                    }

                    if (!splashDismissed) {
                        LaunchedEffect(Unit) {
                            adaptiveRefreshRateManager.setMotionActive(true)
                        }
                        AnimatedSplashOverlay(
                            isAppReady = isAppReady,
                            onSplashExitCompleted = { viewModel.markSplashDismissed() },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (BuildConfig.SELF_UPDATE_ENABLED) {
            viewModel.refreshInstallPermissionState()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(NexoPlaybackService.EXTRA_OPEN_NOW_PLAYING, false)) {
            pendingOpenNowPlaying.value = true
        }
        if (intent.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                viewModel.handleExternalAudioUri(uri)
            }
        }
    }
}

@Composable
private fun NexoRootContent(
    viewModel: MainViewModel,
    openNowPlayingSignal: Boolean,
    onConsumeOpenNowPlayingSignal: () -> Unit,
    splashActive: Boolean,
    onMotionActiveChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }

    val tracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val recentTracks by viewModel.recentlyPlayedTracks.collectAsStateWithLifecycle()
    val favoriteTrackIds by viewModel.favoriteTrackIds.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val mostPlayedTracks by viewModel.mostPlayedTracks.collectAsStateWithLifecycle()
    val trackPlayCounts by viewModel.trackPlayCounts.collectAsStateWithLifecycle()
    val listeningSummary by viewModel.listeningSummary.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val discoveryState by viewModel.discoveryState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val currentLyrics by viewModel.currentLyrics.collectAsStateWithLifecycle()
    val currentWaveform by viewModel.currentWaveform.collectAsStateWithLifecycle()
    val eqState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val customPresets by viewModel.customEqPresets.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val suggestedLanguage by viewModel.suggestedLanguage.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val canInstallUnknownApps by viewModel.canInstallUnknownApps.collectAsStateWithLifecycle()

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAudioPermission = granted
        if (granted) viewModel.scanDeviceLibrary()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    val safAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        viewModel.importAudioFiles(uris)
    }

    var pendingLyricsTrackId by remember { mutableStateOf<String?>(null) }
    val lrcPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val targetId = pendingLyricsTrackId
        pendingLyricsTrackId = null
        if (uri != null && !targetId.isNullOrBlank()) {
            viewModel.importLyricsUri(targetId, uri)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importBackup(uri)
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.onUnknownSourcesPermissionResult()
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        if (!BuildConfig.SELF_UPDATE_ENABLED) return@LaunchedEffect
        viewModel.installApkRequests.collect { apkFile ->
            val launched = viewModel.updateManager.launchApkInstaller(apkFile)
            if (!launched) {
                viewModel.onInstallerLaunchFailed()
            }
        }
    }

    var savedTab by rememberSaveable { mutableStateOf(0) }
    val pagerState = rememberPagerState(initialPage = savedTab, pageCount = { 3 })
    LaunchedEffect(pagerState.currentPage) {
        savedTab = pagerState.currentPage
    }

    val libraryListState = rememberLazyListState()
    val playlistListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    val expandProgress = remember { Animatable(0f) }
    var isEqualizerOpen by rememberSaveable { mutableStateOf(false) }
    var isLanguagePickerOpen by rememberSaveable { mutableStateOf(false) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var editingTrack by remember { mutableStateOf<Track?>(null) }

    val isMotionActive by remember(splashActive) {
        derivedStateOf {
            splashActive ||
                expandProgress.isRunning ||
                pagerState.isScrollInProgress ||
                libraryListState.isScrollInProgress ||
                playlistListState.isScrollInProgress ||
                settingsListState.isScrollInProgress
        }
    }
    LaunchedEffect(isMotionActive) {
        onMotionActiveChanged(isMotionActive)
    }

    LaunchedEffect(openNowPlayingSignal) {
        if (openNowPlayingSignal && playbackState.currentTrack != null) {
            expandProgress.animateTo(1f, tween(250))
            onConsumeOpenNowPlayingSignal()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openNowPlayingRequests.collect {
            expandProgress.animateTo(1f, tween(250))
        }
    }

    val selectedPlaylistTracks by remember(selectedPlaylistId) {
        val id = selectedPlaylistId
        if (id != null) {
            viewModel.observePlaylistTracks(id)
        } else {
            kotlinx.coroutines.flow.flowOf(emptyList())
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val navBarInsetDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val bottomNavHeightDp = 60.dp + navBarInsetDp
    val hasActiveTrack = playbackState.currentTrack != null
    val scrollBottomPadding = bottomNavHeightDp + if (hasActiveTrack) 78.dp else 18.dp

    val showOnboarding = discoveryState != null && discoveryState?.onboardingCompleted == false
    val isNowPlayingCollapsed by remember { derivedStateOf { expandProgress.value < 0.05f } }
    val isNowPlayingExpanded by remember { derivedStateOf { expandProgress.value > 0.85f } }
    val canSwipeTabs = isNowPlayingCollapsed &&
        !isEqualizerOpen &&
        !isLanguagePickerOpen &&
        !isSearchOpen &&
        !showOnboarding &&
        selectedCategory == null &&
        selectedPlaylistId == null

    val activeDiscoveryFeature = resolveActiveDiscoveryFeature(
        discoveryState = discoveryState,
        currentTab = pagerState.currentPage,
        hasActiveTrack = hasActiveTrack,
        isNowPlayingExpanded = isNowPlayingExpanded,
        isEqualizerOpen = isEqualizerOpen,
        isLanguagePickerOpen = isLanguagePickerOpen,
        isSearchOpen = isSearchOpen,
        hasModalOpen = (suggestedLanguage != null && discoveryState?.onboardingCompleted == true) || showUpdateDialog,
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // 3 Main Tabs with Horizontal Swipe (Library <-> Playlist <-> Settings)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            AnimatedVisibility(
                visible = BuildConfig.SELF_UPDATE_ENABLED &&
                    updateState is AppUpdateUiState.ReadyToInstall &&
                    !showUpdateDialog &&
                    pagerState.currentPage != 2 &&
                    !showOnboarding,
            ) {
                UpdateReadyFallbackBanner(
                    updateState = updateState,
                    onActionClick = {
                        if (canInstallUnknownApps) {
                            viewModel.installReadyUpdate()
                        } else {
                            unknownSourcesLauncher.launch(
                                viewModel.updateManager.buildUnknownSourcesSettingsIntent()
                            )
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = canSwipeTabs,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.25f,
                ),
                beyondViewportPageCount = 1,
                modifier = Modifier.weight(1f),
            ) { page ->
                when (page) {
                    0 -> LibraryScreen(
                        tracks = tracks,
                        recentTracks = recentTracks,
                        playlists = playlists,
                        favoriteTrackIds = favoriteTrackIds,
                        favoriteTracks = favoriteTracks,
                        mostPlayedTracks = mostPlayedTracks,
                        trackPlayCounts = trackPlayCounts,
                        listeningSummary = listeningSummary,
                        currentTrackId = playbackState.currentTrack?.id,
                        isPlaying = playbackState.isPlaying,
                        isScanning = isScanning,
                        hasAudioPermission = hasAudioPermission,
                        selectedCategory = selectedCategory,
                        sortOption = settings.librarySortOption,
                        listState = libraryListState,
                        bottomContentPadding = scrollBottomPadding,
                        onRequestAudioPermission = { audioPermissionLauncher.launch(audioPermission) },
                        onImportAudio = { safAudioPickerLauncher.launch(AudioFormats.SAF_PICKER_MIME_TYPES) },
                        onScanDevice = {
                            if (hasAudioPermission) viewModel.scanDeviceLibrary()
                            else audioPermissionLauncher.launch(audioPermission)
                        },
                        onOpenSearch = { isSearchOpen = true },
                        onOpenCategory = { viewModel.openCategory(it) },
                        onSelectSortOption = { viewModel.setLibrarySortOption(it) },
                        onHideFolder = { viewModel.excludeFolder(it) },
                        onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                        onAddTrackToPlaylist = { pl, tr -> viewModel.addTrackToPlaylist(pl, tr.id) },
                        onEditTrack = { editingTrack = it },
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        onPlayNext = { viewModel.playNext(it) },
                        onAddToQueue = { viewModel.addToQueueEnd(it) },
                        onBatchAddToPlaylist = { pl, picked ->
                            viewModel.addTracksToPlaylist(pl, picked.map { it.id })
                        },
                        onBatchAddToQueue = { picked -> viewModel.addTracksToQueue(picked) },
                        onBatchFavorite = { picked ->
                            viewModel.favoriteTracksBatch(picked.map { it.id })
                        },
                        onStopPlayback = { viewModel.stopPlayback() },
                    )

                    1 -> PlaylistScreen(
                        playlists = playlists,
                        allTracks = tracks,
                        selectedPlaylistId = selectedPlaylistId,
                        selectedPlaylistTracks = selectedPlaylistTracks,
                        currentTrackId = playbackState.currentTrack?.id,
                        isPlaying = playbackState.isPlaying,
                        listState = playlistListState,
                        bottomContentPadding = scrollBottomPadding,
                        onOpenSearch = { isSearchOpen = true },
                        onSelectPlaylist = { viewModel.openPlaylist(it) },
                        onCreatePlaylist = { name, art -> viewModel.createPlaylist(name, art) },
                        onRenamePlaylist = { id, newName -> viewModel.renamePlaylist(id, newName) },
                        onDeletePlaylist = { id -> viewModel.deletePlaylist(id) },
                        onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                        onAddTrackToPlaylist = { pl, tr -> viewModel.addTrackToPlaylist(pl, tr.id) },
                        onRemoveTrackFromPlaylist = { plId, trId -> viewModel.removeTrackFromPlaylist(plId, trId) },
                        onEditTrack = { editingTrack = it },
                        favoriteTrackIds = favoriteTrackIds,
                        trackPlayCounts = trackPlayCounts,
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        onPlayNext = { viewModel.playNext(it) },
                        onAddToQueue = { viewModel.addToQueueEnd(it) },
                    )

                    else -> SettingsScreen(
                        settings = settings,
                        shuffleEnabled = playbackState.shuffleEnabled,
                        repeatOption = playbackState.repeatOption,
                        updateState = updateState,
                        canInstallUnknownApps = canInstallUnknownApps,
                        listState = settingsListState,
                        bottomContentPadding = scrollBottomPadding,
                        onOpenSearch = { isSearchOpen = true },
                        onSelectQuality = { viewModel.setAudioQuality(it) },
                        onToggleShuffle = { viewModel.toggleShuffle() },
                        onSelectRepeat = { viewModel.setRepeatOption(it) },
                        onSelectTheme = { viewModel.setThemeMode(it) },
                        onChangeUiBrightness = { viewModel.setUiBrightness(it) },
                        onOpenLanguagePicker = { isLanguagePickerOpen = true },
                        onOpenEqualizer = { isEqualizerOpen = true },
                        onToggleAutoSkipOnError = { viewModel.setAutoSkipOnError(it) },
                        onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                        onInstallOrGrantUpdate = {
                            if (canInstallUnknownApps) {
                                viewModel.installReadyUpdate()
                            } else {
                                unknownSourcesLauncher.launch(
                                    viewModel.updateManager.buildUnknownSourcesSettingsIntent()
                                )
                            }
                        },
                        onToggleAutoUpdate = { viewModel.setAutoUpdateEnabled(it) },
                        onToggleBetaUpdates = { viewModel.setIncludeBetaUpdates(it) },
                        onRequestUnknownSourcesPermission = {
                            unknownSourcesLauncher.launch(
                                viewModel.updateManager.buildUnknownSourcesSettingsIntent()
                            )
                        },
                        onSetCrossfadeSeconds = { viewModel.setCrossfadeSeconds(it) },
                        onToggleGapless = { viewModel.setGaplessEnabled(it) },
                        onToggleReplayGain = { viewModel.setReplayGainEnabled(it) },
                        onToggleWaveformSeekbar = { viewModel.setWaveformSeekbarEnabled(it) },
                        onSetMinTrackDurationSec = { viewModel.setMinTrackDurationSec(it) },
                        onUnhideFolder = { viewModel.unhideFolder(it) },
                        onTogglePauseOnHeadsetDisconnect = { viewModel.setPauseOnHeadsetDisconnect(it) },
                        onToggleAutoPlayOnHeadsetConnect = { viewModel.setAutoPlayOnHeadsetConnect(it) },
                        onToggleRememberLongTrackPosition = { viewModel.setRememberLongTrackPosition(it) },
                        onToggleVisualizer = { viewModel.setVisualizerEnabled(it) },
                        onExportBackup = { exportBackupLauncher.launch("nexo_music_backup.json") },
                        onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                    )
                }
            }
        }

        // Single Shared Bottom Navigation (ONLY Library, Playlist, Settings)
        val showBottomNav by remember { derivedStateOf { expandProgress.value < 0.42f } }
        if (showBottomNav) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = (1f - expandProgress.value * 2.5f).coerceIn(0f, 1f)
                    },
            ) {
                NexoBottomNavigation(
                    selectedTab = pagerState.currentPage,
                    onSelectTab = { idx ->
                        scope.launch { pagerState.animateScrollToPage(idx, animationSpec = tween(240)) }
                    },
                )
            }
        }

        // Single Shared MiniPlayer + Continuous Morphing Now Playing Overlay
        MiniAndNowPlayingContainer(
            playbackState = playbackState,
            playbackPositionMsFlow = viewModel.playbackPositionMs,
            savedPlayerBrightness = settings.playerBrightness,
            bottomNavHeightDp = bottomNavHeightDp,
            expandProgress = expandProgress,
            onTogglePlayPause = { viewModel.togglePlayPause() },
            onNext = { viewModel.skipNext() },
            onPrevious = { viewModel.skipPrevious() },
            onSeekTo = { viewModel.seekTo(it) },
            onToggleShuffle = { viewModel.toggleShuffle() },
            onCycleRepeat = { viewModel.cycleRepeatOption() },
            onVolumeFractionChange = { viewModel.setMusicVolumeFraction(it) },
            onRefreshSystemVolume = { viewModel.refreshSystemVolume() },
            onSavePlayerBrightness = { viewModel.setPlayerBrightness(it) },
            onOpenEqualizer = { isEqualizerOpen = true },
            onSelectQueueIndex = { viewModel.playFromQueueIndex(it) },
            onStopPlayback = { viewModel.stopPlayback() },
            onSetPlaybackSpeed = { viewModel.setPlaybackSpeed(it) },
            onSetSleepTimer = { min, endOfTrack, fade -> viewModel.setSleepTimer(min, endOfTrack, fade) },
            onCancelSleepTimer = { viewModel.cancelSleepTimer() },
            onDismissPlaybackError = { viewModel.dismissPlaybackError() },
            onEditTrack = { editingTrack = it },
            favoriteTrackIds = favoriteTrackIds,
            currentLyrics = currentLyrics,
            waveformBars = currentWaveform,
            waveformSeekbarEnabled = settings.waveformSeekbarEnabled,
            visualizerEnabled = settings.visualizerEnabled,
            onToggleFavorite = { viewModel.toggleFavorite(it) },
            onPickLrcFile = { targetTrack ->
                pendingLyricsTrackId = targetTrack.id
                lrcPickerLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
            },
            onSaveCustomLyrics = { trackId, text -> viewModel.saveCustomLyrics(trackId, text) },
            onClearCustomLyrics = { trackId -> viewModel.clearCustomLyrics(trackId) },
            onSetSleepTimerTracks = { count, fade -> viewModel.setSleepTimerTracks(count, fade) },
            onCycleAbLoop = { viewModel.cycleAbLoop() },
            onShareLyricsCardFailed = { viewModel.notifyMessage(R.string.msg_lyrics_card_error) },
            onMoveQueueItem = { from, to -> viewModel.moveQueueItem(from, to) },
            onRemoveQueueItem = { idx -> viewModel.removeQueueItem(idx) },
        )

        // Search Overlay
        AnimatedVisibility(
            visible = isSearchOpen,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180)),
        ) {
            SearchOverlay(
                tracks = tracks,
                onPlayTrack = { track ->
                    viewModel.playTrack(track, tracks)
                    isSearchOpen = false
                },
                onClose = { isSearchOpen = false },
            )
        }

        // Language Picker Overlay
        AnimatedVisibility(
            visible = isLanguagePickerOpen,
            enter = slideInVertically(tween(240)) { it / 4 } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(220)) { it / 4 } + fadeOut(tween(180)),
        ) {
            LanguagePickerScreen(
                selectedTag = settings.languageTag,
                onSelectLanguage = { tag ->
                    isLanguagePickerOpen = false
                    viewModel.selectLanguage(tag)
                },
                onClose = { isLanguagePickerOpen = false },
            )
        }

        // Equalizer Dashboard Overlay (does not stop playback or close Now Playing)
        AnimatedVisibility(
            visible = isEqualizerOpen,
            enter = slideInVertically(tween(260)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180)),
        ) {
            EqualizerScreen(
                state = eqState,
                customPresets = customPresets,
                onRefreshCapabilities = { viewModel.refreshEqualizerCapabilities() },
                onToggleMaster = { viewModel.setEqEnabled(it) },
                onBandChange = { idx, mb -> viewModel.setEqBand(idx, mb) },
                onApplyPreset = { viewModel.applyPreset(it) },
                onReset = { viewModel.resetEqualizer() },
                onBassBoostChange = { en, str -> viewModel.setBassBoost(en, str) },
                onVirtualizerChange = { en, str -> viewModel.setVirtualizer(en, str) },
                onReverbChange = { en, pre -> viewModel.setReverb(en, pre) },
                onBalanceChange = { viewModel.setAudioBalance(it) },
                onSaveCustomPreset = { name, overwriteId -> viewModel.saveCustomPreset(name, overwriteId) },
                onRenameCustomPreset = { id, name -> viewModel.renameCustomPreset(id, name) },
                onDeleteCustomPreset = { id -> viewModel.deleteCustomPreset(id) },
                onRestoreDefaults = { viewModel.restoreDefaultPresets() },
                onClose = { isEqualizerOpen = false },
            )
        }

        // Contextual Feature Discovery Coachmark (Phase 2 — per feature on first visit)
        FeatureDiscoveryOverlay(
            activeFeature = activeDiscoveryFeature,
            bottomNavHeightDp = bottomNavHeightDp,
            hasActiveTrack = hasActiveTrack,
            onDismissFeature = { viewModel.markFeatureDiscovered(it) },
            onSkipAllTips = { viewModel.skipAllOnboardingAndDiscovery() },
        )

        // First-Launch Onboarding Overview (Phase 1 — only shown once on first launch)
        AnimatedVisibility(
            visible = showOnboarding,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(200)),
        ) {
            OnboardingOverviewOverlay(
                onCompleteOverview = { viewModel.completeOnboarding() },
                onSkipAll = { viewModel.skipAllOnboardingAndDiscovery() },
            )
        }

        // Interface Brightness subtle non-blocking tint layer (when user lowers UI Brightness in Settings)
        val dimAlpha = ((1f - settings.uiBrightness) * 0.65f).coerceIn(0f, 0.45f)
        if (dimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomNavHeightDp + 76.dp),
        )
    }

    editingTrack?.let { target ->
        TrackEditorDialog(
            track = target,
            onSave = { title, artist, album, pickedCoverUri, resetCover ->
                viewModel.saveTrackMetadata(
                    trackId = target.id,
                    title = title,
                    artist = artist,
                    album = album,
                    pickedCoverUri = pickedCoverUri,
                    keepExistingArtworkUri = target.artworkUri,
                    resetCover = resetCover,
                )
                editingTrack = null
            },
            onResetAll = {
                viewModel.resetTrackMetadata(target.id)
                editingTrack = null
            },
            onDismiss = { editingTrack = null },
        )
    }

    if (discoveryState?.onboardingCompleted == true) {
        val cs = MaterialTheme.colorScheme
        suggestedLanguage?.let { lang ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissLanguageSuggestion(keepEnglish = false) },
                containerColor = cs.surface,
                title = { Text(stringResource(R.string.language_suggest_title), color = cs.onSurface) },
                text = {
                    Text(
                        stringResource(R.string.language_suggest_body, lang.nativeName),
                        color = cs.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.selectLanguage(lang.tag) },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                    ) {
                        Text(stringResource(R.string.language_use_suggested, lang.nativeName), color = cs.onPrimary)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissLanguageSuggestion(keepEnglish = true) }) {
                        Text(stringResource(R.string.language_keep_english), color = cs.onSurfaceVariant)
                    }
                },
            )
        }
    }

    if (BuildConfig.SELF_UPDATE_ENABLED && showUpdateDialog && !showOnboarding) {
        AppUpdateDialog(
            updateState = updateState,
            onDownloadAndInstall = { release -> viewModel.startUpdateDownload(release) },
            onInstallNow = { viewModel.installReadyUpdate() },
            onRequestUnknownSourcesPermission = {
                unknownSourcesLauncher.launch(
                    viewModel.updateManager.buildUnknownSourcesSettingsIntent()
                )
            },
            onOpenReleasesPage = { url ->
                runCatching {
                    context.startActivity(
                        viewModel.updateManager.openReleasesPageIntent(
                            url ?: AppUpdateConfig.RELEASES_PAGE_URL
                        )
                    )
                }
            },
            onSkipVersion = { tag -> viewModel.skipUpdateVersion(tag) },
            onDismiss = { viewModel.dismissUpdateDialog() },
        )
    }
}

@Composable
private fun SearchOverlay(
    tracks: List<Track>,
    onPlayTrack: (Track) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler { onClose() }
    var query by remember { mutableStateOf("") }
    val results = remember(tracks, query) {
        if (query.isBlank()) tracks
        else tracks.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
    }

    val cs = MaterialTheme.colorScheme

    Box(modifier = Modifier.fillMaxSize()) {
        com.example.ui.components.SpatialBackdrop()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("search_back_btn"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_close),
                        tint = cs.onBackground,
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = cs.onSurfaceVariant) },
                    placeholder = { Text(stringResource(R.string.search_songs_hint), color = cs.onSurfaceVariant) },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = cs.onSurface,
                        unfocusedTextColor = cs.onSurface,
                        focusedContainerColor = cs.surfaceContainerLow,
                        unfocusedContainerColor = cs.surfaceContainerLow,
                        focusedBorderColor = cs.primary,
                        unfocusedBorderColor = cs.outline.copy(alpha = 0.65f),
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("search_input_field"),
                )
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                items(results, key = { it.id }) { track ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlayTrack(track) }
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AlbumArtwork(track = track, modifier = Modifier.size(44.dp), cornerRadius = 8.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${track.artist} · ${track.album}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = formatDuration(track.durationMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        com.example.ui.components.HairlineDivider(startIndent = 62.dp)
                    }
                }
            }
        }
    }
}

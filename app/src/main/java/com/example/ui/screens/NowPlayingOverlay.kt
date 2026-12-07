package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.RepeatOption
import com.example.data.model.Track
import com.example.lyrics.ParsedLyrics
import com.example.player.PlaybackUiState
import com.example.ui.components.AlbumArtwork
import com.example.ui.components.HairlineDivider
import com.example.ui.components.NowPlayingLyricsView
import com.example.ui.components.NowPlayingVisualizer
import com.example.ui.components.PlaybackSpeedBottomSheet
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.WaveformSeekBar
import com.example.ui.components.formatDuration
import com.example.ui.components.formatSpeedLabel
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimaryWhite
import com.example.ui.theme.rememberAlbumAmbientColor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Single continuous morphing player container rendering BOTH MiniPlayer (expandProgress = 0f)
 * and Full-Screen Now Playing (expandProgress = 1f) with dynamic album ambient colors.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiniAndNowPlayingContainer(
    playbackState: PlaybackUiState,
    playbackPositionMsFlow: StateFlow<Long>,
    savedPlayerBrightness: Float,
    bottomNavHeightDp: Dp,
    expandProgress: Animatable<Float, *>,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onVolumeFractionChange: (Float) -> Unit,
    onRefreshSystemVolume: () -> Unit,
    onSavePlayerBrightness: (Float) -> Unit,
    onOpenEqualizer: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onStopPlayback: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetSleepTimer: (minutes: Int, endOfTrack: Boolean, fadeOut: Boolean) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onDismissPlaybackError: () -> Unit,
    onEditTrack: (Track) -> Unit,
    favoriteTrackIds: Set<String> = emptySet(),
    currentLyrics: ParsedLyrics? = null,
    waveformBars: FloatArray = floatArrayOf(),
    waveformSeekbarEnabled: Boolean = true,
    visualizerEnabled: Boolean = true,
    onToggleFavorite: (String) -> Unit = {},
    onPickLrcFile: (Track) -> Unit = {},
    onSaveCustomLyrics: (String, String) -> Unit = { _, _ -> },
    onClearCustomLyrics: (String) -> Unit = {},
    onSetSleepTimerTracks: (Int, Boolean) -> Unit = { _, _ -> },
    onCycleAbLoop: () -> Unit = {},
    onShareLyricsCardFailed: () -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onRemoveQueueItem: (Int) -> Unit = {},
) {
    val track = playbackState.currentTrack ?: return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = context as? Activity
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val cs = MaterialTheme.colorScheme
    val ambientColor by rememberAlbumAmbientColor(track)

    val overlaySecondaryText = Color.White.copy(alpha = 0.72f)

    val isExpanded by remember(expandProgress) {
        derivedStateOf { expandProgress.value > 0.5f }
    }

    // Window-scoped brightness management (never mutates system-wide Settings)
    var localBrightness by remember(savedPlayerBrightness) {
        mutableFloatStateOf(if (savedPlayerBrightness in 0.1f..1f) savedPlayerBrightness else 0.7f)
    }
    val maxSystemVol = playbackState.maxSystemVolume.coerceAtLeast(1)
    var isAdjustingVolume by remember { mutableStateOf(false) }
    var localVolume by remember {
        mutableFloatStateOf((playbackState.systemVolume.toFloat() / maxSystemVol).coerceIn(0f, 1f))
    }
    var showBrightnessHud by remember { mutableStateOf(false) }
    var showVolumeHud by remember { mutableStateOf(false) }
    var hudHideJob by remember { mutableStateOf<Job?>(null) }

    var activeSeekDirection by remember { mutableStateOf<Int?>(null) } // -1 rewind 2x, +1 forward 2x
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var isDraggingSeekbar by remember { mutableStateOf(false) }
    var seekbarDraftMs by remember { mutableLongStateOf(0L) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var isDraggingFromMini by remember { mutableStateOf(false) }
    var isDraggingFromFull by remember { mutableStateOf(false) }

    if (isExpanded && !isDraggingFromFull) {
        BackHandler {
            scope.launch { expandProgress.animateTo(0f, tween(250)) }
        }
    }

    val latestPlaybackState by rememberUpdatedState(playbackState)
    val latestIsDraggingSeekbar by rememberUpdatedState(isDraggingSeekbar)
    val latestIsAdjustingVolume by rememberUpdatedState(isAdjustingVolume)
    val latestShowVolumeHud by rememberUpdatedState(showVolumeHud)

    LaunchedEffect(playbackState.systemVolume, maxSystemVol, isAdjustingVolume, showVolumeHud) {
        if (!isAdjustingVolume) {
            val sysFrac = (playbackState.systemVolume.toFloat() / maxSystemVol).coerceIn(0f, 1f)
            val roundedLocalStep = (localVolume * maxSystemVol).roundToInt().coerceIn(0, maxSystemVol)
            if (roundedLocalStep != playbackState.systemVolume || !showVolumeHud) {
                localVolume = sysFrac
            }
        }
    }

    val isPastBrightnessThreshold by remember(expandProgress) {
        derivedStateOf { expandProgress.value > 0.08f }
    }
    val playerBrightnessActive = isPastBrightnessThreshold || isDraggingFromFull || isDraggingFromMini
    DisposableEffect(playerBrightnessActive, localBrightness, savedPlayerBrightness) {
        if (playerBrightnessActive && activity != null && savedPlayerBrightness > 0f) {
            val lp = activity.window.attributes
            lp.screenBrightness = localBrightness.coerceIn(0.08f, 1f)
            activity.window.attributes = lp
        } else if (!playerBrightnessActive && activity != null) {
            val lp = activity.window.attributes
            lp.screenBrightness = -1f
            activity.window.attributes = lp
        }
        onDispose { }
    }

    LaunchedEffect(isExpanded) {
        if (isExpanded) onRefreshSystemVolume()
    }

    fun scheduleHudDismiss() {
        hudHideJob?.cancel()
        hudHideJob = scope.launch {
            delay(1200L)
            showBrightnessHud = false
            showVolumeHud = false
        }
    }

    val durationMs = playbackState.durationMs.coerceAtLeast(1L)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val totalHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val miniHeight = 60.dp
        val miniBottomOffset = bottomNavHeightDp + 8.dp
        val dismissDistancePx = (totalHeightPx - with(density) { (miniHeight + miniBottomOffset).toPx() })
            .coerceAtLeast(totalHeightPx * 0.72f)

        val miniSurfaceColor = remember(ambientColor, cs.surfaceContainer) {
            ambientColor.copy(alpha = 0.16f).compositeOver(cs.surfaceContainer)
        }

        // 1. MINIPLAYER BAR (Dynamic Album Tint + Bottom 2dp Progress Line)
        val showMiniLayer by remember(expandProgress) {
            derivedStateOf { expandProgress.value < 0.65f }
        }
        if (showMiniLayer || isDraggingFromMini) {
            val miniShape = RoundedCornerShape(16.dp)
            var miniSwipeOffset by remember(track.id) { mutableFloatStateOf(0f) }
            val swipeThresholdPx = with(density) { 64.dp.toPx() }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = miniBottomOffset)
                    .fillMaxWidth()
                    .height(miniHeight)
                    .graphicsLayer {
                        val p = expandProgress.value.coerceIn(0f, 1f)
                        alpha = (1f - p * 2.4f).coerceIn(0f, 1f)
                        translationX = miniSwipeOffset * 0.35f
                    }
                    .pointerInput(track.id) {
                        val touchSlop = viewConfig.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startPos = down.position
                            var draggingUp = false
                            var draggingHorizontal = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val dx = change.position.x - startPos.x
                                    val dy = change.position.y - startPos.y
                                    if (!draggingUp && !draggingHorizontal) {
                                        if (dy < -touchSlop && abs(dy) > abs(dx)) {
                                            draggingUp = true
                                            isDraggingFromMini = true
                                        } else if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                                            draggingHorizontal = true
                                        }
                                    }
                                    if (draggingUp) {
                                        val upwardDist = (-dy - touchSlop).coerceAtLeast(0f)
                                        val frac = (upwardDist / (totalHeightPx * 0.45f)).coerceIn(0f, 1f)
                                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                            expandProgress.snapTo(frac)
                                        }
                                        change.consume()
                                    } else if (draggingHorizontal) {
                                        miniSwipeOffset = dx
                                        change.consume()
                                    }
                                }
                            } finally {
                                if (draggingUp) {
                                    isDraggingFromMini = false
                                    scope.launch {
                                        if (expandProgress.value > 0.18f) {
                                            expandProgress.animateTo(1f, tween(240))
                                        } else {
                                            expandProgress.animateTo(0f, tween(200))
                                        }
                                    }
                                }
                                if (draggingHorizontal) {
                                    if (miniSwipeOffset < -swipeThresholdPx) {
                                        onNext()
                                    } else if (miniSwipeOffset > swipeThresholdPx) {
                                        onPrevious()
                                    }
                                    miniSwipeOffset = 0f
                                }
                            }
                        }
                    }
                    .testTag("mini_player"),
                shape = miniShape,
                color = miniSurfaceColor,
                border = BorderStroke(0.5.dp, ambientColor.copy(alpha = 0.35f)),
                shadowElevation = 6.dp,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable {
                                    scope.launch { expandProgress.animateTo(1f, tween(260)) }
                                }
                                .testTag("mini_player_expand_area"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AlbumArtwork(
                                track = track,
                                modifier = Modifier.size(42.dp),
                                cornerRadius = 8.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        IconButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mini_player_play_pause"),
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (playbackState.isPlaying) R.string.action_pause else R.string.action_play
                                ),
                                tint = cs.onSurface,
                                modifier = Modifier.size(25.dp),
                            )
                        }
                        IconButton(
                            onClick = onNext,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mini_player_next"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.action_next),
                                tint = cs.onSurface,
                                modifier = Modifier.size(25.dp),
                            )
                        }
                    }

                    Box(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        MiniPlayerProgressBar(
                            playbackPositionMsFlow = playbackPositionMsFlow,
                            durationMs = durationMs,
                            color = ambientColor,
                        )
                    }
                }
            }
        }

        // 2. FULL NOW PLAYING LAYER (Dynamic Ambient Canvas + Hero Artwork + Left-Aligned Info)
        val showFullLayer by remember(expandProgress) {
            derivedStateOf { expandProgress.value > 0.001f }
        }
        if (showFullLayer || isDraggingFromFull) {
            val sheetRoundedShape = remember {
                RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            }
            val artworkSize = min(maxWidth * 0.78f, maxHeight * 0.38f).coerceIn(220.dp, 316.dp)
            val artworkCorner = 14.dp

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(track.id) {
                        val touchSlop = viewConfig.touchSlop
                        val longPressMs = viewConfig.longPressTimeoutMillis

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (latestIsDraggingSeekbar || latestIsAdjustingVolume || down.isConsumed) {
                                return@awaitEachGesture
                            }
                            val startPos = down.position
                            val zoneFraction = (startPos.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val isLeftZone = zoneFraction < 0.30f
                            val isRightZone = zoneFraction > 0.70f

                            var mode = 0
                            var dragStartY = startPos.y
                            var startProgress = expandProgress.value.coerceIn(0f, 1f)
                            var lastAppliedWindowBrightness = localBrightness

                            val longPressJob = if (isLeftZone || isRightZone) {
                                scope.launch {
                                    delay(longPressMs)
                                    if (mode == 0 && !latestIsDraggingSeekbar && !latestIsAdjustingVolume) {
                                        mode = 4
                                        val dir = if (isLeftZone) -1 else 1
                                        activeSeekDirection = dir
                                        seekPreviewMs = playbackPositionMsFlow.value
                                        while (activeSeekDirection == dir) {
                                            val nextMs = (seekPreviewMs + dir * 1000L).coerceIn(0L, durationMs)
                                            seekPreviewMs = nextMs
                                            onSeekTo(nextMs)
                                            delay(500L)
                                        }
                                    }
                                }
                            } else null

                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    if (mode == 0 && (change.isConsumed || latestIsDraggingSeekbar || latestIsAdjustingVolume)) {
                                        longPressJob?.cancel()
                                        break
                                    }

                                    val delta = change.positionChange()
                                    val totalDx = change.position.x - startPos.x
                                    val totalDy = change.position.y - startPos.y

                                    if (mode == 0) {
                                        if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx)) {
                                            longPressJob?.cancel()
                                            mode = when {
                                                isLeftZone -> 2
                                                isRightZone -> {
                                                    isAdjustingVolume = true
                                                    if (!latestShowVolumeHud) {
                                                        val curState = latestPlaybackState
                                                        localVolume = (curState.systemVolume.toFloat() / curState.maxSystemVolume.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                    }
                                                    3
                                                }
                                                totalDy > 0f || expandProgress.value < 0.98f -> {
                                                    isDraggingFromFull = true
                                                    dragStartY = change.position.y
                                                    startProgress = expandProgress.value.coerceIn(0f, 1f)
                                                    1
                                                }
                                                else -> -1
                                            }
                                        } else if (abs(totalDx) > touchSlop) {
                                            longPressJob?.cancel()
                                            mode = -1
                                        }
                                    }

                                    when (mode) {
                                        1 -> {
                                            val dragDeltaY = change.position.y - dragStartY
                                            val nextFrac = (startProgress - dragDeltaY / (totalHeightPx * 0.55f)).coerceIn(0f, 1f)
                                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                                expandProgress.snapTo(nextFrac)
                                            }
                                            change.consume()
                                        }
                                        2 -> {
                                            val step = -delta.y / (totalHeightPx * 0.5f)
                                            localBrightness = (localBrightness + step).coerceIn(0.08f, 1f)
                                            if (abs(localBrightness - lastAppliedWindowBrightness) >= 0.015f) {
                                                lastAppliedWindowBrightness = localBrightness
                                                activity?.window?.let { win ->
                                                    val lp = win.attributes
                                                    lp.screenBrightness = localBrightness
                                                    win.attributes = lp
                                                }
                                            }
                                            showBrightnessHud = true
                                            scheduleHudDismiss()
                                            change.consume()
                                        }
                                        3 -> {
                                            val step = -delta.y / (totalHeightPx * 0.5f)
                                            localVolume = (localVolume + step).coerceIn(0f, 1f)
                                            onVolumeFractionChange(localVolume)
                                            showVolumeHud = true
                                            scheduleHudDismiss()
                                            change.consume()
                                        }
                                        4 -> {
                                            change.consume()
                                        }
                                    }
                                }
                            } finally {
                                longPressJob?.cancel()
                                if (mode == 2) {
                                    activity?.window?.let { win ->
                                        val lp = win.attributes
                                        lp.screenBrightness = localBrightness
                                        win.attributes = lp
                                    }
                                    onSavePlayerBrightness(localBrightness)
                                }
                                if (mode == 3) {
                                    isAdjustingVolume = false
                                }
                                if (activeSeekDirection != null) {
                                    activeSeekDirection = null
                                }
                                if (mode == 1) {
                                    isDraggingFromFull = false
                                    scope.launch {
                                        if (expandProgress.value < 0.78f) {
                                            expandProgress.animateTo(0f, tween(240))
                                        } else {
                                            expandProgress.animateTo(1f, tween(200))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .testTag("now_playing_screen"),
            ) {
                // Dim scrim behind sliding sheet
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = expandProgress.value.coerceIn(0f, 1f)
                            alpha = (p * 0.78f).coerceIn(0f, 1f)
                        }
                        .background(ObsidianBg),
                )

                // Translating full-screen Now Playing sheet
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = expandProgress.value.coerceIn(0f, 1f)
                            translationY = (1f - p) * dismissDistancePx
                            alpha = ((p - 0.02f) / 0.25f).coerceIn(0f, 1f)
                            val scale = 0.95f + 0.05f * p
                            scaleX = scale
                            scaleY = scale
                            shape = if (p >= 0.99f) RectangleShape else sheetRoundedShape
                            clip = true
                        }
                        .background(ObsidianBg),
                ) {
                    // Dynamic Album Ambient Gradient Glow
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        ambientColor.copy(alpha = 0.42f),
                                        ambientColor.copy(alpha = 0.20f),
                                        ObsidianBg,
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Top Bar
                        val remainingTracks = playbackState.sleepTimerRemainingTracks
                        val sleepActive = playbackState.sleepTimerRemainingMs != null ||
                            playbackState.sleepTimerEndOfTrack ||
                            (remainingTracks != null && remainingTracks > 0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { scope.launch { expandProgress.animateTo(0f, tween(250)) } },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("now_playing_collapse_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.action_collapse),
                                    tint = TextPrimaryWhite,
                                    modifier = Modifier.size(30.dp),
                                )
                            }

                            if (sleepActive) {
                                val badgeLabel = when {
                                    playbackState.sleepTimerEndOfTrack -> stringResource(R.string.sleep_timer_end_of_track)
                                    remainingTracks != null && remainingTracks > 0 ->
                                        stringResource(R.string.sleep_timer_tracks_remaining_fmt, remainingTracks)
                                    else -> formatDuration(playbackState.sleepTimerRemainingMs ?: 0L)
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.14f),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.24f)),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { showSleepTimerSheet = true }
                                        .testTag("now_playing_sleep_badge"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bedtime,
                                            contentDescription = null,
                                            tint = TextPrimaryWhite,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = badgeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextPrimaryWhite,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.28f))
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { showMoreMenu = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("now_playing_more_btn"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = stringResource(R.string.action_more_options),
                                        tint = TextPrimaryWhite,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false },
                                    containerColor = cs.surface,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_edit_track), color = cs.onSurface) },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = cs.primary) },
                                        onClick = {
                                            showMoreMenu = false
                                            onEditTrack(track)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.now_playing_speed), color = cs.onSurface) },
                                        leadingIcon = { Icon(Icons.Rounded.Speed, null, tint = cs.primary) },
                                        onClick = {
                                            showMoreMenu = false
                                            showSpeedSheet = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.now_playing_sleep_timer), color = cs.onSurface) },
                                        leadingIcon = { Icon(Icons.Rounded.Bedtime, null, tint = cs.primary) },
                                        onClick = {
                                            showMoreMenu = false
                                            showSleepTimerSheet = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.now_playing_equalizer), color = cs.onSurface) },
                                        leadingIcon = { Icon(Icons.Rounded.Equalizer, null, tint = cs.primary) },
                                        onClick = {
                                            showMoreMenu = false
                                            onOpenEqualizer()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_stop_playback), color = cs.tertiary) },
                                        leadingIcon = { Icon(Icons.Rounded.Stop, null, tint = cs.tertiary) },
                                        onClick = {
                                            showMoreMenu = false
                                            onStopPlayback()
                                            scope.launch { expandProgress.animateTo(0f, tween(220)) }
                                        },
                                    )
                                }
                            }
                        }

                        // Playback Error Banner
                        val errorText = playbackState.lastPlaybackError
                        if (!errorText.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.errorContainer.copy(alpha = 0.92f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = cs.onErrorContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = errorText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onErrorContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = onDismissPlaybackError,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.action_close),
                                            tint = cs.onErrorContainer,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Hero Album Artwork OR Synced Lyrics Card
                        if (showLyrics) {
                            NowPlayingLyricsView(
                                track = track,
                                lyrics = currentLyrics,
                                positionMsFlow = playbackPositionMsFlow,
                                accentColor = ambientColor,
                                onSeekTo = onSeekTo,
                                onPickLrcFile = { onPickLrcFile(track) },
                                onSaveCustomLyrics = { raw -> onSaveCustomLyrics(track.id, raw) },
                                onClearCustomLyrics = { onClearCustomLyrics(track.id) },
                                onCloseLyrics = { showLyrics = false },
                                onShareCardFailed = onShareLyricsCardFailed,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(artworkSize),
                            )
                        } else {
                            var coverSwipeOffset by remember(track.id) { mutableFloatStateOf(0f) }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset((coverSwipeOffset * 0.35f).roundToInt(), 0) }
                                        .size(artworkSize)
                                        .shadow(
                                            elevation = 24.dp,
                                            shape = RoundedCornerShape(artworkCorner),
                                            ambientColor = ambientColor,
                                            spotColor = ambientColor,
                                        )
                                        .pointerInput(track.id, isDraggingSeekbar) {
                                            if (isDraggingSeekbar) return@pointerInput
                                            detectHorizontalDragGestures(
                                                onDragStart = { coverSwipeOffset = 0f },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    coverSwipeOffset += dragAmount
                                                    change.consume()
                                                },
                                                onDragEnd = {
                                                    val threshold = totalWidthPx * 0.16f
                                                    if (coverSwipeOffset < -threshold) {
                                                        onNext()
                                                    } else if (coverSwipeOffset > threshold) {
                                                        onPrevious()
                                                    }
                                                    coverSwipeOffset = 0f
                                                },
                                                onDragCancel = { coverSwipeOffset = 0f },
                                            )
                                        }
                                        .testTag("now_playing_artwork"),
                                ) {
                                    AlbumArtwork(
                                        track = track,
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = artworkCorner,
                                        decodeSizePx = 512,
                                    )
                                }
                                if (visualizerEnabled) {
                                    NowPlayingVisualizer(
                                        waveformBars = waveformBars,
                                        playbackPositionMsFlow = playbackPositionMsFlow,
                                        durationMs = durationMs,
                                        isPlaying = playbackState.isPlaying,
                                        accentColor = ambientColor,
                                        modifier = Modifier
                                            .width(artworkSize)
                                            .testTag("now_playing_visualizer"),
                                    )
                                }
                            }
                        }

                        // Left-Aligned Editorial Track Info + Favorite Heart + Lyrics Toggle
                        val isFavorite = track.id in favoriteTrackIds
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimaryWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Normal,
                                    color = overlaySecondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { onToggleFavorite(track.id) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("now_playing_favorite_btn"),
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = stringResource(R.string.action_toggle_favorite),
                                    tint = if (isFavorite) ambientColor else overlaySecondaryText,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(
                                onClick = { showLyrics = !showLyrics },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("now_playing_lyrics_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lyrics,
                                    contentDescription = stringResource(R.string.lyrics_title),
                                    tint = if (showLyrics) TextPrimaryWhite else overlaySecondaryText,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        // Waveform / Classic SeekBar + Centered Format Badge between timestamps
                        NowPlayingSeekBarSection(
                            playbackPositionMsFlow = playbackPositionMsFlow,
                            durationMs = durationMs,
                            formatLabel = track.formatLabel,
                            waveformBars = waveformBars,
                            waveformSeekbarEnabled = waveformSeekbarEnabled,
                            accentColor = ambientColor,
                            isDraggingSeekbar = isDraggingSeekbar,
                            seekbarDraftMs = seekbarDraftMs,
                            activeSeekDirection = activeSeekDirection,
                            seekPreviewMs = seekPreviewMs,
                            secondaryTextColor = overlaySecondaryText,
                            onDragChange = { draftMs ->
                                isDraggingSeekbar = true
                                seekbarDraftMs = draftMs
                            },
                            onDragFinish = {
                                onSeekTo(seekbarDraftMs)
                                isDraggingSeekbar = false
                            },
                        )

                        // 5 Main Playback Controls with High-Contrast Circular Play Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = onToggleShuffle,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("now_playing_shuffle"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = stringResource(R.string.settings_shuffle_title),
                                    tint = if (playbackState.shuffleEnabled) TextPrimaryWhite else overlaySecondaryText.copy(alpha = 0.55f),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            IconButton(
                                onClick = onPrevious,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("now_playing_prev"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.action_previous),
                                    tint = TextPrimaryWhite,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onTogglePlayPause)
                                    .testTag("now_playing_play_pause"),
                                shape = CircleShape,
                                color = TextPrimaryWhite,
                                shadowElevation = 10.dp,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(
                                            if (playbackState.isPlaying) R.string.action_pause else R.string.action_play
                                        ),
                                        tint = ObsidianBg,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = onNext,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("now_playing_next"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.action_next),
                                    tint = TextPrimaryWhite,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                            IconButton(
                                onClick = onCycleRepeat,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("now_playing_repeat"),
                            ) {
                                val repeatIcon = if (playbackState.repeatOption == RepeatOption.ONE) {
                                    Icons.Rounded.RepeatOne
                                } else {
                                    Icons.Rounded.Repeat
                                }
                                Icon(
                                    imageVector = repeatIcon,
                                    contentDescription = stringResource(R.string.settings_repeat_title),
                                    tint = if (playbackState.repeatOption != RepeatOption.NONE) TextPrimaryWhite else overlaySecondaryText.copy(alpha = 0.55f),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        // Compact Bottom Utility Dock: Volume + Speed + Sleep + Equalizer + Queue
                        val speedActive = abs(playbackState.playbackSpeed - 1.0f) > 0.03f
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.now_playing_volume),
                                    tint = overlaySecondaryText,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Slider(
                                    value = localVolume,
                                    onValueChange = { newFrac ->
                                        isAdjustingVolume = true
                                        localVolume = newFrac.coerceIn(0f, 1f)
                                        onVolumeFractionChange(localVolume)
                                        showVolumeHud = true
                                        scheduleHudDismiss()
                                    },
                                    onValueChangeFinished = {
                                        isAdjustingVolume = false
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = TextPrimaryWhite,
                                        activeTrackColor = TextPrimaryWhite.copy(alpha = 0.90f),
                                        inactiveTrackColor = Color.White.copy(alpha = 0.20f),
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("now_playing_volume_slider"),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { showQueueSheet = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("now_playing_queue_btn"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                        contentDescription = stringResource(R.string.now_playing_queue),
                                        tint = overlaySecondaryText,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (speedActive) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .minimumInteractiveComponentSize()
                                        .clickable { showSpeedSheet = true }
                                        .testTag("now_playing_speed_btn"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Speed,
                                            contentDescription = stringResource(R.string.now_playing_speed),
                                            tint = if (speedActive) TextPrimaryWhite else overlaySecondaryText,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = formatSpeedLabel(playbackState.playbackSpeed),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (speedActive) TextPrimaryWhite else overlaySecondaryText,
                                        )
                                    }
                                }
                                val abStart = playbackState.abLoopStartMs
                                val abEnd = playbackState.abLoopEndMs
                                val abActive = abStart != null
                                val abChipLabel = when {
                                    abStart == null -> "A–B"
                                    abEnd == null -> "A ${formatDuration(abStart)}"
                                    else -> "${formatDuration(abStart)}–${formatDuration(abEnd)}"
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (abActive) ambientColor.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.08f),
                                    border = if (abActive) BorderStroke(0.75.dp, TextPrimaryWhite.copy(alpha = 0.45f)) else null,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .minimumInteractiveComponentSize()
                                        .clickable(onClick = onCycleAbLoop)
                                        .testTag("now_playing_ab_loop_btn"),
                                ) {
                                    Text(
                                        text = abChipLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (abActive) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (abActive) TextPrimaryWhite else overlaySecondaryText,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { showSleepTimerSheet = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("now_playing_sleep_btn"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bedtime,
                                        contentDescription = stringResource(R.string.now_playing_sleep_timer),
                                        tint = if (sleepActive) TextPrimaryWhite else overlaySecondaryText,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                                IconButton(
                                    onClick = onOpenEqualizer,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("now_playing_eq_btn"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Equalizer,
                                        contentDescription = stringResource(R.string.now_playing_equalizer),
                                        tint = overlaySecondaryText,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Brightness vertical HUD (Left edge)
                    AnimatedVisibility(
                        visible = showBrightnessHud,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(180)),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 18.dp),
                    ) {
                        VerticalControlHud(
                            icon = Icons.Rounded.BrightnessHigh,
                            fraction = localBrightness,
                            percentLabel = "${(localBrightness * 100).roundToInt()}%",
                            accentColor = ambientColor,
                        )
                    }

                    // Volume vertical HUD (Right edge)
                    AnimatedVisibility(
                        visible = showVolumeHud,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(180)),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 18.dp),
                    ) {
                        VerticalControlHud(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            fraction = localVolume,
                            percentLabel = "${(localVolume * 100).roundToInt()}%",
                            accentColor = ambientColor,
                        )
                    }

                    // 2x Long-press Seek HUD Overlay
                    AnimatedVisibility(
                        visible = activeSeekDirection != null,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(150)),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 96.dp),
                    ) {
                        val isForward = activeSeekDirection == 1
                        Surface(
                            shape = CircleShape,
                            color = ObsidianSurface.copy(alpha = 0.94f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.25f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                                    contentDescription = null,
                                    tint = TextPrimaryWhite,
                                )
                                Text(
                                    text = if (isForward) {
                                        "${stringResource(R.string.now_playing_seek_2x_forward)} • ${formatDuration(seekPreviewMs)}"
                                    } else {
                                        "${stringResource(R.string.now_playing_seek_2x_backward)} • ${formatDuration(seekPreviewMs)}"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimaryWhite,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = cs.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.now_playing_queue),
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                if (playbackState.queue.isEmpty()) {
                    Text(
                        text = stringResource(R.string.queue_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        itemsIndexed(
                            items = playbackState.queue,
                            key = { idx, qTrack -> "${idx}_${qTrack.id}" },
                        ) { idx, qTrack ->
                            val active = idx == playbackState.currentIndex
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) cs.primary.copy(alpha = 0.12f) else Color.Transparent)
                                        .clickable {
                                            onSelectQueueIndex(idx)
                                            showQueueSheet = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AlbumArtwork(track = qTrack, modifier = Modifier.size(40.dp), cornerRadius = 8.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = qTrack.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (active) cs.primary else cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${qTrack.artist} · ${formatDuration(qTrack.durationMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (idx > 0) {
                                        IconButton(
                                            onClick = { onMoveQueueItem(idx, idx - 1) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("queue_move_up_$idx"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                                contentDescription = stringResource(R.string.queue_move_up),
                                                tint = cs.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    if (idx < playbackState.queue.lastIndex) {
                                        IconButton(
                                            onClick = { onMoveQueueItem(idx, idx + 1) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("queue_move_down_$idx"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = stringResource(R.string.queue_move_down),
                                                tint = cs.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onRemoveQueueItem(idx) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("queue_remove_$idx"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                                if (idx < playbackState.queue.lastIndex) {
                                    HairlineDivider(startIndent = 60.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            remainingMs = playbackState.sleepTimerRemainingMs,
            endOfTrackActive = playbackState.sleepTimerEndOfTrack,
            remainingTracks = playbackState.sleepTimerRemainingTracks,
            fadeOutEnabled = playbackState.sleepTimerFadeOut,
            onSelectMinutes = { min, fade -> onSetSleepTimer(min, false, fade) },
            onSelectEndOfTrack = { fade -> onSetSleepTimer(0, true, fade) },
            onSelectTracks = { count, fade -> onSetSleepTimerTracks(count, fade) },
            onCancelTimer = onCancelSleepTimer,
            onDismiss = { showSleepTimerSheet = false },
        )
    }

    if (showSpeedSheet) {
        PlaybackSpeedBottomSheet(
            currentSpeed = playbackState.playbackSpeed,
            onSelectSpeed = onSetPlaybackSpeed,
            onDismiss = { showSpeedSheet = false },
        )
    }
}

@Composable
private fun VerticalControlHud(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    fraction: Float,
    percentLabel: String,
    accentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface.copy(alpha = 0.92f),
        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.22f)),
    ) {
        Column(
            modifier = Modifier
                .width(50.dp)
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, null, tint = TextPrimaryWhite, modifier = Modifier.size(18.dp))
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(116.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val barFrac = if (fraction <= 0f) 0f else fraction.coerceIn(0.04f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(barFrac)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Text(
                text = percentLabel,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimaryWhite,
                fontSize = 10.sp,
            )
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    playbackPositionMsFlow: StateFlow<Long>,
    durationMs: Long,
    color: Color,
) {
    val positionMs by playbackPositionMsFlow.collectAsStateWithLifecycle()
    LinearProgressIndicator(
        progress = { (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) },
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp),
        color = color,
        trackColor = Color.White.copy(alpha = 0.08f),
    )
}

@Composable
private fun NowPlayingSeekBarSection(
    playbackPositionMsFlow: StateFlow<Long>,
    durationMs: Long,
    formatLabel: String,
    waveformBars: FloatArray,
    waveformSeekbarEnabled: Boolean,
    accentColor: Color,
    isDraggingSeekbar: Boolean,
    seekbarDraftMs: Long,
    activeSeekDirection: Int?,
    seekPreviewMs: Long,
    secondaryTextColor: Color,
    onDragChange: (Long) -> Unit,
    onDragFinish: () -> Unit,
) {
    val positionMs by playbackPositionMsFlow.collectAsStateWithLifecycle()
    val displayPosMs = when {
        isDraggingSeekbar -> seekbarDraftMs
        activeSeekDirection != null -> seekPreviewMs
        else -> positionMs.coerceIn(0L, durationMs)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (waveformSeekbarEnabled && waveformBars.isNotEmpty()) {
            WaveformSeekBar(
                bars = waveformBars,
                progressFraction = (displayPosMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f),
                durationMs = durationMs,
                activeColor = TextPrimaryWhite,
                inactiveColor = accentColor.copy(alpha = 0.28f),
                contentDescriptionText = formatDuration(displayPosMs),
                onSeekChange = onDragChange,
                onSeekFinish = onDragFinish,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
        } else {
            Slider(
                value = displayPosMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { onDragChange(it.toLong()) },
                onValueChangeFinished = onDragFinish,
                valueRange = 0f..durationMs.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = TextPrimaryWhite,
                    activeTrackColor = TextPrimaryWhite,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("now_playing_seekbar"),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatDuration(displayPosMs),
                style = MaterialTheme.typography.bodySmall,
                color = secondaryTextColor,
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.White.copy(alpha = 0.12f),
            ) {
                Text(
                    text = formatLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryTextColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = secondaryTextColor,
            )
        }
    }
}

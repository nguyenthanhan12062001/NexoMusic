package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ListeningSummaryRow
import com.example.data.model.LibrarySortOption
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.ui.components.AlbumArtwork
import com.example.ui.components.GlassCard
import com.example.ui.components.HairlineDivider
import com.example.ui.components.MoreActionButton
import com.example.ui.components.SearchActionButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpatialBackdrop
import com.example.ui.components.formatDuration
import com.example.ui.theme.LocalNexoIsDarkTheme
import com.example.ui.theme.TextPrimaryWhite
import com.example.ui.viewmodel.LibraryCategoryFilter

internal data class LibraryCounts(
    val artistCount: Int,
    val albumCount: Int,
    val genreCount: Int,
    val folderCount: Int,
    val recordingCount: Int,
)

internal fun computeLibraryCounts(tracks: List<Track>): LibraryCounts {
    if (tracks.isEmpty()) return LibraryCounts(0, 0, 0, 0, 0)
    val artists = HashSet<String>(tracks.size)
    val albums = HashSet<String>(tracks.size)
    val genres = HashSet<String>(tracks.size)
    val folders = HashSet<String>()
    var recordings = 0
    for (i in tracks.indices) {
        val t = tracks[i]
        artists.add(t.artist)
        albums.add(t.album)
        genres.add(t.genre)
        folders.add(t.folderName.ifBlank { "Music" })
        if (t.isRecording) recordings++
    }
    return LibraryCounts(
        artistCount = artists.size,
        albumCount = albums.size,
        genreCount = genres.size,
        folderCount = folders.size,
        recordingCount = recordings,
    )
}

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    recentTracks: List<Track>,
    playlists: List<Playlist>,
    favoriteTrackIds: Set<String> = emptySet(),
    favoriteTracks: List<Track> = emptyList(),
    mostPlayedTracks: List<Track> = emptyList(),
    trackPlayCounts: Map<String, Int> = emptyMap(),
    listeningSummary: ListeningSummaryRow = ListeningSummaryRow(),
    currentTrackId: String?,
    isPlaying: Boolean,
    isScanning: Boolean,
    hasAudioPermission: Boolean,
    selectedCategory: LibraryCategoryFilter?,
    sortOption: LibrarySortOption = LibrarySortOption.RECENTLY_ADDED,
    listState: LazyListState,
    bottomContentPadding: Dp,
    onRequestAudioPermission: () -> Unit,
    onImportAudio: () -> Unit,
    onScanDevice: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCategory: (LibraryCategoryFilter?) -> Unit,
    onSelectSortOption: (LibrarySortOption) -> Unit = {},
    onHideFolder: (String) -> Unit = {},
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddTrackToPlaylist: (Playlist, Track) -> Unit,
    onEditTrack: (Track) -> Unit,
    onToggleFavorite: (String) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onBatchAddToPlaylist: (Playlist, List<Track>) -> Unit = { _, _ -> },
    onBatchAddToQueue: (List<Track>) -> Unit = {},
    onBatchFavorite: (List<Track>) -> Unit = {},
    onStopPlayback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selectedCategory != null) {
        BackHandler { onOpenCategory(null) }
    }

    val cs = MaterialTheme.colorScheme
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchPlaylistPicker by remember { mutableStateOf(false) }
    var selectedFolder by remember(selectedCategory) { mutableStateOf<String?>(null) }
    var allSongsFilter by remember(selectedCategory) { mutableStateOf(AllSongsTypeFilter.ALL) }

    val isSelectionMode = selectedTrackIds.isNotEmpty()
    val toggleSelection: (String) -> Unit = { trackId ->
        selectedTrackIds = if (trackId in selectedTrackIds) {
            selectedTrackIds - trackId
        } else {
            selectedTrackIds + trackId
        }
    }

    LaunchedEffect(tracks) {
        if (selectedTrackIds.isNotEmpty()) {
            val validIds = tracks.map { it.id }.toSet()
            val pruned = selectedTrackIds.intersect(validIds)
            if (pruned.size != selectedTrackIds.size) {
                selectedTrackIds = pruned
            }
        }
    }

    val categoryDisplayTracks = remember(
        selectedCategory,
        tracks,
        recentTracks,
        favoriteTracks,
        mostPlayedTracks,
        selectedFolder,
        allSongsFilter,
    ) {
        when (selectedCategory) {
            null -> tracks
            LibraryCategoryFilter.RECENTLY_PLAYED -> recentTracks
            LibraryCategoryFilter.FAVORITES -> favoriteTracks
            LibraryCategoryFilter.MOST_PLAYED -> mostPlayedTracks
            LibraryCategoryFilter.ARTISTS -> tracks.sortedBy { it.artist }
            LibraryCategoryFilter.ALBUMS -> tracks.sortedBy { it.album }
            LibraryCategoryFilter.GENRES -> tracks.sortedBy { it.genre }
            LibraryCategoryFilter.RECORDINGS -> tracks.filter { it.isRecording }
            LibraryCategoryFilter.FOLDERS -> {
                val folder = selectedFolder
                if (folder != null) {
                    tracks.filter { it.folderName.ifBlank { "Music" } == folder }
                } else {
                    emptyList()
                }
            }
            LibraryCategoryFilter.ALL_SONGS -> when (allSongsFilter) {
                AllSongsTypeFilter.ALL -> tracks
                AllSongsTypeFilter.MUSIC_ONLY -> tracks.filter { !it.isRecording }
                AllSongsTypeFilter.RECORDINGS_ONLY -> tracks.filter { it.isRecording }
            }
        }
    }
    val effectiveBottomPadding = bottomContentPadding + if (isSelectionMode) 96.dp else 0.dp

    Box(modifier = modifier.fillMaxSize()) {
        SpatialBackdrop()

        if (selectedCategory != null) {
            CategoryDetailView(
                category = selectedCategory,
                tracks = tracks,
                displayTracks = categoryDisplayTracks,
                selectedFolder = selectedFolder,
                onSelectFolder = { selectedFolder = it },
                allSongsFilter = allSongsFilter,
                onSelectAllSongsFilter = { allSongsFilter = it },
                sortOption = sortOption,
                onSelectSortOption = onSelectSortOption,
                onHideFolder = onHideFolder,
                favoriteTracks = favoriteTracks,
                favoriteTrackIds = favoriteTrackIds,
                trackPlayCounts = trackPlayCounts,
                listeningSummary = listeningSummary,
                playlists = playlists,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                selectedTrackIds = selectedTrackIds,
                selectionMode = isSelectionMode,
                onToggleSelection = toggleSelection,
                bottomContentPadding = effectiveBottomPadding,
                onBack = { onOpenCategory(null) },
                onPlayTrack = onPlayTrack,
                onAddTrackToPlaylist = onAddTrackToPlaylist,
                onEditTrack = onEditTrack,
                onToggleFavorite = onToggleFavorite,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
            )
        } else {
            val counts = remember(tracks) { computeLibraryCounts(tracks) }
            val previewTracks = remember(tracks) { tracks.take(15) }
            val resumeTrack = remember(recentTracks, tracks) {
                recentTracks.firstOrNull() ?: tracks.firstOrNull()
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = effectiveBottomPadding,
                ),
            ) {
                item {
                    LibraryHeader(
                        trackCount = tracks.size,
                        sortOption = sortOption,
                        onSelectSortOption = onSelectSortOption,
                        onSearchClick = onOpenSearch,
                        onScanDevice = onScanDevice,
                        onImportAudio = onImportAudio,
                        onStopPlayback = onStopPlayback,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                if (isScanning) {
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.scanning_music),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.primary,
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(CircleShape),
                                color = cs.primary,
                                trackColor = cs.surfaceContainerHigh,
                            )
                        }
                    }
                }

                if (!hasAudioPermission) {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = stringResource(R.string.permission_audio_prompt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = onRequestAudioPermission,
                                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("grant_audio_permission_btn"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.permission_grant),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = cs.onPrimary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Compact Quick Play / Shuffle Action Strip (replaces heavy vinyl banner)
                item {
                    QuickPlayStrip(
                        track = resumeTrack,
                        trackCount = tracks.size,
                        onPlayQuick = {
                            val target = resumeTrack
                            if (target != null) onPlayTrack(target, tracks)
                        },
                        onShuffleAll = {
                            if (tracks.isNotEmpty()) {
                                val shuffled = tracks.shuffled()
                                onPlayTrack(shuffled.first(), shuffled)
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                // Balanced 2x3 Compact Bento Grid for Categories
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BentoCategoryTile(
                                title = stringResource(R.string.category_all_songs),
                                countLabel = tracks.size.toString(),
                                icon = Icons.Rounded.Audiotrack,
                                onClick = { onOpenCategory(LibraryCategoryFilter.ALL_SONGS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_all_songs"),
                            )
                            BentoCategoryTile(
                                title = stringResource(R.string.category_folders),
                                countLabel = counts.folderCount.toString(),
                                icon = Icons.Rounded.Folder,
                                onClick = { onOpenCategory(LibraryCategoryFilter.FOLDERS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_folders"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BentoCategoryTile(
                                title = stringResource(R.string.category_albums),
                                countLabel = counts.albumCount.toString(),
                                icon = Icons.Rounded.Album,
                                onClick = { onOpenCategory(LibraryCategoryFilter.ALBUMS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_albums"),
                            )
                            BentoCategoryTile(
                                title = stringResource(R.string.category_artists),
                                countLabel = counts.artistCount.toString(),
                                icon = Icons.Rounded.Person,
                                onClick = { onOpenCategory(LibraryCategoryFilter.ARTISTS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_artists"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BentoCategoryTile(
                                title = stringResource(R.string.category_genres),
                                countLabel = counts.genreCount.toString(),
                                icon = Icons.Rounded.Category,
                                onClick = { onOpenCategory(LibraryCategoryFilter.GENRES) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_genres"),
                            )
                            BentoCategoryTile(
                                title = stringResource(R.string.category_recordings),
                                countLabel = counts.recordingCount.toString(),
                                icon = Icons.Rounded.Mic,
                                onClick = { onOpenCategory(LibraryCategoryFilter.RECORDINGS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_recordings"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BentoCategoryTile(
                                title = stringResource(R.string.category_favorites),
                                countLabel = favoriteTracks.size.toString(),
                                icon = Icons.Rounded.Favorite,
                                onClick = { onOpenCategory(LibraryCategoryFilter.FAVORITES) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_favorites"),
                            )
                            BentoCategoryTile(
                                title = stringResource(R.string.category_most_played),
                                countLabel = mostPlayedTracks.size.toString(),
                                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                                onClick = { onOpenCategory(LibraryCategoryFilter.MOST_PLAYED) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_most_played"),
                            )
                        }
                    }
                }

                if (recentTracks.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SectionHeader(
                                title = stringResource(R.string.section_recently_played),
                                onSeeAll = { onOpenCategory(LibraryCategoryFilter.RECENTLY_PLAYED) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(recentTracks, key = { it.id }) { track ->
                                    RecentlyPlayedArtworkCard(
                                        track = track,
                                        isActive = track.id == currentTrackId,
                                        onClick = { onPlayTrack(track, recentTracks) },
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.category_all_songs),
                        onSeeAll = { onOpenCategory(LibraryCategoryFilter.ALL_SONGS) },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
                    )
                }

                if (tracks.isEmpty()) {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            contentPadding = PaddingValues(18.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.empty_library_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.empty_library_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    itemsIndexed(previewTracks, key = { _, t -> t.id }) { index, track ->
                        val isSel = track.id in selectedTrackIds
                        TrackRowItem(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying && track.id == currentTrackId,
                            playlists = playlists,
                            isFavorite = track.id in favoriteTrackIds,
                            playCount = trackPlayCounts[track.id] ?: 0,
                            isSelected = isSel,
                            selectionMode = isSelectionMode,
                            onClick = {
                                if (isSelectionMode) toggleSelection(track.id)
                                else onPlayTrack(track, tracks)
                            },
                            onLongClick = { toggleSelection(track.id) },
                            onAddToPlaylist = { pl -> onAddTrackToPlaylist(pl, track) },
                            onEditTrack = { onEditTrack(track) },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            showDivider = index < previewTracks.lastIndex,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isSelectionMode,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 14.dp, end = 14.dp, bottom = bottomContentPadding + 8.dp),
        ) {
            BatchActionFloatingBar(
                selectedCount = selectedTrackIds.size,
                onSelectAll = {
                    val pool = if (selectedCategory == null) tracks else categoryDisplayTracks
                    selectedTrackIds = pool.map { it.id }.toSet()
                },
                onClear = { selectedTrackIds = emptySet() },
                onAddToPlaylist = { showBatchPlaylistPicker = true },
                onAddToQueue = {
                    val picked = tracks.filter { it.id in selectedTrackIds }
                    onBatchAddToQueue(picked)
                    selectedTrackIds = emptySet()
                },
                onFavoriteAll = {
                    val picked = tracks.filter { it.id in selectedTrackIds }
                    onBatchFavorite(picked)
                    selectedTrackIds = emptySet()
                },
            )
        }
    }

    if (isSelectionMode) {
        BackHandler { selectedTrackIds = emptySet() }
    }

    if (showBatchPlaylistPicker) {
        AlertDialog(
            onDismissRequest = { showBatchPlaylistPicker = false },
            containerColor = cs.surface,
            title = { Text(stringResource(R.string.action_add_to_playlist), color = cs.onSurface) },
            text = {
                if (playlists.isEmpty()) {
                    Text(stringResource(R.string.btn_create_playlist), color = cs.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        playlists.forEach { playlist ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val picked = tracks.filter { it.id in selectedTrackIds }
                                        onBatchAddToPlaylist(playlist, picked)
                                        showBatchPlaylistPicker = false
                                        selectedTrackIds = emptySet()
                                    },
                            ) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchPlaylistPicker = false }) {
                    Text(stringResource(R.string.action_close), color = cs.primary)
                }
            },
        )
    }
}

@Composable
private fun LibraryHeader(
    trackCount: Int,
    sortOption: LibrarySortOption,
    onSelectSortOption: (LibrarySortOption) -> Unit,
    onSearchClick: () -> Unit,
    onScanDevice: () -> Unit,
    onImportAudio: () -> Unit,
    onStopPlayback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.nav_library),
                style = MaterialTheme.typography.headlineMedium,
                color = cs.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.count_songs_format, trackCount),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SortMenuButton(
            sortOption = sortOption,
            onSelectSortOption = onSelectSortOption,
            testTag = "library_home_sort_btn",
        )
        SearchActionButton(onClick = onSearchClick, testTag = "library_search_btn")
        Box {
            MoreActionButton(onClick = { menuExpanded = true }, testTag = "library_more_btn")
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = cs.surface,
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_scan_device), color = cs.onSurface) },
                    leadingIcon = { Icon(Icons.Rounded.Refresh, null, tint = cs.primary) },
                    onClick = {
                        menuExpanded = false
                        onScanDevice()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_import_audio), color = cs.onSurface) },
                    leadingIcon = { Icon(Icons.Rounded.UploadFile, null, tint = cs.primary) },
                    onClick = {
                        menuExpanded = false
                        onImportAudio()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_stop_playback), color = cs.onSurfaceVariant) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = cs.onSurfaceVariant) },
                    onClick = {
                        menuExpanded = false
                        onStopPlayback()
                    },
                )
            }
        }
    }
}

@Composable
private fun QuickPlayStrip(
    track: Track?,
    trackCount: Int,
    onPlayQuick: () -> Unit,
    onShuffleAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = track != null, onClick = onPlayQuick)
            .testTag("promotional_banner"),
        shape = shape,
        color = if (isDark) cs.surfaceContainerLow else cs.surface,
        border = BorderStroke(0.5.dp, cs.outline.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArtwork(
                track = track,
                modifier = Modifier.size(40.dp),
                cornerRadius = 8.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track?.title ?: stringResource(R.string.action_play_all),
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (track != null) {
                        "${track.artist} · ${track.formatLabel}"
                    } else {
                        stringResource(R.string.count_songs_format, trackCount)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onShuffleAll,
                enabled = trackCount > 0,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.settings_shuffle_title),
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(cs.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.action_play),
                    tint = cs.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun BentoCategoryTile(
    title: String,
    countLabel: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = modifier
            .height(54.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (isDark) cs.surfaceContainerLow else cs.surface,
        border = BorderStroke(0.5.dp, cs.outline.copy(alpha = if (isDark) 0.65f else 0.9f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cs.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = cs.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = countLabel,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RecentlyPlayedArtworkCard(
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("recent_card_${track.id}"),
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .then(
                    if (isActive) {
                        Modifier.border(
                            width = 1.5.dp,
                            color = cs.primary,
                            shape = RoundedCornerShape(10.dp),
                        )
                    } else {
                        Modifier
                    }
                ),
        ) {
            AlbumArtwork(
                track = track,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 10.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isActive) cs.primary else cs.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRowItem(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    playlists: List<Playlist>,
    onClick: () -> Unit,
    onAddToPlaylist: (Playlist) -> Unit,
    isFavorite: Boolean = false,
    playCount: Int = 0,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onEditTrack: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    trailingRemoveAction: (() -> Unit)? = null,
    showDivider: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }

    val rowBg = when {
        isSelected -> cs.primary.copy(alpha = 0.20f)
        isCurrent -> cs.primary.copy(alpha = 0.11f)
        else -> Color.Transparent
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(rowBg)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .testTag("track_row_${track.id}")
                .padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(22.dp),
                )
            }
            Box(modifier = Modifier.size(46.dp)) {
                AlbumArtwork(track = track, modifier = Modifier.fillMaxSize(), cornerRadius = 8.dp)
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = TextPrimaryWhite,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isCurrent) cs.primary else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = cs.surfaceContainerHigh,
                    ) {
                        Text(
                            text = track.formatLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    if (playCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = cs.primary.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = "${playCount}×",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        text = formatDuration(track.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            if (onToggleFavorite != null) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("track_favorite_btn_${track.id}"),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(R.string.action_toggle_favorite),
                        tint = if (isFavorite) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.action_more_options),
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = cs.surface,
                ) {
                    if (onPlayNext != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_play_next), color = cs.onSurface) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = cs.primary) },
                            onClick = {
                                menuOpen = false
                                onPlayNext()
                            },
                        )
                    }
                    if (onAddToQueue != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_add_to_queue), color = cs.onSurface) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = cs.primary) },
                            onClick = {
                                menuOpen = false
                                onAddToQueue()
                            },
                        )
                    }
                    if (onEditTrack != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit_track), color = cs.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = cs.primary) },
                            onClick = {
                                menuOpen = false
                                onEditTrack()
                            },
                        )
                    }
                    if (trailingRemoveAction != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_remove_from_playlist), color = cs.tertiary) },
                            onClick = {
                                menuOpen = false
                                trailingRemoveAction()
                            },
                        )
                    }
                    playlists.forEach { pl ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "${stringResource(R.string.action_add_to_playlist)}: ${pl.name}",
                                    color = cs.onSurface,
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onAddToPlaylist(pl)
                            },
                        )
                    }
                }
            }
        }
        if (showDivider && !isCurrent) {
            HairlineDivider(
                startIndent = 66.dp,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
    }
}

private enum class AllSongsTypeFilter {
    ALL,
    MUSIC_ONLY,
    RECORDINGS_ONLY,
}

@Composable
private fun CategoryDetailView(
    category: LibraryCategoryFilter,
    tracks: List<Track>,
    displayTracks: List<Track>,
    selectedFolder: String?,
    onSelectFolder: (String?) -> Unit,
    allSongsFilter: AllSongsTypeFilter,
    onSelectAllSongsFilter: (AllSongsTypeFilter) -> Unit,
    sortOption: LibrarySortOption,
    onSelectSortOption: (LibrarySortOption) -> Unit,
    onHideFolder: (String) -> Unit,
    favoriteTracks: List<Track>,
    favoriteTrackIds: Set<String>,
    trackPlayCounts: Map<String, Int>,
    listeningSummary: ListeningSummaryRow,
    playlists: List<Playlist>,
    currentTrackId: String?,
    isPlaying: Boolean,
    selectedTrackIds: Set<String>,
    selectionMode: Boolean,
    onToggleSelection: (String) -> Unit,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddTrackToPlaylist: (Playlist, Track) -> Unit,
    onEditTrack: (Track) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    if (category == LibraryCategoryFilter.FOLDERS && selectedFolder != null) {
        BackHandler { onSelectFolder(null) }
    }

    val titleText = when {
        category == LibraryCategoryFilter.FOLDERS && selectedFolder != null -> selectedFolder
        category == LibraryCategoryFilter.ALL_SONGS -> stringResource(R.string.category_all_songs)
        category == LibraryCategoryFilter.ARTISTS -> stringResource(R.string.category_artists)
        category == LibraryCategoryFilter.ALBUMS -> stringResource(R.string.category_albums)
        category == LibraryCategoryFilter.GENRES -> stringResource(R.string.category_genres)
        category == LibraryCategoryFilter.FOLDERS -> stringResource(R.string.category_folders)
        category == LibraryCategoryFilter.RECORDINGS -> stringResource(R.string.category_recordings)
        category == LibraryCategoryFilter.FAVORITES -> stringResource(R.string.category_favorites)
        category == LibraryCategoryFilter.MOST_PLAYED -> stringResource(R.string.category_most_played)
        else -> stringResource(R.string.section_recently_played)
    }

    val groupedFolders = remember(tracks) {
        tracks.groupBy { it.folderName.ifBlank { "Music" } }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { it.key to it.value }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    if (category == LibraryCategoryFilter.FOLDERS && selectedFolder != null) {
                        onSelectFolder(null)
                    } else {
                        onBack()
                    }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("category_back_btn"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.action_close),
                    tint = cs.onBackground,
                )
            }
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleLarge,
                color = cs.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val countText = if (category == LibraryCategoryFilter.FOLDERS && selectedFolder == null) {
                stringResource(R.string.folder_count_format, groupedFolders.size)
            } else {
                stringResource(R.string.count_songs_format, displayTracks.size)
            }
            Text(
                text = countText,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp),
            )
            if (category == LibraryCategoryFilter.ALL_SONGS ||
                (category == LibraryCategoryFilter.FOLDERS && selectedFolder != null)
            ) {
                SortMenuButton(
                    sortOption = sortOption,
                    onSelectSortOption = onSelectSortOption,
                    testTag = "library_sort_btn",
                )
            }
        }

        if (category == LibraryCategoryFilter.ALL_SONGS) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    AllSongsTypeFilter.ALL to stringResource(R.string.filter_all),
                    AllSongsTypeFilter.MUSIC_ONLY to stringResource(R.string.filter_music),
                    AllSongsTypeFilter.RECORDINGS_ONLY to stringResource(R.string.filter_recordings),
                ).forEach { (filterOpt, label) ->
                    val selected = allSongsFilter == filterOpt
                    Surface(
                        shape = CircleShape,
                        color = if (selected) cs.primary else cs.surfaceContainerLow,
                        border = BorderStroke(
                            0.5.dp,
                            if (selected) cs.primary else cs.outline.copy(alpha = 0.65f),
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectAllSongsFilter(filterOpt) },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) cs.onPrimary else cs.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        if (category == LibraryCategoryFilter.FOLDERS && selectedFolder == null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomContentPadding),
            ) {
                itemsIndexed(groupedFolders, key = { _, pair -> pair.first }) { idx, (folderName, folderTracks) ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectFolder(folderName) }
                                .testTag("folder_row_$folderName")
                                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(cs.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folderName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.count_songs_format, folderTracks.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onHideFolder(folderName) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("hide_folder_btn_$folderName"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = stringResource(R.string.action_hide_folder),
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                        if (idx < groupedFolders.lastIndex) {
                            HairlineDivider(startIndent = 68.dp, modifier = Modifier.padding(end = 16.dp))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomContentPadding),
            ) {
                if (category == LibraryCategoryFilter.MOST_PLAYED) {
                    item {
                        ListeningStatsSummaryCard(
                            summary = listeningSummary,
                            favoriteCount = favoriteTracks.size,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                if (displayTracks.isEmpty()) {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentPadding = PaddingValues(18.dp),
                        ) {
                            Text(
                                text = when (category) {
                                    LibraryCategoryFilter.FAVORITES -> stringResource(R.string.empty_favorites_title)
                                    LibraryCategoryFilter.MOST_PLAYED -> stringResource(R.string.empty_stats_title)
                                    else -> stringResource(R.string.empty_library_title)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                            )
                        }
                    }
                } else {
                    itemsIndexed(displayTracks, key = { _, t -> t.id }) { idx, track ->
                        val isSel = track.id in selectedTrackIds
                        TrackRowItem(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying && track.id == currentTrackId,
                            playlists = playlists,
                            isFavorite = track.id in favoriteTrackIds,
                            playCount = trackPlayCounts[track.id] ?: 0,
                            isSelected = isSel,
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) onToggleSelection(track.id)
                                else onPlayTrack(track, displayTracks)
                            },
                            onLongClick = { onToggleSelection(track.id) },
                            onAddToPlaylist = { pl -> onAddTrackToPlaylist(pl, track) },
                            onEditTrack = { onEditTrack(track) },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            showDivider = idx < displayTracks.lastIndex,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListeningStatsSummaryCard(
    summary: ListeningSummaryRow,
    favoriteCount: Int,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val totalMinutes = (summary.totalListenMs / 60_000L).toInt()
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    val listenText = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StatsMetricColumn(
                label = stringResource(R.string.stats_total_plays),
                value = summary.totalPlays.toString(),
                modifier = Modifier.weight(1f),
            )
            StatsMetricColumn(
                label = stringResource(R.string.stats_listen_time),
                value = listenText,
                modifier = Modifier.weight(1f),
            )
            StatsMetricColumn(
                label = stringResource(R.string.category_favorites),
                value = favoriteCount.toString(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatsMetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = cs.primary,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SortMenuButton(
    sortOption: LibrarySortOption,
    onSelectSortOption: (LibrarySortOption) -> Unit,
    testTag: String,
) {
    val cs = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Sort,
                contentDescription = stringResource(R.string.sort_by),
                tint = cs.onBackground,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = cs.surface,
        ) {
            val options = listOf(
                LibrarySortOption.RECENTLY_ADDED to R.string.sort_recently_added,
                LibrarySortOption.TITLE_ASC to R.string.sort_title_az,
                LibrarySortOption.ARTIST_ASC to R.string.sort_artist_az,
                LibrarySortOption.DURATION_DESC to R.string.sort_duration_longest,
                LibrarySortOption.FORMAT_HI_RES to R.string.sort_format_hires,
            )
            options.forEach { (opt, labelRes) ->
                val isSelected = opt == sortOption
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(labelRes),
                            color = if (isSelected) cs.primary else cs.onSurface,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    leadingIcon = {
                        if (isSelected) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectSortOption(opt)
                    },
                )
            }
        }
    }
}

@Composable
private fun BatchActionFloatingBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onAddToQueue: () -> Unit,
    onFavoriteAll: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("batch_bar"),
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.batch_selected_count, selectedCount),
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onSelectAll,
                    modifier = Modifier.testTag("batch_select_all_btn"),
                ) {
                    Icon(Icons.Rounded.DoneAll, null, tint = cs.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.batch_select_all), color = cs.primary)
                }
                IconButton(
                    onClick = onClear,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("batch_clear_btn"),
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.batch_clear_selection), tint = cs.onSurfaceVariant)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BatchPillButton(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = stringResource(R.string.batch_add_to_playlist),
                    onClick = onAddToPlaylist,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("batch_playlist_btn"),
                )
                BatchPillButton(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = stringResource(R.string.batch_add_to_queue),
                    onClick = onAddToQueue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("batch_queue_btn"),
                )
                BatchPillButton(
                    icon = Icons.Rounded.Favorite,
                    label = stringResource(R.string.batch_favorite_all),
                    onClick = onFavoriteAll,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("batch_favorite_btn"),
                )
            }
        }
    }
}

@Composable
private fun BatchPillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = cs.primary, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Playlist
import com.example.data.model.PlaylistArtworkType
import com.example.data.model.SmartPlaylistType
import com.example.data.model.Track
import com.example.data.model.isHiResOrLosslessFormat
import com.example.ui.components.GlassCard
import com.example.ui.components.PlaylistArtworkBadge
import com.example.ui.components.SearchActionButton
import com.example.ui.components.SpatialBackdrop
import com.example.ui.theme.LocalNexoIsDarkTheme

@Composable
fun PlaylistScreen(
    playlists: List<Playlist>,
    allTracks: List<Track>,
    selectedPlaylistId: Long?,
    selectedPlaylistTracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    listState: LazyListState,
    bottomContentPadding: Dp,
    onOpenSearch: () -> Unit,
    onSelectPlaylist: (Long?) -> Unit,
    onCreatePlaylist: (String, PlaylistArtworkType) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddTrackToPlaylist: (Playlist, Track) -> Unit,
    onRemoveTrackFromPlaylist: (Long, String) -> Unit,
    onEditTrack: (Track) -> Unit = {},
    favoriteTrackIds: Set<String> = emptySet(),
    trackPlayCounts: Map<String, Int> = emptyMap(),
    onToggleFavorite: (String) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedSmartType by rememberSaveable { mutableStateOf<SmartPlaylistType?>(null) }

    if (selectedPlaylistId != null) {
        BackHandler { onSelectPlaylist(null) }
    }
    if (selectedSmartType != null) {
        BackHandler { selectedSmartType = null }
    }

    val cs = MaterialTheme.colorScheme
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteTarget by remember { mutableStateOf<Playlist?>(null) }

    val recentlyAddedSmartTracks = remember(allTracks) {
        val local = allTracks.filter { !it.isBuiltInSample }.sortedByDescending { it.dateAddedSec }
        (if (local.isNotEmpty()) local else allTracks).take(30)
    }
    val losslessSmartTracks = remember(allTracks) {
        allTracks.filter { isHiResOrLosslessFormat(it.formatLabel) }
    }
    val unplayedSmartTracks = remember(allTracks, trackPlayCounts) {
        allTracks.filter { (trackPlayCounts[it.id] ?: 0) == 0 }
    }

    Box(modifier = modifier.fillMaxSize()) {
        SpatialBackdrop()

        val activePlaylist = remember(playlists, selectedPlaylistId) {
            playlists.firstOrNull { it.id == selectedPlaylistId }
        }
        val currentSmart = selectedSmartType
        if (currentSmart != null) {
            val smartTracks = when (currentSmart) {
                SmartPlaylistType.RECENTLY_ADDED -> recentlyAddedSmartTracks
                SmartPlaylistType.LOSSLESS_HI_RES -> losslessSmartTracks
                SmartPlaylistType.UNPLAYED_REDISCOVER -> unplayedSmartTracks
            }
            SmartPlaylistDetailView(
                smartType = currentSmart,
                tracks = smartTracks,
                allPlaylists = playlists,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                bottomContentPadding = bottomContentPadding,
                onBack = { selectedSmartType = null },
                onPlayTrack = onPlayTrack,
                onAddTrackToPlaylist = onAddTrackToPlaylist,
                onEditTrack = onEditTrack,
                favoriteTrackIds = favoriteTrackIds,
                trackPlayCounts = trackPlayCounts,
                onToggleFavorite = onToggleFavorite,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
            )
        } else if (activePlaylist != null) {
            PlaylistDetailView(
                playlist = activePlaylist,
                tracks = selectedPlaylistTracks,
                allLibraryTracks = allTracks,
                allPlaylists = playlists,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                bottomContentPadding = bottomContentPadding,
                onBack = { onSelectPlaylist(null) },
                onPlayTrack = onPlayTrack,
                onAddTrackToPlaylist = onAddTrackToPlaylist,
                onRemoveTrackFromPlaylist = { track -> onRemoveTrackFromPlaylist(activePlaylist.id, track.id) },
                onEditTrack = onEditTrack,
                favoriteTrackIds = favoriteTrackIds,
                onToggleFavorite = onToggleFavorite,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
            )
        } else {
            val playlistPairs = remember(playlists) { playlists.chunked(2) }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.header_playlist),
                                style = MaterialTheme.typography.headlineMedium,
                                color = cs.onBackground,
                            )
                            Text(
                                text = stringResource(R.string.count_items_format, playlists.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        SearchActionButton(onClick = onOpenSearch, testTag = "playlist_search_btn")
                        IconButton(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("create_playlist_btn"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(cs.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.btn_create_playlist),
                                    tint = cs.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                // Smart Auto-Computed Playlists
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.smart_playlists_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SmartPlaylistMiniCard(
                                title = stringResource(R.string.smart_pl_recently_added),
                                count = recentlyAddedSmartTracks.size,
                                icon = Icons.Rounded.Schedule,
                                onClick = { selectedSmartType = SmartPlaylistType.RECENTLY_ADDED },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("smart_playlist_RECENTLY_ADDED"),
                            )
                            SmartPlaylistMiniCard(
                                title = stringResource(R.string.smart_pl_lossless),
                                count = losslessSmartTracks.size,
                                icon = Icons.Rounded.GraphicEq,
                                onClick = { selectedSmartType = SmartPlaylistType.LOSSLESS_HI_RES },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("smart_playlist_LOSSLESS_HI_RES"),
                            )
                            SmartPlaylistMiniCard(
                                title = stringResource(R.string.smart_pl_unplayed),
                                count = unplayedSmartTracks.size,
                                icon = Icons.Rounded.History,
                                onClick = { selectedSmartType = SmartPlaylistType.UNPLAYED_REDISCOVER },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("smart_playlist_UNPLAYED_REDISCOVER"),
                            )
                        }
                    }
                }

                if (playlists.isEmpty()) {
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(18.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.btn_create_playlist),
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                            )
                        }
                    }
                } else {
                    items(playlistPairs, key = { pair -> pair.joinToString("_") { it.id.toString() } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { playlist ->
                                PlaylistGridCard(
                                    playlist = playlist,
                                    onClick = { onSelectPlaylist(playlist.id) },
                                    onRename = { renameTarget = playlist },
                                    onDelete = { deleteTarget = playlist },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = stringResource(R.string.dialog_create_playlist_title),
            initialName = "",
            showArtworkPicker = true,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, art ->
                showCreateDialog = false
                onCreatePlaylist(name, art)
            },
        )
    }

    renameTarget?.let { pl ->
        PlaylistNameDialog(
            title = stringResource(R.string.dialog_rename_playlist_title),
            initialName = pl.name,
            showArtworkPicker = false,
            onDismiss = { renameTarget = null },
            onConfirm = { newName, _ ->
                renameTarget = null
                onRenamePlaylist(pl.id, newName)
            },
        )
    }

    deleteTarget?.let { pl ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = cs.surface,
            title = { Text(stringResource(R.string.dialog_delete_playlist_title), color = cs.onSurface) },
            text = { Text(stringResource(R.string.dialog_delete_playlist_msg, pl.name), color = cs.onSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = {
                        deleteTarget = null
                        onDeletePlaylist(pl.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.tertiary),
                ) {
                    Text(stringResource(R.string.action_delete), color = cs.onTertiary)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = cs.onSurfaceVariant)
                }
            },
        )
    }
}

@Composable
private fun PlaylistGridCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)

    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("playlist_item_${playlist.id}"),
        shape = shape,
        color = if (isDark) cs.surfaceContainerLow else cs.surface,
        border = BorderStroke(0.5.dp, cs.outline.copy(alpha = if (isDark) 0.7f else 0.9f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                PlaylistArtworkBadge(artworkType = playlist.artworkType, size = 50.dp)
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.action_more_options),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = cs.surface,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_rename), color = cs.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = cs.primary) },
                            onClick = {
                                menuOpen = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = cs.tertiary) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = cs.tertiary) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.count_songs_format, playlist.trackCount),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PlaylistDetailView(
    playlist: Playlist,
    tracks: List<Track>,
    allLibraryTracks: List<Track>,
    allPlaylists: List<Playlist>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddTrackToPlaylist: (Playlist, Track) -> Unit,
    onRemoveTrackFromPlaylist: (Track) -> Unit,
    onEditTrack: (Track) -> Unit,
    favoriteTrackIds: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var showAddSongPicker by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("playlist_detail_back_btn"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.action_close),
                    tint = cs.onBackground,
                )
            }
            Spacer(Modifier.weight(1f))
        }

        // Hero Playlist Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlaylistArtworkBadge(artworkType = playlist.artworkType, size = 68.dp)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = cs.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.count_songs_format, tracks.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        // 50/50 Split Action Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (tracks.isNotEmpty()) {
                Button(
                    onClick = { onPlayTrack(tracks.first(), tracks) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_play_all), maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = { showAddSongPicker = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.75.dp, cs.outline),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .testTag("playlist_add_songs"),
            ) {
                Icon(Icons.Rounded.Add, null, tint = cs.onBackground, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.playlist_add_songs), color = cs.onBackground, maxLines = 1)
            }
        }

        if (tracks.isEmpty()) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(
                    text = stringResource(R.string.playlist_empty_songs),
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onSurfaceVariant,
                )
            }
        } else {
            val otherPlaylists = remember(allPlaylists, playlist.id) {
                allPlaylists.filter { it.id != playlist.id }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = bottomContentPadding),
            ) {
                itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        isPlaying = isPlaying && track.id == currentTrackId,
                        playlists = otherPlaylists,
                        isFavorite = track.id in favoriteTrackIds,
                        onClick = { onPlayTrack(track, tracks) },
                        onAddToPlaylist = { target -> onAddTrackToPlaylist(target, track) },
                        onEditTrack = { onEditTrack(track) },
                        onToggleFavorite = { onToggleFavorite(track.id) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        trailingRemoveAction = { onRemoveTrackFromPlaylist(track) },
                        showDivider = idx < tracks.lastIndex,
                    )
                }
            }
        }
    }

    if (showAddSongPicker) {
        val existingIds = remember(tracks) { tracks.map { it.id }.toSet() }
        val candidates = remember(allLibraryTracks, existingIds) {
            allLibraryTracks.filter { it.id !in existingIds }
        }
        AlertDialog(
            onDismissRequest = { showAddSongPicker = false },
            containerColor = cs.surface,
            title = { Text(stringResource(R.string.playlist_add_songs), color = cs.onSurface) },
            text = {
                if (candidates.isEmpty()) {
                    Text(stringResource(R.string.empty_library_title), color = cs.onSurfaceVariant)
                } else {
                    LazyColumn(
                        modifier = Modifier.height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(candidates, key = { it.id }) { track ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onAddTrackToPlaylist(playlist, track)
                                        showAddSongPicker = false
                                    },
                                color = cs.surfaceContainerHigh,
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(track.title, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddSongPicker = false }) {
                    Text(stringResource(R.string.action_close), color = cs.primary)
                }
            },
        )
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initialName: String,
    showArtworkPicker: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, PlaylistArtworkType) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(initialName) }
    var chosenArt by remember { mutableStateOf(PlaylistArtworkType.MOON_PURPLE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        title = { Text(title, color = cs.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.hint_playlist_name), color = cs.onSurfaceVariant) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = cs.onSurface,
                        unfocusedTextColor = cs.onSurface,
                        focusedBorderColor = cs.primary,
                        unfocusedBorderColor = cs.outline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showArtworkPicker) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        PlaylistArtworkType.entries.forEach { type ->
                            val selected = type == chosenArt
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) cs.primary.copy(alpha = 0.22f) else cs.surfaceContainerHigh.copy(alpha = 0.5f))
                                    .clickable { chosenArt = type }
                                    .padding(4.dp),
                            ) {
                                PlaylistArtworkBadge(artworkType = type, size = 40.dp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name, chosenArt) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
            ) {
                Text(stringResource(R.string.action_save), color = cs.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = cs.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun SmartPlaylistMiniCard(
    title: String,
    count: Int,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (isDark) cs.surfaceContainerLow else cs.surface,
        border = BorderStroke(0.5.dp, cs.outline.copy(alpha = if (isDark) 0.7f else 0.9f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cs.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = cs.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.count_songs_format, count),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SmartPlaylistDetailView(
    smartType: SmartPlaylistType,
    tracks: List<Track>,
    allPlaylists: List<Playlist>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddTrackToPlaylist: (Playlist, Track) -> Unit,
    onEditTrack: (Track) -> Unit,
    favoriteTrackIds: Set<String>,
    trackPlayCounts: Map<String, Int>,
    onToggleFavorite: (String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val (title, subtitle, icon) = when (smartType) {
        SmartPlaylistType.RECENTLY_ADDED -> Triple(
            stringResource(R.string.smart_pl_recently_added),
            stringResource(R.string.smart_pl_recently_added_sub),
            Icons.Rounded.Schedule,
        )
        SmartPlaylistType.LOSSLESS_HI_RES -> Triple(
            stringResource(R.string.smart_pl_lossless),
            stringResource(R.string.smart_pl_lossless_sub),
            Icons.Rounded.GraphicEq,
        )
        SmartPlaylistType.UNPLAYED_REDISCOVER -> Triple(
            stringResource(R.string.smart_pl_unplayed),
            stringResource(R.string.smart_pl_unplayed_sub),
            Icons.Rounded.History,
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("smart_playlist_back_btn"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.action_close),
                    tint = cs.onBackground,
                )
            }
            Spacer(Modifier.weight(1f))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(cs.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = cs.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$subtitle • ${stringResource(R.string.count_songs_format, tracks.size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (tracks.isNotEmpty()) {
            Button(
                onClick = { onPlayTrack(tracks.first(), tracks) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.primary,
                    contentColor = cs.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(46.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_play_all), maxLines = 1)
            }
        }

        if (tracks.isEmpty()) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(
                    text = stringResource(R.string.playlist_empty_songs),
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = bottomContentPadding),
            ) {
                itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        isPlaying = isPlaying && track.id == currentTrackId,
                        playlists = allPlaylists,
                        isFavorite = track.id in favoriteTrackIds,
                        playCount = trackPlayCounts[track.id] ?: 0,
                        onClick = { onPlayTrack(track, tracks) },
                        onAddToPlaylist = { target -> onAddTrackToPlaylist(target, track) },
                        onEditTrack = { onEditTrack(track) },
                        onToggleFavorite = { onToggleFavorite(track.id) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        showDivider = idx < tracks.lastIndex,
                    )
                }
            }
        }
    }
}


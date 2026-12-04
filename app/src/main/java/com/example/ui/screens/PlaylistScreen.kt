package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Playlist
import com.example.data.model.PlaylistArtworkType
import com.example.data.model.Track
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientButton
import com.example.ui.components.MoreActionButton
import com.example.ui.components.PlaylistArtworkBadge
import com.example.ui.components.SearchActionButton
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
    modifier: Modifier = Modifier,
) {
    if (selectedPlaylistId != null) {
        BackHandler { onSelectPlaylist(null) }
    }

    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteTarget by remember { mutableStateOf<Playlist?>(null) }
    var headerMenuOpen by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_bg_playlist_cat),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            cs.background.copy(alpha = if (isDark) 0.84f else 0.88f),
                            cs.background.copy(alpha = if (isDark) 0.62f else 0.72f),
                            cs.background.copy(alpha = if (isDark) 0.78f else 0.85f),
                        )
                    )
                )
        )

        val activePlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
        if (activePlaylist != null) {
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
            )
        } else {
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
                            .height(56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = cs.secondary,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.header_playlist),
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        SearchActionButton(onClick = onOpenSearch, testTag = "playlist_search_btn")
                        Box {
                            MoreActionButton(onClick = { headerMenuOpen = true }, testTag = "playlist_more_btn")
                            DropdownMenu(
                                expanded = headerMenuOpen,
                                onDismissRequest = { headerMenuOpen = false },
                                containerColor = cs.surface,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.btn_create_playlist), color = cs.onSurface) },
                                    leadingIcon = { Icon(Icons.Rounded.Add, null, tint = cs.secondary) },
                                    onClick = {
                                        headerMenuOpen = false
                                        showCreateDialog = true
                                    },
                                )
                            }
                        }
                    }
                }

                item {
                    GradientButton(
                        text = stringResource(R.string.btn_create_playlist),
                        icon = Icons.Rounded.Add,
                        onClick = { showCreateDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_playlist_btn"),
                    )
                }

                item { Spacer(Modifier.height(2.dp)) }

                items(playlists, key = { it.id }) { playlist ->
                    PlaylistRowItem(
                        playlist = playlist,
                        onClick = { onSelectPlaylist(playlist.id) },
                        onRename = { renameTarget = playlist },
                        onDelete = { deleteTarget = playlist },
                    )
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
private fun PlaylistRowItem(
    playlist: Playlist,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("playlist_item_${playlist.id}"),
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceVariant.copy(alpha = if (isDark) 0.56f else 0.92f),
        border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.18f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlaylistArtworkBadge(artworkType = playlist.artworkType, size = 54.dp)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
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
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.action_more_options),
                        tint = cs.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = cs.surface,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename), color = cs.onSurface) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = cs.secondary) },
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
) {
    val cs = MaterialTheme.colorScheme
    var showAddSongPicker by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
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
            PlaylistArtworkBadge(artworkType = playlist.artworkType, size = 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.count_songs_format, tracks.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = { showAddSongPicker = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("playlist_add_songs"),
            ) {
                Icon(Icons.Rounded.Add, null, tint = cs.secondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.playlist_add_songs), color = cs.secondary)
            }
        }

        if (tracks.isNotEmpty()) {
            GradientButton(
                text = stringResource(R.string.action_play_all),
                icon = Icons.Rounded.PlayArrow,
                onClick = { onPlayTrack(tracks.first(), tracks) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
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
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(tracks, key = { it.id }) { track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        isPlaying = isPlaying && track.id == currentTrackId,
                        playlists = otherPlaylists,
                        onClick = { onPlayTrack(track, tracks) },
                        onAddToPlaylist = { target -> onAddTrackToPlaylist(target, track) },
                        onEditTrack = { onEditTrack(track) },
                        trailingRemoveAction = { onRemoveTrackFromPlaylist(track) },
                    )
                }
            }
        }
    }

    if (showAddSongPicker) {
        val existingIds = tracks.map { it.id }.toSet()
        val candidates = allLibraryTracks.filter { it.id !in existingIds }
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
                                color = cs.surfaceVariant,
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
                    Text(stringResource(R.string.action_close), color = cs.secondary)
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
                                    .background(if (selected) cs.primary.copy(alpha = 0.35f) else cs.surfaceVariant.copy(alpha = 0.4f))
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

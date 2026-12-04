package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.ui.components.AlbumArtwork
import com.example.ui.components.AppLogo
import com.example.ui.components.GlassCard
import com.example.ui.components.MoreActionButton
import com.example.ui.components.SearchActionButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.ThemedPhotoBackdrop
import com.example.ui.components.formatDuration
import com.example.ui.theme.CategoryBlueEnd
import com.example.ui.theme.CategoryBlueStart
import com.example.ui.theme.CategoryOrangeEnd
import com.example.ui.theme.CategoryOrangeStart
import com.example.ui.theme.CategoryPinkEnd
import com.example.ui.theme.CategoryPinkStart
import com.example.ui.theme.CategoryTealEnd
import com.example.ui.theme.CategoryTealStart
import com.example.ui.theme.LocalNexoIsDarkTheme
import com.example.ui.theme.MidnightNavy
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
    currentTrackId: String?,
    isPlaying: Boolean,
    isScanning: Boolean,
    hasAudioPermission: Boolean,
    selectedCategory: LibraryCategoryFilter?,
    listState: LazyListState,
    bottomContentPadding: Dp,
    onRequestAudioPermission: () -> Unit,
    onImportAudio: () -> Unit,
    onScanDevice: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCategory: (LibraryCategoryFilter?) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddTrackToPlaylist: (Playlist, Track) -> Unit,
    onEditTrack: (Track) -> Unit,
    onStopPlayback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selectedCategory != null) {
        BackHandler { onOpenCategory(null) }
    }

    val cs = MaterialTheme.colorScheme

    Box(modifier = modifier.fillMaxSize()) {
        ThemedPhotoBackdrop(imageRes = R.drawable.img_bg_playlist_cat)

        if (selectedCategory != null) {
            CategoryDetailView(
                category = selectedCategory,
                tracks = tracks,
                recentTracks = recentTracks,
                playlists = playlists,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                bottomContentPadding = bottomContentPadding,
                onBack = { onOpenCategory(null) },
                onPlayTrack = onPlayTrack,
                onAddTrackToPlaylist = onAddTrackToPlaylist,
                onEditTrack = onEditTrack,
            )
        } else {
            val counts = remember(tracks) { computeLibraryCounts(tracks) }
            val previewTracks = remember(tracks) { tracks.take(10) }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item {
                    LibraryHeader(
                        onSearchClick = onOpenSearch,
                        onScanDevice = onScanDevice,
                        onImportAudio = onImportAudio,
                        onStopPlayback = onStopPlayback,
                    )
                }

                if (isScanning) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.scanning_music),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.secondary,
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp)),
                                color = cs.primary,
                                trackColor = cs.surfaceVariant,
                            )
                        }
                    }
                }

                if (!hasAudioPermission) {
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = cs.tertiary,
                                    modifier = Modifier.size(26.dp),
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

                item {
                    PromotionalBanner(
                        onClick = {
                            tracks.firstOrNull()?.let { onPlayTrack(it, tracks) }
                        }
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(
                            title = stringResource(R.string.section_your_library),
                            leadingIcon = Icons.Rounded.MusicNote,
                            onSeeAll = { onOpenCategory(LibraryCategoryFilter.ALL_SONGS) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CategoryCard(
                                title = stringResource(R.string.category_all_songs),
                                countLabel = stringResource(R.string.count_songs_format, tracks.size),
                                icon = Icons.Rounded.Audiotrack,
                                gradient = listOf(CategoryPinkStart, CategoryPinkEnd),
                                onClick = { onOpenCategory(LibraryCategoryFilter.ALL_SONGS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_all_songs"),
                            )
                            CategoryCard(
                                title = stringResource(R.string.category_artists),
                                countLabel = stringResource(R.string.count_items_format, counts.artistCount),
                                icon = Icons.Rounded.Person,
                                gradient = listOf(CategoryTealStart, CategoryTealEnd),
                                onClick = { onOpenCategory(LibraryCategoryFilter.ARTISTS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_artists"),
                            )
                            CategoryCard(
                                title = stringResource(R.string.category_albums),
                                countLabel = stringResource(R.string.count_items_format, counts.albumCount),
                                icon = Icons.Rounded.Album,
                                gradient = listOf(CategoryBlueStart, CategoryBlueEnd),
                                onClick = { onOpenCategory(LibraryCategoryFilter.ALBUMS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_albums"),
                            )
                            CategoryCard(
                                title = stringResource(R.string.category_genres),
                                countLabel = stringResource(R.string.count_items_format, counts.genreCount),
                                icon = Icons.Rounded.Category,
                                gradient = listOf(CategoryOrangeStart, CategoryOrangeEnd),
                                onClick = { onOpenCategory(LibraryCategoryFilter.GENRES) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_genres"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CategoryCard(
                                title = stringResource(R.string.category_folders),
                                countLabel = stringResource(R.string.folder_count_format, counts.folderCount),
                                icon = Icons.Rounded.Folder,
                                gradient = listOf(CategoryBlueStart, CategoryTealEnd),
                                onClick = { onOpenCategory(LibraryCategoryFilter.FOLDERS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_folders"),
                            )
                            CategoryCard(
                                title = stringResource(R.string.category_recordings),
                                countLabel = stringResource(R.string.count_songs_format, counts.recordingCount),
                                icon = Icons.Rounded.Mic,
                                gradient = listOf(CategoryOrangeStart, CategoryPinkEnd),
                                onClick = { onOpenCategory(LibraryCategoryFilter.RECORDINGS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("category_recordings"),
                            )
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(
                            title = stringResource(R.string.section_recently_played),
                            leadingIcon = Icons.Rounded.History,
                            onSeeAll = { onOpenCategory(LibraryCategoryFilter.RECENTLY_PLAYED) },
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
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

                item {
                    SectionHeader(
                        title = stringResource(R.string.category_all_songs),
                        leadingIcon = Icons.Rounded.Audiotrack,
                        onSeeAll = { onOpenCategory(LibraryCategoryFilter.ALL_SONGS) },
                    )
                }

                if (tracks.isEmpty()) {
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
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
                    itemsIndexed(previewTracks, key = { _, t -> t.id }) { _, track ->
                        TrackRowItem(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying && track.id == currentTrackId,
                            playlists = playlists,
                            onClick = { onPlayTrack(track, tracks) },
                            onAddToPlaylist = { pl -> onAddTrackToPlaylist(pl, track) },
                            onEditTrack = { onEditTrack(track) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryHeader(
    onSearchClick: () -> Unit,
    onScanDevice: () -> Unit,
    onImportAudio: () -> Unit,
    onStopPlayback: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppLogo(size = 50.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = cs.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
                    leadingIcon = { Icon(Icons.Rounded.Refresh, null, tint = cs.secondary) },
                    onClick = {
                        menuExpanded = false
                        onScanDevice()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_import_audio), color = cs.onSurface) },
                    leadingIcon = { Icon(Icons.Rounded.UploadFile, null, tint = cs.tertiary) },
                    onClick = {
                        menuExpanded = false
                        onImportAudio()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_stop_playback), color = cs.onSurface) },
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
private fun PromotionalBanner(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(114.dp)
            .shadow(12.dp, shape, ambientColor = cs.primary.copy(alpha = 0.5f))
            .clip(shape)
            .border(1.dp, cs.secondary.copy(alpha = 0.25f), shape)
            .clickable(onClick = onClick)
            .testTag("promotional_banner"),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_banner_vinyl),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MidnightNavy.copy(alpha = 0.90f),
                            cs.primary.copy(alpha = 0.45f),
                            Color.Transparent,
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.banner_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimaryWhite,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.banner_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = cs.tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CategoryCard(
    title: String,
    countLabel: String,
    icon: ImageVector,
    gradient: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(104.dp)
            .shadow(8.dp, shape, ambientColor = gradient.first().copy(alpha = 0.35f))
            .clip(shape)
            .background(Brush.verticalGradient(gradient))
            .border(1.dp, TextPrimaryWhite.copy(alpha = 0.18f), shape)
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = TextPrimaryWhite,
                modifier = Modifier.size(30.dp),
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimaryWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimaryWhite.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
            .width(88.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("recent_card_${track.id}"),
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .size(86.dp)
                .border(
                    width = if (isActive) 2.dp else 1.dp,
                    color = if (isActive) cs.primary else cs.secondary.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(14.dp),
                ),
        ) {
            AlbumArtwork(
                track = track,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 14.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = if (isActive) cs.primary else cs.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TrackRowItem(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    playlists: List<Playlist>,
    onClick: () -> Unit,
    onAddToPlaylist: (Playlist) -> Unit,
    onEditTrack: (() -> Unit)? = null,
    trailingRemoveAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("track_row_${track.id}"),
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) {
            cs.primary.copy(alpha = if (isDark) 0.24f else 0.14f)
        } else {
            cs.surfaceVariant.copy(alpha = if (isDark) 0.50f else 0.88f)
        },
        border = BorderStroke(
            1.dp,
            if (isCurrent) cs.primary.copy(alpha = 0.65f) else cs.secondary.copy(alpha = 0.18f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(46.dp)) {
                AlbumArtwork(track = track, modifier = Modifier.fillMaxSize(), cornerRadius = 12.dp)
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MidnightNavy.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = TextPrimaryWhite,
                            modifier = Modifier.size(22.dp),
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
                Text(
                    text = "${track.artist} • ${track.formatLabel} • ${formatDuration(track.durationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                    if (onEditTrack != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit_track), color = cs.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = cs.secondary) },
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
    recentTracks: List<Track>,
    playlists: List<Playlist>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onAddTrackToPlaylist: (Playlist, Track) -> Unit,
    onEditTrack: (Track) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    var selectedFolder by remember(category) { mutableStateOf<String?>(null) }
    var allSongsFilter by remember(category) { mutableStateOf(AllSongsTypeFilter.ALL) }

    val activeFolder = selectedFolder
    if (category == LibraryCategoryFilter.FOLDERS && activeFolder != null) {
        BackHandler { selectedFolder = null }
    }

    val titleText = when {
        category == LibraryCategoryFilter.FOLDERS && activeFolder != null -> activeFolder
        category == LibraryCategoryFilter.ALL_SONGS -> stringResource(R.string.category_all_songs)
        category == LibraryCategoryFilter.ARTISTS -> stringResource(R.string.category_artists)
        category == LibraryCategoryFilter.ALBUMS -> stringResource(R.string.category_albums)
        category == LibraryCategoryFilter.GENRES -> stringResource(R.string.category_genres)
        category == LibraryCategoryFilter.FOLDERS -> stringResource(R.string.category_folders)
        category == LibraryCategoryFilter.RECORDINGS -> stringResource(R.string.category_recordings)
        else -> stringResource(R.string.section_recently_played)
    }

    val groupedFolders = remember(tracks) {
        tracks.groupBy { it.folderName.ifBlank { "Music" } }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { it.key to it.value }
    }

    val displayTracks = remember(category, tracks, recentTracks, selectedFolder, allSongsFilter) {
        when (category) {
            LibraryCategoryFilter.RECENTLY_PLAYED -> recentTracks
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
                        selectedFolder = null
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
                modifier = Modifier.padding(end = 12.dp),
            )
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
                        color = if (selected) cs.primary else cs.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(
                            1.dp,
                            if (selected) cs.primary else cs.outline.copy(alpha = 0.45f),
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { allSongsFilter = filterOpt },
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(groupedFolders, key = { it.first }) { (folderName, folderTracks) ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedFolder = folderName }
                            .testTag("folder_row_$folderName"),
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.90f),
                        border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.22f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = cs.secondary,
                                modifier = Modifier.size(30.dp),
                            )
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
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(displayTracks, key = { it.id }) { track ->
                    TrackRowItem(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        isPlaying = isPlaying && track.id == currentTrackId,
                        playlists = playlists,
                        onClick = { onPlayTrack(track, displayTracks) },
                        onAddToPlaylist = { pl -> onAddTrackToPlaylist(pl, track) },
                        onEditTrack = { onEditTrack(track) },
                    )
                }
            }
        }
    }
}

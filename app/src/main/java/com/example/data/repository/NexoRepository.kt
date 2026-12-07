package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.data.backup.BackupRestoreSummary
import com.example.data.backup.NexoBackupManager
import com.example.data.local.CustomEqPresetEntity
import com.example.data.local.DiscoveryFeature
import com.example.data.local.FavoriteTrackEntity
import com.example.data.local.ListeningSummaryRow
import com.example.data.local.NexoDatabase
import com.example.data.local.OnboardingDiscoveryState
import com.example.data.local.PlaybackSnapshot
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.PreferencesRepository
import com.example.data.local.RecentlyPlayedEntity
import com.example.data.local.TrackLyricsEntity
import com.example.data.local.TrackMetadataOverrideEntity
import com.example.data.local.TrackPlayStatsEntity
import com.example.data.local.UserSettingsData
import com.example.data.model.AppThemeMode
import com.example.data.model.AudioFormats
import com.example.data.model.AudioQualityOption
import com.example.data.model.EqPreset
import com.example.data.model.EqualizerState
import com.example.data.model.LibrarySortOption
import com.example.data.model.Playlist
import com.example.data.model.PlaylistArtworkType
import com.example.data.model.RepeatOption
import com.example.data.model.ReverbPresetOption
import com.example.data.model.Track
import com.example.data.model.parseEnumOrDefault
import com.example.data.model.parseEqBandsCsv
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class NexoRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db = NexoDatabase.getInstance(appContext)
    private val prefs = PreferencesRepository(appContext)
    private val libraryRepo = MusicLibraryRepository(appContext)
    private val backupManager = NexoBackupManager(appContext, db)

    private val deviceTracksFlow = MutableStateFlow<List<Track>>(emptyList())
    private val externalSessionTracksFlow = MutableStateFlow<List<Track>>(emptyList())

    val settingsFlow: Flow<UserSettingsData> = prefs.settingsFlow
    val equalizerFlow: Flow<EqualizerState> = prefs.equalizerFlow
    val onboardingDiscoveryFlow: Flow<OnboardingDiscoveryState> = prefs.onboardingDiscoveryFlow
    val favoriteTrackIdsFlow: Flow<List<String>> = db.favoriteTrackDao().observeFavoriteIds()
    val trackPlayStatsFlow: Flow<List<TrackPlayStatsEntity>> = db.trackPlayStatsDao().observeStats()
    val listeningSummaryFlow: Flow<ListeningSummaryRow> = db.trackPlayStatsDao().observeSummary()

    val allTracksFlow: Flow<List<Track>> = combine(
        deviceTracksFlow,
        db.importedTrackDao().observeImportedTracks(),
        externalSessionTracksFlow,
        db.trackMetadataOverrideDao().observeOverrides(),
    ) { deviceTracks, importedEntities, externalTracks, overrides ->
        val overrideMap = overrides.associateBy { it.trackId }
        val imported = importedEntities.map { e ->
            val format = if (e.formatLabel.isNotBlank() && e.formatLabel != "AUDIO") {
                e.formatLabel
            } else {
                AudioFormats.resolveFormatLabel(e.mimeType, e.uriString)
            }
            val isRec = AudioFormats.isLikelyRecording(e.uriString, e.title, 0, e.mimeType)
            Track(
                id = e.id,
                title = e.title,
                artist = e.artist,
                album = e.album,
                genre = e.genre,
                durationMs = e.durationMs,
                uriString = e.uriString,
                artworkResName = "img_album_vinyl_night",
                isBuiltInSample = false,
                dateAddedSec = e.addedAt / 1000L,
                mimeType = e.mimeType,
                formatLabel = format,
                folderName = "Imported",
                relativePath = "Imported",
                isRecording = isRec,
            )
        }
        val builtIn = libraryRepo.builtInTracks()
        // Prioritize real device + imported + external tracks, keeping built-in offline ambient tracks available
        (deviceTracks + imported + externalTracks + builtIn)
            .distinctBy { it.id }
            .map { track ->
                val ov = overrideMap[track.id] ?: return@map track
                track.copy(
                    title = ov.customTitle?.takeIf { it.isNotBlank() } ?: track.title,
                    artist = ov.customArtist?.takeIf { it.isNotBlank() } ?: track.artist,
                    album = ov.customAlbum?.takeIf { it.isNotBlank() } ?: track.album,
                    artworkUri = ov.customArtworkUri?.takeIf { it.isNotBlank() } ?: track.artworkUri,
                )
            }
    }.flowOn(Dispatchers.Default)

    val playlistsFlow: Flow<List<Playlist>> = db.playlistDao().observePlaylistsWithCounts().map { rows ->
        rows.map { r ->
            Playlist(
                id = r.id,
                name = r.name,
                artworkType = parseEnumOrDefault(r.artworkType, PlaylistArtworkType.MOON_PURPLE),
                trackCount = r.trackCount,
                isBuiltIn = r.isBuiltIn,
            )
        }
    }.flowOn(Dispatchers.Default)

    val recentTrackIdsFlow: Flow<List<String>> = db.recentlyPlayedDao().observeRecentTrackIds()

    val customEqPresetsFlow: Flow<List<EqPreset>> = db.customEqPresetDao().observeCustomPresets().map { list ->
        list.map { e ->
            EqPreset(
                id = "custom_${e.id}",
                name = e.name,
                bandLevelsMb = parseEqBandsCsv(e.bandsCsv),
                isCustom = true,
                customDbId = e.id,
                bassBoostStrength = e.bassBoostStrength,
                virtualizerStrength = e.virtualizerStrength,
                reverbPreset = parseEnumOrDefault(e.reverbPresetName, ReverbPresetOption.NONE),
            )
        }
    }.flowOn(Dispatchers.Default)

    fun observePlaylistTrackIds(playlistId: Long): Flow<List<String>> =
        db.playlistDao().observeTrackIdsForPlaylist(playlistId)

    suspend fun refreshDeviceAudio() {
        deviceTracksFlow.value = libraryRepo.scanDeviceAudio()
    }

    suspend fun importAudioUris(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var added = 0
        for (uri in uris) {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val meta = libraryRepo.extractMetadataFromUri(uri)
            if (meta != null) {
                db.importedTrackDao().insertImported(meta)
                added++
            }
        }
        added
    }

    suspend fun openExternalAudioUri(uri: Uri): Track? = withContext(Dispatchers.IO) {
        val persisted = runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            true
        }.getOrDefault(false)

        if (persisted) {
            val meta = libraryRepo.extractMetadataFromUri(uri)
            if (meta != null) {
                db.importedTrackDao().insertImported(meta)
            }
        }

        val track = libraryRepo.buildExternalTrack(uri) ?: return@withContext null
        val current = externalSessionTracksFlow.value
        if (current.none { it.id == track.id }) {
            externalSessionTracksFlow.value = listOf(track) + current
        }
        track
    }

    suspend fun saveCustomTrackMetadata(
        trackId: String,
        title: String,
        artist: String,
        album: String,
        pickedCoverUri: Uri?,
        keepExistingArtworkUri: String?,
        resetCover: Boolean,
    ) = withContext(Dispatchers.IO) {
        val resolvedArtwork = when {
            resetCover -> {
                deleteLocalCoverFile(trackId)
                null
            }
            pickedCoverUri != null -> {
                deleteLocalCoverFile(trackId)
                saveCoverImageToInternalStorage(trackId, pickedCoverUri)
            }
            else -> keepExistingArtworkUri
        }
        db.trackMetadataOverrideDao().upsertOverride(
            TrackMetadataOverrideEntity(
                trackId = trackId,
                customTitle = title.trim().takeIf { it.isNotBlank() },
                customArtist = artist.trim().takeIf { it.isNotBlank() },
                customAlbum = album.trim().takeIf { it.isNotBlank() },
                customArtworkUri = resolvedArtwork,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun resetTrackMetadata(trackId: String) = withContext(Dispatchers.IO) {
        deleteLocalCoverFile(trackId)
        db.trackMetadataOverrideDao().deleteOverride(trackId)
    }

    private suspend fun saveCoverImageToInternalStorage(trackId: String, sourceUri: Uri): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = customCoversDir().apply { mkdirs() }
                val destFile = File(dir, "${safeTrackFilePrefix(trackId)}_${System.currentTimeMillis()}.jpg")
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                appContext.contentResolver.openInputStream(sourceUri)?.use { s ->
                    BitmapFactory.decodeStream(s, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                var sampleSize = 1
                while (bounds.outWidth / sampleSize > 1024 || bounds.outHeight / sampleSize > 1024) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bitmap = appContext.contentResolver.openInputStream(sourceUri)?.use { s ->
                    BitmapFactory.decodeStream(s, null, opts)
                } ?: return@withContext null
                destFile.outputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                bitmap.recycle()
                Uri.fromFile(destFile).toString()
            }.getOrNull()
        }

    private fun deleteLocalCoverFile(trackId: String) {
        runCatching {
            val prefix = safeTrackFilePrefix(trackId)
            customCoversDir().listFiles()?.filter { it.name.startsWith(prefix) }?.forEach { it.delete() }
        }
    }

    private fun customCoversDir(): File = File(appContext.filesDir, "custom_covers")

    private fun safeTrackFilePrefix(trackId: String): String =
        trackId.replace(SAFE_FILENAME_REGEX, "_")

    suspend fun isTrackPlayable(track: Track): Boolean = withContext(Dispatchers.IO) {
        libraryRepo.isUriReadable(track.uriString)
    }

    suspend fun recordRecentlyPlayed(trackId: String) {
        val now = System.currentTimeMillis()
        db.recentlyPlayedDao().recordPlayed(RecentlyPlayedEntity(trackId, now))
        val existing = db.trackPlayStatsDao().getById(trackId)
        db.trackPlayStatsDao().upsert(
            TrackPlayStatsEntity(
                trackId = trackId,
                playCount = (existing?.playCount ?: 0) + 1,
                totalListenMs = existing?.totalListenMs ?: 0L,
                lastPlayedAt = now,
                lastPositionMs = existing?.lastPositionMs ?: 0L,
            )
        )
    }

    suspend fun addListenDuration(trackId: String, deltaMs: Long) {
        if (trackId.isBlank() || deltaMs <= 0L) return
        val now = System.currentTimeMillis()
        val existing = db.trackPlayStatsDao().getById(trackId)
        db.trackPlayStatsDao().upsert(
            TrackPlayStatsEntity(
                trackId = trackId,
                playCount = existing?.playCount ?: 1,
                totalListenMs = (existing?.totalListenMs ?: 0L) + deltaMs,
                lastPlayedAt = now,
                lastPositionMs = existing?.lastPositionMs ?: 0L,
            )
        )
    }

    suspend fun saveTrackLastPosition(trackId: String, positionMs: Long) {
        if (trackId.isBlank()) return
        val now = System.currentTimeMillis()
        val cleanPos = positionMs.coerceAtLeast(0L)
        val updated = db.trackPlayStatsDao().updateLastPosition(trackId, cleanPos, now)
        if (updated == 0) {
            db.trackPlayStatsDao().upsert(
                TrackPlayStatsEntity(
                    trackId = trackId,
                    playCount = 0,
                    totalListenMs = 0L,
                    lastPlayedAt = now,
                    lastPositionMs = cleanPos,
                )
            )
        }
    }

    suspend fun getTrackLastPosition(trackId: String): Long {
        if (trackId.isBlank()) return 0L
        return db.trackPlayStatsDao().getById(trackId)?.lastPositionMs ?: 0L
    }

    suspend fun toggleFavorite(trackId: String): Boolean {
        val dao = db.favoriteTrackDao()
        return if (dao.isFavorite(trackId)) {
            dao.removeFavorite(trackId)
            false
        } else {
            dao.addFavorite(FavoriteTrackEntity(trackId = trackId))
            true
        }
    }

    fun observeSavedLyrics(trackId: String): Flow<TrackLyricsEntity?> =
        db.trackLyricsDao().observeLyrics(trackId)

    suspend fun getSavedLyrics(trackId: String): String? =
        db.trackLyricsDao().getLyrics(trackId)?.rawLrc

    suspend fun saveCustomLyrics(trackId: String, rawLrc: String) {
        db.trackLyricsDao().upsertLyrics(TrackLyricsEntity(trackId = trackId, rawLrc = rawLrc))
    }

    suspend fun clearCustomLyrics(trackId: String) {
        db.trackLyricsDao().deleteLyrics(trackId)
    }

    suspend fun exportBackup(uri: Uri, tracks: List<Track>): Result<BackupRestoreSummary> =
        backupManager.exportToUri(uri, tracks)

    suspend fun importBackup(uri: Uri, tracks: List<Track>): Result<BackupRestoreSummary> =
        backupManager.importFromUri(uri, tracks)

    suspend fun createPlaylist(name: String, artworkType: PlaylistArtworkType): Long {
        return db.playlistDao().insertPlaylist(
            PlaylistEntity(name = name.trim(), artworkType = artworkType.name, isBuiltIn = false)
        )
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        if (newName.isNotBlank()) {
            db.playlistDao().renamePlaylist(playlistId, newName.trim())
        }
    }

    suspend fun deletePlaylist(playlistId: Long) {
        db.playlistDao().clearPlaylistTracks(playlistId)
        db.playlistDao().deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        db.playlistDao().addTrackToPlaylist(PlaylistTrackCrossRef(playlistId, trackId))
    }

    suspend fun addTracksToPlaylist(playlistId: Long, trackIds: Collection<String>) {
        trackIds.forEach { trackId ->
            db.playlistDao().addTrackToPlaylist(PlaylistTrackCrossRef(playlistId, trackId))
        }
    }

    suspend fun addFavorites(trackIds: Collection<String>) {
        val now = System.currentTimeMillis()
        trackIds.forEach { trackId ->
            db.favoriteTrackDao().addFavorite(FavoriteTrackEntity(trackId = trackId, favoritedAt = now))
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        db.playlistDao().removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun saveCustomEqPreset(name: String, state: EqualizerState, overwriteId: Long = 0L): Long {
        return db.customEqPresetDao().upsertPreset(
            CustomEqPresetEntity(
                id = overwriteId,
                name = name.trim(),
                bandsCsv = state.bandLevelsMb.joinToString(","),
                bassBoostStrength = state.bassBoostStrength,
                virtualizerStrength = state.virtualizerStrength,
                reverbPresetName = state.reverbPreset.name,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun renameCustomEqPreset(id: Long, newName: String) {
        if (newName.isNotBlank()) {
            db.customEqPresetDao().renamePreset(id, newName.trim())
        }
    }

    suspend fun deleteCustomEqPreset(id: Long) {
        db.customEqPresetDao().deletePreset(id)
    }

    suspend fun resetCustomEqPresets() {
        db.customEqPresetDao().clearAll()
    }

    suspend fun setShuffle(enabled: Boolean) = prefs.setShuffle(enabled)
    suspend fun setRepeat(option: RepeatOption) = prefs.setRepeat(option)
    suspend fun setAudioQuality(option: AudioQualityOption) = prefs.setAudioQuality(option)
    suspend fun setThemeMode(mode: AppThemeMode) = prefs.setThemeMode(mode)
    suspend fun setUiBrightness(value: Float) = prefs.setUiBrightness(value)
    suspend fun setPlayerBrightness(value: Float) = prefs.setPlayerBrightness(value)
    suspend fun setLanguageTag(tag: String) = prefs.setLanguageTag(tag)
    suspend fun markFirstLaunchSuggestionShown() = prefs.markFirstLaunchSuggestionShown()
    suspend fun setAutoSkipOnError(enabled: Boolean) = prefs.setAutoSkipOnError(enabled)
    suspend fun setAutoUpdateEnabled(enabled: Boolean) = prefs.setAutoUpdateEnabled(enabled)
    suspend fun setIncludeBetaUpdates(enabled: Boolean) = prefs.setIncludeBetaUpdates(enabled)
    suspend fun setSkippedUpdateTag(tag: String) = prefs.setSkippedUpdateTag(tag)
    suspend fun setCrossfadeSeconds(seconds: Int) = prefs.setCrossfadeSeconds(seconds)
    suspend fun setGaplessEnabled(enabled: Boolean) = prefs.setGaplessEnabled(enabled)
    suspend fun setReplayGainEnabled(enabled: Boolean) = prefs.setReplayGainEnabled(enabled)
    suspend fun setWaveformSeekbarEnabled(enabled: Boolean) = prefs.setWaveformSeekbarEnabled(enabled)
    suspend fun setLibrarySortOption(option: LibrarySortOption) = prefs.setLibrarySortOption(option)
    suspend fun setMinTrackDurationSec(seconds: Int) = prefs.setMinTrackDurationSec(seconds)
    suspend fun excludeFolder(folderName: String) = prefs.excludeFolder(folderName)
    suspend fun unhideFolder(folderName: String) = prefs.unhideFolder(folderName)
    suspend fun setPauseOnHeadsetDisconnect(enabled: Boolean) = prefs.setPauseOnHeadsetDisconnect(enabled)
    suspend fun setAutoPlayOnHeadsetConnect(enabled: Boolean) = prefs.setAutoPlayOnHeadsetConnect(enabled)
    suspend fun setRememberLongTrackPosition(enabled: Boolean) = prefs.setRememberLongTrackPosition(enabled)
    suspend fun setVisualizerEnabled(enabled: Boolean) = prefs.setVisualizerEnabled(enabled)
    suspend fun saveEqualizerState(state: EqualizerState) = prefs.saveEqualizerState(state)
    suspend fun getPlaybackSnapshot(): PlaybackSnapshot = prefs.getPlaybackSnapshot()
    suspend fun savePlaybackSnapshot(trackId: String?, positionMs: Long, queueIds: List<String>) =
        prefs.savePlaybackSnapshot(trackId, positionMs, queueIds)

    suspend fun completeOnboarding() = prefs.completeOnboarding()
    suspend fun markFeatureDiscovered(feature: DiscoveryFeature) = prefs.markFeatureDiscovered(feature)
    suspend fun skipAllOnboardingAndDiscovery() = prefs.skipAllOnboardingAndDiscovery()

    companion object {
        private val SAFE_FILENAME_REGEX = Regex("[^a-zA-Z0-9._-]")
    }
}

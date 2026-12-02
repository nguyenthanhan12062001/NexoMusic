package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.CustomEqPresetEntity
import com.example.data.local.DiscoveryFeature
import com.example.data.local.NexoDatabase
import com.example.data.local.OnboardingDiscoveryState
import com.example.data.local.PlaybackSnapshot
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.PreferencesRepository
import com.example.data.local.RecentlyPlayedEntity
import com.example.data.local.UserSettingsData
import com.example.data.model.AppThemeMode
import com.example.data.model.AudioFormats
import com.example.data.model.AudioQualityOption
import com.example.data.model.EqPreset
import com.example.data.model.EqualizerState
import com.example.data.model.Playlist
import com.example.data.model.PlaylistArtworkType
import com.example.data.model.RepeatOption
import com.example.data.model.ReverbPresetOption
import com.example.data.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class NexoRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db = NexoDatabase.getInstance(appContext)
    private val prefs = PreferencesRepository(appContext)
    private val libraryRepo = MusicLibraryRepository(appContext)

    private val deviceTracksFlow = MutableStateFlow<List<Track>>(emptyList())

    val settingsFlow: Flow<UserSettingsData> = prefs.settingsFlow
    val equalizerFlow: Flow<EqualizerState> = prefs.equalizerFlow
    val onboardingDiscoveryFlow: Flow<OnboardingDiscoveryState> = prefs.onboardingDiscoveryFlow

    val allTracksFlow: Flow<List<Track>> = combine(
        deviceTracksFlow,
        db.importedTrackDao().observeImportedTracks(),
    ) { deviceTracks, importedEntities ->
        val imported = importedEntities.map { e ->
            val format = if (e.formatLabel.isNotBlank() && e.formatLabel != "AUDIO") {
                e.formatLabel
            } else {
                AudioFormats.resolveFormatLabel(e.mimeType, e.uriString)
            }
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
            )
        }
        val builtIn = libraryRepo.builtInTracks()
        // Prioritize real device + imported tracks, keeping built-in offline ambient tracks available
        (deviceTracks + imported + builtIn).distinctBy { it.id }
    }

    val playlistsFlow: Flow<List<Playlist>> = db.playlistDao().observePlaylistsWithCounts().map { rows ->
        rows.map { r ->
            Playlist(
                id = r.id,
                name = r.name,
                artworkType = runCatching { PlaylistArtworkType.valueOf(r.artworkType) }
                    .getOrDefault(PlaylistArtworkType.MOON_PURPLE),
                trackCount = r.trackCount,
                isBuiltIn = r.isBuiltIn,
            )
        }
    }

    val recentTrackIdsFlow: Flow<List<String>> = db.recentlyPlayedDao().observeRecentTrackIds()

    val customEqPresetsFlow: Flow<List<EqPreset>> = db.customEqPresetDao().observeCustomPresets().map { list ->
        list.map { e ->
            val bands = e.bandsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }
                .takeIf { it.size == 10 } ?: List(10) { 0 }
            EqPreset(
                id = "custom_${e.id}",
                name = e.name,
                bandLevelsMb = bands,
                isCustom = true,
                customDbId = e.id,
                bassBoostStrength = e.bassBoostStrength,
                virtualizerStrength = e.virtualizerStrength,
                reverbPreset = runCatching { ReverbPresetOption.valueOf(e.reverbPresetName) }
                    .getOrDefault(ReverbPresetOption.NONE),
            )
        }
    }

    fun observePlaylistTrackIds(playlistId: Long): Flow<List<String>> =
        db.playlistDao().observeTrackIdsForPlaylist(playlistId)

    suspend fun refreshDeviceAudio() {
        deviceTracksFlow.value = libraryRepo.scanDeviceAudio()
    }

    suspend fun importAudioUris(uris: List<Uri>): Int {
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
        return added
    }

    fun isTrackPlayable(track: Track): Boolean = libraryRepo.isUriReadable(track.uriString)

    suspend fun recordRecentlyPlayed(trackId: String) {
        db.recentlyPlayedDao().recordPlayed(RecentlyPlayedEntity(trackId, System.currentTimeMillis()))
    }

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
    suspend fun saveEqualizerState(state: EqualizerState) = prefs.saveEqualizerState(state)
    suspend fun getPlaybackSnapshot(): PlaybackSnapshot = prefs.getPlaybackSnapshot()
    suspend fun savePlaybackSnapshot(trackId: String?, positionMs: Long, queueIds: List<String>) =
        prefs.savePlaybackSnapshot(trackId, positionMs, queueIds)

    suspend fun completeOnboarding() = prefs.completeOnboarding()
    suspend fun markFeatureDiscovered(feature: DiscoveryFeature) = prefs.markFeatureDiscovered(feature)
    suspend fun skipAllOnboardingAndDiscovery() = prefs.skipAllOnboardingAndDiscovery()
}

package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.local.CustomEqPresetEntity
import com.example.data.local.FavoriteTrackEntity
import com.example.data.local.NexoDatabase
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.TrackLyricsEntity
import com.example.data.local.TrackMetadataOverrideEntity
import com.example.data.model.PlaylistArtworkType
import com.example.data.model.Track
import com.example.data.model.parseEnumOrDefault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupRestoreSummary(
    val playlistsRestored: Int,
    val favoritesRestored: Int,
    val eqPresetsRestored: Int,
    val lyricsRestored: Int,
    val metadataOverridesRestored: Int,
)

data class BackupPlaylistSnapshot(
    val name: String,
    val artworkType: String,
    val isBuiltIn: Boolean,
    val trackRefs: List<BackupTrackRef>,
)

data class BackupTrackRef(
    val trackId: String,
    val title: String,
    val artist: String,
    val uriString: String,
)

class NexoBackupManager(
    private val context: Context,
    private val db: NexoDatabase,
) {
    suspend fun exportToUri(uri: Uri, currentTracks: List<Track>): Result<BackupRestoreSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trackById = currentTracks.associateBy { it.id }
                val playlists = db.playlistDao().observePlaylistsWithCounts().first()
                val favoriteIds = db.favoriteTrackDao().observeFavoriteIds().first()
                val eqPresets = db.customEqPresetDao().observeCustomPresets().first()
                val overrides = db.trackMetadataOverrideDao().getAllOverrides()
                val lyrics = db.trackLyricsDao().getAllLyrics()

                val root = JSONObject().apply {
                    put("schemaVersion", 1)
                    put("exportedAt", System.currentTimeMillis())

                    val plArray = JSONArray()
                    playlists.forEach { pl ->
                        val trackIds = db.playlistDao().observeTrackIdsForPlaylist(pl.id).first()
                        val tracksArr = JSONArray()
                        trackIds.forEach { tid ->
                            val t = trackById[tid]
                            tracksArr.put(
                                JSONObject().apply {
                                    put("trackId", tid)
                                    put("title", t?.title.orEmpty())
                                    put("artist", t?.artist.orEmpty())
                                    put("uriString", t?.uriString.orEmpty())
                                }
                            )
                        }
                        plArray.put(
                            JSONObject().apply {
                                put("name", pl.name)
                                put("artworkType", pl.artworkType)
                                put("isBuiltIn", pl.isBuiltIn)
                                put("tracks", tracksArr)
                            }
                        )
                    }
                    put("playlists", plArray)

                    val favArray = JSONArray()
                    favoriteIds.forEach { favArray.put(it) }
                    put("favorites", favArray)

                    val eqArray = JSONArray()
                    eqPresets.forEach { preset ->
                        eqArray.put(
                            JSONObject().apply {
                                put("name", preset.name)
                                put("bandsCsv", preset.bandsCsv)
                                put("bassBoostStrength", preset.bassBoostStrength)
                                put("virtualizerStrength", preset.virtualizerStrength)
                                put("reverbPresetName", preset.reverbPresetName)
                            }
                        )
                    }
                    put("eqPresets", eqArray)

                    val overrideArray = JSONArray()
                    overrides.forEach { ov ->
                        overrideArray.put(
                            JSONObject().apply {
                                put("trackId", ov.trackId)
                                put("customTitle", ov.customTitle)
                                put("customArtist", ov.customArtist)
                                put("customAlbum", ov.customAlbum)
                            }
                        )
                    }
                    put("metadataOverrides", overrideArray)

                    val lyricsArray = JSONArray()
                    lyrics.forEach { l ->
                        lyricsArray.put(
                            JSONObject().apply {
                                put("trackId", l.trackId)
                                put("rawLrc", l.rawLrc)
                            }
                        )
                    }
                    put("lyrics", lyricsArray)
                }

                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(root.toString(2).toByteArray(Charsets.UTF_8))
                } ?: error("Cannot open output stream for backup file")

                BackupRestoreSummary(
                    playlistsRestored = playlists.size,
                    favoritesRestored = favoriteIds.size,
                    eqPresetsRestored = eqPresets.size,
                    lyricsRestored = lyrics.size,
                    metadataOverridesRestored = overrides.size,
                )
            }
        }

    suspend fun importFromUri(uri: Uri, currentTracks: List<Track>): Result<BackupRestoreSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jsonText = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: error("Cannot read backup file")

                val root = JSONObject(jsonText)
                val byId = currentTracks.associateBy { it.id }
                val byUri = currentTracks.associateBy { it.uriString }
                val byTitleArtist = currentTracks.associateBy {
                    "${it.title.lowercase().trim()}|${it.artist.lowercase().trim()}"
                }

                fun resolveTrackId(rawId: String, uriStr: String, title: String, artist: String): String {
                    if (byId.containsKey(rawId)) return rawId
                    if (uriStr.isNotBlank()) byUri[uriStr]?.let { return it.id }
                    if (title.isNotBlank()) {
                        byTitleArtist["${title.lowercase().trim()}|${artist.lowercase().trim()}"]
                            ?.let { return it.id }
                    }
                    return rawId
                }

                var playlistsCount = 0
                val existingPlaylists = db.playlistDao().observePlaylistsWithCounts().first()
                val plArray = root.optJSONArray("playlists") ?: JSONArray()
                for (i in 0 until plArray.length()) {
                    val obj = plArray.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    val artwork = parseEnumOrDefault(
                        obj.optString("artworkType", ""),
                        PlaylistArtworkType.MOON_PURPLE,
                    )
                    val existing = existingPlaylists.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    val targetPlaylistId = existing?.id ?: db.playlistDao().insertPlaylist(
                        PlaylistEntity(
                            name = name,
                            artworkType = artwork.name,
                            isBuiltIn = obj.optBoolean("isBuiltIn", false),
                        )
                    )
                    val tracksArr = obj.optJSONArray("tracks") ?: JSONArray()
                    for (j in 0 until tracksArr.length()) {
                        val tObj = tracksArr.optJSONObject(j) ?: continue
                        val resolvedId = resolveTrackId(
                            rawId = tObj.optString("trackId", ""),
                            uriStr = tObj.optString("uriString", ""),
                            title = tObj.optString("title", ""),
                            artist = tObj.optString("artist", ""),
                        )
                        if (resolvedId.isNotBlank()) {
                            db.playlistDao().addTrackToPlaylist(
                                PlaylistTrackCrossRef(playlistId = targetPlaylistId, trackId = resolvedId)
                            )
                        }
                    }
                    playlistsCount++
                }

                var favCount = 0
                val favArr = root.optJSONArray("favorites") ?: JSONArray()
                for (i in 0 until favArr.length()) {
                    val id = favArr.optString(i, "").trim()
                    if (id.isNotEmpty()) {
                        db.favoriteTrackDao().addFavorite(FavoriteTrackEntity(trackId = id))
                        favCount++
                    }
                }

                var eqCount = 0
                val existingEqNames = db.customEqPresetDao().observeCustomPresets().first()
                    .map { it.name.lowercase() }
                    .toMutableSet()
                val eqArr = root.optJSONArray("eqPresets") ?: JSONArray()
                for (i in 0 until eqArr.length()) {
                    val obj = eqArr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    if (name.isEmpty() || existingEqNames.contains(name.lowercase())) continue
                    existingEqNames.add(name.lowercase())
                    db.customEqPresetDao().upsertPreset(
                        CustomEqPresetEntity(
                            name = name,
                            bandsCsv = obj.optString("bandsCsv", "0,0,0,0,0,0,0,0,0,0"),
                            bassBoostStrength = obj.optInt("bassBoostStrength", 0).coerceIn(0, 900),
                            virtualizerStrength = obj.optInt("virtualizerStrength", 0).coerceIn(0, 1000),
                            reverbPresetName = obj.optString("reverbPresetName", "NONE"),
                        )
                    )
                    eqCount++
                }

                var overridesCount = 0
                val ovArr = root.optJSONArray("metadataOverrides") ?: JSONArray()
                for (i in 0 until ovArr.length()) {
                    val obj = ovArr.optJSONObject(i) ?: continue
                    val tid = obj.optString("trackId", "").trim()
                    if (tid.isEmpty()) continue
                    db.trackMetadataOverrideDao().upsertOverride(
                        TrackMetadataOverrideEntity(
                            trackId = tid,
                            customTitle = obj.optString("customTitle", "").takeIf { it.isNotBlank() },
                            customArtist = obj.optString("customArtist", "").takeIf { it.isNotBlank() },
                            customAlbum = obj.optString("customAlbum", "").takeIf { it.isNotBlank() },
                        )
                    )
                    overridesCount++
                }

                var lyricsCount = 0
                val lyrArr = root.optJSONArray("lyrics") ?: JSONArray()
                for (i in 0 until lyrArr.length()) {
                    val obj = lyrArr.optJSONObject(i) ?: continue
                    val tid = obj.optString("trackId", "").trim()
                    val rawLrc = obj.optString("rawLrc", "")
                    if (tid.isNotEmpty() && rawLrc.isNotBlank()) {
                        db.trackLyricsDao().upsertLyrics(TrackLyricsEntity(trackId = tid, rawLrc = rawLrc))
                        lyricsCount++
                    }
                }

                BackupRestoreSummary(
                    playlistsRestored = playlistsCount,
                    favoritesRestored = favCount,
                    eqPresetsRestored = eqCount,
                    lyricsRestored = lyricsCount,
                    metadataOverridesRestored = overridesCount,
                )
            }
        }
}

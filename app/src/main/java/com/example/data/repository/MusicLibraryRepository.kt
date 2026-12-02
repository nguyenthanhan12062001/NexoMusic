package com.example.data.repository

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.R
import com.example.data.local.ImportedTrackEntity
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MusicLibraryRepository(private val context: Context) {

    fun builtInTracks(): List<Track> = listOf(
        Track(
            id = "sample_better_days",
            title = "Better Days",
            artist = "Unknown Artist",
            album = "Twilight Sessions",
            genre = "Lo-Fi Chill",
            durationMs = 32_000L,
            uriString = rawUri(R.raw.track_better_days),
            artworkResName = "img_album_cat_headphones",
            isBuiltInSample = true,
            dateAddedSec = 4L,
        ),
        Track(
            id = "sample_sakura_twilight",
            title = "Sakura Twilight",
            artist = "Nexo Soundscape",
            album = "Violet Horizon",
            genre = "Anime Ambient",
            durationMs = 30_000L,
            uriString = rawUri(R.raw.track_sakura_twilight),
            artworkResName = "img_album_sunset_flowers",
            isBuiltInSample = true,
            dateAddedSec = 3L,
        ),
        Track(
            id = "sample_midnight_vinyl",
            title = "Midnight Vinyl",
            artist = "Luna Echo",
            album = "Velvet Night",
            genre = "Synthwave",
            durationMs = 28_000L,
            uriString = rawUri(R.raw.track_midnight_vinyl),
            artworkResName = "img_album_vinyl_night",
            isBuiltInSample = true,
            dateAddedSec = 2L,
        ),
        Track(
            id = "sample_starry_meadow",
            title = "Starry Meadow",
            artist = "Astral Cat",
            album = "Moonlit Notes",
            genre = "Dream Pop",
            durationMs = 30_000L,
            uriString = rawUri(R.raw.track_starry_meadow),
            artworkResName = "img_album_cat_twilight",
            isBuiltInSample = true,
            dateAddedSec = 1L,
        ),
    )

    private fun rawUri(resId: Int): String =
        "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/$resId"

    suspend fun scanDeviceAudio(): List<Track> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 2000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                val artworkPool = listOf(
                    "img_album_cat_headphones",
                    "img_album_sunset_flowers",
                    "img_album_vinyl_night",
                    "img_album_cat_twilight",
                )

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Untitled Track"
                    val rawArtist = cursor.getString(artistCol)
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") {
                        "Unknown Artist"
                    } else rawArtist
                    val album = cursor.getString(albumCol)?.takeIf { it.isNotBlank() } ?: "Single"
                    val albumId = cursor.getLong(albumIdCol)
                    val duration = cursor.getLong(durationCol).coerceAtLeast(1000L)
                    val dateAdded = cursor.getLong(dateCol)

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )
                    val albumArtUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId,
                    )

                    result.add(
                        Track(
                            id = "ms_$id",
                            title = title,
                            artist = artist,
                            album = album,
                            genre = "Offline MP3",
                            durationMs = duration,
                            uriString = contentUri.toString(),
                            artworkResName = artworkPool[(id % artworkPool.size).toInt()],
                            artworkUri = albumArtUri.toString(),
                            isBuiltInSample = false,
                            dateAddedSec = dateAdded,
                        )
                    )
                }
            }
        }
        result
    }

    suspend fun extractMetadataFromUri(uri: Uri): ImportedTrackEntity? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        return@withContext try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: queryDisplayName(uri)
                ?: "Imported Audio"
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: "Unknown Artist"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }
                ?: "Imported"
            val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                ?.takeIf { it.isNotBlank() }
                ?: "Offline Audio"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(1000L)
                ?: 180_000L
            ImportedTrackEntity(
                id = "imp_${uri.toString().hashCode().toUInt()}",
                title = title,
                artist = artist,
                album = album,
                genre = genre,
                durationMs = durationMs,
                uriString = uri.toString(),
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.substringBeforeLast('.')
                    } else null
                }
        }.getOrNull()
    }

    fun isUriReadable(uriString: String): Boolean {
        val uri = Uri.parse(uriString)
        if (uri.scheme == ContentResolver.SCHEME_ANDROID_RESOURCE) return true
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }
}

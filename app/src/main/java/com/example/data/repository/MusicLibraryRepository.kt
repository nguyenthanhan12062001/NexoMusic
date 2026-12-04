package com.example.data.repository

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.R
import com.example.data.local.ImportedTrackEntity
import com.example.data.model.AudioFormats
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
            folderName = "Nexo Samples",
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
            folderName = "Nexo Samples",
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
            folderName = "Nexo Samples",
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
            folderName = "Nexo Samples",
        ),
    )

    private fun rawUri(resId: Int): String =
        "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/$resId"

    suspend fun scanDeviceAudio(): List<Track> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Track>()
        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.IS_MUSIC,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.GENRE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
            projectionList.add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
        } else {
            @Suppress("DEPRECATION")
            projectionList.add(MediaStore.Audio.Media.DATA)
        }
        val projection = projectionList.toTypedArray()

        // Include non-IS_MUSIC audio files (e.g. FLAC, WAV, OPUS, OGG, M4A, MKA in Downloads/folders)
        // while excluding system ringtones, alarms, and notification tones.
        val selection = buildString {
            append("(${MediaStore.Audio.Media.DURATION} > 2000 OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE '%wav%') AND ")
            append("(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR (")
            append("${MediaStore.Audio.Media.IS_RINGTONE} == 0 AND ")
            append("${MediaStore.Audio.Media.IS_ALARM} == 0 AND ")
            append("${MediaStore.Audio.Media.IS_NOTIFICATION} == 0")
            append("))")
        }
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
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val isMusicCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else -1
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                } else -1

                val artworkPool = listOf(
                    "img_album_cat_headphones",
                    "img_album_sunset_flowers",
                    "img_album_vinyl_night",
                    "img_album_cat_twilight",
                )

                while (cursor.moveToNext()) {
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val displayName = if (displayNameCol >= 0) cursor.getString(displayNameCol) else null
                    val isMusic = if (isMusicCol >= 0) cursor.getInt(isMusicCol) else 1
                    val rawDuration = cursor.getLong(durationCol)
                    val duration = rawDuration.coerceAtLeast(1000L)
                    val isWav = mimeType?.contains("wav", ignoreCase = true) == true ||
                        displayName?.endsWith(".wav", ignoreCase = true) == true

                    if (isMusic == 0 && (!AudioFormats.isSupportedAudio(mimeType, displayName) || (!isWav && rawDuration <= 4000L))) {
                        continue
                    }

                    val rawRelPath = when {
                        relPathCol >= 0 -> cursor.getString(relPathCol)
                        dataCol >= 0 -> cursor.getString(dataCol)
                        else -> null
                    }
                    val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                    val folderName = bucketName?.takeIf { it.isNotBlank() }
                        ?: AudioFormats.extractFolderName(rawRelPath, fallback = "Music")
                    val isRecording = AudioFormats.isLikelyRecording(
                        relativePathOrFilePath = rawRelPath ?: folderName,
                        displayName = displayName,
                        isMusicFlag = isMusic,
                        mimeType = mimeType,
                    )

                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                        ?: "Untitled Track"
                    val rawArtist = cursor.getString(artistCol)
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") {
                        "Unknown Artist"
                    } else rawArtist
                    val album = cursor.getString(albumCol)?.takeIf { it.isNotBlank() } ?: "Single"
                    val albumId = cursor.getLong(albumIdCol)
                    val dateAdded = cursor.getLong(dateCol)
                    val formatLabel = AudioFormats.resolveFormatLabel(mimeType, displayName)
                    val rawGenre = if (genreCol >= 0) cursor.getString(genreCol) else null
                    val genre = rawGenre?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Offline $formatLabel"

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
                            genre = genre,
                            durationMs = duration,
                            uriString = contentUri.toString(),
                            artworkResName = artworkPool[(id % artworkPool.size).toInt()],
                            artworkUri = albumArtUri.toString(),
                            isBuiltInSample = false,
                            dateAddedSec = dateAdded,
                            mimeType = mimeType,
                            formatLabel = formatLabel,
                            folderName = folderName,
                            relativePath = rawRelPath ?: folderName,
                            isRecording = isRecording,
                        )
                    )
                }
            }
        }
        result
    }

    suspend fun extractMetadataFromUri(uri: Uri): ImportedTrackEntity? = withContext(Dispatchers.IO) {
        val fullDisplayName = queryDisplayName(uri)
        val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val formatLabel = AudioFormats.resolveFormatLabel(resolverMime, fullDisplayName ?: uri.toString())

        val retriever = MediaMetadataRetriever()
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var genre: String? = null
        var durationMs: Long? = null
        var retrieverSucceeded = false

        try {
            retriever.setDataSource(context, uri)
            retrieverSucceeded = true
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }
            genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                ?.takeIf { it.isNotBlank() }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
                ?.coerceAtLeast(1000L)
        } catch (_: Exception) {
            retrieverSucceeded = false
        } finally {
            runCatching { retriever.release() }
        }

        // Some formats (e.g. Opus/Ogg, MKA/WebM, certain FLAC/ALAC/MIDI files) may fail MediaMetadataRetriever
        // even though Media3 ExoPlayer decodes them cleanly. Fall back when URI is readable and audio-compatible.
        if (!retrieverSucceeded) {
            val isAudio = AudioFormats.isSupportedAudio(resolverMime, fullDisplayName ?: uri.toString())
            if (!isAudio || !isUriReadable(uri.toString())) {
                return@withContext null
            }
        }

        ImportedTrackEntity(
            id = "imp_${uri.toString().hashCode().toUInt()}",
            title = title ?: fullDisplayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Imported Audio",
            artist = artist ?: "Unknown Artist",
            album = album ?: "Imported",
            genre = genre ?: "Offline $formatLabel",
            durationMs = durationMs ?: 0L,
            uriString = uri.toString(),
            mimeType = resolverMime,
            formatLabel = formatLabel,
        )
    }

    suspend fun buildExternalTrack(uri: Uri): Track? = withContext(Dispatchers.IO) {
        if (!isUriReadable(uri.toString())) return@withContext null
        val entity = extractMetadataFromUri(uri)
        val displayName = queryDisplayName(uri) ?: uri.lastPathSegment
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val formatLabel = entity?.formatLabel ?: AudioFormats.resolveFormatLabel(mime, displayName ?: uri.toString())
        val isRec = AudioFormats.isLikelyRecording(uri.path, displayName, 0, mime)
        val folder = AudioFormats.extractFolderName(uri.path, fallback = "External")
        Track(
            id = entity?.id ?: "ext_${uri.toString().hashCode().toUInt()}",
            title = entity?.title ?: displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Audio File",
            artist = entity?.artist ?: "Unknown Artist",
            album = entity?.album ?: "External",
            genre = entity?.genre ?: "Offline $formatLabel",
            durationMs = entity?.durationMs ?: 0L,
            uriString = uri.toString(),
            artworkResName = "img_album_vinyl_night",
            isBuiltInSample = false,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            mimeType = entity?.mimeType ?: mime,
            formatLabel = formatLabel,
            folderName = folder,
            relativePath = uri.path ?: folder,
            isRecording = isRec,
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
        }.getOrNull()
    }

    fun isUriReadable(uriString: String): Boolean {
        val uri = Uri.parse(uriString)
        if (uri.scheme == ContentResolver.SCHEME_ANDROID_RESOURCE) return true
        if (uri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
            val rawPath = uri.path ?: return false
            val canonical = runCatching { java.io.File(rawPath).canonicalPath }.getOrNull() ?: return false
            val privateRoots = listOfNotNull(
                runCatching { context.filesDir.canonicalPath }.getOrNull(),
                runCatching { context.cacheDir.canonicalPath }.getOrNull(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    runCatching { context.dataDir.canonicalPath }.getOrNull()
                } else null,
            )
            if (privateRoots.any { root -> canonical == root || canonical.startsWith("$root/") }) {
                return false
            }
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }
}

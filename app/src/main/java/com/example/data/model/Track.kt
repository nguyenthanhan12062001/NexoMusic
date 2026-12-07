package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import com.example.R

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationMs: Long,
    val uriString: String,
    val artworkResName: String = "img_album_cat_headphones",
    val artworkUri: String? = null,
    val isBuiltInSample: Boolean = false,
    val dateAddedSec: Long = 0L,
    val mimeType: String? = null,
    val formatLabel: String = "MP3",
    val folderName: String = "",
    val relativePath: String = "",
    val isRecording: Boolean = false,
)

@DrawableRes
fun resolveTrackFallbackArtworkRes(artworkResName: String?): Int = when (artworkResName) {
    "img_album_sunset_flowers" -> R.drawable.img_album_sunset_flowers
    "img_album_vinyl_night" -> R.drawable.img_album_vinyl_night
    "img_album_cat_twilight" -> R.drawable.img_album_cat_twilight
    else -> R.drawable.img_album_cat_headphones
}

inline fun <reified T : Enum<T>> parseEnumOrDefault(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name == raw } ?: default
}

enum class RepeatOption {
    NONE,
    ALL,
    ONE,
}

enum class AudioQualityOption {
    HIGH_PRIORITY,
    BALANCED,
    DATA_SAVER,
}

enum class AppThemeMode {
    SYSTEM_AUTO,
    DARK_FANTASY,
    MIDNIGHT_AMOLED,
    SAKURA_AURORA,
    LIGHT_FANTASY,
}

enum class LibrarySortOption {
    RECENTLY_ADDED,
    TITLE_ASC,
    ARTIST_ASC,
    DURATION_DESC,
    FORMAT_HI_RES,
}

enum class SmartPlaylistType {
    RECENTLY_ADDED,
    LOSSLESS_HI_RES,
    UNPLAYED_REDISCOVER,
}

private val HI_RES_FORMAT_SET = setOf("FLAC", "WAV", "ALAC", "AIFF", "OPUS", "DSD")

fun isHiResOrLosslessFormat(formatLabel: String): Boolean =
    formatLabel.uppercase() in HI_RES_FORMAT_SET

fun sortTracks(tracks: List<Track>, sortOption: LibrarySortOption): List<Track> = when (sortOption) {
    LibrarySortOption.RECENTLY_ADDED -> tracks.sortedWith(
        compareByDescending<Track> { it.dateAddedSec }
            .thenBy { it.isBuiltInSample }
            .thenBy { it.title.lowercase() }
    )
    LibrarySortOption.TITLE_ASC -> tracks.sortedBy { it.title.lowercase() }
    LibrarySortOption.ARTIST_ASC -> tracks.sortedWith(
        compareBy<Track> { it.artist.lowercase() }.thenBy { it.title.lowercase() }
    )
    LibrarySortOption.DURATION_DESC -> tracks.sortedByDescending { it.durationMs }
    LibrarySortOption.FORMAT_HI_RES -> tracks.sortedWith(
        compareByDescending<Track> { isHiResOrLosslessFormat(it.formatLabel) }
            .thenBy { it.formatLabel.lowercase() }
            .thenBy { it.title.lowercase() }
    )
}

fun filterLibraryTracks(
    tracks: List<Track>,
    minDurationSec: Int,
    excludedFolders: Set<String>,
): List<Track> {
    val minDurationMs = minDurationSec.coerceAtLeast(0) * 1000L
    if (minDurationMs <= 0L && excludedFolders.isEmpty()) return tracks
    return tracks.filter { track ->
        val folderKey = track.folderName.ifBlank { "Music" }
        val folderAllowed = track.isBuiltInSample || folderKey !in excludedFolders
        val durationAllowed = track.isBuiltInSample || minDurationMs <= 0L || track.durationMs >= minDurationMs
        folderAllowed && durationAllowed
    }
}

/**
 * Splits a raw title like "Son Tung M-TP - Chung Ta Cua Hien Tai" into (Artist, Title).
 * Returns null if no clean " - " / " – " separator produces two non-blank halves.
 */
fun splitArtistAndTitle(rawTitle: String): Pair<String, String>? {
    val separators = listOf(" - ", " – ", " — ")
    for (sep in separators) {
        val idx = rawTitle.indexOf(sep)
        if (idx > 0 && idx + sep.length < rawTitle.length) {
            val left = rawTitle.substring(0, idx).trim()
            val right = rawTitle.substring(idx + sep.length).trim()
            if (left.isNotEmpty() && right.isNotEmpty()) {
                return left to right
            }
        }
    }
    return null
}


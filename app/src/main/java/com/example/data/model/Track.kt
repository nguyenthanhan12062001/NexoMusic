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

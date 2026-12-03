package com.example.data.model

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

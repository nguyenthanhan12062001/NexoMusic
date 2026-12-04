package com.example.data.model

import androidx.compose.runtime.Immutable

enum class PlaylistArtworkType {
    HEART_PINK,
    STAR_YELLOW,
    LEAF_GREEN,
    MOON_PURPLE,
    HEADPHONES_INDIGO,
}

@Immutable
data class Playlist(
    val id: Long,
    val name: String,
    val artworkType: PlaylistArtworkType,
    val trackCount: Int,
    val isBuiltIn: Boolean = false,
)

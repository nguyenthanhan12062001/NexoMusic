package com.example.data.model

enum class PlaylistArtworkType {
    HEART_PINK,
    STAR_YELLOW,
    LEAF_GREEN,
    MOON_PURPLE,
    HEADPHONES_INDIGO,
}

data class Playlist(
    val id: Long,
    val name: String,
    val artworkType: PlaylistArtworkType,
    val trackCount: Int,
    val isBuiltIn: Boolean = false,
)

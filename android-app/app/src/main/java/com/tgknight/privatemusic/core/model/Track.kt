package com.tgknight.privatemusic.core.model

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkColor: Long
)

data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<String> = emptyList(),
    val createdAtEpochMs: Long,
    val description: String = ""
)

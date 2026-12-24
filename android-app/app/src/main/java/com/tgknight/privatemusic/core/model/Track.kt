package com.tgknight.privatemusic.core.model

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkColor: Long,
    val origin: TrackOrigin = TrackOrigin.PREVIEW,
    val availability: TrackAvailability = TrackAvailability.AVAILABLE,
    val artworkRevision: Long = 0,
    val importedAt: Long? = null
)

enum class TrackOrigin { PREVIEW, LOCAL }

enum class TrackAvailability {
    AVAILABLE, MISSING, PERMISSION_REQUIRED, STORAGE_UNAVAILABLE, PROVIDER_UNAVAILABLE, UNREADABLE, UNVERIFIED
}

data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<String> = emptyList(),
    val createdAtEpochMs: Long,
    val description: String = ""
)

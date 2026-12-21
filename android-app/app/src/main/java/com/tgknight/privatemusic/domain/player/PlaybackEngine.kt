package com.tgknight.privatemusic.domain.player

import com.tgknight.privatemusic.core.model.Track
import kotlinx.coroutines.flow.StateFlow

data class PlaybackSnapshot(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val queue: List<Track> = emptyList()
)

interface PlaybackEngine {
    val state: StateFlow<PlaybackSnapshot>
    suspend fun prepare(track: Track)
    suspend fun play()
    suspend fun pause()
    suspend fun skipToNext()
    suspend fun skipToPrevious()
}

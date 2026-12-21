package com.tgknight.privatemusic.domain.library

import com.tgknight.privatemusic.core.model.Playlist

interface PlaylistRepository {
    suspend fun getAll(): List<Playlist>
    suspend fun create(name: String): Playlist
    suspend fun addTrack(playlistId: String, trackId: String)
    suspend fun delete(id: String)
}

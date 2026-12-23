package com.tgknight.privatemusic.domain.library

import com.tgknight.privatemusic.core.model.Playlist
import kotlinx.coroutines.flow.StateFlow

interface PlaylistRepository {
    val state: StateFlow<DocumentState<Playlist>>
    suspend fun load()
    suspend fun recoverCandidate()
    suspend fun create(name: String): Playlist
    suspend fun addTrack(playlistId: String, trackId: String)
    suspend fun edit(expected: Playlist, edit: PlaylistEdit)
    suspend fun delete(id: String, expected: Playlist? = null)
}

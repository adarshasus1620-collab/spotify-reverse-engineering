package com.tgknight.privatemusic.domain.library

import com.tgknight.privatemusic.core.model.Playlist
import java.io.IOException
import kotlinx.coroutines.flow.StateFlow

enum class StorageProblem {
    INACCESSIBLE, FULL, CORRUPT, UNSUPPORTED, LIMIT, INVALID, MISSING_PLAYLIST,
    RECOVERY_REQUIRED, EMPTY_RECOVERY, CONFLICT, UNCERTAIN, WRITE_FAILED
}

class StorageException(val problem: StorageProblem) : IOException(problem.name)

sealed interface PlaylistStorageState {
    data object Loading : PlaylistStorageState
    data class Ready(
        val playlists: List<Playlist>,
        val revision: Long,
        val recovered: Boolean = false
    ) : PlaylistStorageState
    data class Blocked(val problem: StorageProblem, val lastGood: Ready?) : PlaylistStorageState
}

interface PlaylistRepository {
    val state: StateFlow<PlaylistStorageState>
    suspend fun load()
    suspend fun recoverCandidate()
    suspend fun create(name: String): Playlist
    suspend fun addTrack(playlistId: String, trackId: String)
    suspend fun delete(id: String)
}

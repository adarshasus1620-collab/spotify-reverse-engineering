package com.tgknight.privatemusic.data.library

import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.storage.JsonPlaylistDataSource
import com.tgknight.privatemusic.domain.library.PlaylistRepository
import com.tgknight.privatemusic.domain.library.PlaylistRules
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import java.util.UUID

internal class LocalPlaylistRepository(
    private val dataSource: JsonPlaylistDataSource
) : PlaylistRepository {
    override val state = dataSource.state

    override suspend fun load() = dataSource.load()

    override suspend fun recoverCandidate() = dataSource.load(confirmCandidate = true)

    override suspend fun create(name: String): Playlist {
        val normalized = PlaylistRules.normalizedName(name) ?: throw StorageException(StorageProblem.INVALID)
        lateinit var created: Playlist
        dataSource.mutate { playlists ->
            created = Playlist(UUID.randomUUID().toString(), normalized, createdAtEpochMs = System.currentTimeMillis())
            playlists + created
        }
        return created
    }

    override suspend fun addTrack(playlistId: String, trackId: String) = dataSource.mutate { playlists ->
        if (trackId.isBlank()) throw StorageException(StorageProblem.INVALID)
        val target = playlists.find { it.id == playlistId } ?: throw StorageException(StorageProblem.MISSING_PLAYLIST)
        if (trackId in target.trackIds) playlists
        else playlists.map {
            if (it == target) target.copy(trackIds = target.trackIds + trackId) else it
        }
    }

    override suspend fun delete(id: String) = dataSource.mutate { playlists ->
        playlists.filterNot { it.id == id }.also {
            if (it.size == playlists.size) throw StorageException(StorageProblem.MISSING_PLAYLIST)
        }
    }
}

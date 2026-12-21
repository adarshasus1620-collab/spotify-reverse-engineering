package com.tgknight.privatemusic.data.library

import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.storage.JsonPlaylistDataSource
import com.tgknight.privatemusic.domain.library.PlaylistRepository
import com.tgknight.privatemusic.domain.library.PlaylistRules
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LocalPlaylistRepository(
    private val dataSource: JsonPlaylistDataSource
) : PlaylistRepository {
    private val mutex = Mutex()

    override suspend fun getAll(): List<Playlist> = mutex.withLock { dataSource.read() }

    override suspend fun create(name: String): Playlist = mutex.withLock {
        val normalizedName = requireNotNull(PlaylistRules.normalizedName(name)) {
            "Playlist names must be 1-${PlaylistRules.MAX_NAME_LENGTH} characters"
        }
        val playlists = dataSource.read()
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = normalizedName,
            createdAtEpochMs = System.currentTimeMillis()
        )
        dataSource.write(playlists + playlist)
        playlist
    }

    override suspend fun addTrack(playlistId: String, trackId: String) = mutex.withLock {
        val playlists = dataSource.read()
        if (playlists.none { it.id == playlistId }) throw IOException("Playlist no longer exists")
        val updated = playlists.map { playlist ->
            if (playlist.id == playlistId && trackId !in playlist.trackIds) {
                playlist.copy(trackIds = playlist.trackIds + trackId)
            } else {
                playlist
            }
        }
        dataSource.write(updated)
    }

    override suspend fun delete(id: String) = mutex.withLock {
        val playlists = dataSource.read()
        val remaining = playlists.filterNot { it.id == id }
        if (remaining.size == playlists.size) throw IOException("Playlist no longer exists")
        dataSource.write(remaining)
    }
}

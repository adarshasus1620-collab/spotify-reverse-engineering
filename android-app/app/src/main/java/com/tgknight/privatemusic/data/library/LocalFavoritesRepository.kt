package com.tgknight.privatemusic.data.library

import com.tgknight.privatemusic.core.storage.JsonFavoritesDataSource
import com.tgknight.privatemusic.domain.library.Favorite
import com.tgknight.privatemusic.domain.library.FavoritesRepository
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem

internal class LocalFavoritesRepository(
    private val source: JsonFavoritesDataSource,
    private val aliases: () -> Map<String, String> = { emptyMap() }
) : FavoritesRepository {
    override val state = source.state
    override suspend fun load() = source.load()
    override suspend fun recoverCandidate() = source.load(confirmCandidate = true)

    override suspend fun add(favorite: Favorite) = source.mutate { entries ->
        if (favorite.trackId.isBlank() || favorite.addedAtEpochMs < 0) throw StorageException(StorageProblem.INVALID)
        val ids = aliases()
        val id = ids[favorite.trackId] ?: favorite.trackId
        if (entries.any { (ids[it.trackId] ?: it.trackId) == id }) entries else entries + favorite.copy(trackId = id)
    }

    override suspend fun remove(trackId: String) = source.mutate { entries ->
        if (trackId.isBlank()) throw StorageException(StorageProblem.INVALID)
        val ids = aliases()
        val id = ids[trackId] ?: trackId
        entries.filterNot { (ids[it.trackId] ?: it.trackId) == id }
    }
}

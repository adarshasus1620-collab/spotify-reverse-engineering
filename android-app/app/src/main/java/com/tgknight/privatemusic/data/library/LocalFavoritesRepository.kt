package com.tgknight.privatemusic.data.library

import com.tgknight.privatemusic.core.storage.JsonFavoritesDataSource
import com.tgknight.privatemusic.domain.library.Favorite
import com.tgknight.privatemusic.domain.library.FavoritesRepository
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem

internal class LocalFavoritesRepository(private val source: JsonFavoritesDataSource) : FavoritesRepository {
    override val state = source.state
    override suspend fun load() = source.load()
    override suspend fun recoverCandidate() = source.load(confirmCandidate = true)

    override suspend fun add(favorite: Favorite) = source.mutate { entries ->
        if (favorite.trackId.isBlank() || favorite.addedAtEpochMs < 0) throw StorageException(StorageProblem.INVALID)
        if (entries.any { it.trackId == favorite.trackId }) entries else entries + favorite
    }

    override suspend fun remove(trackId: String) = source.mutate { entries ->
        if (trackId.isBlank()) throw StorageException(StorageProblem.INVALID)
        entries.filterNot { it.trackId == trackId }
    }
}

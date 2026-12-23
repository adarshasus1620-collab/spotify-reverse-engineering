package com.tgknight.privatemusic.domain.library

import kotlinx.coroutines.flow.StateFlow

data class Favorite(val trackId: String, val addedAtEpochMs: Long)

interface FavoritesRepository {
    val state: StateFlow<DocumentState<Favorite>>
    suspend fun load()
    suspend fun recoverCandidate()

    // Idempotent operations let callers retry without reversing their intention.
    suspend fun add(favorite: Favorite)
    suspend fun remove(trackId: String)
}

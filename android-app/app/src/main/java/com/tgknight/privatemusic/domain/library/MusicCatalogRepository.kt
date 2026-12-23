package com.tgknight.privatemusic.domain.library

import com.tgknight.privatemusic.core.model.Track
import kotlinx.coroutines.flow.Flow

// A stable ID survives relocation and revoked access. The opaque local reference
// belongs to the source adapter and is never used as a filename or log field.
data class CatalogEntry(val track: Track, val sourceId: String, val sourceReference: String)

interface MusicCatalogRepository {
    fun observeTrack(id: String): Flow<CatalogEntry?>
    suspend fun findBySource(sourceId: String, sourceReference: String): CatalogEntry?
    suspend fun upsert(entries: List<CatalogEntry>)
}

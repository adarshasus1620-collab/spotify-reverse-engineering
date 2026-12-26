package com.tgknight.privatemusic.domain.library

import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackAvailability
import kotlinx.coroutines.flow.StateFlow

internal enum class SourceKind { DEVICE, FILE, TREE }

// Private, opaque content locations. Never expose these as track IDs, log fields or cache filenames.
internal data class MusicSource(val kind: SourceKind, val root: String) {
    override fun toString() = kind.name
}

internal data class Location(
    val source: MusicSource,
    val uri: String,
    val identity: String,
    val stamp: String,
    val status: TrackAvailability = TrackAvailability.AVAILABLE,
    val fileKey: String = ""
) {
    override fun toString() = status.name
}

// Keep historical tags and artwork cache coordinates without rewriting either saved collection.
internal data class TrackAlias(val track: Track, val mime: String)

internal data class CatalogEntry(
    val track: Track, val mime: String, val locations: List<Location>,
    val aliases: List<TrackAlias> = emptyList()
) {
    val accessible get() = locations.filter { it.status == TrackAvailability.AVAILABLE }
    fun withLocations(updated: List<Location>): CatalogEntry {
        val status = updated.minByOrNull { it.status.ordinal }?.status ?: TrackAvailability.MISSING
        return copy(track = track.copy(availability = status), locations = updated)
    }
}

internal data class CatalogSnapshot(
    val sources: List<MusicSource> = emptyList(),
    val entries: List<CatalogEntry> = emptyList()
) {
    val aliases by lazy {
        buildMap {
            for (entry in this@CatalogSnapshot.entries) for (old in entry.aliases) put(old.track.id, entry.track.id)
        }
    }
    val byId by lazy {
        buildMap {
            for (entry in this@CatalogSnapshot.entries) {
                put(entry.track.id, entry)
                entry.aliases.forEach { put(it.track.id, entry) }
            }
        }
    }
    fun findBySource(source: MusicSource, uri: String) =
        entries.firstOrNull { row -> row.locations.any { it.source == source && it.uri == uri } }
}

internal interface MusicCatalogRepository {
    val state: StateFlow<DocumentState<CatalogSnapshot>>
    suspend fun load(confirm: Boolean = false)
    suspend fun update(transform: (CatalogSnapshot) -> CatalogSnapshot)
}

internal fun interface AudioSourceResolver {
    suspend fun resolve(id: String, excluded: Set<Location>): SourceResolution
}

internal sealed interface SourceResolution {
    data class Authorized(val location: Location, val rejected: Set<Location> = emptySet()) : SourceResolution
    data class Unavailable(val status: TrackAvailability) : SourceResolution
    data object PreviewOnly : SourceResolution
}

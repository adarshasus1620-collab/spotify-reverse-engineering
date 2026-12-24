package com.tgknight.privatemusic.feature.discovery

import androidx.annotation.StringRes
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.model.Track


internal enum class CollectionKind(@param:StringRes val label: Int) {
    ALL(R.string.all_results),
    SONGS(R.string.songs),
    ALBUMS(R.string.albums),
    PLAYLISTS(R.string.sidebar_playlists),
    ARTISTS(R.string.artists),
    FAVORITES(R.string.favorites)
}

internal enum class CollectionOrder(@param:StringRes val label: Int) {
    NEWEST(R.string.sort_newest), OLDEST(R.string.sort_oldest),
    ASCENDING(R.string.sort_az), DESCENDING(R.string.sort_za)
}

internal data class CollectionEntry(
    val key: String,
    val name: String,
    val kind: CollectionKind,
    val tracks: List<Track>,
    val playlist: Playlist? = null,
    val addedAt: Long? = null
)


internal fun Playlist.coverTracks(catalog: TrackResolver = PreviewCatalog): List<Track> =
    trackIds.asSequence().mapNotNull(catalog::resolve).take(4).toList()

// Preserve the stored order. An unknown ID must never resolve to a different song.
internal fun Playlist.knownTracks(catalog: TrackResolver = PreviewCatalog): List<Track> = trackIds.mapNotNull(catalog::resolve)

internal fun Playlist.candidates(catalog: TrackResolver = PreviewCatalog): List<Track> = catalog.candidates(trackIds)

private val byName = compareBy(String.CASE_INSENSITIVE_ORDER, CollectionEntry::name)

internal fun List<CollectionEntry>.ordered(order: CollectionOrder): List<CollectionEntry> =
    when (order) {
        CollectionOrder.NEWEST -> sortedByDescending { it.playlist?.createdAtEpochMs ?: it.addedAt }
        CollectionOrder.OLDEST -> sortedBy { it.playlist?.createdAtEpochMs ?: it.addedAt }
        CollectionOrder.ASCENDING -> sortedWith(byName)
        CollectionOrder.DESCENDING -> sortedWith(byName.reversed())
    }

internal fun collectionEntries(
    kind: CollectionKind,
    playlists: List<Playlist>,
    favorites: Set<String>,
    query: String = "",
    favoriteDates: Map<String, Long> = emptyMap(),
    catalog: TrackResolver = PreviewCatalog
): List<CollectionEntry> {
    val term = query.trim()
    fun matches(text: String) = text.contains(term, ignoreCase = true)
    fun songs(source: List<Track>) = source.filter {
        term.isEmpty() || matches(catalog.songLabels.getValue(it.id))
    }.map { CollectionEntry("song/${it.id}", it.title, CollectionKind.SONGS, listOf(it)) }

    return when (kind) {
        CollectionKind.ALL -> listOf(
            CollectionKind.SONGS, CollectionKind.ALBUMS, CollectionKind.PLAYLISTS, CollectionKind.ARTISTS
        ).flatMap { collectionEntries(it, playlists, favorites, term, favoriteDates, catalog) }
        CollectionKind.SONGS -> songs(catalog.tracks)
        CollectionKind.FAVORITES -> songs(catalog.tracks.filter { it.id in favorites }).map {
            it.copy(addedAt = favoriteDates[it.tracks.single().id])
        }
        CollectionKind.PLAYLISTS -> playlists.filter { matches(it.name) || matches(it.description) }.map {
            CollectionEntry("playlist/${it.id}", it.name, kind, it.coverTracks(catalog), it)
        }
        CollectionKind.ALBUMS -> catalog.albums
            .filterKeys { matches(it.first) }.map { (album, tracks) ->
                CollectionEntry("album/${tracks.first().id}", album.first, kind, tracks)
            }
        CollectionKind.ARTISTS -> catalog.artists
            .filterKeys { matches(it.first) }.map { (artist, tracks) ->
                CollectionEntry("artist/${artist.second}/${artist.first}", artist.first, kind, tracks)
            }
    }
}

internal fun Track.durationLabel(): String {
    if (durationMs <= 0 && origin == com.tgknight.privatemusic.core.model.TrackOrigin.LOCAL) return "—"
    val seconds = durationMs / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

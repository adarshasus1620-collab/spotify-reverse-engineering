package com.tgknight.privatemusic.feature.discovery

import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.library.LibraryView
import com.tgknight.privatemusic.feature.navigation.AppUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionsTest {
    private val older = Playlist("one", "Zebra", listOf("preview-3", "missing", "preview-1"), 10L)
    private val newer = Playlist("two", "apple", createdAtEpochMs = 50L)
    private val playlists = listOf(older, newer)

    private fun results(kind: CollectionKind, query: String = "") =
        collectionEntries(kind, playlists, emptySet(), query)

    @Test
    fun mosaicSkipsMissingIdsAndStopsAfterFourCovers() {
        val ids = listOf("unknown", "preview-4", "preview-2", "gone", "preview-1", "preview-5", "preview-3")
        val playlist = older.copy(trackIds = ids)
        assertEquals(listOf("preview-4", "preview-2", "preview-1", "preview-5"), playlist.coverTracks().map { it.id })
        assertEquals(5, playlist.knownTracks().size)
        assertEquals(ids, playlist.trackIds)
    }

    @Test
    fun cachedGroupsStayCompleteAfterAlternatingQueries() {
        for (kind in listOf(CollectionKind.ALBUMS, CollectionKind.ARTISTS)) {
            val all = results(kind)
            val first = all.first()
            assertEquals(listOf(first), results(kind, first.name.uppercase()))
            assertTrue(results(kind, "nonexistent").isEmpty())
            assertEquals(all, results(kind))
        }
    }

    @Test
    fun songSearchKeepsTrimmedCaseInsensitiveAndCrossFieldMatching() {
        for (query in listOf("  qUiet  ", "MIRA", "open water", "current mira")) {
            assertEquals(listOf(previewTracks.first()), results(CollectionKind.SONGS, query).flatMap { it.tracks })
        }
        assertEquals(previewTracks, results(CollectionKind.SONGS, "  ").flatMap { it.tracks })
        assertTrue(results(CollectionKind.ALL, "nonexistent").isEmpty())
    }

    @Test
    fun filtersRestrictResultsToTheSelectedMetadata() {
        assertEquals("Open Water", results(CollectionKind.ALBUMS, "water").single().name)
        assertEquals("Mira Sol", results(CollectionKind.ARTISTS, "sol").single().name)
        assertTrue(results(CollectionKind.ARTISTS, "water").isEmpty())
        assertEquals(older, results(CollectionKind.PLAYLISTS, "ZEB").single().playlist)
        assertEquals(newer, results(CollectionKind.ALL, "Apple").single().playlist)
        assertEquals(
            listOf(CollectionKind.SONGS, CollectionKind.ARTISTS),
            results(CollectionKind.ALL, "Mira").map { it.kind }
        )
    }

    @Test
    fun duplicateNamesAndDifferentKindsHaveStableDistinctKeys() {
        val sameName = older.copy(name = newer.name)
        val all = collectionEntries(CollectionKind.ALL, listOf(sameName, newer), emptySet())
        assertEquals(all.size, all.map { it.key }.distinct().size)
        assertEquals(2, all.count { it.name == newer.name })
    }

    @Test
    fun sortOrdersUseCreationTimeOrCaseInsensitiveNameWithoutChangingOriginalData() {
        val entries = results(CollectionKind.PLAYLISTS)
        fun sort(order: CollectionOrder) = entries.ordered(order).map { it.playlist }
        assertEquals(listOf(newer, older), sort(CollectionOrder.NEWEST))
        assertEquals(listOf(newer, older), sort(CollectionOrder.ASCENDING))
        assertEquals(playlists, sort(CollectionOrder.OLDEST))
        assertEquals(playlists, sort(CollectionOrder.DESCENDING))
        assertEquals(playlists, entries.map { it.playlist })
    }

    @Test
    fun catalogAndPlaylistSortSelectionsStayIndependent() {
        val view = LibraryView().sortedBy(CollectionOrder.OLDEST)
            .copy(kind = CollectionKind.ARTISTS).sortedBy(CollectionOrder.DESCENDING)
        assertEquals(CollectionOrder.DESCENDING, view.order)
        assertEquals(CollectionOrder.OLDEST, view.copy(kind = CollectionKind.PLAYLISTS).order)
    }

    @Test
    fun playlistArtFollowsStoredOrderAndCandidatesExcludeSavedIds() {
        assertEquals(listOf("preview-3", "preview-1"), older.knownTracks().map { it.id })
        assertEquals(listOf("preview-2", "preview-4", "preview-5"), older.candidates().map { it.id })
        val full = older.copy(trackIds = previewTracks.map { it.id })
        val entry = collectionEntries(CollectionKind.PLAYLISTS, listOf(full), emptySet()).single()
        assertEquals(previewTracks.take(4), entry.tracks)
        assertEquals(5, entry.playlist?.trackIds?.size)
        assertTrue(full.candidates().isEmpty())
    }

    @Test
    fun favoritesOnlyContainSelectedPreviewTracks() {
        assertTrue(results(CollectionKind.FAVORITES).isEmpty())
        val favorites = collectionEntries(CollectionKind.FAVORITES, playlists, setOf("preview-2", "unknown"))
        assertEquals(previewTracks[1], favorites.single().tracks.single())
    }

    @Test
    fun switchingDetailsRetainsOneParentAndTheSearchQuery() {
        val search = AppUiState(searchQuery = "apple").selectTab(AppDestination.Search)
        val details = search.navigate(AppDestination.PlaylistDetails("one"))
            .navigate(AppDestination.PlaylistDetails("two"))
        assertEquals(AppDestination.PlaylistDetails("two"), details.destination)
        assertEquals(search, details.goBack())
    }
}

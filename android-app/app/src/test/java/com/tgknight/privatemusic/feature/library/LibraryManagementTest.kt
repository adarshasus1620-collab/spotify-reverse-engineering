package com.tgknight.privatemusic.feature.library

import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.storage.Fixture
import com.tgknight.privatemusic.core.storage.PRIMARY
import com.tgknight.privatemusic.core.storage.legacy
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.library.PlaylistEdit
import com.tgknight.privatemusic.domain.library.StorageProblem
import com.tgknight.privatemusic.feature.discovery.CollectionKind
import com.tgknight.privatemusic.feature.discovery.CollectionOrder
import com.tgknight.privatemusic.feature.discovery.TrackResolver
import com.tgknight.privatemusic.feature.discovery.collectionEntries
import com.tgknight.privatemusic.feature.discovery.ordered
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.navigation.AppUiState
import com.tgknight.privatemusic.feature.navigation.submitPlaylistDialog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LibraryManagementTest {
    private val order = listOf(0, 1, 2, 3)
    private val disk = Fixture(PRIMARY to legacy)
    private val ui = MutableStateFlow(AppUiState())
    private suspend fun draft(): PlaylistDialogState {
        disk.repo.load()
        val original = disk.ready.entries.first()
        return PlaylistDialogState(name = original.name, editing = original)
    }

    @Test fun moveUsesOriginalOccurrenceKeys() {
        assertEquals(listOf(1, 2, 3, 0), order.moveOccurrence(0, 3))
        assertEquals(order, order.moveOccurrence(0, 3).moveOccurrence(3, 0))
        assertEquals(listOf(0, 2, 1, 3), order.moveOccurrence(2, 1))
    }

    @Test fun boundariesDoNotChangeDraft() {
        assertSame(order, order.moveOccurrence(0, -1))
        assertSame(order, order.moveOccurrence(3, 4))
        assertSame(order, order.moveOccurrence(2, 2))
    }

    @Test fun edgeScrollIsBoundedAndStopsAwayFromEdges() {
        assertEquals(-1f, edgeScroll(-100f, 500, 50f))
        assertEquals(1f, edgeScroll(600f, 500, 50f))
        assertEquals(0f, edgeScroll(250f, 500, 50f))
        assertEquals(0f, edgeScroll(10f, 0, 50f))
        assertEquals(0.5f, edgeScroll(475f, 500, 50f))
    }

    @Test fun explicitSaveOnlyCommitsFinalDraft() = runBlocking {
        val edit = draft()
        val first = listOf(0, 1, 2).moveOccurrence(0, 1)
        ui.value = ui.value.changePlaylistDialog(edit.copy(positions = first))
        ui.value = ui.value.changePlaylistDialog(edit.copy(positions = first.moveOccurrence(1, 2)))
        assertEquals(0, disk.writes)
        ui.submitPlaylistDialog(disk.repo)
        assertNull(ui.value.playlistDialog)
        assertEquals(1L, disk.ready.revision)
        assertEquals(listOf("unknown", "unknown", "preview-3"), ui.value.playlists.first().trackIds)
    }

    @Test fun cancellationDiscardsOnlyDraft() = runBlocking {
        ui.value = ui.value.changePlaylistDialog(draft().copy(positions = listOf(2, 1, 0)))
        ui.value = ui.value.changePlaylistDialog(null)
        ui.submitPlaylistDialog(disk.repo)
        assertEquals(0, disk.writes)
    }

    @Test fun invalidDescriptionPreservesBothFields() = runBlocking {
        val edit = draft().copy(name = "New", description = "a".repeat(501))
        ui.value = ui.value.changePlaylistDialog(edit)
        ui.submitPlaylistDialog(disk.repo)
        assertEquals(edit.copy(error = R.string.description_limit), ui.value.playlistDialog)
        assertEquals(0, disk.writes)
    }

    @Test fun renameRetainsIdentityAndEnablesDescriptionSearch() = runBlocking {
        val edit = draft().copy(name = "New", description = "Night drive")
        ui.value = ui.value.changePlaylistDialog(edit)
        ui.submitPlaylistDialog(disk.repo)
        val matches = collectionEntries(CollectionKind.PLAYLISTS, ui.value.playlists, emptySet(), "DRIVE")
        assertEquals(edit.editing!!.copy(name = "New", description = "Night drive"), matches.single().playlist)
    }

    @Test fun removalConfirmationChecksOriginalPosition() = runBlocking {
        ui.value = ui.value.changePlaylistDialog(draft().copy(removal = PlaylistEdit.Remove(1, "unknown")))
        ui.submitPlaylistDialog(disk.repo)
        assertEquals(listOf("preview-3", "unknown"), ui.value.playlists.first().trackIds)
    }

    @Test fun staleReorderRetainsDraftWithError() = runBlocking {
        val edit = draft().copy(positions = listOf(2, 0, 1))
        ui.value = ui.value.changePlaylistDialog(edit)
        disk.repo.addTrack(edit.editing!!.id, "new")
        ui.submitPlaylistDialog(disk.repo)
        assertEquals(edit.copy(error = R.string.stale_edit), ui.value.playlistDialog)
    }

    @Test fun favoriteSortingUsesAddedTimeAndStableTies() {
        val dates = mapOf("preview-1" to 4L, "preview-3" to 6L, "preview-2" to 6L)
        val songs = collectionEntries(CollectionKind.FAVORITES, emptyList(), dates.keys, favoriteDates = dates)
        fun ids(sort: CollectionOrder) = songs.ordered(sort).map { it.tracks.single().id }
        assertEquals(listOf("preview-2", "preview-3", "preview-1"), ids(CollectionOrder.NEWEST))
        assertEquals("preview-1", ids(CollectionOrder.OLDEST).first())
        assertEquals("preview-3", ids(CollectionOrder.ASCENDING).first())
        assertEquals(ids(CollectionOrder.ASCENDING).reversed(), ids(CollectionOrder.DESCENDING))
    }

    @Test fun favoritesHaveIndependentSort() {
        val view = LibraryView(kind = CollectionKind.FAVORITES).sortedBy(CollectionOrder.OLDEST)
        assertEquals(CollectionOrder.OLDEST, view.order)
        assertEquals(CollectionOrder.NEWEST, view.copy(kind = CollectionKind.PLAYLISTS).order)
        assertEquals(CollectionOrder.ASCENDING, view.copy(kind = CollectionKind.SONGS).order)
    }

    @Test fun favoritesDisableWhileLoadingBlockedOrSaving() {
        assertFalse(LibraryActions(favorites = DocumentState.Loading).enabled("x"))
        assertFalse(LibraryActions(favorites = DocumentState.Blocked<String>(StorageProblem.FULL, null)).enabled("x"))
        val saving = LibraryActions(pending = setOf("x"))
        assertFalse(saving.enabled("x"))
        assertTrue(saving.enabled("other"))
    }

    @Test fun explicitRestoreRequiredOnlyForCandidates() {
        assertEquals(setOf(StorageProblem.EMPTY_RECOVERY, StorageProblem.RECOVERY_REQUIRED),
            StorageProblem.entries.filter { it.confirmRestore }.toSet())
        assertEquals(R.string.favorite_unsupported, StorageProblem.UNSUPPORTED.favoriteMessage())
    }

    @Test fun resolverNeverSubstitutesAnotherTrack() {
        val resolver = TrackResolver(previewTracks)
        assertNull(resolver.resolve("gone"))
        assertEquals(previewTracks.last(), resolver.resolve(previewTracks.last().id))
        assertEquals(previewTracks.drop(1), resolver.candidates(listOf("gone", previewTracks.first().id)))
    }

    @Test fun catalogRejectsDuplicateAndBlankIds() {
        assertThrows(IllegalArgumentException::class.java) { TrackResolver(previewTracks + previewTracks.first()) }
        assertThrows(IllegalArgumentException::class.java) { TrackResolver(listOf(previewTracks.first().copy(id = ""))) }
    }
}

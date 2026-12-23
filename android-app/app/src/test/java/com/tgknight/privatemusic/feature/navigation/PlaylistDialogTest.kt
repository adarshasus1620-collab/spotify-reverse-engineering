package com.tgknight.privatemusic.feature.navigation

import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.library.PlaylistEdit
import com.tgknight.privatemusic.domain.library.PlaylistRepository
import com.tgknight.privatemusic.domain.library.PlaylistRules
import com.tgknight.privatemusic.feature.library.PlaylistDialogState
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistDialogTest {
    private val playlist = Playlist("one", "Morning", createdAtEpochMs = 0L)
    private val library = AppUiState(
        backStack = listOf(AppDestination.Library),
        playlists = listOf(playlist)
    )
    private val details = library.navigate(AppDestination.PlaylistDetails(playlist.id))
    private val confirmation = PlaylistDialogState(deleteTarget = playlist)
    private val repository = RecordingRepository()

    @Test
    fun invalidInputStaysEditableAndOnlyTheCorrectedNameIsSaved() = runBlocking {
        val state = MutableStateFlow(library.changePlaylistDialog(PlaylistDialogState(name = "   ")))
        state.submitPlaylistDialog(repository)
        val empty = checkNotNull(state.value.playlistDialog)
        assertEquals("   ", empty.name)
        assertEquals(R.string.playlist_name_required, empty.error)

        val longName = "x".repeat(PlaylistRules.MAX_NAME_LENGTH + 1)
        state.value = state.value.changePlaylistDialog(empty.edit(longName))
        state.submitPlaylistDialog(repository)
        val overlong = checkNotNull(state.value.playlistDialog)
        assertEquals(longName, overlong.name)
        assertEquals(R.string.playlist_name_too_long, overlong.error)
        assertTrue(repository.created.isEmpty())

        val corrected = overlong.edit("  Road trip  ")
        assertNull(corrected.error)
        state.value = state.value.changePlaylistDialog(corrected)
        state.submitPlaylistDialog(repository)
        assertEquals(listOf("Road trip"), repository.created)
        assertEquals("Road trip", state.value.playlists.last().name)
        assertNull(state.value.playlistDialog)
    }

    @Test
    fun failedCreatePreservesTheOriginalDraftForRetry() = runBlocking {
        val draft = PlaylistDialogState(name = "  Road trip  ")
        val state = MutableStateFlow(library.changePlaylistDialog(draft))
        repository.fail = true
        state.submitPlaylistDialog(repository)
        assertEquals(draft.copy(error = R.string.playlist_create_error), state.value.playlistDialog)
        assertEquals(library.playlists, state.value.playlists)

        repository.fail = false
        state.submitPlaylistDialog(repository)
        assertNull(state.value.playlistDialog)
        assertEquals(2, state.value.playlists.size)
    }

    @Test
    fun dismissingConfirmationLeavesThePlaylistUntouched() = runBlocking {
        val state = MutableStateFlow(details.changePlaylistDialog(confirmation))
        state.value = state.value.changePlaylistDialog(null)
        state.submitPlaylistDialog(repository)
        assertEquals(details, state.value)
        assertTrue(repository.deleted.isEmpty())
    }

    @Test
    fun failedDeletionStaysOnDetailsAndCanBeRetried() = runBlocking {
        val state = MutableStateFlow(details.changePlaylistDialog(confirmation))
        repository.fail = true
        state.submitPlaylistDialog(repository)
        assertEquals(details.backStack, state.value.backStack)
        assertEquals(details.playlists, state.value.playlists)
        assertEquals(confirmation.copy(error = R.string.playlist_delete_error), state.value.playlistDialog)

        repository.fail = false
        state.submitPlaylistDialog(repository)
        assertNull(state.value.playlistDialog)
        assertEquals(library.backStack, state.value.backStack)
        assertTrue(state.value.playlists.isEmpty())
    }

    @Test
    fun deletionWaitsForStorageAndRejectsRepeatedConfirmation() = runBlocking {
        val state = MutableStateFlow(details.changePlaylistDialog(confirmation))
        val pending = CompletableDeferred<Unit>()
        repository.waitForDelete = pending
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            state.submitPlaylistDialog(repository)
        }
        try {
            assertEquals(details.destination, state.value.destination)
            assertEquals(details.playlists, state.value.playlists)
            assertEquals(confirmation.copy(saving = true), state.value.playlistDialog)
            assertEquals(state.value, state.value.changePlaylistDialog(null))
            repository.waitForDelete = null
            state.submitPlaylistDialog(repository)
            assertEquals(listOf(playlist.id), repository.deleted)
        } finally {
            pending.complete(Unit)
        }
        job.join()
        assertEquals(library.backStack, state.value.backStack)
        assertEquals(R.string.playlist_deleted, state.value.message)
        assertTrue(state.value.playlists.isEmpty())
    }

    @Test
    fun delayedDeletionNeverPopsAnUnrelatedScreen() = runBlocking {
        val state = MutableStateFlow(details.changePlaylistDialog(confirmation))
        val pending = CompletableDeferred<Unit>()
        repository.waitForDelete = pending
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            state.submitPlaylistDialog(repository)
        }
        state.value = state.value.selectTab(AppDestination.Settings).navigate(AppDestination.Privacy)
        pending.complete(Unit)
        job.join()
        assertEquals(AppDestination.Privacy, state.value.destination)
        assertTrue(state.value.playlists.isEmpty())
    }

    private inner class RecordingRepository : PlaylistRepository {
        override val state = MutableStateFlow<DocumentState<Playlist>>(DocumentState.Ready(listOf(playlist), 1))
        override suspend fun load(): Unit = error("Unexpected read")
        override suspend fun recoverCandidate(): Unit = error("Unexpected recovery")
        val created = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        var fail = false
        var waitForDelete: CompletableDeferred<Unit>? = null

        override suspend fun create(name: String): Playlist {
            if (fail) throw IOException("Simulated storage failure")
            created.add(name)
            val createdPlaylist = Playlist("new", name, createdAtEpochMs = 0L)
            state.value = DocumentState.Ready(listOf(playlist, createdPlaylist), 2)
            return createdPlaylist
        }

        override suspend fun edit(expected: Playlist, edit: PlaylistEdit) = error("Unexpected edit")
        override suspend fun delete(id: String, expected: Playlist?) {
            deleted.add(id)
            waitForDelete?.await()
            state.value = DocumentState.Ready(emptyList(), 2)
            if (fail) throw IOException("Simulated storage failure")
        }

        override suspend fun addTrack(playlistId: String, trackId: String) = error("Unexpected add")
    }
}

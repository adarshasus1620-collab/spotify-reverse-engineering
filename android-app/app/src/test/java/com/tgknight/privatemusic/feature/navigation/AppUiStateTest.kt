package com.tgknight.privatemusic.feature.navigation

import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.core.storage.Fixture
import com.tgknight.privatemusic.core.storage.JsonFavoritesDataSource
import com.tgknight.privatemusic.data.library.LocalFavoritesRepository
import com.tgknight.privatemusic.domain.library.Favorite
import com.tgknight.privatemusic.feature.home.previewTracks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AppUiStateTest {
    @Test
    fun navigationPushesAndBackReturnsToPreviousDestination() {
        val initial = AppUiState()
        val player = initial.navigate(AppDestination.Player)

        assertEquals(AppDestination.Player, player.destination)
        assertEquals(AppDestination.Home, player.goBack().destination)
        assertEquals(initial, initial.goBack())
    }

    @Test
    fun favoriteToggleAddsThenRemovesTrackId() = runBlocking {
        val repository = LocalFavoritesRepository(JsonFavoritesDataSource(Fixture()))
        fun snapshot() = AppUiState(favoriteDates = repository.state.value.datesByTrack())
        repository.add(Favorite("track-1", 1))
        assertEquals(setOf("track-1"), snapshot().favoriteTrackIds)
        repository.remove("track-1")
        assertEquals(emptySet<String>(), snapshot().favoriteTrackIds)
    }

    @Test
    fun selectedPreviewTrackIsReflectedInState() {
        assertEquals(
            "preview-3",
            AppUiState().selectPreviewTrack("preview-3").selectedPreviewTrackId
        )
    }

    @Test
    fun repeatedQueueSelectionsKeepOnePlayerAndReturnToTheOriginalTab() {
        var state = AppUiState().selectTab(AppDestination.Search).navigate(AppDestination.Player)
        repeat(10) { index ->
            val track = previewTracks[index % previewTracks.size]
            val queue = state.navigate(AppDestination.Queue).navigate(AppDestination.Queue)
            assertEquals(listOf(AppDestination.Search, AppDestination.Player, AppDestination.Queue), queue.backStack)

            state = queue.selectPreviewTrack(track.id).navigate(AppDestination.Player)
            assertEquals(listOf(AppDestination.Search, AppDestination.Player), state.backStack)
            assertEquals(track, state.selectedPreviewTrack)
            assertEquals(track, state.goBack().selectedPreviewTrack)
        }
        assertEquals(AppDestination.Search, state.goBack().destination)
    }

    @Test
    fun reopeningFromMiniPlayerKeepsSelectionAndBackFromQueueReturnsToPlayer() {
        val track = previewTracks.last()
        val library = AppUiState().selectTab(AppDestination.Library).selectPreviewTrack(track.id)
        val player = library.navigate(AppDestination.Player)
        val queue = player.navigate(AppDestination.Queue)

        assertEquals(player, queue.goBack())
        assertEquals(player, queue.navigate(AppDestination.Player))
        assertEquals(track, player.goBack().navigate(AppDestination.Player).selectedPreviewTrack)
    }
}

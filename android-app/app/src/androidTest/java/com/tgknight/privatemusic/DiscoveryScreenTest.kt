package com.tgknight.privatemusic

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.feature.library.LibraryScreen
import com.tgknight.privatemusic.feature.library.LibraryView
import com.tgknight.privatemusic.feature.library.PlaylistDetailsScreen
import com.tgknight.privatemusic.feature.search.SearchScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DiscoveryScreenTest {
    @get:Rule val compose = createComposeRule()

    private val playlist = Playlist("local", "Weekend", listOf("preview-1"), 1L)

    @Test
    fun selectingACategoryFiltersMatchesAndClearingReturnsToBrowse() {
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.RED) {
                var query by remember { mutableStateOf("") }
                SearchScreen(PaddingValues(), query, listOf(playlist), { query = it }, {}, {})
            }
        }
        compose.onNodeWithText("Albums").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("water")
        compose.onNode(hasText("Albums") and isSelected()).assertIsSelected()
        compose.onNodeWithText("Open Water").assertIsDisplayed()
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithText("Browse collections").assertIsDisplayed()
    }

    @Test
    fun playlistGridKeepsCountsAndOpensTheSamePlaylist() {
        var opened: Playlist? = null
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                var view by remember { mutableStateOf(LibraryView()) }
                LibraryScreen(
                    PaddingValues(), listOf(playlist), emptySet(), view, { view = it },
                    {}, { opened = it }, {}, {}
                )
            }
        }
        compose.onNodeWithContentDescription("Show grid").performClick()
        compose.onNodeWithContentDescription("Show list").assertIsDisplayed()
        compose.onNodeWithText("1 track").performClick()
        compose.runOnIdle { assertEquals(playlist, opened) }
    }

    @Test
    fun savedTracksHaveNoAddButtonAndMenuRequestsConfirmation() {
        var target: Playlist? = null
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                PlaylistDetailsScreen(playlist, PaddingValues(), { target = it }, { _, _ -> }, {}, {})
            }
        }
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("Quiet Current"))
        compose.onNodeWithContentDescription("Add Quiet Current to playlist").assertDoesNotExist()
        list.performScrollToNode(hasText("Weekend"))
        compose.onNodeWithContentDescription("Options for Weekend").performClick()
        compose.onNodeWithText("Delete playlist").performClick()
        compose.runOnIdle { assertEquals(playlist, target) }
    }
}

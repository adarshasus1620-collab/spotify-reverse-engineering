package com.tgknight.privatemusic

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.domain.library.PlaylistEdit
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.library.FavoriteButton
import com.tgknight.privatemusic.feature.library.LibraryActions
import com.tgknight.privatemusic.feature.library.LocalLibrary
import com.tgknight.privatemusic.feature.library.PlaylistDetailsScreen
import com.tgknight.privatemusic.feature.library.PlaylistDialog
import com.tgknight.privatemusic.feature.library.PlaylistDialogState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LibraryManagementDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val playlist = Playlist("p", "Set", listOf("preview-1", "unknown"), 3)

    @Test fun favoriteControlsShareTheSameSelection() {
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.RED) {
                var dates by remember { mutableStateOf(emptyMap<String, Long>()) }
                val actions = LibraryActions(dates, setFavorite = { id, add ->
                    dates = if (add) dates + (id to 1L) else dates - id
                })
                CompositionLocalProvider(LocalLibrary provides actions) {
                    Column { repeat(2) { FavoriteButton(previewTracks.first()) } }
                }
            }
        }
        compose.onAllNodesWithContentDescription("Favorite Quiet Current")[0].performClick()
        compose.onAllNodesWithContentDescription("Remove Quiet Current from favorites")[1].assertIsSelected()
    }

    @Test fun removalTargetsVisibleOccurrence() {
        var choice: PlaylistDialogState? = null
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.RED) {
                CompositionLocalProvider(LocalLibrary provides LibraryActions(showDialog = { choice = it })) {
                    PlaylistDetailsScreen(playlist, PaddingValues(), {}, { _, _ -> }, {}, {})
                }
            }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Quiet Current"))
        compose.onNodeWithContentDescription("Options for Quiet Current, position 1").performClick()
        compose.onNodeWithText("Remove from playlist").performClick()
        compose.runOnIdle { assertEquals(PlaylistEdit.Remove(0, "preview-1"), choice?.removal) }
    }

    @Test fun accessibleMoveIsOnlyADraftUntilSave() {
        var saved: List<Int>? = null
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.RED) {
                var draft by remember {
                    mutableStateOf(PlaylistDialogState(editing = playlist, positions = listOf(0, 1)))
                }
                PlaylistDialog(draft, { if (it != null) draft = it }, { saved = draft.positions })
            }
        }
        compose.onNodeWithContentDescription("Move Quiet Current down from position 1").performClick()
        compose.runOnIdle { assertEquals(null, saved) }
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertEquals(listOf(1, 0), saved) }
    }

    @Test fun editingPresentsExistingNameAndDescription() {
        var saved: PlaylistDialogState? = null
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.RED) {
                var draft by remember {
                    mutableStateOf(PlaylistDialogState(name = playlist.name, editing = playlist, description = "Notes"))
                }
                PlaylistDialog(draft, { if (it != null) draft = it }, { saved = draft })
            }
        }
        compose.onNodeWithContentDescription("Name").performTextReplacement("New")
        compose.onNodeWithText("Notes").performTextReplacement("Updated")
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle {
            assertEquals("New", saved?.name)
            assertEquals("Updated", saved?.description)
        }
    }
}

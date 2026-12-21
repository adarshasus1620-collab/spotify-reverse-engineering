package com.tgknight.privatemusic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.domain.settings.UserPreferences
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.library.PlaylistDetailsScreen
import com.tgknight.privatemusic.feature.player.PlayerScreen
import com.tgknight.privatemusic.feature.player.QueueScreen
import com.tgknight.privatemusic.feature.settings.PrivacyScreen
import com.tgknight.privatemusic.feature.settings.SettingsScreen
import org.junit.Rule
import org.junit.Test

class MiniPlayerTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun upwardMiniDragAndDownwardArtworkDragPreserveTheSamePreview() {
        val mini = hasContentDescription("Quiet Current by Mira Sol", substring = true)
        compose.onNode(mini).performTouchInput {
            swipe(center, center - Offset(0f, height * 8f), durationMillis = 160)
        }
        compose.onNode(hasTestTag("expandedCover")).assertIsDisplayed().performTouchInput {
            swipe(center, center + Offset(0f, height * 1.3f), durationMillis = 160)
        }
        compose.onNode(mini).assertIsDisplayed()
    }

    @Test
    fun minimizingShowsTheSelectedQueueTrackInTheMiniPlayer() {
        compose.onNode(hasContentDescription("Preview only", substring = true)).performClick()
        compose.onNode(hasContentDescription("Queue")).performClick()
        val title = previewTracks.last().title
        compose.onNode(hasScrollToIndexAction() and !hasAnyAncestor(hasTestTag("musicSidebar")))
            .performScrollToNode(hasText(title))
        compose.onNodeWithText(title).performClick()
        compose.onNode(hasContentDescription("Minimize")).performClick()
        compose.onNode(hasContentDescription("$title by ${previewTracks.last().artist}", substring = true))
            .assertIsDisplayed()
    }
}

class CompactScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun playerFooterIsReachable() {
        compose.setContent {
            Box(Modifier.size(280.dp, 200.dp)) {
                PlayerScreen(PaddingValues(), previewTracks.first(), emptySet(), {}, {}, {}, onTrackSelected = {})
            }
        }
        compose.onNodeWithText("Preview only · No audio").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun lastQueueItemIsReachable() {
        compose.setContent {
            Box(Modifier.size(280.dp, 200.dp)) { QueueScreen(previewTracks.first(), {}) {} }
        }
        val title = previewTracks.last().title
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(title))
        compose.onNodeWithText(title).assertIsDisplayed()
    }

    @Test
    fun settingsPrivacyButtonIsReachable() {
        compose.setContent {
            Box(Modifier.size(280.dp, 200.dp)) {
                SettingsScreen(PaddingValues(), UserPreferences(), {}, {}, {})
            }
        }
        compose.onNodeWithText("Open privacy dashboard").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun privacyBackButtonIsReachable() {
        compose.setContent {
            Box(Modifier.size(280.dp, 200.dp)) { PrivacyScreen(PaddingValues()) {} }
        }
        compose.onNodeWithText("Back to settings").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun playlistDeleteButtonIsReachable() {
        val playlist = Playlist("one", "Morning", createdAtEpochMs = 0L)
        compose.setContent {
            Box(Modifier.size(280.dp, 200.dp)) {
                PlaylistDetailsScreen(playlist, PaddingValues(), {}, { _, _ -> }, {}, {})
            }
        }
        compose.onNode(hasContentDescription("Options for Morning")).performClick()
        compose.onNodeWithText("Delete playlist").performScrollTo().assertIsDisplayed()
    }
}

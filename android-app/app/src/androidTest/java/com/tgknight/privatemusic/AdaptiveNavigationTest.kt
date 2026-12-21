package com.tgknight.privatemusic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.designsystem.adaptive.AdaptiveLayoutPolicy
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.feature.navigation.AdaptiveScaffold
import com.tgknight.privatemusic.feature.navigation.AppUiState
import com.tgknight.privatemusic.feature.player.GlassMiniPlayer
import com.tgknight.privatemusic.feature.navigation.scrollKey
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AdaptiveNavigationTest {
    @get:Rule val compose = createComposeRule()

    private var state by mutableStateOf(AppUiState(selectedPreviewTrackId = "preview-2"))
    private var creates = 0
    private var expanded by mutableStateOf(false)

    private fun render() {
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                val width = if (expanded) 1024.dp else 320.dp
                CompositionLocalProvider(
                    LocalMusicLayout provides AdaptiveLayoutPolicy.resolve(width, 768.dp),
                    LocalMusicMotion provides MusicMotion.DISABLED
                ) {
                    Box(Modifier.size(width, 600.dp)) {
                        AdaptiveScaffold(
                            state, remember { SnackbarHostState() },
                            onSelect = { state = state.selectTab(it) },
                            onPlaylist = { state = state.openSidebarPlaylist(it) },
                            onTrack = { state = state.selectPreviewTrack(it.id) },
                            onOpen = { state = state.navigate(AppDestination.Player) },
                            onCreate = { creates++ }
                        ) { screen, padding ->
                            LazyColumn(contentPadding = padding) {
                                items(100) { Text("${screen.scrollKey} item $it") }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun searchAndTrackStaySelectedWhenSwitchingToSidebar() {
        render()
        compose.onNodeWithText("Search").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Search").assertIsSelected()
        compose.runOnIdle { expanded = true }
        compose.onNodeWithTag("musicSidebar").assertIsDisplayed()
        compose.onNodeWithText("Search").assertIsSelected()
        compose.onNode(hasContentDescription("Paper Satellites by North Window", substring = true)).assertIsDisplayed()
    }

    @Test
    fun lastRowClearsPlayerAndHomeScrollSurvivesTabSwitch() {
        render()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(99)
        compose.onNodeWithText("Your Library").performClick()
        compose.onNodeWithText("Your Library").assertIsSelected()
        compose.onNodeWithText("Home").performClick()
        val last = compose.onNodeWithText("home item 99").assertIsDisplayed().fetchSemanticsNode()
        val player = compose.onNode(hasContentDescription("Preview only", substring = true)).fetchSemanticsNode()
        assertTrue(last.boundsInRoot.bottom <= player.boundsInRoot.top)
    }

    @Test
    fun miniPlayerOpensAndRestoresTheCurrentTrackWithoutSimulatingPlayback() {
        render()
        compose.onNode(hasContentDescription("Paper Satellites by North Window", substring = true)).performClick()
        compose.runOnIdle {
            assertTrue(state.destination == AppDestination.Player)
            state = state.selectPreviewTrack("preview-4").goBack()
        }
        compose.onNode(hasContentDescription("Slow Orbit by Elm & Echo", substring = true)).assertIsDisplayed()
        compose.onNode(hasContentDescription("Paper Satellites by North Window", substring = true)).assertDoesNotExist()
    }

    @Test
    fun compactTabsExposeAccessibleNamesTouchTargetsAndSelection() {
        render()
        for (tab in listOf("Home", "Settings", "Search", "Your Library")) {
            val item = compose.onNodeWithText(tab)
            item.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
            item.assertIsSelected()
        }
    }

    @Test
    fun createDoesNotChangeSelectedTab() {
        render()
        compose.onNodeWithText("Search").performClick()
        compose.onNodeWithText("Create").performClick()
        compose.runOnIdle { assertTrue(creates == 1) }
        compose.onNodeWithText("Search").assertIsSelected()
    }

    @Test
    fun compactPreviewHasOneDisabledControl() {
        render()
        compose.onNodeWithContentDescription("Play unavailable in preview").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Next track unavailable in preview").assertDoesNotExist()
    }

    @Test
    fun widePreviewControlsRemainDisabled() {
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                GlassMiniPlayer(state.selectedPreviewTrack, {}, Modifier.requiredWidth(500.dp))
            }
        }
        compose.onNodeWithContentDescription("Play unavailable in preview").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Next track unavailable in preview").assertIsNotEnabled()
    }
}

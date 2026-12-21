package com.tgknight.privatemusic

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.designsystem.adaptive.AdaptiveLayoutPolicy
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.artwork.ArtworkCache
import com.tgknight.privatemusic.core.designsystem.artwork.COVER_EDGE
import com.tgknight.privatemusic.core.designsystem.artwork.PreviewArtwork
import com.tgknight.privatemusic.core.designsystem.components.ArtworkGradientBackground
import com.tgknight.privatemusic.core.designsystem.components.GroupedSettingsCard
import com.tgknight.privatemusic.core.designsystem.components.IOSSearchField
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicTrackRow
import com.tgknight.privatemusic.core.designsystem.components.PlaybackSlider
import com.tgknight.privatemusic.core.designsystem.glass.GlassIconButton
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.player.PlayerControls
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MusicComponentTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun previewPositionExposesNoSeekActionAndFavoriteIsSelectable() {
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                var selected by remember { mutableStateOf(false) }
                Column(Modifier.width(280.dp)) {
                    GlassIconButton(MusicGlyph.Favorite, "Favorite", { selected = !selected }, isSelected = selected)
                    PlaybackSlider(0f, "Preview position")
                }
            }
        }
        compose.onNodeWithContentDescription("Favorite")
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Preview position").assertIsNotEnabled()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetProgress))
    }

    @Test
    fun playerGlassKeepsPreviewTransportDisabledAndActionsAvailable() {
        val track = previewTracks.first()
        var queueOpened = false
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.RED) {
                var favorite by remember { mutableStateOf(false) }
                PlayerControls(track, favorite, { favorite = !favorite }, { queueOpened = true }, false)
            }
        }
        for (label in listOf(
            "Shuffle", "Previous track", "Play unavailable in preview", "Next track", "Repeat",
            "Volume unavailable in preview"
        )) {
            compose.onNodeWithContentDescription(label).assertIsNotEnabled()
                .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        }
        compose.onNodeWithContentDescription("Playback position, preview only").assertIsNotEnabled()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetProgress))
        compose.onNodeWithContentDescription("Favorite ${track.title}").performClick()
        compose.onNodeWithContentDescription("Remove ${track.title} from favorites").assertIsSelected()
        compose.onNodeWithContentDescription("Queue").performClick()
        compose.runOnIdle { assertTrue(queueOpened) }
    }

    @Test
    fun searchClearsTheExternalQuery() {
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.RED) {
                var query by remember { mutableStateOf("") }
                IOSSearchField(query, { query = it }, Modifier.width(280.dp))
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("mira")
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithContentDescription("Clear search").assertDoesNotExist()
        compose.onNodeWithText("Songs, artists, albums").assertIsDisplayed()
    }

    @Test
    fun rowRemainsActionableAsTheLayoutPolicyChanges() {
        var expanded by mutableStateOf(false)
        val track = previewTracks.first()
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                val width = if (expanded) 1024.dp else 280.dp
                CompositionLocalProvider(LocalMusicLayout provides AdaptiveLayoutPolicy.resolve(width, 768.dp)) {
                    ArtworkGradientBackground(PreviewArtwork.CURRENT.palette, Modifier.width(width)) {
                        GroupedSettingsCard {
                            MusicTrackRow(track, onClick = { expanded = true }) { Text("3:34") }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText(track.title).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(track.artist).assertIsDisplayed()
        compose.runOnIdle { assertTrue(expanded) }
    }
}

class ArtworkCacheTest {
    @Test
    fun bundledJpegsDecodeAtRequestedSizeAndCacheEvictsByBytes() = runBlocking {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val cache = ArtworkCache(resources, 150 * 1024)
        for (cover in PreviewArtwork.entries) {
            val bitmap = checkNotNull(cache.load(cover, 8))
            assertTrue(bitmap.width in (COVER_EDGE / 8)..(COVER_EDGE / 8 + 1))
            assertEquals(bitmap.width, bitmap.height)
            assertSame(bitmap, cache.load(cover, 8))
            assertNull(cache.cached(cover, 4))
        }
        assertNull(cache.cached(PreviewArtwork.CURRENT, 8))
        cache.onTrimMemory(20)
        assertNull(cache.cached(PreviewArtwork.HOURGLASS, 8))
    }
}

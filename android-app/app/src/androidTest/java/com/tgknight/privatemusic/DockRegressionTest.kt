package com.tgknight.privatemusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalGlassQuality
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.navigation.FloatingControls
import com.tgknight.privatemusic.feature.navigation.MusicTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DockRegressionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun gapMasksHighContrastContentAndBlocksClicksInBothAppearances() {
        var dark by mutableStateOf(true)
        var clicks = 0
        compose.setContent {
            PrivateMusicTheme(dark, AccentColor.RED) {
                CompositionLocalProvider(LocalGlassQuality provides GlassQuality.LIGHTWEIGHT) {
                    Box(Modifier.width(320.dp).testTag("dock")) {
                        Box(Modifier.matchParentSize().background(Color.Magenta).clickable { clicks++ })
                        FloatingControls(previewTracks.first(), MusicTab.HOME, false, {}, {}, {}, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        for (night in listOf(true, false)) {
            compose.runOnIdle { dark = night }
            val dock = compose.onNodeWithTag("dock")
            val bounds = dock.fetchSemanticsNode().boundsInRoot
            val mini = compose.onNode(hasContentDescription("Preview only", substring = true)).fetchSemanticsNode()
            val home = compose.onNodeWithText("Home").fetchSemanticsNode()
            val gap = Offset(bounds.width / 2, (mini.boundsInRoot.bottom + home.boundsInRoot.top) / 2 - bounds.top)
            val pixel = dock.captureToImage().toPixelMap()[gap.x.toInt(), gap.y.toInt()]
            assertTrue("Unexpected magenta bleed: $pixel", kotlin.math.abs(pixel.red - pixel.green) < 0.05f)
            dock.performTouchInput { click(gap) }
            compose.runOnIdle { assertEquals(0, clicks) }
        }
    }

    @Test
    fun dockTargetsSurviveTextScaling() {
        var scale by mutableStateOf(1f)
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.BLUE) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    FloatingControls(previewTracks.first(), MusicTab.HOME, false, {}, {}, {}, Modifier.width(280.dp))
                }
            }
        }
        for (size in listOf(1f, 1.5f, 2f)) {
            compose.runOnIdle { scale = size }
            compose.onNodeWithText("Home").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            compose.onNode(hasContentDescription("Preview only", substring = true)).assertHeightIsAtLeast(48.dp)
        }
    }
}

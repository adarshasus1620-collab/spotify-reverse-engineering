package com.tgknight.privatemusic

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.designsystem.glass.DOCK_OPTICS
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalGlassQuality
import com.tgknight.privatemusic.core.designsystem.glass.DockCrop
import com.tgknight.privatemusic.core.designsystem.glass.LiquidGlassSurface
import com.tgknight.privatemusic.core.designsystem.glass.rememberDockBackdrop
import com.tgknight.privatemusic.core.designsystem.glass.LocalDockBackdrop
import com.tgknight.privatemusic.core.designsystem.glass.LocalReflection
import com.tgknight.privatemusic.core.designsystem.glass.dockSource
import com.tgknight.privatemusic.core.designsystem.glass.refract
import com.tgknight.privatemusic.core.designsystem.glass.rememberReflection
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.navigation.FloatingControls
import com.tgknight.privatemusic.feature.navigation.MusicTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GlassOpticsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    @SdkSuppress(minSdkVersion = 33)
    fun shaderCompilesAndBindsTheDiffusedScene() {
        val blur = RenderEffect.createBlurEffect(12f, 12f, Shader.TileMode.CLAMP)
        val bounds = IntRect(0, 0, 320, 60)
        val crop = DockCrop(IntRect.Zero, bounds, bounds, IntSize(80, 15))
        refract(RuntimeShader(DOCK_OPTICS), blur, crop, 1f)
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun changingTheBodyChangesTheSampledLens() {
        var color by mutableStateOf(Color.Red)
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                CompositionLocalProvider(LocalGlassQuality provides GlassQuality.LIGHTWEIGHT) {
                    // Use the production eligibility and sampling path.
                    SampleBody(color)
                }
            }
        }
        fun center(): Color {
            val image = compose.onNodeWithTag("sample").captureToImage().toPixelMap()
            return image[image.width / 2, image.height / 2]
        }
        val red = center()
        compose.runOnIdle { color = Color.Blue }
        val blue = center()
        assertTrue(red.red > blue.red + 0.1f && blue.blue > red.blue + 0.1f)
    }

    @Composable
    private fun SampleBody(color: Color, outsideSource: Color = Color.Transparent) {
        val backdrop = rememberDockBackdrop()
        Box(Modifier.size(160.dp, 56.dp).testTag("sample")) {
            Box(Modifier.matchParentSize().dockSource(backdrop).background(color))
            Box(Modifier.matchParentSize().background(outsideSource))
            CompositionLocalProvider(LocalDockBackdrop provides backdrop) {
                LiquidGlassSurface(Modifier.matchParentSize(), floating = true) {}
            }
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun overlaysOutsideTheBodyCannotFeedBackIntoGlass() {
        var overlay by mutableStateOf(Color.Green)
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.BLUE) {
                SampleBody(Color.Red, overlay)
            }
        }
        fun center(): Color {
            val image = compose.onNodeWithTag("sample").captureToImage().toPixelMap()
            return image[image.width / 2, image.height / 2]
        }
        val before = center()
        assertTrue(before.red > before.green + 0.1f)
        compose.runOnIdle { overlay = Color.Blue }
        assertEquals(before, center())
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun bothLensesTrackDifferentRegionsOfOneScrollingSource() {
        var swap by mutableStateOf(false)
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.MINT) {
                val backdrop = rememberDockBackdrop()
                Box(Modifier.size(220.dp, 120.dp).testTag("pair")) {
                    Column(Modifier.matchParentSize().dockSource(backdrop)) {
                        Box(Modifier.size(220.dp, 60.dp).background(if (swap) Color.Blue else Color.Red))
                        Box(Modifier.size(220.dp, 60.dp).background(if (swap) Color.Red else Color.Blue))
                    }
                    CompositionLocalProvider(LocalDockBackdrop provides backdrop) {
                        Column {
                            LiquidGlassSurface(Modifier.size(220.dp, 56.dp), floating = true) {}
                            Spacer(Modifier.height(8.dp))
                            LiquidGlassSurface(
                                Modifier.size(220.dp, 56.dp), shape = RoundedCornerShape(26.dp), floating = true
                            ) {}
                        }
                    }
                }
            }
        }
        for (flipped in listOf(false, true)) {
            compose.runOnIdle { swap = flipped }
            val image = compose.onNodeWithTag("pair").captureToImage().toPixelMap()
            val top = image[image.width / 2, image.height / 4]
            val bottom = image[image.width / 2, 3 * image.height / 4]
            assertEquals(flipped, top.blue > top.red)
            assertEquals(flipped, bottom.red > bottom.blue)
        }
    }

    @Test
    fun disabledTransportBlocksBothHiddenRowsAndPlayerExpansion() {
        var clicks = 0
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                val track = previewTracks.first()
                val backdrop = rememberDockBackdrop()
                CompositionLocalProvider(
                    LocalDockBackdrop provides backdrop,
                    LocalReflection provides rememberReflection(track.id)
                ) {
                    Box(Modifier.width(320.dp)) {
                        Box(Modifier.matchParentSize().dockSource(backdrop).clickable { clicks++ })
                        FloatingControls(track, MusicTab.HOME, false, {}, { clicks++ }, {})
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Play unavailable in preview")
            .assertIsNotEnabled().performTouchInput { click() }
        compose.runOnIdle { assertEquals(0, clicks) }
    }
}

package com.tgknight.privatemusic.core.designsystem.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.assessGlassQuality
import com.tgknight.privatemusic.core.designsystem.dockAccent
import com.tgknight.privatemusic.core.designsystem.musicColors
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.feature.navigation.lensIcon
import com.tgknight.privatemusic.feature.navigation.lensLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassRenderingTest {
    private fun plan(api: Int, heap: Long = 384, pixels: Long = 2_000_000, gpu: Boolean = true) =
        glassPlan(api, gpu, GlassQuality.STANDARD, heap, pixels, MusicMotion.STANDARD)

    @Test
    fun availabilityFollowsBothPlatformBoundaries() {
        for (api in 24..37) {
            val expected = when {
                api < 31 -> DockTier.EFFICIENT
                api < 33 -> DockTier.STANDARD
                else -> DockTier.ADVANCED
            }
            assertEquals(expected, plan(api).tier)
        }
    }

    @Test
    fun lowRamAndSmallHeapsKeepSamplingWhileSoftwareFallsBack() {
        val pixels = 720L * 1600
        for (heap in listOf(128, 192, 512)) {
            val quality = assessGlassQuality(33, true, true, heap, pixels)
            val glass = glassPlan(33, true, quality, heap.toLong(), pixels, MusicMotion.STANDARD)
            assertEquals(DockTier.EFFICIENT, glass.tier)
            assertTrue(glass.live)
            assertEquals(4, glass.divisor)
            assertEquals(Diffusion.PLATFORM, glass.blur)
        }
        assertEquals(DockTier.STATIC, plan(33, gpu = false).tier)
        assertEquals(DockTier.STATIC, plan(33, pixels = 0).tier)
    }

    @Test
    fun resizingOrSmallerBudgetsKeepDiffusionWithoutShader() {
        assertEquals(DockTier.EFFICIENT, plan(33, 192).tier)
        assertEquals(DockTier.ADVANCED, plan(33, 384, 3_500_000).tier)
        val resized = plan(33, 384, 3_500_001).withoutShader()
        assertEquals(Displacement.BANDS, resized.lens)
        assertEquals(Diffusion.PLATFORM, resized.blur)
        assertTrue(resized.live)
    }

    @Test
    fun readingAreaLimitsLightFromBothInputsAcrossAccents() {
        for (dark in listOf(true, false)) {
            val glass = dockAppearance(dark, true)
            assertTrue(glass.transmission in 0.5f..0.75f)
            assertTrue(glass.edgeTransmission > glass.transmission)
            assertTrue(glass.reflectionMix in 0f..0.08f)
            assertEquals(0f, dockAppearance(dark, false).reflectionMix)
            val brightOrDark = if (dark) Color.White else Color.Black
            // Darken and Lighten choose the guard on this worst-case input.
            val wash = glass.base.copy(alpha = 1 - glass.transmission).compositeOver(brightOrDark)
            val face = glass.guard.compositeOver(wash)
            for (accent in AccentColor.entries) {
                val palette = musicColors(dark, accent)
                val ink = palette.lensLabel
                val lens = palette.dockAccent.copy(alpha = 0.10f).compositeOver(face)
                val a = ink.luminance() + 0.05f
                val b = lens.luminance() + 0.05f
                val ratio = maxOf(a, b) / minOf(a, b)
                assertTrue("dark=$dark accent=$accent ratio=$ratio", ratio >= 4.5f)
                val icon = palette.lensIcon.luminance() + 0.05f
                val iconRatio = maxOf(icon, b) / minOf(icon, b)
                assertTrue("dark=$dark accent=$accent icon=$iconRatio", iconRatio >= 3f)
            }
        }
    }

    @Test
    fun meshCoversTheLensAndNeverFoldsEvenWhenMirrored() {
        for (flipped in listOf(true, false)) {
            val mesh = reflectionMesh(320f, 56f, flipped)
            val stride = (COLUMNS + 1) * 2
            assertEquals(stride * (ROWS + 1), mesh.size)
            assertTrue(mesh[2] < 320f / COLUMNS)
            for (row in 0..ROWS) for (col in 0..COLUMNS) {
                val i = row * stride + col * 2
                val x = mesh[i]
                val y = mesh[i + 1]
                assertTrue(x in 0f..320f && y in 0f..56f)
                if (col == 0 || col == COLUMNS) assertEquals(320f * col / COLUMNS, x)
                if (row == 0 || row == ROWS) assertEquals(if ((row == 0) == flipped) 56f else 0f, y)
                if (col > 0) assertTrue(x > mesh[i - 2])
                if (row > 0) assertEquals(!flipped, y > mesh[i + 1 - stride])
            }
        }
    }
}

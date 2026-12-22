package com.tgknight.privatemusic.feature.player

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.artwork.PreviewArtwork
import com.tgknight.privatemusic.feature.home.previewTracks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPolicyTest {
    @Test
    fun extremeReleaseSpeedsStayBoundedAndInvalidSamplesSettleByDistance() {
        assertEquals(4f, releaseVelocity(18f), 0f)
        assertEquals(-4f, releaseVelocity(-27f), 0f)
        assertEquals(1.3f, releaseVelocity(1.3f), 0f)
        assertTrue(shouldExpand(0.8f, Float.NaN, wasOpen = true))
        assertFalse(shouldExpand(0.1f, Float.POSITIVE_INFINITY, wasOpen = false))
    }

    @Test
    fun glassControlsFitNarrowPanesAndKeepPlayProminent() {
        for (width in listOf(180, 220, 248, 280, 320, 360, 412, 452, 720)) {
            val sizes = transportSizes(width.dp)
            val circles = (sizes.small + sizes.skip) * 2 + sizes.play
            assertTrue(circles + 4.dp * 4 <= width.dp)
            assertTrue(sizes.play > sizes.skip && sizes.skip > sizes.small)
            assertTrue(sizes.play <= 90.dp)
        }
    }

    @Test
    fun eachCoverKeepsItsOwnColorsAcrossAppearances() {
        for (light in listOf(false, true)) {
            val palettes = PreviewArtwork.entries.map { playerPalette(it.palette, light) }
            assertEquals(PreviewArtwork.entries.size, palettes.map { it.dominant }.distinct().size)
            assertEquals(PreviewArtwork.entries.map { it.palette.highlight }, palettes.map { it.highlight })
        }
    }

    @Test
    fun foregroundContrastsWithEachBaseGradientStop() {
        for (cover in PreviewArtwork.entries) {
            for (light in listOf(false, true)) {
                val palette = playerPalette(cover.palette, light)
                val ink = palette.foreground.luminance()
                for (stop in listOf(palette.dominant, palette.secondary, palette.base)) {
                    val ground = stop.luminance()
                    val contrast = (maxOf(ink, ground) + 0.05f) / (minOf(ink, ground) + 0.05f)
                    assertTrue(contrast >= 4.5f)
                }
            }
        }
    }

    @Test
    fun queueExcludesOnlyTheSelectedPreviewInCatalogOrder() {
        for (track in previewTracks) {
            val upcoming = upcomingPreviews(track.id)
            assertEquals(previewTracks - track, upcoming)
            assertEquals(upcoming.size, upcoming.distinctBy { it.id }.size)
        }
    }

    @Test
    fun shortGesturesSettleBackAndDeliberateDragsChangeDestination() {
        assertTrue(shouldExpand(0.91f, 0f, wasOpen = true))
        assertFalse(shouldExpand(0.12f, 0f, wasOpen = false))
        assertTrue(shouldExpand(0.34f, 0f, wasOpen = false))
        assertFalse(shouldExpand(0.64f, 0f, wasOpen = true))
    }

    @Test
    fun releaseDirectionCanReverseTheDrag() {
        assertTrue(shouldExpand(0.60f, 1.5f, wasOpen = true))
        assertFalse(shouldExpand(0.40f, -1.5f, wasOpen = false))
        assertTrue(shouldExpand(0.10f, 2f, wasOpen = false))
        assertFalse(shouldExpand(0.90f, -2f, wasOpen = true))
    }

    @Test
    fun dragClampsAtBothEndsAndUsesCurrentWindowHeight() = runBlocking {
        val expansion = PlayerExpansion(this, false)
        expansion.height = 800f
        expansion.move(-400f)
        assertEquals(0.5f, expansion.progress, 0f)
        expansion.height = 400f
        expansion.move(100f)
        assertEquals(0.25f, expansion.progress, 0f)
        expansion.move(800f)
        assertEquals(0f, expansion.progress, 0f)
        expansion.move(-800f)
        assertEquals(1f, expansion.progress, 0f)
        expansion.settle(false, MusicMotion.DISABLED)
        assertEquals(0f, expansion.progress, 0f)
    }
}

package com.tgknight.privatemusic.core.designsystem.artwork

import androidx.compose.ui.graphics.luminance
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.feature.home.previewTracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewArtworkTest {
    @Test
    fun coversFollowStableTrackIds() {
        val covers = previewTracks.reversed().map { PreviewArtwork.forTrack(it.id) }
        assertEquals(PreviewArtwork.entries.reversed(), covers)
        assertEquals(5, PreviewArtwork.entries.map { it.resource }.distinct().size)
        assertNull(PreviewArtwork.forTrack("unknown"))
    }

    @Test
    fun paletteStopsKeepForegroundReadable() {
        for (cover in PreviewArtwork.entries) {
            val palette = cover.palette
            for (stop in listOf(palette.dominant, palette.secondary, palette.base)) {
                val contrast = (palette.foreground.luminance() + 0.05f) / (stop.luminance() + 0.05f)
                assertTrue(cover.name, contrast >= 4.5f)
            }
        }
    }

    @Test
    fun thumbnailsShareSamplesAndLargeWindowsRespectQualityLimits() {
        assertEquals(16, sampleFor(64, false))
        assertEquals(8, sampleFor(96, false))
        assertEquals(8, sampleFor(160, true))
        assertEquals(4, sampleFor(280, false))
        assertEquals(2, sampleFor(512, false))
        assertEquals(2, sampleFor(4000, true))
        assertEquals(1, sampleFor(4000, false))
    }

    @Test
    fun cacheBudgetIsHeapAwareAndBounded() {
        val mib = 1024 * 1024
        assertEquals(4 * mib, cacheBytes(64L * mib))
        assertEquals(8 * mib, cacheBytes(128L * mib))
        assertEquals(12 * mib, cacheBytes(512L * mib))
    }

    @Test
    fun everyVectorParsesAndIsReused() {
        for (glyph in MusicGlyph.entries) {
            assertTrue(glyph.vector.root.size > 0)
            assertSame(glyph.vector, glyph.vector)
        }
    }
}

package com.tgknight.privatemusic.feature.player

import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.feature.home.previewTracks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPolicyTest {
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

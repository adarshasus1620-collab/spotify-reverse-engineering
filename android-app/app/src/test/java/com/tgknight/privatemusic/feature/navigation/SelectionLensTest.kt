package com.tgknight.privatemusic.feature.navigation

import com.tgknight.privatemusic.core.designsystem.MusicMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionLensTest {
    @Test
    fun movingLensStretchesAndContractsWithoutEnteringCreate() {
        val motion = MusicMotion.STANDARD
        val flying = selectionBounds(3f, 2f, 0f, motion, false)
        assertEquals(1.66f, flying.start, 0.001f)
        assertEquals(3f, flying.end)
        val reverse = selectionBounds(0f, 2f, 3f, motion, false)
        assertEquals(2f, reverse.start)
        assertEquals(3.34f, reverse.end, 0.001f)
        for (lead in listOf(-0.5f, 0f, 1.4f, 3f, 3.5f)) {
            for (trail in listOf(-1f, 0.5f, 3f, 4f)) {
                val lens = selectionBounds(0f, lead, trail, motion, false)
                assertTrue(lens.start >= 0f && lens.end <= 4f)
                assertTrue(lens.end - lens.start in 0.999f..1.341f)
                val rtl = selectionBounds(0f, lead, trail, motion, true)
                assertEquals(5f - lens.end, rtl.start)
                assertEquals(5f - lens.start, rtl.end)
            }
        }
    }

    @Test
    fun reducedMotionIgnoresResidualSpringVelocity() {
        for (motion in listOf(MusicMotion.REDUCED, MusicMotion.DISABLED)) {
            for (i in navigationTabs.indices) {
                val lens = selectionBounds(i.toFloat(), 0.7f, 2.4f, motion, false)
                assertEquals(i.toFloat(), lens.start)
                assertEquals(i + 1f, lens.end)
            }
        }
    }
}

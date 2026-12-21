package com.tgknight.privatemusic.core.designsystem.adaptive

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutPolicyTest {
    private val policy = AdaptiveLayoutPolicy

    @Test
    fun widthBoundariesUseTheCurrentWindow() {
        val cases = mapOf(
            0 to WindowWidth.COMPACT, 599 to WindowWidth.COMPACT,
            600 to WindowWidth.MEDIUM, 839 to WindowWidth.MEDIUM,
            840 to WindowWidth.EXPANDED, 1199 to WindowWidth.EXPANDED,
            1200 to WindowWidth.LARGE, 1599 to WindowWidth.LARGE,
            1600 to WindowWidth.EXTRA_LARGE
        )
        cases.forEach { (width, expected) ->
            assertEquals("width=$width", expected, policy.resolve(width.dp, 960.dp).widthClass)
        }
    }

    @Test
    fun heightIsIndependentOfWidth() {
        for (width in listOf(320.dp, 840.dp, 1600.dp)) {
            assertEquals(WindowHeight.COMPACT, policy.resolve(width, 479.dp).heightClass)
            assertEquals(WindowHeight.MEDIUM, policy.resolve(width, 480.dp).heightClass)
            assertEquals(WindowHeight.MEDIUM, policy.resolve(width, 899.dp).heightClass)
            assertEquals(WindowHeight.EXPANDED, policy.resolve(width, 900.dp).heightClass)
        }
    }

    @Test
    fun compactAndMediumUseFloatingNavigationWithDifferentGridDensity() {
        val phone = policy.resolve(360.dp, 800.dp)
        val tablet = policy.resolve(720.dp, 960.dp)
        assertEquals(NavigationLayout.FLOATING, phone.navigation)
        assertEquals(NavigationLayout.FLOATING, tablet.navigation)
        assertEquals(2, phone.searchColumns)
        assertEquals(3, phone.playlistColumns)
        assertEquals(PlayerLayout.STACKED, phone.player)
        assertTrue(tablet.searchColumns > phone.searchColumns)
        assertTrue(tablet.playlistColumns > phone.playlistColumns)
        assertTrue(tablet.spacing.contentMargin > phone.spacing.contentMargin)
    }

    @Test
    fun expandedWindowOnlyEnablesPanesThatFit() {
        val narrow = policy.resolve(840.dp, 960.dp)
        val wide = policy.resolve(1280.dp, 800.dp)
        assertEquals(NavigationLayout.SIDEBAR, narrow.navigation)
        assertFalse(narrow.showLibraryDetail)
        assertFalse(narrow.showQueuePanel)
        assertEquals(NavigationLayout.SIDEBAR, wide.navigation)
        assertTrue(wide.showLibraryDetail)
        assertTrue(wide.showQueuePanel)
        assertEquals(PlayerLayout.SIDE_BY_SIDE, wide.player)
    }

    @Test
    fun landscapeKeepsUsableControlsInShortAndNarrowWindows() {
        val landscape = policy.resolve(900.dp, 360.dp)
        assertEquals(PlayerLayout.SIDE_BY_SIDE, landscape.player)
        assertEquals(NavigationLayout.FLOATING, landscape.navigation)
        assertFalse(landscape.showQueuePanel)
        assertEquals(PlayerLayout.STACKED, policy.resolve(640.dp, 220.dp).player)
        assertEquals(PlayerLayout.STACKED, policy.resolve(640.dp, 360.dp, fontScale = 2f).player)
    }

    @Test
    fun insetsReducePaneSpaceWithoutReclassifyingTheWindow() {
        val layout = policy.resolve(850.dp, 700.dp, horizontalInsets = 40.dp)
        assertEquals(WindowWidth.EXPANDED, layout.widthClass)
        assertEquals(NavigationLayout.FLOATING, layout.navigation)
        val short = policy.resolve(1200.dp, 500.dp, verticalInsets = 48.dp)
        assertFalse(short.showQueuePanel)
        assertFalse(short.showLibraryDetail)
    }

    @Test
    fun largeTextAndTransientZeroSizeNeverProduceAnEmptyGrid() {
        val largeText = policy.resolve(360.dp, 800.dp, fontScale = 2f)
        assertEquals(1, largeText.searchColumns)
        assertEquals(1, largeText.playlistColumns)
        val zero = policy.resolve(0.dp, 0.dp, horizontalInsets = 32.dp)
        assertEquals(1, zero.searchColumns)
        assertEquals(1, zero.playlistColumns)
        assertFalse(zero.showLibraryDetail)
        assertEquals(48.dp, zero.spacing.touchTarget)
    }
}

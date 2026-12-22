package com.tgknight.privatemusic.feature.navigation

import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.adaptive.AdaptiveLayoutPolicy
import com.tgknight.privatemusic.core.designsystem.adaptive.NavigationLayout
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.feature.home.previewTracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationPolicyTest {
    @Test
    fun representativeWindowsRetainUsableTargetsAndAdjustGridDensity() {
        val windows = listOf(
            280 to 480, 320 to 568, 360 to 640, 360 to 800, 412 to 915,
            640 to 360, 720 to 400, 600 to 960, 800 to 1280, 1024 to 768,
            1280 to 800, 1600 to 1000
        )
        for ((width, height) in windows) {
            val normal = AdaptiveLayoutPolicy.resolve(width.dp, height.dp)
            for (scale in listOf(1f, 1.5f, 2f)) {
                val layout = AdaptiveLayoutPolicy.resolve(width.dp, height.dp, scale)
                val dock = dockMetrics(width.dp, height.dp)
                assertTrue(layout.searchColumns in 1..normal.searchColumns)
                assertTrue(layout.playlistColumns >= 1)
                assertTrue(layout.spacing.touchTarget >= 48.dp)
                assertTrue(dock.miniHeight >= 48.dp && dock.barHeight - 8.dp >= 48.dp)
                assertTrue(navigationWidth(width.dp - 40.dp, scale) / NAVIGATION_SLOTS >= 48.dp)
                assertEquals(normal.navigation, layout.navigation)
            }
        }
    }

    @Test
    fun safeInsetsCanCollapseSidebarWithoutChangingNavigationState() {
        val state = AppUiState().selectTab(AppDestination.Settings).navigate(AppDestination.Privacy)
        val full = AdaptiveLayoutPolicy.resolve(860.dp, 510.dp)
        val inset = AdaptiveLayoutPolicy.resolve(860.dp, 510.dp, horizontalInsets = 40.dp, verticalInsets = 48.dp)
        assertEquals(NavigationLayout.SIDEBAR, full.navigation)
        assertEquals(NavigationLayout.FLOATING, inset.navigation)
        assertEquals(MusicTab.SETTINGS, state.activeTab)
        assertEquals(AppDestination.Settings, state.goBack().destination)
    }

    @Test
    fun phoneDockTracksTheReferenceProportions() {
        val dock = dockMetrics(360.dp, 760.dp)
        assertEquals(52f, dock.miniHeight.value, 0.5f)
        assertEquals(64.dp, dock.barHeight)
        assertEquals(360.dp, navigationWidth(360.dp, 1f))
    }

    @Test
    fun resizingPreservesTouchTargetsAndRestrictsOverflowToTinyRows() {
        for (width in 140..430) {
            val row = navigationWidth(width.dp, 1f)
            assertTrue(row / NAVIGATION_SLOTS >= 48.dp)
            assertEquals(maxOf(width, 240).dp, row)
        }
    }

    @Test
    fun playerAndQueueKeepTheOriginatingTab() {
        for (tab in MusicTab.entries) {
            val root = AppUiState().selectTab(tab.destination)
            val player = root.navigate(AppDestination.Player)
            val queue = player.navigate(AppDestination.Queue)
            assertEquals(tab, root.activeTab)
            assertEquals(tab, player.activeTab)
            assertEquals(tab, queue.activeTab)
            assertEquals(root, queue.goBack().goBack())
        }
    }

    @Test
    fun shortcutsReplaceEarlierPlaylistAndRetainPreviewAndQuery() {
        val chosen = previewTracks.last()
        val initial = AppUiState(searchQuery = "after").selectTab(AppDestination.Search)
            .selectPreviewTrack(chosen.id)
        val details = initial.openSidebarPlaylist("first").openSidebarPlaylist("second")
        assertEquals(MusicTab.LIBRARY, details.activeTab)
        assertEquals(listOf(AppDestination.Library, AppDestination.PlaylistDetails("second")), details.backStack)
        assertEquals(chosen, details.goBack().selectedPreviewTrack)
        assertEquals("after", details.selectTab(AppDestination.Search).searchQuery)
    }

    @Test
    fun childDestinationsDetermineTheSelectedTab() {
        assertEquals(MusicTab.SETTINGS, AppUiState().navigate(AppDestination.Privacy).activeTab)
        val details = AppUiState().navigate(AppDestination.PlaylistDetails("p"))
        assertEquals(MusicTab.LIBRARY, details.navigate(AppDestination.Player).navigate(AppDestination.Queue).activeTab)
    }

    @Test
    fun screenKeysAreStableAndDistinctEvenForPlaylistNamesMatchingTabs() {
        val destinations = MusicTab.entries.map { it.destination } + listOf(
            AppDestination.Queue, AppDestination.Player, AppDestination.Privacy,
            AppDestination.PlaylistDetails("home"), AppDestination.PlaylistDetails("library")
        )
        assertEquals(destinations.size, destinations.map { it.scrollKey }.distinct().size)
        assertEquals(AppDestination.PlaylistDetails("home").scrollKey, destinations[7].scrollKey)
    }

    @Test
    fun floatingControlsReflowForAvailableWidthAndHeight() {
        assertTrue(dockMetrics(640.dp, 360.dp).compact)
        assertEquals(48.dp, dockMetrics(320.dp, 200.dp).miniHeight)
        assertEquals(56.dp, dockMetrics(320.dp, 200.dp).barHeight)
        assertEquals(64.dp, dockMetrics(600.dp, 960.dp).barHeight)
        assertEquals(NavigationLayout.SIDEBAR, AdaptiveLayoutPolicy.resolve(1024.dp, 768.dp).navigation)
    }

    @Test
    fun labelsRemainAvailableAtLargeFontScalesAndNarrowWidths() {
        assertEquals(420.dp, navigationWidth(330.dp, 2f))
        assertEquals(240.dp, navigationWidth(160.dp, 1f))
        assertEquals(500.dp, navigationWidth(500.dp, 1.2f))
    }

    @Test
    fun createIsTheOnlyActionAndHasNoDestination() {
        assertEquals(listOf(MusicTab.HOME, MusicTab.SEARCH, MusicTab.LIBRARY, MusicTab.SETTINGS), navigationTabs)
        assertEquals(navigationTabs.size + 1, NAVIGATION_SLOTS)
        assertEquals(MusicTab.entries.toSet(), navigationTabs.toSet())
    }

    @Test
    fun playerAndQueueLeavePlaylistAnchoredUntilDismissal() {
        val details = AppDestination.PlaylistDetails("mix")
        val root = AppUiState().navigate(details)
        val player = root.navigate(AppDestination.Player)
        val queue = player.navigate(AppDestination.Queue)
        assertEquals(details, player.browsingDestination)
        assertEquals(details, queue.browsingDestination)
        val picked = queue.selectPreviewTrack("preview-4").navigate(AppDestination.Player)
        assertEquals(player.backStack, picked.backStack)
        assertEquals(details, picked.goBack().destination)
        assertEquals("preview-4", picked.goBack().selectedPreviewTrackId)
    }
}

package com.tgknight.privatemusic.feature.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.navigation.AppDestination

internal enum class MusicTab(
    val destination: AppDestination,
    @param:StringRes val label: Int,
    val glyph: MusicGlyph
) {
    HOME(AppDestination.Home, R.string.tab_home, MusicGlyph.Home),
    LIBRARY(AppDestination.Library, R.string.your_library, MusicGlyph.Library),
    SETTINGS(AppDestination.Settings, R.string.tab_settings, MusicGlyph.Settings),
    SEARCH(AppDestination.Search, R.string.tab_search, MusicGlyph.Search)
}

// The player and queue inherit the most recent browsing destination.
internal val AppUiState.activeTab: MusicTab
    get() {
        for (screen in backStack.asReversed()) {
            when (screen) {
                AppDestination.Home -> return MusicTab.HOME
                AppDestination.Search -> return MusicTab.SEARCH
                AppDestination.Library, is AppDestination.PlaylistDetails -> return MusicTab.LIBRARY
                AppDestination.Settings, AppDestination.Privacy -> return MusicTab.SETTINGS
                AppDestination.Player, AppDestination.Queue -> continue
            }
        }
        return MusicTab.HOME
    }

// SaveableStateHolder requires Bundle-compatible keys. Keep each playlist independent.
internal val AppDestination.scrollKey: String
    get() = when (this) {
        AppDestination.Home -> "home"
        AppDestination.Library -> "library"
        AppDestination.Settings -> "settings"
        AppDestination.Search -> "search"
        AppDestination.Privacy -> "privacy"
        AppDestination.Player -> "player"
        AppDestination.Queue -> "queue"
        is AppDestination.PlaylistDetails -> "playlist/$playlistId"
    }

// Create is an action, never part of the destination stack or selected state.
internal val navigationTabs = listOf(MusicTab.HOME, MusicTab.SEARCH, MusicTab.LIBRARY, MusicTab.SETTINGS)
internal const val NAVIGATION_SLOTS = 5

internal data class DockMetrics(val miniHeight: Dp, val barHeight: Dp, val compact: Boolean)

internal fun dockMetrics(width: Dp, height: Dp): DockMetrics {
    val compact = height < 400.dp
    return DockMetrics(
        miniHeight = if (compact) 48.dp else (width * 0.145f).coerceIn(48.dp, 60.dp),
        barHeight = if (compact) 56.dp else 64.dp,
        compact = compact
    )
}

// Grow the scrollable row only when the effective label or touch widths require it.
internal fun navigationWidth(available: Dp, fontScale: Float): Dp =
    maxOf(available, maxOf(48.dp, 42.dp * fontScale) * NAVIGATION_SLOTS)

internal val AppUiState.browsingDestination: AppDestination
    get() = backStack.lastOrNull { it != AppDestination.Player && it != AppDestination.Queue }
        ?: AppDestination.Home

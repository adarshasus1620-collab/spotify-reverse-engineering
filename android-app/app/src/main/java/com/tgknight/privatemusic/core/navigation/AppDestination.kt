package com.tgknight.privatemusic.core.navigation

sealed interface AppDestination {
    data object Home : AppDestination
    data object Search : AppDestination
    data object Library : AppDestination
    data object Player : AppDestination
    data object Queue : AppDestination
    data object Settings : AppDestination
    data object Privacy : AppDestination
    data class PlaylistDetails(val playlistId: String) : AppDestination
}

package com.tgknight.privatemusic.feature.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.feature.discovery.CollectionKind
import com.tgknight.privatemusic.feature.home.HomeScreen
import com.tgknight.privatemusic.feature.library.LibraryScreen
import com.tgknight.privatemusic.feature.library.LibraryView
import com.tgknight.privatemusic.feature.library.PlaylistDetailsScreen
import com.tgknight.privatemusic.feature.library.PlaylistDialog
import com.tgknight.privatemusic.feature.library.PlaylistDialogState
import com.tgknight.privatemusic.feature.player.PlayerScreen
import com.tgknight.privatemusic.feature.player.PlayerTransitionHost
import com.tgknight.privatemusic.feature.search.SearchScreen
import com.tgknight.privatemusic.feature.settings.PrivacyScreen
import com.tgknight.privatemusic.feature.settings.SettingsScreen

@Composable
fun PrivateMusicApp(appViewModel: AppViewModel, onDarkThemeChanged: (Boolean) -> Unit) {
    val state by appViewModel.state.collectAsState()
    val darkTheme = when (state.preferences.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val immersive = state.destination == AppDestination.Player || state.destination == AppDestination.Queue
    val darkBars = darkTheme || state.destination == AppDestination.Queue
    LaunchedEffect(darkBars) { onDarkThemeChanged(darkBars) }
    PrivateMusicTheme(darkTheme = darkTheme, accentColor = state.preferences.accentColor) {
        val snackbarHostState = remember { SnackbarHostState() }
        BackHandler(enabled = state.backStack.size > 1) { appViewModel.goBack() }

        val message = state.message?.let { stringResource(it) }
        LaunchedEffect(message) {
            message?.let {
                snackbarHostState.showSnackbar(it)
                appViewModel.dismissMessage()
            }
        }

        val selectedTrack = state.selectedPreviewTrack
        var library by rememberSaveable(stateSaver = LibraryView.Saver) { mutableStateOf(LibraryView()) }
        fun openPlaylist(playlist: Playlist) {
            library = library.copy(kind = CollectionKind.PLAYLISTS)
            appViewModel.navigate(AppDestination.PlaylistDetails(playlist.id))
        }
        fun deletePlaylist(playlist: Playlist) {
            appViewModel.changePlaylistDialog(PlaylistDialogState(deleteTarget = playlist))
        }
        state.playlistDialog?.let {
            PlaylistDialog(it, appViewModel::changePlaylistDialog, appViewModel::confirmPlaylistDialog)
        }
        PlayerTransitionHost(
            open = immersive,
            onChange = { expand ->
                if (expand) appViewModel.navigate(AppDestination.Player)
                else if (immersive) appViewModel.goBack()
            },
            browsing = {
                AdaptiveScaffold(
                    state = state,
                    snackbar = snackbarHostState,
                    onSelect = appViewModel::selectTab,
                    onPlaylist = {
                        library = library.copy(kind = CollectionKind.PLAYLISTS)
                        appViewModel.openSidebarPlaylist(it)
                    },
                    onTrack = appViewModel::openPreviewTrack,
                    onOpen = { appViewModel.navigate(AppDestination.Player) },
                    onCreate = { appViewModel.changePlaylistDialog(PlaylistDialogState()) }
                ) { destination, contentPadding ->
                    when (destination) {
                        AppDestination.Home -> HomeScreen(
                            padding = contentPadding,
                            playlists = state.playlists,
                            onCollection = {
                                library = library.copy(kind = it)
                                appViewModel.navigate(AppDestination.Library)
                            },
                            onPlaylist = ::openPlaylist,
                            onSettings = { appViewModel.navigate(AppDestination.Settings) },
                            onTrackSelected = appViewModel::openPreviewTrack
                        )
                        AppDestination.Search -> SearchScreen(
                            padding = contentPadding,
                            query = state.searchQuery,
                            playlists = state.playlists,
                            onPlaylist = ::openPlaylist,
                            onQueryChange = appViewModel::updateSearchQuery,
                            onTrackSelected = appViewModel::openPreviewTrack
                        )
                        AppDestination.Library, is AppDestination.PlaylistDetails -> {
                            val id = (destination as? AppDestination.PlaylistDetails)?.playlistId
                            val split = id != null && LocalMusicLayout.current.showLibraryDetail
                            Row(Modifier.fillMaxSize()) {
                                if (id == null || split) {
                                    Box(Modifier.weight(1f)) {
                                        LibraryScreen(
                                            contentPadding, state.playlists, state.favoriteTrackIds, library,
                                            onView = { library = it },
                                            onCreatePlaylist = { appViewModel.changePlaylistDialog(PlaylistDialogState()) },
                                            onOpenPlaylist = ::openPlaylist,
                                            onDelete = ::deletePlaylist,
                                            onTrackSelected = appViewModel::openPreviewTrack,
                                            selectedId = id
                                        )
                                    }
                                }
                                if (split) VerticalDivider()
                                if (id != null) {
                                    Box(Modifier.weight(1f)) {
                                        PlaylistDetailsScreen(
                                            state.playlists.firstOrNull { it.id == id }, contentPadding,
                                            onDelete = ::deletePlaylist, onAddTrack = appViewModel::addTrackToPlaylist,
                                            onBack = appViewModel::goBack, onTrackSelected = appViewModel::openPreviewTrack
                                        )
                                    }
                                }
                            }
                        }
                        AppDestination.Player, AppDestination.Queue -> Unit // Handled by the full-window overlay.
                        AppDestination.Settings -> SettingsScreen(
                            padding = contentPadding,
                            preferences = state.preferences,
                            onThemeMode = appViewModel::setThemeMode,
                            onAccentColor = appViewModel::setAccentColor,
                            onNavigate = appViewModel::navigate
                        )
                        AppDestination.Privacy -> PrivacyScreen(
                            padding = contentPadding,
                            onBack = appViewModel::goBack
                        )
                    }
                }
            }
        ) {
            PlayerScreen(
                padding = PaddingValues(),
                track = selectedTrack,
                favoriteTrackIds = state.favoriteTrackIds,
                onFavorite = appViewModel::toggleFavorite,
                onNavigate = { if (immersive) appViewModel.navigate(it) },
                onBack = { if (immersive) appViewModel.goBack() },
                queueOpen = state.destination == AppDestination.Queue,
                onTrackSelected = appViewModel::openPreviewTrack
            )
        }
    }
}

package com.tgknight.privatemusic.feature.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.tgknight.privatemusic.feature.player.LocalPlayback
import com.tgknight.privatemusic.feature.player.LocalCollectionAction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.feature.discovery.CollectionKind
import com.tgknight.privatemusic.feature.home.HomeScreen
import com.tgknight.privatemusic.feature.library.LibraryActions
import com.tgknight.privatemusic.feature.library.LibraryScreen
import com.tgknight.privatemusic.feature.library.LibraryView
import com.tgknight.privatemusic.feature.library.LocalLibrary
import com.tgknight.privatemusic.feature.library.PlaylistDetailsScreen
import com.tgknight.privatemusic.feature.library.PlaylistDialog
import com.tgknight.privatemusic.feature.library.PlaylistDialogState
import com.tgknight.privatemusic.feature.library.confirmRestore
import com.tgknight.privatemusic.feature.library.favoriteMessage
import com.tgknight.privatemusic.feature.player.PlayerScreen
import com.tgknight.privatemusic.feature.player.PlayerTransitionHost
import com.tgknight.privatemusic.feature.search.SearchScreen
import com.tgknight.privatemusic.feature.settings.SettingsScreen

@Composable
fun PrivateMusicApp(appViewModel: AppViewModel, onDarkThemeChanged: (Boolean) -> Unit) {
    val base by appViewModel.state.collectAsState()
    val activeId by appViewModel.activeTrackId.collectAsState()
    val storageState by appViewModel.owner.catalog.state.collectAsState()
    val snapshot = storageState.visible?.entries?.singleOrNull()
    val catalog by androidx.compose.runtime.produceState(
        com.tgknight.privatemusic.feature.discovery.PreviewCatalog, snapshot
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.tgknight.privatemusic.feature.discovery.TrackResolver(
                snapshot?.entries.orEmpty().map { it.track } + com.tgknight.privatemusic.feature.home.previewTracks,
                snapshot?.aliases.orEmpty()
            )
        }
    }
    val dates = remember(catalog, base.favoriteDates) { catalog.favoriteDates(base.favoriteDates) }
    val state = base.copy(favoriteDates = dates, selectedLocalTrack = activeId?.let(catalog::resolve) ?: base.selectedLocalTrack?.let { song ->
        catalog.resolve(song.id) ?: song.copy(
            availability = com.tgknight.privatemusic.core.model.TrackAvailability.UNVERIFIED)
    })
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

        val storage = state.playlistStatus
        val favorites = state.favoriteStatus
        val favoriteIssue = (favorites as? DocumentState.Blocked)?.problem
        val playlistIssue = (storage as? DocumentState.Blocked)?.problem
        val showFavorite = favoriteIssue != null && (immersive || playlistIssue == null)
        val problem = if (showFavorite) favoriteIssue else playlistIssue
        val recover = problem?.confirmRestore == true
        val retryPreferences = state.message == R.string.preferences_load_error
        val message = (state.message ?: if (showFavorite) problem?.favoriteMessage() else problem?.messageId())?.let { stringResource(it) }
        val action = when {
            state.message != null && !retryPreferences -> null
            recover && !retryPreferences -> stringResource(R.string.storage_restore)
            problem != null || retryPreferences -> stringResource(R.string.storage_retry)
            else -> null
        }
        val dialogOpen = state.playlistDialog != null
        LaunchedEffect(message, action, showFavorite, dialogOpen, problem, state.destination) {
            if (message != null && !dialogOpen) {
                val result = snackbarHostState.showSnackbar(
                    message, actionLabel = action, withDismissAction = action != null,
                    duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long
                )
                if (state.message != null) appViewModel.dismissMessage()
                if (result == SnackbarResult.ActionPerformed) {
                    if (retryPreferences) appViewModel.observePreferences()
                    else if (problem != null) appViewModel.retryLibrary(showFavorite, recover)
                }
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
        val actions = remember(state.favoriteDates, state.pendingFavorites, favorites, storage) {
            LibraryActions(state.favoriteDates, state.pendingFavorites, favorites, storage,
                appViewModel::setFavorite, appViewModel::changePlaylistDialog, appViewModel::retryLibrary)
        }
        val openImport = com.tgknight.privatemusic.feature.importmusic.importMenu(appViewModel.owner, storageState)
        CompositionLocalProvider(
            LocalPlayback provides appViewModel.playback,
            LocalCollectionAction provides appViewModel::openCollection,
            LocalLibrary provides actions,
            com.tgknight.privatemusic.feature.discovery.LocalCatalog provides catalog,
            com.tgknight.privatemusic.feature.importmusic.LocalImport provides openImport,
            com.tgknight.privatemusic.core.designsystem.artwork.LocalSongs provides snapshot
        ) {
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
                        onTrack = appViewModel::openTrack,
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
                                onTrackSelected = appViewModel::openTrack
                            )
                            AppDestination.Search -> SearchScreen(
                                padding = contentPadding,
                                query = state.searchQuery,
                                playlists = state.playlists,
                                onPlaylist = ::openPlaylist,
                                onQueryChange = appViewModel::updateSearchQuery,
                                onTrackSelected = appViewModel::openTrack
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
                                                onTrackSelected = appViewModel::openTrack,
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
                                                onBack = appViewModel::goBack, onTrackSelected = appViewModel::openTrack
                                            )
                                        }
                                    }
                                }
                            }
                            AppDestination.Player, AppDestination.Queue -> Unit // Handled by the full-window overlay.
                            AppDestination.Settings, AppDestination.Privacy -> SettingsScreen(
                                padding = contentPadding,
                                preferences = state.preferences,
                                onThemeMode = appViewModel::setThemeMode,
                                onAccentColor = appViewModel::setAccentColor,
                                privacyOpen = destination == AppDestination.Privacy,
                                onBack = appViewModel::goBack,
                                onNavigate = appViewModel::navigate
                            )
                        }
                    }
                }
            ) {
                PlayerScreen(
                    padding = PaddingValues(),
                    track = selectedTrack,
                    favoriteTrackIds = state.favoriteTrackIds,
                    onFavorite = { appViewModel.setFavorite(it, it !in state.favoriteTrackIds) },
                    onNavigate = { if (immersive) appViewModel.navigate(it) },
                    onBack = { if (immersive) appViewModel.goBack() },
                    queueOpen = state.destination == AppDestination.Queue,
                    onTrackSelected = appViewModel::openTrack
                )
            }
        }
        if (immersive) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                SnackbarHost(snackbarHostState, Modifier.navigationBarsPadding())
            }
        }
    }
}

package com.tgknight.privatemusic.feature.navigation

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tgknight.privatemusic.PrivateMusicApplication
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.library.PlaylistRepository
import com.tgknight.privatemusic.domain.library.PlaylistStorageState
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.domain.settings.UserPreferences
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.library.PlaylistDialogState
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppUiState(
    val backStack: List<AppDestination> = listOf(AppDestination.Home),
    val preferences: UserPreferences = UserPreferences(),
    val playlists: List<Playlist> = emptyList(),
    val searchQuery: String = "",
    val favoriteTrackIds: Set<String> = emptySet(),
    val selectedPreviewTrackId: String = "preview-1",
    val playlistDialog: PlaylistDialogState? = null,
    @param:StringRes val message: Int? = null
) {
    val destination: AppDestination
        get() = backStack.last()

    val selectedPreviewTrack: Track
        get() = previewTracks.firstOrNull { it.id == selectedPreviewTrackId } ?: previewTracks.first()

    fun selectTab(destination: AppDestination): AppUiState =
        copy(backStack = listOf(destination), message = null)

    fun openSidebarPlaylist(id: String): AppUiState =
        selectTab(AppDestination.Library).navigate(AppDestination.PlaylistDetails(id))

    fun navigate(destination: AppDestination): AppUiState {
        if (this.destination == destination) return this
        // Switching rows in the expanded Library replaces the detail pane.
        // Back always returns to the original collection, even after resizing.
        if (this.destination is AppDestination.PlaylistDetails && destination is AppDestination.PlaylistDetails) {
            return copy(backStack = backStack.dropLast(1) + destination, message = null)
        }
        // Picking a queue item returns to the existing player and its original parent.
        val index = backStack.indexOf(destination)
        val stack = if (index >= 0) backStack.take(index + 1) else backStack + destination
        return copy(backStack = stack, message = null)
    }

    fun changePlaylistDialog(dialog: PlaylistDialogState?): AppUiState =
        if (playlistDialog?.saving == true) this else copy(playlistDialog = dialog)

    fun goBack(): AppUiState =
        if (backStack.size > 1) copy(backStack = backStack.dropLast(1)) else this

    fun toggleFavorite(trackId: String): AppUiState =
        copy(
            favoriteTrackIds = if (trackId in favoriteTrackIds) {
                favoriteTrackIds - trackId
            } else {
                favoriteTrackIds + trackId
            }
        )

    fun selectPreviewTrack(trackId: String): AppUiState = copy(selectedPreviewTrackId = trackId)
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val owner = application as PrivateMusicApplication
    private val playlistRepository = owner.playlists
    private val preferencesRepository = owner.preferences
    val storage = playlistRepository.state
    private var preferenceJob: Job? = null
    private val mutableState = MutableStateFlow(AppUiState())
    val state = mutableState.asStateFlow()

    init {
        observePreferences()
        viewModelScope.launch {
            storage.collect { snapshot ->
                val visible = when (snapshot) {
                    is PlaylistStorageState.Ready -> snapshot
                    is PlaylistStorageState.Blocked -> snapshot.lastGood
                    PlaylistStorageState.Loading -> null
                }
                if (visible != null) {
                    mutableState.update {
                        it.copy(
                            playlists = visible.playlists,
                            message = if (snapshot is PlaylistStorageState.Ready && snapshot.recovered) {
                                R.string.storage_recovered
                            } else it.message
                        )
                    }
                }
            }
        }
        if (storage.value == PlaylistStorageState.Loading) retryStorage()
    }

    fun retryStorage(recover: Boolean = false) {
        viewModelScope.launch {
            if (recover) playlistRepository.recoverCandidate() else playlistRepository.load()
        }
    }

    fun observePreferences() {
        preferenceJob?.cancel()
        preferenceJob = viewModelScope.launch {
            preferencesRepository.preferences
                .retry(2) { cause ->
                    if (cause !is IOException) return@retry false
                    delay(500)
                    true
                }
                .catch { exception ->
                    if (exception is IOException) {
                        mutableState.update { it.copy(message = R.string.preferences_load_error) }
                    } else {
                        throw exception
                    }
                }
                .collect { preferences -> mutableState.update { it.copy(preferences = preferences) } }
        }
    }

    fun selectTab(destination: AppDestination) {
        mutableState.update { it.selectTab(destination) }
    }

    fun openSidebarPlaylist(id: String) {
        mutableState.update { it.openSidebarPlaylist(id) }
    }

    fun navigate(destination: AppDestination) {
        mutableState.update { it.navigate(destination) }
    }

    fun goBack() {
        mutableState.update { it.goBack() }
    }

    fun updateSearchQuery(query: String) {
        mutableState.update { it.copy(searchQuery = query) }
    }

    fun toggleFavorite(trackId: String) {
        mutableState.update { it.toggleFavorite(trackId) }
    }

    fun openPreviewTrack(track: Track) {
        mutableState.update { it.selectPreviewTrack(track.id).navigate(AppDestination.Player) }
    }

    fun changePlaylistDialog(dialog: PlaylistDialogState?) {
        mutableState.update { it.changePlaylistDialog(dialog) }
    }

    fun confirmPlaylistDialog() {
        viewModelScope.launch { mutableState.submitPlaylistDialog(playlistRepository) }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            try {
                playlistRepository.addTrack(playlistId, trackId)
            } catch (failure: IOException) {
                mutableState.update { it.copy(message = failure.messageId(R.string.playlist_add_error)) }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        persistPreferences { preferencesRepository.setThemeMode(mode) }
    }

    fun setAccentColor(color: AccentColor) {
        persistPreferences { preferencesRepository.setAccentColor(color) }
    }

    private fun persistPreferences(update: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                update()
            } catch (_: IOException) {
                mutableState.update { it.copy(message = R.string.preferences_save_error) }
            }
        }
    }

    fun dismissMessage() {
        mutableState.update { it.copy(message = null) }
    }
}

internal suspend fun MutableStateFlow<AppUiState>.submitPlaylistDialog(repository: PlaylistRepository) {
    val dialog = value.playlistDialog ?: return
    if (dialog.saving) return
    val target = dialog.deleteTarget
    val name = dialog.normalizedName
    if (target == null && name == null) {
        update { it.copy(playlistDialog = dialog.copy(error = dialog.nameError)) }
        return
    }

    update { it.copy(playlistDialog = dialog.copy(saving = true, error = null)) }
    try {
        if (target == null) {
            repository.create(checkNotNull(name))
            val committed = repository.committedPlaylists()
            update { state ->
                state.copy(
                    playlists = committed,
                    playlistDialog = null,
                    message = R.string.playlist_created
                )
            }
        } else {
            repository.delete(target.id)
            val committed = repository.committedPlaylists()
            update { state ->
                val details = AppDestination.PlaylistDetails(target.id)
                val next = if (state.destination == details) state.goBack() else state
                next.copy(
                    playlists = committed,
                    playlistDialog = null,
                    message = R.string.playlist_deleted
                )
            }
        }
    } catch (failure: IOException) {
        val fallback = if (target == null) R.string.playlist_create_error else R.string.playlist_delete_error
        update { it.copy(playlistDialog = dialog.copy(error = failure.messageId(fallback))) }
    }
}


private fun PlaylistRepository.committedPlaylists(): List<Playlist> = when (val snapshot = state.value) {
    is PlaylistStorageState.Ready -> snapshot.playlists
    is PlaylistStorageState.Blocked -> snapshot.lastGood?.playlists.orEmpty()
    PlaylistStorageState.Loading -> error("Storage did not publish the committed playlist snapshot")
}

private fun IOException.messageId(fallback: Int): Int =
    (this as? StorageException)?.problem?.messageId() ?: fallback

@StringRes
internal fun StorageProblem.messageId(): Int = when (this) {
    StorageProblem.FULL -> R.string.storage_full
    StorageProblem.CORRUPT -> R.string.storage_corrupt
    StorageProblem.UNSUPPORTED -> R.string.storage_unsupported
    StorageProblem.LIMIT -> R.string.storage_limit
    StorageProblem.RECOVERY_REQUIRED -> R.string.storage_candidate
    StorageProblem.EMPTY_RECOVERY -> R.string.storage_empty_candidate
    StorageProblem.CONFLICT -> R.string.storage_conflict
    StorageProblem.UNCERTAIN -> R.string.storage_uncertain
    StorageProblem.MISSING_PLAYLIST -> R.string.playlist_missing
    StorageProblem.INACCESSIBLE -> R.string.storage_inaccessible
    StorageProblem.INVALID -> R.string.storage_invalid
    StorageProblem.WRITE_FAILED -> R.string.storage_write_failed
}

package com.tgknight.privatemusic.feature.navigation

import android.app.Application
import android.app.KeyguardManager
import android.os.PowerManager
import com.tgknight.privatemusic.playback.CatalogOpener
import com.tgknight.privatemusic.playback.Media3PlaybackEngine
import com.tgknight.privatemusic.playback.PlaybackCoordinator
import com.tgknight.privatemusic.domain.library.CatalogSnapshot
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tgknight.privatemusic.PrivateMusicApplication
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.library.Favorite
import com.tgknight.privatemusic.domain.library.PlaylistEdit
import com.tgknight.privatemusic.domain.library.PlaylistRepository
import com.tgknight.privatemusic.domain.library.PlaylistRules
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.domain.settings.ThemeMode
import com.tgknight.privatemusic.domain.settings.UserPreferences
import com.tgknight.privatemusic.feature.home.previewTracks
import com.tgknight.privatemusic.feature.library.PlaylistDialogState
import com.tgknight.privatemusic.feature.library.favoriteMessage
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun DocumentState<Favorite>.datesByTrack(): Map<String, Long> =
    visible?.entries?.associate { it.trackId to it.addedAtEpochMs }.orEmpty()

data class AppUiState(
    val backStack: List<AppDestination> = listOf(AppDestination.Home),
    val preferences: UserPreferences = UserPreferences(),
    val playlistStatus: DocumentState<Playlist> = DocumentState.Loading,
    val favoriteStatus: DocumentState<Favorite> = DocumentState.Loading,
    val playlists: List<Playlist> = emptyList(),
    val searchQuery: String = "",
    val favoriteDates: Map<String, Long> = emptyMap(),
    val pendingFavorites: Set<String> = emptySet(),
    val selectedLocalTrack: Track? = null,
    val selectedPreviewTrackId: String = "preview-1",
    val playlistDialog: PlaylistDialogState? = null,
    @param:StringRes val message: Int? = null
) {
    val favoriteTrackIds get() = favoriteDates.keys
    val destination: AppDestination
        get() = backStack.last()

    val selectedPreviewTrack: Track
        get() = selectedLocalTrack ?: previewTracks.firstOrNull { it.id == selectedPreviewTrackId } ?: previewTracks.first()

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

    fun selectPreviewTrack(trackId: String): AppUiState = copy(selectedPreviewTrackId = trackId, selectedLocalTrack = null)
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    internal val owner = application as PrivateMusicApplication
    private val power = application.getSystemService(PowerManager::class.java)
    private val keyguard = application.getSystemService(KeyguardManager::class.java)
    internal val playback = PlaybackCoordinator(
        viewModelScope, Media3PlaybackEngine(owner, CatalogOpener(owner, owner.catalog)), owner.audioSources,
        { (owner.catalog.state.value as? DocumentState.Ready<CatalogSnapshot>)?.entries?.singleOrNull() },
        { power?.isInteractive == true && keyguard?.isKeyguardLocked == false },
        save = owner.playbackCheckpoints::save
    )
    internal val activeTrackId = playback.state.map { it.sequence.current }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val playlistRepository = owner.playlists
    private val preferencesRepository = owner.preferences
    private val storage = playlistRepository.state
    private val favoriteStorage = owner.favorites.state
    private var preferenceJob: Job? = null
    private val mutableState = MutableStateFlow(AppUiState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            owner.catalog.state.collect { playback.reconcile((it as? DocumentState.Ready)?.entries?.singleOrNull()) }
        }
        viewModelScope.launch { restoreSelection() }
        viewModelScope.launch {
            owner.playbackCheckpoints.writeFailed.collect { failed ->
                if (failed) mutableState.update { it.copy(message = R.string.playback_save_error) }
            }
        }
        observePreferences()
        viewModelScope.launch {
            favoriteStorage.collect { snapshot ->
                val dates = withContext(Dispatchers.Default) { snapshot.datesByTrack() }
                if (favoriteStorage.value == snapshot) {
                    mutableState.update {
                        it.copy(
                            favoriteStatus = snapshot,
                            favoriteDates = dates,
                            message = if (snapshot is DocumentState.Ready && snapshot.recovered) {
                                R.string.favorites_recovered
                            } else it.message
                        )
                    }
                }
            }
        }
        if (favoriteStorage.value == DocumentState.Loading) retryLibrary(true, false)
        viewModelScope.launch {
            storage.collect { snapshot ->
                mutableState.update {
                    it.copy(
                        playlistStatus = snapshot,
                        playlists = snapshot.visible?.entries.orEmpty(),
                        message = if (snapshot is DocumentState.Ready && snapshot.recovered) {
                            R.string.storage_recovered
                        } else it.message
                    )
                }
            }
        }
        if (storage.value == DocumentState.Loading) retryStorage()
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

    fun retryLibrary(favorites: Boolean, recover: Boolean) {
        if (!favorites) return retryStorage(recover)
        viewModelScope.launch {
            if (recover) owner.favorites.recoverCandidate() else owner.favorites.load()
        }
    }

    fun setFavorite(id: String, desired: Boolean) {
        if (favoriteStorage.value !is DocumentState.Ready || id in state.value.pendingFavorites) return
        mutableState.update { it.copy(pendingFavorites = it.pendingFavorites + id) }
        viewModelScope.launch {
            try {
                if (desired) owner.favorites.add(Favorite(id, System.currentTimeMillis()))
                else owner.favorites.remove(id)
                // Keep the button disabled until the UI projection catches up with this commit.
                state.first { it.favoriteStatus == favoriteStorage.value }
            } catch (error: IOException) {
                val message = (error as? StorageException)?.problem?.favoriteMessage() ?: R.string.favorite_failed
                mutableState.update { it.copy(message = message) }
            } finally {
                mutableState.update { it.copy(pendingFavorites = it.pendingFavorites - id) }
            }
        }
    }

    private suspend fun restoreSelection() {
        val point = try {
            owner.playbackCheckpoints.read()
        } catch (_: IOException) {
            if (playback.canRestore) mutableState.update { it.copy(message = R.string.playback_restore_error) }
            return
        } ?: return
        if (!playback.canRestore) return
        if (point.trackId.startsWith("preview-")) {
            if (previewTracks.any { it.id == point.trackId }) {
                mutableState.update { it.selectPreviewTrack(point.trackId) }
            }
            return
        }
        // onResume loads/reconciles the catalog independently. Never restore from a blocked snapshot.
        owner.catalog.state.first { it is DocumentState.Ready }
        if (playback.canRestore && !playback.restore(point)) {
            mutableState.update { it.copy(message = R.string.playback_restore_missing) }
        }
    }

    override fun onCleared() {
        playback.background()
        super.onCleared()
    }

    fun openTrack(track: Track) = openCollection(track, listOf(track))

    internal fun openCollection(track: Track, collection: List<Track>) {
        playback.select(track, collection.map { it.id })
        mutableState.update {
            val next = if (track.origin == com.tgknight.privatemusic.core.model.TrackOrigin.LOCAL)
                it.copy(selectedLocalTrack = track) else it.selectPreviewTrack(track.id)
            next.navigate(AppDestination.Player)
        }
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
    val isMetadata = dialog.editing != null && dialog.removal == null && dialog.positions == null
    if (isMetadata && dialog.description.length > PlaylistRules.MAX_DESCRIPTION_LENGTH) {
        update { it.copy(playlistDialog = dialog.copy(error = R.string.description_limit)) }
        return
    }
    if (target == null && (dialog.editing == null || isMetadata) && name == null) {
        update { it.copy(playlistDialog = dialog.copy(error = dialog.nameError)) }
        return
    }

    update { it.copy(playlistDialog = dialog.copy(saving = true, error = null)) }
    try {
        if (dialog.editing != null) {
            val edit = dialog.removal ?: dialog.positions?.let { PlaylistEdit.Reorder(it) }
                ?: PlaylistEdit.Metadata(dialog.name, dialog.description)
            repository.edit(dialog.editing, edit)
            val committed = repository.committedPlaylists()
            update { it.copy(playlists = committed, playlistDialog = null, message = R.string.playlist_updated) }
        } else if (target == null) {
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
            repository.delete(target.id, target)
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
        val fallback = when {
            dialog.editing != null -> R.string.storage_write_failed
            target == null -> R.string.playlist_create_error
            else -> R.string.playlist_delete_error
        }
        update { it.copy(playlistDialog = dialog.copy(error = failure.messageId(fallback))) }
    }
}


private fun PlaylistRepository.committedPlaylists(): List<Playlist> = when (val snapshot = state.value) {
    is DocumentState.Ready -> snapshot.entries
    is DocumentState.Blocked -> snapshot.lastGood?.entries.orEmpty()
    DocumentState.Loading -> error("Storage did not publish the committed playlist snapshot")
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
    StorageProblem.STALE_EDIT -> R.string.stale_edit
    StorageProblem.CONFLICT -> R.string.storage_conflict
    StorageProblem.UNCERTAIN -> R.string.storage_uncertain
    StorageProblem.MISSING_PLAYLIST -> R.string.playlist_missing
    StorageProblem.INACCESSIBLE -> R.string.storage_inaccessible
    StorageProblem.INVALID -> R.string.storage_invalid
    StorageProblem.WRITE_FAILED -> R.string.storage_write_failed
}

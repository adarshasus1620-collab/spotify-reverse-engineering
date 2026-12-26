package com.tgknight.privatemusic

import android.app.Application
import com.tgknight.privatemusic.core.storage.AtomicCatalogStore
import com.tgknight.privatemusic.core.storage.PlaybackCheckpointStore
import com.tgknight.privatemusic.data.library.MusicImportCoordinator
import com.tgknight.privatemusic.data.local.LocalArtworkLoader
import com.tgknight.privatemusic.core.storage.AndroidStorageFiles
import com.tgknight.privatemusic.core.storage.DataStoreUserPreferencesRepository
import com.tgknight.privatemusic.core.storage.JsonFavoritesDataSource
import com.tgknight.privatemusic.core.storage.JsonPlaylistDataSource
import com.tgknight.privatemusic.core.storage.StorageDocumentSpec
import com.tgknight.privatemusic.data.library.LocalFavoritesRepository
import com.tgknight.privatemusic.data.library.LocalPlaylistRepository
import com.tgknight.privatemusic.domain.library.FavoritesRepository
import com.tgknight.privatemusic.domain.library.PlaylistRepository
import com.tgknight.privatemusic.domain.settings.UserPreferencesRepository

// One owner per process. Construction never resolves filesDir or reads a document.
class PrivateMusicApplication : Application() {
    internal val catalog by lazy { AtomicCatalogStore(AndroidStorageFiles(this, StorageDocumentSpec.CATALOG)) }
    internal val audioSources by lazy { com.tgknight.privatemusic.data.local.LocalAudioSourceResolver(this, catalog) }
    internal val imports by lazy { MusicImportCoordinator(this, catalog) }
    internal val playbackCheckpoints by lazy { PlaybackCheckpointStore(this) }
    internal val covers by lazy { LocalArtworkLoader(this) }
    private fun aliases() = catalog.state.value.visible?.entries?.singleOrNull()?.aliases.orEmpty()
    internal val playlists: PlaylistRepository by lazy {
        LocalPlaylistRepository(JsonPlaylistDataSource(AndroidStorageFiles(this)), ::aliases)
    }
    internal val favorites: FavoritesRepository by lazy {
        LocalFavoritesRepository(JsonFavoritesDataSource(AndroidStorageFiles(this, StorageDocumentSpec.FAVORITES)), ::aliases)
    }
    internal val preferences: UserPreferencesRepository by lazy {
        DataStoreUserPreferencesRepository(this)
    }
}

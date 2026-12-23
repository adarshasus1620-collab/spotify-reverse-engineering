package com.tgknight.privatemusic

import android.app.Application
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
    internal val playlists: PlaylistRepository by lazy {
        LocalPlaylistRepository(JsonPlaylistDataSource(AndroidStorageFiles(this)))
    }
    internal val favorites: FavoritesRepository by lazy {
        LocalFavoritesRepository(JsonFavoritesDataSource(AndroidStorageFiles(this, StorageDocumentSpec.FAVORITES)))
    }
    internal val preferences: UserPreferencesRepository by lazy {
        DataStoreUserPreferencesRepository(this)
    }
}

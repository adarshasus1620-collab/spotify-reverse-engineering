package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.core.model.Playlist

internal class JsonPlaylistDataSource(files: StorageFiles) :
    AtomicJsonDocumentStore<Playlist>(files, StorageDocumentSpec.PLAYLISTS, PlaylistJsonCodec)

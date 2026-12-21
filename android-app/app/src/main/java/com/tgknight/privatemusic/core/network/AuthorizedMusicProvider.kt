package com.tgknight.privatemusic.core.network

import com.tgknight.privatemusic.core.model.Track

interface AuthorizedMusicProvider {
    val providerId: String
    val isAuthorized: Boolean

    suspend fun search(query: String): List<Track>
}

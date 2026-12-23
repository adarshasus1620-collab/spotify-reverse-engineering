package com.tgknight.privatemusic.feature.discovery

import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.feature.home.previewTracks

// Immutable catalog snapshot. Never match on display metadata or substitute a different ID.
internal class TrackResolver(source: List<Track>) {
    private val tracks = source.toList()
    private val index = tracks.associateBy(Track::id)

    init {
        require(index.size == tracks.size && index.keys.none(String::isBlank))
    }

    fun resolve(id: String): Track? = index[id]

    fun candidates(saved: List<String>): List<Track> {
        val excluded = saved.toHashSet()
        return tracks.filterNot { it.id in excluded }
    }
}

internal val PreviewCatalog = TrackResolver(previewTracks)

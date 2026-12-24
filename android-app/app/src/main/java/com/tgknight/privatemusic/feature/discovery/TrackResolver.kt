package com.tgknight.privatemusic.feature.discovery

import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.feature.home.previewTracks

// Immutable catalog snapshot. Never match on display metadata or substitute a different ID.
internal class TrackResolver(source: List<Track>, private val aliases: Map<String, String> = emptyMap()) {
    val tracks = source.toList()
    val imported = tracks.filter { it.origin == com.tgknight.privatemusic.core.model.TrackOrigin.LOCAL }
    val recent = imported.sortedByDescending(Track::importedAt).take(20)
    val albums = tracks.groupBy { Triple(it.album, it.artist, it.origin) }
    val artists = tracks.groupBy { it.artist to it.origin }
    val songLabels = tracks.associate { it.id to listOf(it.title, it.artist, it.album).joinToString(" ") }
    private val index = tracks.associateBy(Track::id)

    init {
        require(index.size == tracks.size && index.keys.none(String::isBlank))
    }

    fun canonical(id: String) = aliases[id] ?: id

    fun resolve(id: String): Track? = index[canonical(id)]

    fun favoriteDates(saved: Map<String, Long>): Map<String, Long> {
        if (aliases.isEmpty()) return saved
        val dates = mutableMapOf<String, Long>()
        for ((id, date) in saved) {
            val key = canonical(id)
            dates[key] = minOf(dates[key] ?: date, date)
        }
        return dates
    }

    fun candidates(saved: List<String>): List<Track> {
        val excluded = saved.mapTo(hashSetOf(), ::canonical)
        return tracks.filterNot { it.id in excluded }
    }
}

internal val PreviewCatalog = TrackResolver(previewTracks)
internal val LocalCatalog = androidx.compose.runtime.staticCompositionLocalOf { PreviewCatalog }

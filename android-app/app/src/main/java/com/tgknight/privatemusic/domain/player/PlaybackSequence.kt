package com.tgknight.privatemusic.domain.player

import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.domain.library.CatalogSnapshot

/** Snapshot the chosen display order. Keep only IDs, never URIs, bitmaps or open descriptors. */
internal data class PlaybackSequence(val ids: List<String> = emptyList(), val index: Int = -1) {
    val current get() = ids.getOrNull(index)
    val hasNext get() = index in 0 until ids.lastIndex
    val hasPrevious get() = index > 0

    fun at(target: Int) = if (target in ids.indices) copy(index = target) else null

    fun reconcile(catalog: CatalogSnapshot): PlaybackSequence {
        val selected = current ?: return this
        return build(selected, ids, catalog)
    }

    companion object {
        fun build(selected: String, order: List<String>, catalog: CatalogSnapshot): PlaybackSequence {
            val current = catalog.aliases[selected] ?: selected
            val ids = order.asSequence().map { catalog.aliases[it] ?: it }.filter { id ->
                val track = catalog.byId[id]?.track
                id == current || (track?.origin == TrackOrigin.LOCAL && track.availability == TrackAvailability.AVAILABLE)
            }.distinct().toList()
            val index = ids.indexOf(current)
            return if (index < 0) PlaybackSequence(listOf(current), 0) else PlaybackSequence(ids, index)
        }
    }
}

internal fun Track.isLocalSelection() = origin == TrackOrigin.LOCAL && id.startsWith("local:")

internal fun TrackAvailability.failure() = when (this) {
    TrackAvailability.MISSING -> PlaybackFailure.MISSING
    TrackAvailability.PERMISSION_REQUIRED -> PlaybackFailure.PERMISSION
    TrackAvailability.STORAGE_UNAVAILABLE -> PlaybackFailure.STORAGE
    TrackAvailability.PROVIDER_UNAVAILABLE -> PlaybackFailure.PROVIDER
    TrackAvailability.UNREADABLE -> PlaybackFailure.UNREADABLE
    TrackAvailability.UNVERIFIED, TrackAvailability.AVAILABLE -> PlaybackFailure.UNVERIFIED
}

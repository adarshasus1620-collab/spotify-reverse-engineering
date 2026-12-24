package com.tgknight.privatemusic.core.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.model.TrackOrigin

internal fun Track.availabilityLabel() = when (availability) {
    TrackAvailability.MISSING -> R.string.import_missing
    TrackAvailability.PERMISSION_REQUIRED -> R.string.import_permission
    TrackAvailability.STORAGE_UNAVAILABLE -> R.string.import_storage
    TrackAvailability.PROVIDER_UNAVAILABLE -> R.string.import_provider
    TrackAvailability.UNREADABLE -> R.string.import_unreadable
    TrackAvailability.UNVERIFIED -> R.string.import_verify
    TrackAvailability.AVAILABLE -> if (origin == TrackOrigin.LOCAL) R.string.import_playback else R.string.preview_unavailable
}

@Composable
internal fun sourceCaption(track: Track, subtitle: String): String = when {
    track.origin == TrackOrigin.PREVIEW -> stringResource(R.string.preview_artist, subtitle)
    track.availability == TrackAvailability.AVAILABLE ->
        stringResource(R.string.import_track_artist, subtitle, stringResource(R.string.import_local))
    else -> stringResource(R.string.import_track_artist, stringResource(track.availabilityLabel()), subtitle)
}

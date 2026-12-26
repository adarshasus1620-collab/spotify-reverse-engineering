package com.tgknight.privatemusic.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.components.availabilityLabel
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.domain.player.PlaybackFailure
import com.tgknight.privatemusic.domain.player.PlaybackSnapshot
import com.tgknight.privatemusic.domain.player.PlaybackStatus
import com.tgknight.privatemusic.playback.PlaybackCoordinator

internal val LocalPlayback = staticCompositionLocalOf<PlaybackCoordinator?> { null }
internal val LocalCollectionAction = staticCompositionLocalOf<((Track, List<Track>) -> Unit)?> { null }

@Composable
internal fun collectionAction(fallback: (Track) -> Unit): (Track, List<Track>) -> Unit =
    LocalCollectionAction.current ?: { track, _ -> fallback(track) }

@Composable
internal fun playbackFor(track: Track): PlaybackSnapshot? =
    LocalPlayback.current?.state?.collectAsState()?.value?.takeIf { it.sequence.current == track.id }

internal fun PlaybackSnapshot?.canToggle(track: Track) =
    this != null && sequence.current == track.id && track.origin == TrackOrigin.LOCAL &&
        (transport.playWhenReady || track.availability == TrackAvailability.AVAILABLE)

internal fun PlaybackSnapshot?.label(track: Track): Int {
    val value = this?.transport ?: return track.availabilityLabel()
    return when (value.failure) {
        PlaybackFailure.PERMISSION -> R.string.playback_permission
        PlaybackFailure.MISSING -> R.string.playback_missing
        PlaybackFailure.STORAGE -> R.string.import_storage
        PlaybackFailure.PROVIDER -> R.string.import_provider
        PlaybackFailure.UNVERIFIED -> R.string.import_verify
        PlaybackFailure.UNREADABLE -> R.string.import_unreadable
        PlaybackFailure.UNSUPPORTED -> R.string.playback_unsupported
        PlaybackFailure.MALFORMED -> R.string.playback_malformed
        PlaybackFailure.OUTPUT -> R.string.playback_output
        PlaybackFailure.FOCUS -> R.string.playback_focus
        null -> when {
            value.isPlaying -> R.string.playback_playing
            value.suppressed -> R.string.playback_interrupted
            value.status == PlaybackStatus.ENDED -> R.string.playback_ended
            !value.playWhenReady -> R.string.playback_paused
            value.status == PlaybackStatus.BUFFERING -> R.string.playback_buffering
            else -> R.string.playback_loading
        }
    }
}

internal fun playbackClock(ms: Long?): String {
    if (ms == null || ms < 0) return "—"
    val seconds = ms / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

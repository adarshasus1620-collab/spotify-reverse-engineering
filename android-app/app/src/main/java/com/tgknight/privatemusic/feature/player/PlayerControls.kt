package com.tgknight.privatemusic.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tgknight.privatemusic.domain.player.PlaybackSnapshot
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.components.PlaybackSlider
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.core.designsystem.components.availabilityLabel
import com.tgknight.privatemusic.feature.discovery.durationLabel
import com.tgknight.privatemusic.feature.library.LocalLibrary

// Queue keeps its original plain close action.
@Composable
internal fun PlayerAction(glyph: MusicGlyph, description: String, onClick: () -> Unit) {
    IconButton(onClick) {
        MusicIcon(glyph, Modifier.size(24.dp), Color.White, description)
    }
}

@Composable
internal fun PlayerControls(
    track: Track,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onQueue: () -> Unit,
    queueVisible: Boolean
) {
    val snapshot = playbackFor(track)
    val ink = LocalContentColor.current
    val secondary = ink.copy(alpha = 0.78f)
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().playerFade()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    track.title, Modifier.semantics { heading() }, style = type.headlineSmall,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.55).sp
                )
                Text(
                    track.artist, Modifier.padding(top = 2.dp), style = type.titleMedium,
                    fontWeight = FontWeight.Normal, color = secondary
                )
            }
            PlayerGlassButton(
                if (favorite) MusicGlyph.Heart else MusicGlyph.HeartOutline,
                stringResource(if (favorite) R.string.unfavorite_track else R.string.favorite_track, track.title),
                selected = favorite, onClick = onFavorite.takeIf { LocalLibrary.current.enabled(track.id) }
            )
        }

        Progress(track, snapshot, ink, secondary)
        TransportRow(track, snapshot)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PlayerGlassButton(MusicGlyph.Volume, stringResource(R.string.volume_unavailable), diameter = 38.dp, iconSize = 19.dp)
            Text(
                stringResource(snapshot.label(track)), Modifier.weight(1f).padding(horizontal = 8.dp),
                color = secondary, style = type.bodySmall, textAlign = TextAlign.Center
            )
            PlayerGlassButton(
                MusicGlyph.Queue, stringResource(if (queueVisible) R.string.close_queue else R.string.open_queue),
                selected = queueVisible, onClick = onQueue
            )
        }
    }
}

internal data class TransportSizes(val small: Dp, val skip: Dp, val play: Dp)

internal fun transportSizes(width: Dp): TransportSizes {
    // Budget the five circles together, leaving breathing room between them.
    val scale = (width / 308.dp).coerceIn(0f, 1.18f)
    return TransportSizes(40.dp * scale, 52.dp * scale, 76.dp * scale)
}

@Composable
private fun Progress(track: Track, snapshot: PlaybackSnapshot?, ink: Color, secondary: Color) {
    val playback = LocalPlayback.current
    val transport = snapshot?.transport
    val duration = transport?.durationMs
    val local = track.origin == TrackOrigin.LOCAL
    var drag by remember(track.id, duration, transport?.canSeek) { mutableStateOf<Float?>(null) }
    var position by remember(track.id, transport) { mutableLongStateOf(transport?.positionMs ?: 0L) }
    // Only the expanded controls subscribe to the playback clock. No extrapolation or paused timer.
    LaunchedEffect(track.id, transport, drag != null) {
        if (playback != null && transport?.isPlaying == true && drag == null) {
            while (playback.state.value.sequence.current == track.id) {
                position = playback.position()
                delay(250)
            }
        }
    }
    val seek = duration != null && duration > 0 && transport.canSeek
    val fraction = drag ?: if (duration != null && duration > 0) position.toFloat() / duration else 0f
    PlaybackSlider(
        fraction = fraction,
        description = stringResource(if (local) R.string.playback_position else R.string.preview_progress),
        modifier = if (seek) Modifier else Modifier.padding(top = 6.dp).height(26.dp),
        color = MaterialTheme.colorScheme.primary, railColor = ink.copy(alpha = 0.26f),
        onChange = if (seek) ({ drag = it }) else null,
        onFinished = {
            val target = drag
            if (target != null && duration != null && playback?.state?.value?.sequence?.current == track.id) {
                playback.seek((target.toDouble() * duration).toLong())
                position = playback.position()
            }
            drag = null
        }
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val shown = drag?.let { (it * (duration ?: 0)).toLong() } ?: position
        Text(if (local) playbackClock(shown) else stringResource(R.string.preview_start),
            style = MaterialTheme.typography.labelMedium, color = secondary)
        Text(if (local && transport != null) playbackClock(duration) else track.durationLabel(),
            style = MaterialTheme.typography.labelMedium, color = secondary)
    }
}

@Composable
private fun TransportRow(track: Track, snapshot: PlaybackSnapshot?) {
    val local = track.origin == TrackOrigin.LOCAL
    val playback = LocalPlayback.current
    val pause = snapshot?.transport?.playWhenReady == true
    val canPrevious = snapshot != null && (snapshot.sequence.hasPrevious || snapshot.transport.canSeek)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
        val sizes = transportSizes(maxWidth)
        Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerGlassButton(
                MusicGlyph.Shuffle, stringResource(R.string.shuffle),
                diameter = sizes.small, iconSize = sizes.small * 0.48f
            )
            PlayerGlassButton(
                MusicGlyph.Previous, stringResource(R.string.previous_track),
                diameter = sizes.skip, iconSize = sizes.skip * 0.49f,
                onClick = if (canPrevious) ({ playback?.previous() }) else null
            )
            PlayerGlassButton(
                if (pause) MusicGlyph.Pause else MusicGlyph.Play,
                stringResource(when {
                    !local -> R.string.preview_play_unavailable
                    !snapshot.canToggle(track) -> R.string.import_play_disabled
                    pause -> R.string.playback_pause
                    else -> R.string.playback_play
                }),
                diameter = sizes.play, iconSize = sizes.play * 0.46f,
                onClick = if (snapshot.canToggle(track)) ({ playback?.toggle() }) else null
            )
            PlayerGlassButton(
                MusicGlyph.Next, stringResource(R.string.next_track),
                diameter = sizes.skip, iconSize = sizes.skip * 0.49f,
                onClick = if (snapshot?.sequence?.hasNext == true) ({ playback?.next() }) else null
            )
            PlayerGlassButton(
                MusicGlyph.Repeat, stringResource(R.string.repeat),
                diameter = sizes.small, iconSize = sizes.small * 0.48f
            )
        }
    }
}

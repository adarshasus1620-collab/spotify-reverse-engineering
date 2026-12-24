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
    val local = track.origin == TrackOrigin.LOCAL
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

        // Only the rail is visible at zero. There is no clock, position stub or seek action.
        PlaybackSlider(
            fraction = 0f, description = stringResource(if (local) R.string.import_play_disabled else R.string.preview_progress),
            modifier = Modifier.padding(top = 6.dp).height(26.dp),
            color = MaterialTheme.colorScheme.primary, railColor = ink.copy(alpha = 0.26f)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.preview_start), style = type.labelMedium, color = secondary)
            Text(track.durationLabel(), style = type.labelMedium, color = secondary)
        }

        TransportRow(local)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PlayerGlassButton(MusicGlyph.Volume, stringResource(R.string.volume_unavailable), diameter = 38.dp, iconSize = 19.dp)
            Text(
                stringResource(track.availabilityLabel()), Modifier.weight(1f).padding(horizontal = 8.dp),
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
private fun TransportRow(local: Boolean) {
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
                diameter = sizes.skip, iconSize = sizes.skip * 0.49f
            )
            PlayerGlassButton(
                MusicGlyph.Play, stringResource(if (local) R.string.import_play_disabled else R.string.preview_play_unavailable),
                diameter = sizes.play, iconSize = sizes.play * 0.46f
            )
            PlayerGlassButton(
                MusicGlyph.Next, stringResource(R.string.next_track),
                diameter = sizes.skip, iconSize = sizes.skip * 0.49f
            )
            PlayerGlassButton(
                MusicGlyph.Repeat, stringResource(R.string.repeat),
                diameter = sizes.small, iconSize = sizes.small * 0.48f
            )
        }
    }
}

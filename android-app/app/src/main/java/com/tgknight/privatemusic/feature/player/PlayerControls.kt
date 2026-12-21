package com.tgknight.privatemusic.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.components.PlaybackSlider
import com.tgknight.privatemusic.core.designsystem.dockAccent
import com.tgknight.privatemusic.core.designsystem.glass.GlassIconButton
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.feature.discovery.durationLabel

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
    val colors = MaterialTheme.colorScheme
    val secondary = Color.White.copy(alpha = 0.78f)
    Column(Modifier.fillMaxWidth().playerFade()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(track.title, style = MaterialTheme.typography.headlineSmall)
                Text(track.artist, style = MaterialTheme.typography.bodyLarge, color = secondary)
            }
            GlassIconButton(
                glyph = if (favorite) MusicGlyph.Heart else MusicGlyph.HeartOutline,
                description = stringResource(if (favorite) R.string.unfavorite_track else R.string.favorite_track, track.title),
                onClick = onFavorite, isSelected = favorite,
                tint = if (favorite) colors.dockAccent else colors.onSurface
            )
        }
        PlaybackSlider(0f, stringResource(R.string.preview_progress), Modifier.height(30.dp), color = Color.White)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.preview_start), style = MaterialTheme.typography.bodySmall, color = secondary)
            Text(track.durationLabel(), style = MaterialTheme.typography.bodySmall, color = secondary)
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            UnavailableControl(MusicGlyph.Shuffle, stringResource(R.string.shuffle), 22.dp)
            UnavailableControl(MusicGlyph.Previous, stringResource(R.string.previous_track), 32.dp)
            UnavailableControl(MusicGlyph.Play, stringResource(R.string.preview_play_unavailable), 30.dp)
            UnavailableControl(MusicGlyph.Next, stringResource(R.string.next_track), 32.dp)
            UnavailableControl(MusicGlyph.Repeat, stringResource(R.string.repeat), 22.dp)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            UnavailableControl(MusicGlyph.Volume, stringResource(R.string.volume_unavailable), 21.dp)
            Text(
                stringResource(R.string.preview_unavailable), Modifier.weight(1f).padding(horizontal = 8.dp),
                color = secondary, style = MaterialTheme.typography.bodySmall
            )
            GlassIconButton(
                MusicGlyph.Queue, stringResource(if (queueVisible) R.string.close_queue else R.string.open_queue),
                onQueue, isSelected = queueVisible,
                tint = if (queueVisible) colors.dockAccent else colors.onSurface
            )
        }
    }
}

@Composable
private fun UnavailableControl(glyph: MusicGlyph, description: String, edge: Dp) {
    val play = glyph == MusicGlyph.Play
    Box(
        Modifier.size(if (play) 64.dp else edge)
            .then(if (play) Modifier.background(Color.White.copy(alpha = 0.76f), CircleShape) else Modifier)
            .semantics {
                contentDescription = description
                role = Role.Button
                disabled()
            },
        contentAlignment = Alignment.Center
    ) {
        MusicIcon(glyph, Modifier.size(edge), if (play) Color.Black else Color.White.copy(alpha = 0.58f))
    }
}

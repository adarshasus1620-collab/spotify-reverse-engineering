package com.tgknight.privatemusic.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.model.Track

@Composable
fun MusicTrackRow(
    track: Track,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String = track.artist,
    secondary: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    actionLabel: String? = null,
    trailing: @Composable () -> Unit = { MusicIcon(MusicGlyph.Chevron, Modifier.size(16.dp), secondary) }
) {
    val spacing = LocalMusicLayout.current.spacing
    val lines = if (LocalDensity.current.fontScale > 1.2f) Int.MAX_VALUE else 2
    val action = if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick)
    else Modifier.semantics(mergeDescendants = true) {}
    Row(
        modifier.fillMaxWidth().heightIn(min = spacing.touchTarget).then(action).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.gridGap.coerceAtMost(16.dp))
    ) {
        CoverArtwork(track, Modifier.size(36.dp + spacing.gridGap), spacing.artworkRadius / 2)
        Column(Modifier.weight(1f)) {
            Text(
                track.title, style = MaterialTheme.typography.titleSmall, color = LocalContentColor.current,
                maxLines = lines, overflow = TextOverflow.Ellipsis
            )
            Text(
                sourceCaption(track, subtitle), style = MaterialTheme.typography.bodyMedium, color = secondary,
                maxLines = lines, overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}

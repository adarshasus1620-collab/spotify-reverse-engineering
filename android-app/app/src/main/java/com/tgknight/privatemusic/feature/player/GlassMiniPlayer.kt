package com.tgknight.privatemusic.feature.player

import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.artwork.trackPalette
import com.tgknight.privatemusic.core.designsystem.components.CoverArtwork
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.designsystem.glass.LiquidGlassSurface
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.core.designsystem.components.availabilityLabel

@Composable
internal fun GlassMiniPlayer(
    track: Track,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    artworkOnly: Boolean = false,
    height: Dp = if (artworkOnly) 56.dp else LocalMusicLayout.current.spacing.miniPlayerHeight
) {
    val motion = LocalMusicMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed && motion == MusicMotion.STANDARD) 0.975f else 1f,
        motion.selection, label = "preview press"
    )
    val local = track.origin == TrackOrigin.LOCAL
    val playback = LocalPlayback.current
    val snapshot = playbackFor(track)
    val pause = snapshot?.transport?.playWhenReady == true
    val description = if (local) stringResource(
        R.string.import_track_summary, track.title, track.artist, stringResource(snapshot.label(track))
    ) else stringResource(R.string.preview_description, track.title, track.artist)
    val openLabel = stringResource(if (local) R.string.import_open else R.string.open_preview)
    val expansion = LocalPlayerExpansion.current
    LiquidGlassSurface(
        modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        floating = true,
        lightPosition = {
            if (motion == MusicMotion.STANDARD) {
                0.26f + (1f - scale.value) * 8f + (expansion?.progress ?: 0f) * 0.48f
            } else 0.26f
        },
        artworkTint = trackPalette(track).dominant
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val showTransport = !artworkOnly && maxWidth >= 232.dp && LocalDensity.current.fontScale <= 1.5f
            val showNext = maxWidth >= 480.dp
            val cover = height * 0.74f
            Row(
                Modifier.fillMaxWidth().heightIn(min = height).padding(end = if (showTransport) 3.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Only the cover and metadata open the player. Disabled controls have no tap handler.
                Crossfade(
                    targetState = track,
                    animationSpec = motion.miniPlayer,
                    modifier = Modifier.weight(1f).playerDrag()
                        .semantics { contentDescription = description }
                        .clickable(
                            interactionSource = source, indication = LocalIndication.current,
                            role = Role.Button, onClickLabel = openLabel, onClick = onOpen
                        ),
                    label = "preview track"
                ) { current ->
                    Row(
                        // Announce the single current description, even during a crossfade.
                        Modifier.clearAndSetSemantics {}.fillMaxWidth().heightIn(min = height)
                            .padding(horizontal = if (artworkOnly) 7.dp else 13.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoverArtwork(current, Modifier.size(cover).coverAnchor(mini = true), cover * 0.17f)
                        if (!artworkOnly) {
                            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                                Text(
                                    current.title, style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 17.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    com.tgknight.privatemusic.core.designsystem.components.sourceCaption(current, current.artist),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 12.sp, lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.94f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (showTransport) {
                    if (snapshot.canToggle(track)) {
                        MiniControl(if (pause) MusicGlyph.Pause else MusicGlyph.Play,
                            if (pause) R.string.playback_pause else R.string.playback_play) { playback?.toggle() }
                    } else MiniControl(MusicGlyph.Play, if (local) R.string.import_play_disabled else R.string.preview_play_unavailable)
                    if (showNext) {
                        if (snapshot?.sequence?.hasNext == true) {
                            MiniControl(MusicGlyph.Next, R.string.next_track) { playback?.next() }
                        } else MiniControl(MusicGlyph.Next, if (local) R.string.import_next_disabled else R.string.preview_next_unavailable)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniControl(glyph: MusicGlyph, @StringRes label: Int, onClick: (() -> Unit)? = null) {
    if (onClick != null) {
        androidx.compose.material3.IconButton(onClick, Modifier.size(48.dp)) {
            MusicIcon(glyph, Modifier.size(22.dp), MaterialTheme.colorScheme.onSurface, stringResource(label))
        }
        return
    }
    val description = stringResource(label)
    Box(
        Modifier.size(48.dp).semantics {
            contentDescription = description
            role = Role.Button
            disabled()
        },
        contentAlignment = Alignment.Center
    ) {
        MusicIcon(
            glyph, Modifier.size(if (glyph == MusicGlyph.Play) 20.dp else 24.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.64f)
        )
    }
}

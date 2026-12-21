package com.tgknight.privatemusic.feature.player

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalGlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.adaptive.PlayerLayout
import com.tgknight.privatemusic.core.designsystem.artwork.PreviewArtwork
import com.tgknight.privatemusic.core.designsystem.components.ArtworkGradientBackground
import com.tgknight.privatemusic.core.designsystem.components.CoverArtwork
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.glass.supportsDockBlur
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.feature.discovery.CollectionDialog
import com.tgknight.privatemusic.feature.discovery.MenuAction

@Composable
internal fun PlayerScreen(
    padding: PaddingValues,
    track: Track,
    favoriteTrackIds: Set<String>,
    onFavorite: (String) -> Unit,
    onNavigate: (AppDestination) -> Unit,
    onBack: () -> Unit,
    queueOpen: Boolean = false,
    onTrackSelected: (Track) -> Unit
) {
    val layout = LocalMusicLayout.current
    val motion = LocalMusicMotion.current
    val favorite = track.id in favoriteTrackIds
    var options by rememberSaveable(track.id) { mutableStateOf(false) }
    val toggle = { onFavorite(track.id) }
    val queue = { if (!queueOpen) onNavigate(AppDestination.Queue) }
    if (options) {
        CollectionDialog({ options = false }) {
            Text(track.title, style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.track_metadata, track.artist, track.album),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MenuAction(
                stringResource(if (favorite) R.string.unfavorite_track else R.string.favorite_track, track.title),
                if (favorite) MusicGlyph.Heart else MusicGlyph.HeartOutline
            ) {
                toggle()
                options = false
            }
            MenuAction(
                stringResource(if (queueOpen) R.string.close_queue else R.string.open_queue), MusicGlyph.Queue
            ) {
                options = false
                if (queueOpen) onBack() else queue()
            }
            MenuAction(stringResource(R.string.close), MusicGlyph.Clear) { options = false }
        }
    }

    Box(Modifier.fillMaxSize().padding(padding)) {
        PlayerBackdrop(track)
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Crossfade(queueOpen, Modifier.fillMaxSize(), motion.navigationFade, label = "queue presentation") { showing ->
                val panel = showing && layout.showQueuePanel
                Row(Modifier.fillMaxSize()) {
                    if (!showing || panel) {
                        Box(Modifier.weight(1f)) {
                            PlayerBody(
                                track, favorite, toggle, { options = true },
                                onQueue = if (panel) onBack else queue,
                                queueVisible = panel,
                                onBack = onBack
                            )
                        }
                    }
                    if (showing) {
                        val pane = if (panel) Modifier.fillMaxWidth(0.34f) else Modifier.fillMaxWidth()
                        Box(pane.fillMaxHeight().background(Color.Black.copy(alpha = if (panel) 0.62f else 0.48f))) {
                            QueueScreen(track, onBack, onTrackSelected)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerBackdrop(track: Track) {
    val expansion = LocalPlayerExpansion.current
    val palette = (PreviewArtwork.forTrack(track.id) ?: PreviewArtwork.CURRENT).palette
    val motion = LocalMusicMotion.current
    val haze by animateColorAsState(
        palette.highlight, if (motion == MusicMotion.STANDARD) tween(260) else snap(), label = "ambient light"
    )
    val split = LocalMusicLayout.current.player == PlayerLayout.SIDE_BY_SIDE
    val backdrop = palette.copy(
        dominant = lerp(palette.dominant, Color.Black, 0.43f),
        secondary = lerp(palette.dominant, palette.base, 0.62f),
        base = lerp(palette.base, Color.Black, 0.48f)
    )
    ArtworkGradientBackground(
        backdrop,
        Modifier.fillMaxSize().graphicsLayer { alpha = expansion?.progress ?: 1f }
    ) {
        Box(Modifier.matchParentSize().drawWithCache {
            val light = Brush.radialGradient(
                listOf(haze.copy(alpha = 0.24f), haze.copy(alpha = 0f)),
                center = Offset(size.width * if (split) 0.27f else 0.5f, size.height * 0.36f),
                radius = size.minDimension * 0.67f
            )
            val shade = Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.42f), 0.24f to Color.Transparent,
                0.72f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f)
            )
            onDrawBehind {
                drawRect(light)
                drawRect(shade)
            }
        })
        if (supportsDockBlur(Build.VERSION.SDK_INT, LocalGlassQuality.current)) {
            // Blur a thumbnail before enlarging it. The foreground cover stays sharp.
            CoverArtwork(
                track,
                Modifier.align(Alignment.Center).size(120.dp).graphicsLayer {
                    scaleX = 3.5f
                    scaleY = 3.5f
                    translationY = -size.height * 0.7f
                    alpha = 0.32f
                }.blur(25.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
                radius = 28.dp
            )
        }
    }
}

@Composable
private fun PlayerBody(
    track: Track,
    favorite: Boolean,
    toggle: () -> Unit,
    options: () -> Unit,
    onQueue: () -> Unit,
    queueVisible: Boolean,
    onBack: () -> Unit
) {
    val layout = LocalMusicLayout.current
    val gap = layout.spacing.contentMargin
    val motion = LocalMusicMotion.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = layout.player == PlayerLayout.SIDE_BY_SIDE && maxWidth >= 540.dp
        val width = maxWidth
        val height = maxHeight
        val gutter = gap.coerceAtMost(width * 0.08f)
        val maxArt = if (wide) minOf(width * 0.46f - gutter, height - 24.dp, 520.dp)
            else minOf(width * 0.77f, 460.dp, (height - 300.dp * density.fontScale).coerceAtLeast(148.dp))
        val edge = maxArt.coerceAtLeast(80.dp)
        val art: @Composable () -> Unit = {
            Box(
                Modifier.size(edge).testTag("expandedCover")
                    .coverAnchor(mini = false).playerDrag(enabled = !queueVisible)
            ) {
                Crossfade(
                    track, Modifier.fillMaxSize().sharedPlayerCover()
                        .shadow(12.dp, RoundedCornerShape(18.dp), clip = false),
                    motion.navigationFade, label = "album cover"
                ) { CoverArtwork(it, Modifier.fillMaxSize(), radius = 18.dp) }
            }
        }
        val heading: @Composable () -> Unit = {
            Row(
                Modifier.fillMaxWidth().playerFade().playerDrag(enabled = !queueVisible),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerAction(MusicGlyph.Minimize, stringResource(R.string.minimize_player), onBack)
                Text(
                    track.album, Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                PlayerAction(MusicGlyph.More, stringResource(R.string.track_options, track.title), options)
            }
        }
        val controls: @Composable () -> Unit = {
            PlayerControls(track, favorite, toggle, onQueue, queueVisible)
        }
        if (wide) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = gutter),
                horizontalArrangement = Arrangement.spacedBy(gutter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { art() }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    heading()
                    controls()
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = gutter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                Box(Modifier.widthIn(max = 560.dp)) { heading() }
                art()
                Box(Modifier.widthIn(max = 520.dp).padding(vertical = 12.dp)) { controls() }
            }
        }
    }
}

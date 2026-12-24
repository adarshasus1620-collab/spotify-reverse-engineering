package com.tgknight.privatemusic.core.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalGlassQuality
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.artwork.LocalArtworkCache
import com.tgknight.privatemusic.core.designsystem.artwork.PreviewArtwork
import com.tgknight.privatemusic.core.designsystem.artwork.rememberArtworkCache
import com.tgknight.privatemusic.core.designsystem.artwork.sampleFor
import com.tgknight.privatemusic.core.model.Track

@Composable
fun ArtworkCard(
    track: Track,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalMusicLayout.current.spacing
    Column(
        modifier.sizeIn(minWidth = spacing.touchTarget, minHeight = spacing.touchTarget)
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        CoverArtwork(track, Modifier.fillMaxWidth().aspectRatio(1f))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            subtitle, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

// Caller supplies bounds and adjacent track metadata. Decorative artwork stays silent.
@Composable
fun CoverArtwork(
    track: Track,
    modifier: Modifier,
    radius: Dp = LocalMusicLayout.current.spacing.artworkRadius,
    description: String? = null
) {
    val art = PreviewArtwork.forTrack(track.id)
    val local = com.tgknight.privatemusic.core.designsystem.artwork.LocalSongs.current?.byId?.get(track.id)
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as?
        com.tgknight.privatemusic.PrivateMusicApplication
    val cache = LocalArtworkCache.current ?: rememberArtworkCache()
    val lightweight = LocalGlassQuality.current == GlassQuality.LIGHTWEIGHT
    var edge by remember { mutableIntStateOf(0) }
    val sample by remember(lightweight) {
        derivedStateOf { if (edge > 0) sampleFor(edge, lightweight) else 0 }
    }
    // Retain the existing pixels during a resize, but never across track changes.
    var image by remember(cache, art, local) { mutableStateOf<ImageBitmap?>(null) }
    // Paint cache hits in this frame without a coroutine or a placeholder flash.
    val exact = remember(cache, art, sample) {
        if (art != null && sample > 0) cache.cached(art, sample)?.asImageBitmap() else null
    }
    if (local != null && edge > 0 && app != null) {
        val bucket = com.tgknight.privatemusic.data.local.artworkBucket(edge, lightweight)
        LaunchedEffect(cache, local, bucket) {
            image = cache.local(app.covers, local, bucket)?.asImageBitmap()
        }
    } else if (exact != null) {
        SideEffect { image = exact }
    } else if (art != null && sample > 0) {
        LaunchedEffect(cache, art, sample) {
            if (image == null) {
                // Reuse the visible thumbnail while the player cover decodes.
                // These are cache lookups only, with no additional decode.
                var smaller = sample * 2
                while (smaller <= 16 && image == null) {
                    image = cache.cached(art, smaller)?.asImageBitmap()
                    smaller *= 2
                }
            }
            cache.load(art, sample)?.let { image = it.asImageBitmap() }
        }
    }
    Box(
        modifier.onSizeChanged { edge = maxOf(it.width, it.height) }
            .clip(RoundedCornerShape(radius))
            .background(art?.palette?.dominant ?: Color(track.artworkColor)),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = exact ?: image
        if (bitmap != null) {
            Image(bitmap, description, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else {
            MusicIcon(MusicGlyph.Album, tint = Color.White.copy(alpha = 0.7f), description = description)
        }
    }
}

package com.tgknight.privatemusic.core.designsystem.artwork

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.get
import androidx.core.graphics.scale
import com.tgknight.privatemusic.PrivateMusicApplication
import com.tgknight.privatemusic.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun trackPalette(track: Track): ArtworkPalette {
    PreviewArtwork.forTrack(track.id)?.let { return it.palette }
    val entry = LocalSongs.current?.byId?.get(track.id)
    val cache = LocalArtworkCache.current
    val owner = LocalContext.current.applicationContext as? PrivateMusicApplication
    val tint = key(entry, track.id) {
        val color by produceState(Color(track.artworkColor), cache) {
            if (owner != null && cache != null && entry != null) {
                val cover = cache.local(owner.covers, entry, 160) ?: return@produceState
                value = withContext(Dispatchers.Default) {
                    val small = cover.scale(1, 1, filter = true)
                    val cpu = if (android.os.Build.VERSION.SDK_INT >= 26 && small.config == Bitmap.Config.HARDWARE)
                        small.copy(Bitmap.Config.ARGB_8888, false) else small
                    Color(cpu[0, 0]).copy(alpha = 1f)
                }
            }
        }
        color
    }
    return ArtworkPalette(lerp(tint, Color.Black, 0.28f), lerp(tint, Color.Black, 0.50f),
        lerp(tint, Color.Black, 0.85f), lerp(tint, Color.White, 0.24f))
}

package com.tgknight.privatemusic.core.designsystem.glass

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalGlassQuality

internal val LocalDockBackdrop = compositionLocalOf<DockBackdrop?> { null }

internal fun supportsDockBlur(apiLevel: Int, quality: GlassQuality) =
    apiLevel >= 31 && quality != GlassQuality.LIGHTWEIGHT

@Composable
internal fun rememberDockBackdrop(): DockBackdrop? {
    if (!supportsDockBlur(Build.VERSION.SDK_INT, LocalGlassQuality.current)) return null
    val layer = rememberGraphicsLayer()
    return remember(layer) { DockBackdrop(layer) }
}

internal fun Modifier.dockSource(backdrop: DockBackdrop?): Modifier {
    if (backdrop == null) return this
    return onGloballyPositioned { backdrop.origin = it.positionInRoot() }
        .drawWithContent { backdrop.drawBody(this) }
}

// Record only the scaffold body. Reuse the display list for the body and
// the three small glass backgrounds. Never include the dock in its own source.
internal class DockBackdrop(private val body: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)

    fun drawBody(scope: ContentDrawScope) = with(scope) {
        body.record { scope.drawContent() }
        drawLayer(body)
    }

    @Composable
    fun Diffusion(modifier: Modifier) {
        var position by remember { mutableStateOf(Offset.Zero) }
        // Blur the local rectangle before drawing the rim, icons or metadata.
        Box(
            modifier.onGloballyPositioned { position = it.positionInRoot() }
                .blur(14.dp)
                .drawBehind {
                    val delta = origin - position
                    translate(delta.x, delta.y) { drawLayer(body) }
                }
        )
    }
}

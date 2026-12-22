package com.tgknight.privatemusic.core.designsystem.glass

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalGlassQuality
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion

internal val LocalDockBackdrop = compositionLocalOf<DockBackdrop?> { null }

// Separate from live sampling. This budget is for the player's decorative cover.
internal fun supportsDockBlur(apiLevel: Int, quality: GlassQuality) =
    apiLevel >= 31 && quality != GlassQuality.LIGHTWEIGHT

internal data class DockCrop(val mini: IntRect, val bar: IntRect, val area: IntRect, val size: IntSize) {
    val scaleX get() = size.width.toFloat() / area.width.coerceAtLeast(1)
    val scaleY get() = size.height.toFloat() / area.height.coerceAtLeast(1)
}

internal fun dockCrop(mini: IntRect, bar: IntRect, bleed: Int, plan: GlassPlan): DockCrop {
    val union = when {
        mini.isEmpty -> bar
        bar.isEmpty -> mini
        else -> IntRect(
            minOf(mini.left, bar.left), minOf(mini.top, bar.top),
            maxOf(mini.right, bar.right), maxOf(mini.bottom, bar.bottom)
        )
    }
    val area = if (union.isEmpty) IntRect.Zero else union.inflate(bleed)
    return DockCrop(mini, bar, area, sampleSize(area.size, plan))
}

internal class DockGeometry {
    var mini by mutableStateOf(IntRect.Zero)
    var bar by mutableStateOf(IntRect.Zero)
    var origin by mutableStateOf(IntOffset.Zero)

    fun update(isMini: Boolean, bounds: IntRect) {
        if (isMini) mini = bounds else bar = bounds
    }
}

@Composable
internal fun rememberDockBackdrop(visible: Boolean = true): DockBackdrop? {
    val window = LocalWindowInfo.current.containerSize
    val heap = remember { Runtime.getRuntime().maxMemory() / (1024 * 1024) }
    val accelerated = LocalView.current.isHardwareAccelerated
    val monitor = rememberGlassMonitor(visible && accelerated)
    if (!visible) return null
    val quality = LocalGlassQuality.current
    val motion = LocalMusicMotion.current
    var failed by remember { mutableStateOf(false) }
    val plan = remember(window, accelerated, quality, monitor, motion, failed) {
        val choice = glassPlan(
            Build.VERSION.SDK_INT, accelerated, quality, heap, window.width.toLong() * window.height,
            motion, monitor.pressure, monitor.trial
        )
        if (failed) choice.static("record-failed") else choice
    }
    val geometry = remember { DockGeometry() }
    val bleed = with(LocalDensity.current) { 10.dp.roundToPx() }
    val crop = remember(geometry.mini, geometry.bar, plan, bleed) {
        dockCrop(geometry.mini, geometry.bar, bleed, plan)
    }
    val effects = rememberDockEffects(plan, crop)
    monitor.Report(effects.plan, crop, heap)
    if (!plan.live) return null

    val body = rememberGraphicsLayer()
    val strip = rememberGraphicsLayer()
    val softened = if (effects.plan.blur == Diffusion.TAPS) rememberGraphicsLayer() else null
    val ground = MaterialTheme.colorScheme.background
    return remember(body, strip, softened, geometry, crop, effects, ground) {
        DockBackdrop(body, strip, softened, geometry, crop, effects, ground) { failed = true }
    }
}

internal fun Modifier.dockSource(backdrop: DockBackdrop?): Modifier {
    if (backdrop == null) return this
    return onGloballyPositioned { backdrop.geometry.origin = it.positionInRoot().round() }
        .drawWithContent { backdrop.drawBody(this) }
}

// Only the scaffold body is recorded. It is a retained display list, without
// a full-window offscreen target. Both lenses consume the same small GPU layer.
internal class DockBackdrop(
    private val body: GraphicsLayer,
    private val strip: GraphicsLayer,
    private val softened: GraphicsLayer?,
    val geometry: DockGeometry,
    private val crop: DockCrop,
    private val effects: DockEffects,
    private val ground: Color,
    private val onFailure: () -> Unit
) {
    val plan get() = effects.plan

    init {
        require(body !== strip && body !== softened && strip !== softened)
    }

    fun drawBody(scope: ContentDrawScope) = with(scope) {
        // Never catch failures from the application's own drawContent.
        body.record { scope.drawContent() }
        drawLayer(body)
        if (crop.size == IntSize.Zero) return@with
        val delta = geometry.origin - crop.area.topLeft
        try {
            strip.compositingStrategy = CompositingStrategy.Offscreen
            strip.clip = true
            strip.renderEffect = effects.effect
            strip.record(size = crop.size) {
                drawRect(ground)
                scale(crop.scaleX, crop.scaleY, Offset.Zero) {
                    translate(delta.x.toFloat(), delta.y.toFloat()) { drawLayer(body) }
                }
            }
            if (softened != null) {
                softened.compositingStrategy = CompositingStrategy.Offscreen
                softened.clip = true
                softened.record(size = crop.size) {
                    blurStrip(strip, plan.radiusDp * density * crop.scaleY)
                }
            }
        } catch (_: RuntimeException) {
            onFailure()
        }
    }

    @Composable
    fun Diffusion(modifier: Modifier, mini: Boolean) {
        DisposableEffect(geometry, mini) {
            onDispose { geometry.update(mini, IntRect.Zero) }
        }
        Box(
            modifier.onGloballyPositioned {
                // Measure around the invariant pivot so press scaling does not
                // move the sampling rectangle or rebind shader uniforms.
                val pivot = Offset(it.size.width / 2f, it.size.height / 2f)
                geometry.update(mini, IntRect((it.localToRoot(pivot) - pivot).round(), it.size))
            }.drawBehind {
                val rect = if (mini) crop.mini else crop.bar
                if (rect.isEmpty || crop.size == IntSize.Zero) return@drawBehind
                val delta = crop.area.topLeft - rect.topLeft
                drawLens(plan.lens) {
                    translate(delta.x.toFloat(), delta.y.toFloat()) {
                        scale(1f / crop.scaleX, 1f / crop.scaleY, Offset.Zero) {
                            drawLayer(softened ?: strip)
                        }
                    }
                }
            }
        )
    }
}

package com.tgknight.privatemusic.feature.player

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val LocalPlayerExpansion = compositionLocalOf<PlayerExpansion?> { null }

internal data class CoverBounds(val origin: Offset, val edge: Float)

internal fun releaseVelocity(velocity: Float): Float =
    if (velocity.isFinite()) velocity.coerceIn(-4f, 4f) else 0f

// The threshold is fractional so release behavior scales with available height.
// Project a short velocity window to allow a deliberate, quick flick.
internal fun shouldExpand(progress: Float, velocity: Float, wasOpen: Boolean): Boolean {
    val projected = progress + releaseVelocity(velocity) * 0.14f
    return projected >= if (wasOpen) 0.72f else 0.28f
}

internal class PlayerExpansion(
    private val scope: CoroutineScope,
    initiallyOpen: Boolean
) {
    var progress by mutableFloatStateOf(if (initiallyOpen) 1f else 0f)
        private set
    var height = 1f
    var mini by mutableStateOf<CoverBounds?>(null)
    var destination by mutableStateOf<CoverBounds?>(null)
    private var animation: Job? = null
    var requested = initiallyOpen
    var onChange: (Boolean) -> Unit = {}
    var releaseSpeed = 0f

    fun move(pixels: Float) {
        animation?.cancel()
        animation = null
        progress = (progress - pixels / height).coerceIn(0f, 1f)
    }

    fun settle(open: Boolean, motion: MusicMotion, velocity: Float = 0f) {
        animation?.cancel()
        val end = if (open) 1f else 0f
        if (motion == MusicMotion.DISABLED || progress == end) {
            progress = end
            return
        }
        animation = scope.launch {
            // Use the same velocity bound as release projection. A fast flick on
            // a short window must not jump through the rest of the shared path.
            animate(progress, end, initialVelocity = releaseVelocity(velocity), animationSpec = motion.miniPlayer) { value, _ ->
                progress = value.coerceIn(0f, 1f)
            }
            progress = end
        }
    }
}

@Composable
internal fun PlayerTransitionHost(
    open: Boolean,
    onChange: (Boolean) -> Unit,
    browsing: @Composable () -> Unit,
    player: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val expansion = remember { PlayerExpansion(scope, open) }
    val motion = LocalMusicMotion.current
    val visible by remember { derivedStateOf { expansion.progress > 0f } }
    val covered = remember { derivedStateOf { expansion.progress == 1f } }
    val focus = LocalFocusManager.current
    LaunchedEffect(open, motion) {
        if (open) focus.clearFocus()
        expansion.settle(open, motion, expansion.releaseSpeed)
        expansion.releaseSpeed = 0f
    }
    SideEffect {
        expansion.requested = open
        expansion.onChange = onChange
    }
    CompositionLocalProvider(LocalPlayerExpansion provides expansion) {
        Box(Modifier.fillMaxSize().onSizeChanged { expansion.height = it.height.coerceAtLeast(1).toFloat() }) {
            // Keep scroll positions and the mini cover anchor alive. Skip the
            // underlying draw pass once the opaque player fills the window.
            Box(
                Modifier.fillMaxSize().then(if (open || visible) Modifier.clearAndSetSemantics {} else Modifier)
                    .drawWithContent { if (!covered.value) drawContent() }
            ) { browsing() }
            if (open || visible) {
                Box(Modifier.fillMaxSize().pointerInput(Unit) {}) { player() }
            }
        }
    }
}

@Composable
internal fun Modifier.playerDrag(enabled: Boolean = true): Modifier {
    val expansion = LocalPlayerExpansion.current ?: return this
    if (!enabled) return this
    val motion = LocalMusicMotion.current
    val drag = rememberDraggableState { delta -> expansion.move(delta) }
    return draggable(
        drag, Orientation.Vertical,
        onDragStarted = { expansion.move(0f) },
        onDragStopped = { pixelsPerSecond ->
            val speed = -pixelsPerSecond / expansion.height
            val target = shouldExpand(expansion.progress, speed, wasOpen = expansion.requested)
            if (target != expansion.requested) {
                expansion.releaseSpeed = speed
                expansion.onChange(target)
            } else {
                expansion.settle(target, motion, speed)
            }
        }
    )
}

@Composable
internal fun Modifier.coverAnchor(mini: Boolean): Modifier {
    val expansion = LocalPlayerExpansion.current ?: return this
    val spatial = LocalMusicMotion.current == MusicMotion.STANDARD
    val hidden = remember(expansion) { derivedStateOf { expansion.progress > 0f } }
    val anchor = onGloballyPositioned {
        val bounds = CoverBounds(it.positionInRoot(), it.size.width.toFloat())
        if (mini) expansion.mini = bounds else expansion.destination = bounds
    }
    // During spatial travel the enlarged layer owns the artwork, including
    // the first few pixels of the drag, so there is no duplicate thumbnail.
    return if (mini && spatial) anchor.graphicsLayer {
        alpha = if (hidden.value) 0f else 1f
    } else anchor
}

@Composable
internal fun Modifier.sharedPlayerCover(): Modifier {
    val expansion = LocalPlayerExpansion.current ?: return this
    val spatial = LocalMusicMotion.current == MusicMotion.STANDARD
    return graphicsLayer {
        val start = expansion.mini
        val end = expansion.destination
        val fraction = expansion.progress
        alpha = 1f
        translationX = 0f
        translationY = 0f
        scaleX = 1f
        scaleY = 1f
        if (spatial && start != null && end != null && end.edge > 0f) {
            val delta = (start.origin - end.origin) * (1f - fraction)
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = delta.x
            translationY = delta.y
            scaleX = fraction + (1f - fraction) * start.edge / end.edge
            scaleY = scaleX
        } else {
            alpha = fraction
        }
    }
}

@Composable
internal fun Modifier.playerFade(): Modifier {
    val expansion = LocalPlayerExpansion.current ?: return this
    val spatial = LocalMusicMotion.current == MusicMotion.STANDARD
    return graphicsLayer {
        alpha = if (spatial) ((expansion.progress - 0.2f) / 0.8f).coerceIn(0f, 1f) else expansion.progress
        translationY = if (spatial) (1f - expansion.progress) * size.height * 0.24f else 0f
    }
}

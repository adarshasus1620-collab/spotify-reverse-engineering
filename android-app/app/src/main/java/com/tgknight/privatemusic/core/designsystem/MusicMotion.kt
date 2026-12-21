package com.tgknight.privatemusic.core.designsystem

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.MotionDurationScale

enum class MusicMotion(val navigationFade: FiniteAnimationSpec<Float>) {
    DISABLED(snap()),
    REDUCED(tween(120)),
    STANDARD(tween(220));

    val selection: FiniteAnimationSpec<Float>
        get() = if (this == STANDARD) spring(0.86f, 540f) else snap()

    val miniPlayer: FiniteAnimationSpec<Float>
        get() = if (this == STANDARD) spring(0.92f, 320f) else navigationFade

    companion object {
        // Compose applies the exact system multiplier. Only choose the effect here.
        fun forScale(scale: Float): MusicMotion = when {
            scale <= 0f -> DISABLED
            scale < 1f -> REDUCED
            else -> STANDARD
        }
    }
}

val LocalMusicMotion = compositionLocalOf { MusicMotion.STANDARD }

@Composable
internal fun currentMotionPolicy(): MusicMotion {
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    return MusicMotion.forScale(scale)
}

package com.tgknight.privatemusic.core.designsystem.glass

import androidx.compose.ui.unit.IntSize
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import kotlin.math.sqrt

internal enum class DockTier { STATIC, EFFICIENT, STANDARD, ADVANCED }
internal enum class Diffusion { NONE, TAPS, PLATFORM }
internal enum class Displacement { NONE, BANDS, SHADER }

// The comparison modes are selected only by a debug activity launch.
internal enum class GlassTrial { AUTO, QUARTER, BLUR, LENS, HALF }

internal data class GlassPlan(
    val tier: DockTier,
    val divisor: Int,
    val maxPixels: Int,
    val blur: Diffusion,
    val radiusDp: Float,
    val lens: Displacement,
    val lightHz: Int,
    val reason: String
) {
    val live get() = tier != DockTier.STATIC

    fun withoutShader() = copy(
        tier = if (tier == DockTier.ADVANCED) DockTier.STANDARD else tier,
        lens = Displacement.BANDS, reason = "shader-unavailable"
    )

    fun withoutPlatformBlur() = copy(
        tier = DockTier.EFFICIENT, blur = Diffusion.TAPS,
        lens = if (lens == Displacement.NONE) lens else Displacement.BANDS,
        reason = "platform-blur-unavailable"
    )

    fun static(reason: String) = copy(
        tier = DockTier.STATIC, blur = Diffusion.NONE, lens = Displacement.NONE,
        lightHz = 0, reason = reason
    )
}

internal fun glassPlan(
    api: Int,
    accelerated: Boolean,
    quality: GlassQuality,
    heapMb: Long,
    windowPixels: Long,
    motion: MusicMotion,
    pressure: Int = 0,
    trial: GlassTrial = GlassTrial.AUTO
): GlassPlan {
    val limited = quality == GlassQuality.LIGHTWEIGHT || heapMb <= 192 || windowPixels > 3_500_000
    val budget = if (limited) 32_768 else 98_304
    val comparison = trial != GlassTrial.AUTO
    val level = if (comparison) 0 else pressure
    val divisor = when {
        trial == GlassTrial.HALF -> 2
        level >= 2 -> 8
        level == 1 -> 6
        else -> 4
    }
    val blur = when {
        trial == GlassTrial.QUARTER -> Diffusion.NONE
        api < 31 -> Diffusion.TAPS
        else -> Diffusion.PLATFORM
    }
    val lens = when {
        trial == GlassTrial.QUARTER || trial == GlassTrial.BLUR -> Displacement.NONE
        api >= 33 && level == 0 -> Displacement.SHADER
        level >= 2 -> Displacement.NONE
        else -> Displacement.BANDS
    }
    val plan = GlassPlan(
        tier = when {
            limited || level > 0 || api < 31 -> DockTier.EFFICIENT
            lens == Displacement.SHADER -> DockTier.ADVANCED
            else -> DockTier.STANDARD
        },
        divisor = divisor,
        maxPixels = budget,
        blur = blur,
        radiusDp = if (level > 0) 4f else if (limited) 5f else 6f,
        lens = lens,
        lightHz = when {
            motion != MusicMotion.STANDARD || level >= 2 -> 0
            limited || level > 0 -> 30
            else -> 60
        },
        reason = when {
            comparison -> "debug-comparison"
            level > 0 -> "sustained-slow-frames"
            limited -> "constrained-budget"
            api < 31 -> "compatibility"
            else -> "normal"
        }
    )
    return when {
        api < 24 || !accelerated -> plan.static("no-hardware-canvas")
        windowPixels <= 0 -> plan.static("waiting-for-layout")
        else -> plan
    }
}

// Bound both area and individual dimensions on folded, very wide and tall windows.
internal fun sampleSize(area: IntSize, plan: GlassPlan): IntSize {
    if (!plan.live || area.width <= 0 || area.height <= 0) return IntSize.Zero
    val ratio = maxOf(
        plan.divisor.toDouble(), maxOf(area.width, area.height) / 512.0,
        sqrt(area.width.toDouble() * area.height / plan.maxPixels)
    )
    val width = (area.width / ratio).toInt().coerceAtLeast(1)
    val height = (area.height / ratio).toInt().coerceAtLeast(1)
    return IntSize(width, height)
}

// Only lower detail, at most twice in a scaffold lifetime. Ignore initial layout,
// isolated stalls and idle periods. No frame polling or periodic recovery timer.
internal class GlassPressure {
    private var observed = 0
    private var slow = 0
    private var level = 0

    fun observe(frameNs: Long, firstDraw: Boolean): Int {
        if (level >= 2 || firstDraw || frameNs <= 0) return level
        if (frameNs > 25_000_000L) slow++
        if (++observed >= 120) {
            if (slow >= 40) level++
            observed = 0
            slow = 0
        }
        return level
    }
}

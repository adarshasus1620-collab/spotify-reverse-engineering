package com.tgknight.privatemusic.core.designsystem

import android.app.ActivityManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo

enum class GlassQuality { LIGHTWEIGHT, STANDARD, ENHANCED }

val LocalGlassQuality = compositionLocalOf { GlassQuality.LIGHTWEIGHT }

// Conservative starting budgets, not performance measurements. Enhanced rendering
// requires separate device validation and is never enabled by an API level alone.
internal fun assessGlassQuality(
    apiLevel: Int,
    hardwareAccelerated: Boolean,
    lowRam: Boolean,
    heapClassMb: Int,
    windowPixels: Long,
    enhancedValidated: Boolean = false
): GlassQuality = when {
    !hardwareAccelerated || lowRam || apiLevel < 28 || heapClassMb <= 192 -> GlassQuality.LIGHTWEIGHT
    windowPixels <= 0L || (windowPixels > 3_000_000L && heapClassMb <= 256) -> GlassQuality.LIGHTWEIGHT
    enhancedValidated && apiLevel >= 31 && heapClassMb >= 384 -> GlassQuality.ENHANCED
    else -> GlassQuality.STANDARD
}

@Composable
internal fun currentGlassQuality(): GlassQuality {
    val context = LocalContext.current.applicationContext
    val manager = remember(context) { context.getSystemService(ActivityManager::class.java) }
    val accelerated = LocalView.current.isHardwareAccelerated
    val size = LocalWindowInfo.current.containerSize
    val lowRam = remember(manager) { manager?.isLowRamDevice ?: true }
    val heap = remember(manager) { manager?.memoryClass ?: 0 }
    return assessGlassQuality(
        apiLevel = Build.VERSION.SDK_INT,
        hardwareAccelerated = accelerated,
        lowRam = lowRam,
        heapClassMb = heap,
        windowPixels = size.width.toLong() * size.height
    )
}

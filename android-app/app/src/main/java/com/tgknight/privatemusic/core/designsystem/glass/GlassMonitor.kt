package com.tgknight.privatemusic.core.designsystem.glass

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

internal data class GlassMonitor(val debug: Boolean, val trial: GlassTrial, val pressure: Int)

@Composable
internal fun rememberGlassMonitor(enabled: Boolean): GlassMonitor {
    val context = LocalContext.current
    val activity = remember(context) { context.activity() }
    val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    val trial = remember(activity) {
        val name = if (debug) activity?.intent?.getStringExtra("glassTrial") else null
        GlassTrial.entries.firstOrNull { it.name == name } ?: GlassTrial.AUTO
    }
    val meter = remember { GlassPressure() }
    var pressure by remember { mutableIntStateOf(0) }
    val window = activity?.window
    val watch = enabled && trial == GlassTrial.AUTO && pressure < 2
    DisposableEffect(window, watch) {
        if (!watch || window == null) return@DisposableEffect onDispose {}
        val listener = Window.OnFrameMetricsAvailableListener { _, frame, _ ->
            val next = meter.observe(
                frame.getMetric(FrameMetrics.TOTAL_DURATION),
                frame.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L
            )
            if (next != pressure) pressure = next
        }
        window.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper()))
        onDispose { window.removeOnFrameMetricsAvailableListener(listener) }
    }
    return GlassMonitor(debug, trial, pressure)
}

// Log only renderer configuration changes. No track, pixel, account or device data.
@Composable
internal fun GlassMonitor.Report(plan: GlassPlan, crop: DockCrop, heap: Long) {
    if (!debug) return
    LaunchedEffect(plan, crop.size, crop.area.size, trial) {
        val size = crop.size
        val active = plan.live && size.width > 0 && size.height > 0
        val source = if (active) "scaffold-body" else "none"
        Log.d(
            "PrivateMusicGlass",
            "trial=$trial tier=${plan.tier} eligible=${plan.live} source=$source " +
                "crop=${crop.area.width}x${crop.area.height} texture=${size.width}x${size.height} " +
                "targetDivisor=${plan.divisor} blur=${if (active) plan.blur else Diffusion.NONE} " +
                "radiusDp=${if (active && plan.blur != Diffusion.NONE) plan.radiusDp else 0f} " +
                "lens=${if (active) plan.lens else Displacement.NONE} lightHz=${plan.lightHz} " +
                "budgetPx=${plan.maxPixels} heapMiB=$heap reason=${plan.reason}"
        )
    }
}

// Source pixels follow the retained body on invalidation. Limit only the decorative
// light updates, leaving touch tracking and the selected tab at display cadence.
@Composable
internal fun sampledLight(hz: Int, position: () -> Float): () -> Float {
    if (hz == 0) return { 0.3f }
    val current by rememberUpdatedState(position)
    val value = remember { mutableFloatStateOf(0.3f) }
    LaunchedEffect(hz) {
        snapshotFlow { current() }.conflate().collect {
            value.floatValue = it
            delay(1000L / hz)
        }
    }
    return remember { { value.floatValue } }
}

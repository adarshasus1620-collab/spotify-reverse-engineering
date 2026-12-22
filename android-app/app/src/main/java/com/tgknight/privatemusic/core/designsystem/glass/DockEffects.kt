package com.tgknight.privatemusic.core.designsystem.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

internal data class DockEffects(
    val plan: GlassPlan,
    val effect: androidx.compose.ui.graphics.RenderEffect? = null
)

@Composable
internal fun rememberDockEffects(plan: GlassPlan, crop: DockCrop): DockEffects {
    if (crop.size == IntSize.Zero || plan.blur != Diffusion.PLATFORM || Build.VERSION.SDK_INT < 31) {
        return DockEffects(plan)
    }
    val density = LocalDensity.current.density
    val radius = (plan.radiusDp * density * crop.scaleY).coerceAtLeast(0.8f)
    val blur = remember(radius) { platformBlur(radius) }
        ?: return DockEffects(plan.withoutPlatformBlur())
    if (Build.VERSION.SDK_INT >= 33 && plan.lens == Displacement.SHADER) {
        return rememberRefraction(plan, crop, density, blur)
    }
    return remember(plan, blur) { DockEffects(plan, blur.asComposeRenderEffect()) }
}

@RequiresApi(31)
private fun platformBlur(radius: Float): RenderEffect? = try {
    RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
} catch (_: RuntimeException) {
    null
}

@RequiresApi(33)
@Composable
private fun rememberRefraction(
    plan: GlassPlan,
    crop: DockCrop,
    density: Float,
    blur: RenderEffect
): DockEffects {
    // One program for both rounded rectangles. Only geometry changes rebind it.
    val shader = remember {
        try {
            RuntimeShader(DOCK_OPTICS)
        } catch (_: RuntimeException) {
            null
        }
    }
    return remember(shader, plan, crop, density, blur) {
        val effect = if (shader == null) null else try {
            refract(shader, blur, crop, density)
        } catch (_: RuntimeException) {
            null
        }
        if (effect == null) DockEffects(plan.withoutShader(), blur.asComposeRenderEffect())
        else DockEffects(plan, effect.asComposeRenderEffect())
    }
}

@RequiresApi(33)
internal fun refract(shader: RuntimeShader, blur: RenderEffect, crop: DockCrop, density: Float): RenderEffect {
    fun bind(name: String, rect: IntRect) {
        shader.setFloatUniform(
            name, (rect.left - crop.area.left) * crop.scaleX, (rect.top - crop.area.top) * crop.scaleY,
            rect.width * crop.scaleX, rect.height * crop.scaleY
        )
    }
    bind("mini", crop.mini)
    bind("bar", crop.bar)
    shader.setFloatUniform("barRadius", 26f * density * crop.scaleY)
    val lens = RenderEffect.createRuntimeShaderEffect(shader, "scene")
    return RenderEffect.createChainEffect(lens, blur)
}

// One lookup per reduced-resolution pixel. Pull the outer band inward,
// using each surface's own normal. No time uniform, noise or extra color passes.
internal const val DOCK_OPTICS = """
    uniform shader scene;
    uniform float4 mini;
    uniform float4 bar;
    uniform float barRadius;

    half4 main(float2 xy) {
        bool topLens = mini.w > 0.0 && xy.y <= mini.y + mini.w;
        float4 box = topLens ? mini : bar;
        float2 halfSize = box.zw * 0.5;
        float2 p = xy - box.xy - halfSize;
        float radius = max(0.5, min(min(halfSize.x, halfSize.y),
                                    topLens ? box.w * 0.39 : barRadius));
        float2 q = max(abs(p) - (halfSize - float2(radius)), float2(0.0));
        float distanceToCore = length(q);
        float2 normal = sign(p) * q / max(distanceToCore, 0.001);
        float t = smoothstep(radius * 0.35, radius, distanceToCore);
        float2 uv = xy - normal * (0.32 * radius * t * t);
        half4 color = scene.eval(uv);
        float facing = max(dot(normal, float2(-0.6, -0.8)), 0.0);
        return half4(mix(color.rgb, half3(color.a), half(0.09 * t * facing)), color.a);
    }
"""

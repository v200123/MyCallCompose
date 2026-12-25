package com.lastcoffee.top.oppo_call_compose.ui.common

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

internal class InCallLight {
    var container: LayoutCoordinates? = null
    var owner by mutableStateOf<LayoutCoordinates?>(null)
    var spot by mutableStateOf<Spot?>(null)

    data class Spot(val center: Offset, val radius: Float, val color: Color)
}

internal val LocalInCallLight = staticCompositionLocalOf<InCallLight?> { null }

@Composable
internal fun InCallButtonGroup(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Keep one layer across pickup. Only a press over video activates the light.
    val light = if (Build.VERSION.SDK_INT >= 33) remember { InCallLight() } else null
    val layer = if (Build.VERSION.SDK_INT >= 33 && light != null) buttonLightLayer(light) else Modifier
    CompositionLocalProvider(LocalInCallLight provides light) {
        Column(modifier = layer.then(modifier), content = content)
    }
}

@Composable
internal fun Modifier.trackButtonPress(light: InCallLight?, pressed: Boolean, color: Color): Modifier {
    if (light == null) return this
    var button by remember { mutableStateOf<LayoutCoordinates?>(null) }
    DisposableEffect(pressed, button, color, light) {
        val child = button
        val parent = light.container
        if (pressed && child != null && child.isAttached && parent != null && parent.isAttached) {
            val radius = child.size.width / 2f
            val center = parent.localPositionOf(child, Offset(radius, radius))
            light.spot = InCallLight.Spot(center, radius + 4f, color)
            light.owner = child
        }
        onDispose { if (light.owner === child) light.owner = null }
    }
    return onGloballyPositioned { button = it }
}

// Light falls on the surrounding controls, never on the video under the transparent group.
@RequiresApi(33)
@Composable
private fun buttonLightLayer(light: InCallLight): Modifier {
    val shader by remember { lazy { RuntimeShader(OUTER_LIGHT) } }
    val interpolator = remember { AccelerateDecelerateInterpolator() }
    val intensity by animateFloatAsState(
        targetValue = if (light.owner != null) 0.3f else 0f,
        animationSpec = tween(200, easing = { interpolator.getInterpolation(it) }),
        label = "call button outer light",
    )
    return Modifier.onGloballyPositioned { light.container = it }.graphicsLayer {
        val spot = light.spot
        val amount = intensity
        renderEffect = if (spot != null && amount > 0f) {
            shader.setFloatUniform("center", spot.center.x, spot.center.y)
            shader.setFloatUniform("radius", spot.radius)
            shader.setFloatUniform("falloff", 90.dp.toPx())
            val tint = spot.color
            shader.setFloatUniform("glow", tint.red * amount, tint.green * amount, tint.blue * amount)
            RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        } else null
    }
}

private const val OUTER_LIGHT = """
    uniform shader content;
    uniform float2 center;
    uniform float radius;
    uniform float falloff;
    uniform float3 glow;
    half4 main(float2 p) {
        half4 src = content.eval(p);
        float d = distance(p, center) - radius;
        if (src.a <= 0.01 || d < 0.0 || d >= falloff) return src;
        float strength = 1.0 - smoothstep(0.0, falloff, d);
        return half4(min(src.rgb + half3(glow * strength), half3(src.a)), src.a);
    }
"""

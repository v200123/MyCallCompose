package com.lastcoffee.top.oppo_call_compose.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal const val CALL_BUTTON_REVEAL_MS = 520

@Composable
internal fun InCallButtonSurface(
    modifier: Modifier = Modifier,
    diameter: Dp = 66.dp,
    selected: Boolean = false,
    pressed: Boolean = false,
    enabled: Boolean = true,
    overVideo: Boolean = false,
    customColor: Color? = null,
    glowColor: Color = if (overVideo) Color.White else Color(0xFFCEE8F3),
    content: @Composable BoxScope.() -> Unit,
) {
    val whiteFill = selected && customColor == null
    val isPressed = enabled && pressed
    val groupLight = LocalInCallLight.current
    val background by animateColorAsState(
        targetValue = customColor ?: if (whiteFill) Color.White else InCallButtonBackground,
        animationSpec = tween(150),
        label = "call button selection",
    )
    val edgeLightAmount by animateFloatAsState(
        targetValue = when {
            whiteFill || customColor != null -> 0f
            overVideo -> 1f
            enabled -> 0.80f
            else -> 0.55f
        },
        animationSpec = tween(CALL_BUTTON_REVEAL_MS, easing = EaseInOutSine),
        label = "call button edge light",
    )
    val pressAmount by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = if (overVideo) spring(dampingRatio = 1f, stiffness = 438.65f)
            else tween(if (isPressed) 70 else 180),
        label = "call button press",
    )
    Box(
        modifier = modifier
            .size(diameter)
            .trackButtonPress(groupLight, isPressed, glowColor)
            .graphicsLayer {
                val scale = 1f - (if (overVideo) 0.0672f else 0.10f) * pressAmount
                scaleX = scale
                scaleY = scale
            }
            // Paint the white face in the same frame as the black icon, independent of the video.
            .background(if (whiteFill) Color.White else background, CircleShape)
            .drawWithCache {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                if (radius <= 0f) return@drawWithCache onDrawBehind { }

                // Use the same soft rim on wallpaper and video. Normal alpha blending keeps
                // it visible over bright clips without washing out the center of the icon.
                val innerLight = Brush.radialGradient(
                    0.50f to Color(0x00FFFFFF),
                    0.70f to Color(0x0FFFFFFF),
                    0.86f to Color(0x29FFFFFF),
                    0.96f to Color(0x54FFFFFF),
                    1f to Color(0x65FFFFFF),
                    center = center,
                    radius = radius,
                )
                val rim = Brush.verticalGradient(
                    0f to Color(0x50FFFFFF),
                    0.55f to Color(0x19FFFFFF),
                    1f to Color(0x36FFFFFF),
                )
                val rimWidth = 0.8.dp.toPx()
                val haloRadius = radius + 8.dp.toPx()
                val haloEdge = radius / haloRadius
                val pressGlow = Brush.radialGradient(
                    0f to glowColor.copy(alpha = 0f),
                    (haloEdge * 0.74f) to glowColor.copy(alpha = 0f),
                    haloEdge to glowColor.copy(alpha = 0.64f),
                    1f to glowColor.copy(alpha = 0f),
                    center = center,
                    radius = haloRadius,
                )
                onDrawBehind {
                    if (!whiteFill && edgeLightAmount > 0f) {
                        drawCircle(innerLight, radius, alpha = edgeLightAmount)
                        drawCircle(rim, (radius - rimWidth / 2f).coerceAtLeast(0f),
                            alpha = edgeLightAmount, style = Stroke(rimWidth))
                    }
                    if (pressAmount > 0f) {
                        drawCircle(pressGlow, if (groupLight == null) haloRadius else radius, alpha = pressAmount)
                    }
                }
            }
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

internal fun Modifier.inCallPreviewBackdrop() = background(Color(0xFF030B09))
    .drawWithCache {
        val upperGlow = Brush.radialGradient(
            colors = listOf(Color(0xFF577766).copy(alpha = 0.63f), Color(0xFF183D2E).copy(alpha = 0.55f), Color.Transparent),
            center = Offset(size.width * 0.58f, size.height * 0.02f),
            radius = size.width * 0.90f,
        )
        val sideGlow = Brush.radialGradient(
            colors = listOf(Color(0xFF436753).copy(alpha = 0.68f), Color(0xFF0F2F24).copy(alpha = 0.44f), Color.Transparent),
            center = Offset(size.width * 0.86f, size.height * 0.42f),
            radius = size.width * 0.76f,
        )
        onDrawBehind {
            drawRect(upperGlow)
            drawRect(sideGlow)
        }
    }

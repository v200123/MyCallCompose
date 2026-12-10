package com.lastcoffee.top.oppo_call_compose.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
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

@Composable
internal fun InCallButtonSurface(
    modifier: Modifier = Modifier,
    diameter: Dp = 66.dp,
    selected: Boolean = false,
    pressed: Boolean = false,
    enabled: Boolean = true,
    customColor: Color? = null,
    glowColor: Color = Color(0xFFCEE8F3),
    content: @Composable BoxScope.() -> Unit,
) {
    val isSelected = enabled && selected
    val isPressed = enabled && pressed
    val background by animateColorAsState(
        targetValue = customColor ?: if (isSelected) Color.White else InCallButtonBackground,
        animationSpec = tween(150),
        label = "call button selection",
    )
    val edgeLightAmount by animateFloatAsState(
        targetValue = when {
            isSelected || customColor != null -> 0f
            enabled -> 1f
            else -> 0.6f
        },
        animationSpec = tween(150),
        label = "call button edge light",
    )
    val pressAmount by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = tween(if (isPressed) 70 else 180),
        label = "call button press",
    )
    Box(
        modifier = modifier
            .size(diameter)
            .graphicsLayer {
                val scale = 1f - 0.10f * pressAmount
                scaleX = scale
                scaleY = scale
            }
            .drawWithCache {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                if (radius <= 0f) return@drawWithCache onDrawBehind { }

                val innerLight = Brush.radialGradient(
                    0f to Color(0x160C1B26),
                    0.62f to Color.Transparent,
                    0.88f to Color(0x1C87A8B7),
                    1f to Color(0x49BFDBE3),
                    center = center + Offset(0f, radius * 0.08f),
                    radius = radius,
                )
                val rim = Brush.verticalGradient(
                    0f to Color(0x4BCFDFE6),
                    0.55f to Color(0x11E9F1F6),
                    1f to Color(0x349BB8C7),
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
                    drawCircle(background, radius)
                    if (edgeLightAmount > 0f) {
                        drawCircle(innerLight, radius, alpha = edgeLightAmount)
                        drawCircle(rim, (radius - rimWidth / 2f).coerceAtLeast(0f),
                            alpha = edgeLightAmount, style = Stroke(rimWidth))
                    }
                    if (pressAmount > 0f) {
                        drawCircle(pressGlow, haloRadius, alpha = pressAmount)
                    }
                }
            }
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
internal fun InCallPreviewBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF030B09))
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
            },
    )
}

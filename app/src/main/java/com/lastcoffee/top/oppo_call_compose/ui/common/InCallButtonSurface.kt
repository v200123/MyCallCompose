package com.lastcoffee.top.oppo_call_compose.ui.common

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private data class VideoRimSize(val diameterPx: Int, val strokePx: Float)
private data class VideoButtonLight(val rim: ImageBitmap, val pressed: ImageBitmap)

// The action buttons and keypad share a static circular rim. Render the shadow on
// software canvas once per size so it is independent of the video frame rate.
private object VideoButtonLights : LruCache<VideoRimSize, VideoButtonLight>(2) {
    override fun create(key: VideoRimSize): VideoButtonLight {
        val diameter = key.diameterPx
        val bitmap = Bitmap.createBitmap(diameter, diameter, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = diameter / 2f
        val circle = Path().apply { addCircle(radius, radius, radius, Path.Direction.CW) }
        val paint = Paint().apply {
            style = Paint.Style.STROKE
            color = android.graphics.Color.TRANSPARENT
        }

        // OPPO uses pixel units for both shadows and dp only for the fine outline.
        paint.strokeWidth = 12f
        paint.setShadowLayer(8f, 0f, 2f, 0x33FFFFFF)
        canvas.drawPath(circle, paint)
        paint.strokeWidth = 20f
        paint.setShadowLayer(32f, 0f, 8f, 0x5CFFFFFF)
        canvas.drawPath(circle, paint)
        paint.clearShadowLayer()
        paint.isAntiAlias = true
        paint.strokeWidth = key.strokePx
        paint.color = 0x28FFFFFF
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) paint.blendMode = BlendMode.SOFT_LIGHT
        canvas.drawPath(circle, paint)

        val pressed = Bitmap.createBitmap(diameter, diameter, Bitmap.Config.ARGB_8888)
        val pressedCanvas = Canvas(pressed)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) paint.blendMode = BlendMode.LIGHTEN
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.shader = RadialGradient(
            radius, radius, radius, 0x00FFFFFF, 0xCCFFFFFF.toInt(), Shader.TileMode.CLAMP,
        )
        pressedCanvas.drawPath(circle, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.color = 0xE5FFFFFF.toInt()
        pressedCanvas.drawPath(circle, paint)
        return VideoButtonLight(bitmap.asImageBitmap(), pressed.asImageBitmap())
    }
}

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
    val isSelected = enabled && selected
    val isPressed = enabled && pressed
    val groupLight = LocalInCallLight.current
    val background by animateColorAsState(
        targetValue = when {
            customColor != null -> customColor
            isSelected -> Color.White
            else -> InCallButtonBackground
        },
        animationSpec = tween(150),
        label = "call button selection",
    )
    val edgeLightAmount by animateFloatAsState(
        targetValue = when {
            isSelected || customColor != null -> 0f
            overVideo || enabled -> 1f
            else -> 0.6f
        },
        animationSpec = tween(150),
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
                // BaseShadowedImageView clips the complete shadow bitmap to the button outline.
                if (overVideo) {
                    shape = CircleShape
                    clip = customColor != Color.Transparent
                }
            }
            .drawWithCache {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                if (radius <= 0f) return@drawWithCache onDrawBehind { }

                val videoLight = if (overVideo && customColor == null) {
                    VideoButtonLights.get(VideoRimSize(size.minDimension.toInt(), 1.2.dp.toPx()))
                } else null
                val innerLight = if (overVideo) null else Brush.radialGradient(
                    0f to Color(0x160C1B26),
                    0.62f to Color.Transparent,
                    0.88f to Color(0x1C87A8B7),
                    1f to Color(0x49BFDBE3),
                    center = center + Offset(0f, radius * 0.08f),
                    radius = radius,
                )
                val rim = if (overVideo) null else Brush.verticalGradient(
                    0f to Color(0x4BCFDFE6),
                    0.55f to Color(0x11E9F1F6),
                    1f to Color(0x349BB8C7),
                )
                val rimWidth = 0.8.dp.toPx()
                val haloRadius = radius + 8.dp.toPx()
                val haloEdge = radius / haloRadius
                val pressGlow = if (groupLight != null) null else Brush.radialGradient(
                    0f to glowColor.copy(alpha = 0f),
                    (haloEdge * 0.74f) to glowColor.copy(alpha = 0f),
                    haloEdge to glowColor.copy(alpha = 0.64f),
                    1f to glowColor.copy(alpha = 0f),
                    center = center,
                    radius = haloRadius,
                )
                onDrawBehind {
                    drawCircle(background, radius)
                    if (videoLight != null && edgeLightAmount > 0f) {
                        val origin = center - Offset(radius, radius)
                        drawImage(videoLight.rim, topLeft = origin, alpha = edgeLightAmount)
                        if (pressAmount > 0f) {
                            drawImage(videoLight.pressed, topLeft = origin, alpha = 0.9f * pressAmount)
                        }
                    } else if (edgeLightAmount > 0f && innerLight != null && rim != null) {
                        drawCircle(innerLight, radius, alpha = edgeLightAmount)
                        drawCircle(rim, (radius - rimWidth / 2f).coerceAtLeast(0f),
                            alpha = edgeLightAmount, style = Stroke(rimWidth))
                    }
                    if (pressGlow != null && pressAmount > 0f) {
                        drawCircle(pressGlow, haloRadius, alpha = pressAmount)
                    }
                }
            }
            .then(if (overVideo) Modifier else Modifier.clip(CircleShape)),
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

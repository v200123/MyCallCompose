package com.lastcoffee.top.oppo_call_compose.feature.call

import android.graphics.PixelFormat
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toDrawable
import com.lastcoffee.top.oppo_call_compose.ui.common.InCallPreviewBackdrop

@Composable
internal fun InCallBackdrop(blurWallpaper: Boolean) {
    val window = LocalActivity.current?.window
    if (window == null || LocalInspectionMode.current) {
        InCallPreviewBackdrop()
        return
    }

    DisposableEffect(window) {
        val originalAttributes = WindowManager.LayoutParams().apply { copyFrom(window.attributes) }
        val originalBackground = window.decorView.background
        window.setBackgroundDrawable(android.graphics.Color.TRANSPARENT.toDrawable())
        window.setFormat(PixelFormat.TRANSLUCENT)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)

        onDispose {
            window.attributes = originalAttributes
            window.setBackgroundDrawable(originalBackground)
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val blurRadius = if (blurWallpaper) with(LocalDensity.current) { 20.dp.roundToPx() } else 0
        SideEffect {
            val attributes = window.attributes
            val blurFlag = WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            val flags = if (blurWallpaper) attributes.flags or blurFlag else attributes.flags and blurFlag.inv()
            if (attributes.blurBehindRadius != blurRadius || attributes.flags != flags) {
                attributes.blurBehindRadius = blurRadius
                attributes.flags = flags
                window.attributes = attributes
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
}

@Composable
internal fun RingbackControlsScrim(controlsHeightPx: Int, spaceBelowControls: Dp) {
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val controlsTop = if (controlsHeightPx > 0) {
                size.height - controlsHeightPx - spaceBelowControls.toPx()
            } else {
                size.height * 0.42f
            }
            val fadeEnd = controlsTop.coerceAtLeast(1f)
            val shade = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                startY = (fadeEnd - 96.dp.toPx()).coerceAtLeast(0f),
                endY = fadeEnd,
            )
            onDrawBehind { drawRect(shade) }
        },
    )
}

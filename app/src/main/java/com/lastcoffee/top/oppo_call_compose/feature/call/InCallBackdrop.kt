package com.lastcoffee.top.oppo_call_compose.feature.call

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val DialingFallback = Color(0xFF61768C)

/** Fetch just the system palette while the dialer is visible, never block a tap on wallpaper I/O. */
@Composable
internal fun rememberDialingColor(context: Context = LocalContext.current) = produceState(DialingFallback, context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        val primary = withContext(Dispatchers.IO) {
            runCatching {
                WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                    ?.primaryColor?.toArgb()
            }.getOrNull()
        }
        if (primary != null) {
            val tint = Color(primary)
            // A nearly black palette must not reintroduce a dark flash before the wallpaper arrives.
            value = lerp(tint, DialingFallback, if (tint.luminance() < 0.05f) 0.72f else 0.25f)
        }
    }
}

/** One wallpaper reveal for the entire dial attempt, including the preparation screen. */
@Composable
internal fun rememberInCallBackdrop(dialingColor: Color): Modifier {
    val window = LocalActivity.current?.window ?: return Modifier
    val blurRadius = with(LocalDensity.current) { 20.dp.roundToPx() }
    DisposableEffect(window, blurRadius) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val lightStatusBar = bars.isAppearanceLightStatusBars
        val lightNavigationBar = bars.isAppearanceLightNavigationBars
        val navigationContrast = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced
        } else false
        val originalFlags = window.attributes.flags
        val originalBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.attributes.blurBehindRadius else 0
        val originalBackground = window.decorView.background
        window.setBackgroundDrawable(android.graphics.Color.TRANSPARENT.toDrawable())
        window.attributes = window.attributes.apply {
            flags = flags or WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = blurRadius
            }
        }
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false

        onDispose {
            bars.isAppearanceLightStatusBars = lightStatusBar
            bars.isAppearanceLightNavigationBars = lightNavigationBar
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = navigationContrast
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.attributes = window.attributes.apply { blurBehindRadius = originalBlur }
            }
            window.setFlags(originalFlags, WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER or WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.setBackgroundDrawable(originalBackground)
        }
    }
    val cover = remember { Animatable(1f) }
    val initialColor = remember { dialingColor }
    LaunchedEffect(cover) {
        cover.animateTo(0f, tween(280, delayMillis = 100, easing = EaseInOutSine))
    }
    return Modifier.drawBehind {
        if (cover.value > 0f) drawRect(initialColor, alpha = cover.value)
        drawRect(Color.Black, alpha = 0.22f)
    }
}

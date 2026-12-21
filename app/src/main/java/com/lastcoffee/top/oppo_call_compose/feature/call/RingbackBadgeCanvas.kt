package com.lastcoffee.top.oppo_call_compose.feature.call

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.lastcoffee.top.oppo_call_compose.data.BadgeAsset
import com.lastcoffee.top.oppo_call_compose.data.BadgeAnimationType
import com.lastcoffee.top.oppo_call_compose.data.BadgePlacement
import com.lastcoffee.top.oppo_call_compose.data.BadgeRule
import com.lastcoffee.top.oppo_call_compose.data.BadgeSettings
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
internal fun InCallRingbackBadges(rule: BadgeRule, compactHeader: Boolean, animated: Boolean) {
    // Only anchor untouched presets to the screen edges. Edited layouts use the editor's coordinates.
    val edgeRule = remember(rule, compactHeader) {
        if (!rule.isPreset || BadgeSettings().rules.none { it.id == rule.id && it.placements == rule.placements }) {
            return@remember null
        }
        rule.copy(placements = rule.placements.map { placement ->
            when (placement.asset) {
                BadgeAsset.TWO -> placement.copy(xPercent = 0f)
                BadgeAsset.THREE -> placement.copy(xPercent = 1f, yPercent = 1f)
                BadgeAsset.ONE, BadgeAsset.FOUR -> if (compactHeader) {
                    placement.copy(xPercent = 0f, yPercent = 1f)
                } else placement.copy(yPercent = 0f)
                BadgeAsset.FIVE -> placement
            }
        })
    }
    val canvas = Modifier.fillMaxSize()
    RingbackBadgeCanvas(
        rule = edgeRule ?: rule,
        modifier = if (edgeRule != null) canvas.systemBarsPadding().padding(8.dp)
            else canvas.padding(top = 60.dp, bottom = 100.dp),
        animated = animated,
    )
}

/** The same normalized canvas is used by the editor and during video playback. */
@Composable
fun RingbackBadgeCanvas(
    rule: BadgeRule?,
    modifier: Modifier = Modifier,
    selected: BadgeAsset? = null,
    onSelect: ((BadgeAsset) -> Unit)? = null,
    onChange: ((BadgePlacement) -> Unit)? = null,
    animated: Boolean = false,
) {
    BoxWithConstraints(modifier.clipToBounds()) {
        val canvasWidth = maxWidth.value
        val canvasHeight = maxHeight.value
        val density = LocalDensity.current
        val latestRule by rememberUpdatedState(rule)
        Box(Modifier.fillMaxSize()) {
            rule?.placements?.sortedBy { it.zIndex }?.forEach { placement ->
                val asset = placement.asset
                val width = asset.widthDp * placement.scale
                val height = asset.heightDp * placement.scale
                val left = (placement.xPercent * canvasWidth - width / 2f).coerceIn(0f, (canvasWidth - width).coerceAtLeast(0f))
                val top = (placement.yPercent * canvasHeight - height / 2f).coerceIn(0f, (canvasHeight - height).coerceAtLeast(0f))
                val imageModifier = Modifier.offset(left.dp, top.dp).size(width.dp, height.dp)
                    .then(if (selected == asset) Modifier.background(Color(0x334AA3FF)) else Modifier)
                    .then(if (onChange != null) Modifier.pointerInput(asset, canvasWidth, canvasHeight) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val current = latestRule?.placements?.firstOrNull { it.asset == asset } ?: return@detectTransformGestures
                            val panDp = with(density) { Offset(pan.x.toDp().value, pan.y.toDp().value) }
                            onChange(current.copy(
                                xPercent = (current.xPercent + panDp.x / canvasWidth).coerceIn(0f, 1f),
                                yPercent = (current.yPercent + panDp.y / canvasHeight).coerceIn(0f, 1f),
                                scale = (current.scale * zoom).coerceIn(0.2f, 2f),
                            ))
                        }
                    } else Modifier)
                    .then(if (onSelect != null) Modifier.clickable { onSelect(asset) } else Modifier)
                BadgeImage(placement, canvasWidth, canvasHeight, animated, imageModifier)
            }
        }
    }
}

@Composable
private fun BadgeImage(placement: BadgePlacement, canvasWidth: Float, canvasHeight: Float, animated: Boolean, modifier: Modifier) {
    val scale = remember(placement.asset) { Animatable(1f) }
    val x = remember(placement.asset) { Animatable(0f) }
    val y = remember(placement.asset) { Animatable(0f) }
    val rotation = remember(placement.asset) { Animatable(0f) }
    val density = LocalDensity.current
    LaunchedEffect(placement.asset, placement.animations, placement.restoreAfterAnimation, animated) {
        scale.snapTo(1f)
        x.snapTo(0f)
        y.snapTo(0f)
        rotation.snapTo(0f)
        if (!animated || placement.animations.isEmpty()) return@LaunchedEffect
        while (isActive) {
            placement.animations.forEach { step ->
                delay((step.delaySeconds * 1000).toLong())
                val duration = (step.durationSeconds * 1000).toInt()
                when (step.type) {
                    BadgeAnimationType.SCALE -> scale.animateTo(step.targetScale, tween(duration))
                    BadgeAnimationType.TRANSLATE -> coroutineScope {
                        launch { x.animateTo(step.xPercent, tween(duration)) }
                        launch { y.animateTo(step.yPercent, tween(duration)) }
                    }
                    BadgeAnimationType.ROTATE -> rotation.animateTo(step.targetRotation, tween(duration))
                }
            }
            if (!placement.restoreAfterAnimation) break
            // Restore the original placement before repeating the queue.
            coroutineScope {
                launch { scale.animateTo(1f, tween(300)) }
                launch { x.animateTo(0f, tween(300)) }
                launch { y.animateTo(0f, tween(300)) }
                launch {
                    if (rotation.value == 360f || rotation.value == -360f) rotation.snapTo(0f)
                    else rotation.animateTo(0f, tween(300))
                }
            }
        }
    }
    Image(
        painterResource(placement.asset.drawable),
        contentDescription = placement.asset.title,
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            rotationZ = rotation.value
            translationX = with(density) { (x.value * canvasWidth).dp.toPx() }
            translationY = with(density) { (y.value * canvasHeight).dp.toPx() }
        },
    )
}

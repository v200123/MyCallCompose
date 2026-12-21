package com.lastcoffee.top.oppo_call_compose.feature.call

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import com.lastcoffee.top.oppo_call_compose.model.CallButtonId
import com.lastcoffee.top.oppo_call_compose.model.CallFlowConfiguration
import com.lastcoffee.top.oppo_call_compose.model.CallMediaEntry
import com.lastcoffee.top.oppo_call_compose.model.CallScreenVariant
import com.lastcoffee.top.oppo_call_compose.model.CallStage
import com.lastcoffee.top.oppo_call_compose.model.CallStatusRule
import com.lastcoffee.top.oppo_call_compose.model.CallVisualStyle
import com.lastcoffee.top.oppo_call_compose.ui.common.InCallButtonSurface
import com.lastcoffee.top.oppo_call_compose.ui.theme.OPPO_Call_ComposeTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InCallButtonTransitionTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test fun preparingAndDialingShareTheFirstWallpaperFrame() {
        val ready = mutableStateOf(false)
        val dialing = CallStatusRule("dial", "正在拨号", CallStage.DIALING)
        val color = Color(0xFFAC56CD)
        compose.mainClock.autoAdvance = false
        try {
            compose.setContent {
                OPPO_Call_ComposeTheme {
                    val backdrop = rememberInCallBackdrop(color)
                    if (!ready.value) {
                        PreparingCallScreen(
                            backdrop, "13700000008", null, null, CallScreenVariant.WITHOUT_AVATAR,
                            dialing, simSlot = null, onCancel = {},
                        )
                    } else {
                        InCallScreen(
                            number = "13700000008", mode = CallAudioMode.DEFAULT_TONE,
                            initialStatusId = dialing.id, configuration = CallFlowConfiguration(statuses = listOf(dialing)),
                            mediaEntries = emptyList(), backdrop = backdrop, onCallFinished = {},
                        )
                    }
                }
            }
            fun checkCover() {
                compose.mainClock.advanceTimeBy(32)
                // Capture our window before any system activity transition is composited.
                val pixels = compose.onRoot().captureToImage().toPixelMap()
                val pixel = pixels[pixels.width / 24, pixels.height / 3]
                assertEquals("Wallpaper color under the 22% scrim", color.red * 0.78f, pixel.red, 0.03f)
                assertEquals("No dark placeholder", color.blue * 0.78f, pixel.blue, 0.03f)
            }
            checkCover()
            compose.runOnIdle { ready.value = true }
            checkCover()
            compose.onNodeWithContentDescription("保持").assertExists()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun softRimIsVisibleOnBothDarkAndBrightMaskedFrames() {
        // The lightest possible white video frame under the 40% mask is #999999.
        val colors = listOf(Color.Black, Color(0xFF999999))
        compose.setContent {
            Column {
                colors.forEachIndexed { index, color ->
                    Box(Modifier.background(color).padding(8.dp)) {
                        InCallButtonSurface(modifier = Modifier.testTag("rim$index"), overVideo = true) {}
                    }
                }
            }
        }
        colors.indices.forEach { index ->
            val pixels = compose.onNodeWithTag("rim$index").captureToImage().toPixelMap()
            fun red(fraction: Float) = pixels[pixels.width / 2, (pixels.height * fraction).toInt()].red
            assertTrue("Broad inner light on frame $index", red(0.10f) > red(0.5f) + 0.025f)
            assertTrue("Outer light on frame $index", red(0.03f) > red(0.10f) + 0.05f)
        }
    }

    @Test fun selectedButtonsStayWhiteWhileHoldLightsUpAfterPickup() {
        val clip = File.createTempFile("pickup-", ".mp4", instrumentation.targetContext.cacheDir)
        try {
            instrumentation.context.assets.open("ringback-loop.mp4").use { input ->
                clip.outputStream().use(input::copyTo)
            }
            val media = CallMediaEntry("video", CallAudioMode.RINGBACK, "测试彩铃", clip.path, "video/mp4")
            // Drive pickup explicitly so the video decoder and wall clock cannot advance the rule.
            val waiting = CallStatusRule("wait", "等待接听", CallStage.WAITING)
            val active = CallStatusRule("talk", "通话中", CallStage.ACTIVE)
            val style = CallVisualStyle(
                backgroundColorArgb = Color.Red.value.toLong(), textColorArgb = Color.Cyan.value.toLong(),
            )
            val configuration = CallFlowConfiguration(initialStatusId = waiting.id, statuses = listOf(
                waiting.copy(buttons = waiting.buttons.map {
                    if (it.id == CallButtonId.KEYPAD) it.copy(targetStatusId = active.id) else it
                }),
                active.copy(buttons = active.buttons.map {
                    if (it.id == CallButtonId.SPEAKER || it.id == CallButtonId.RECORD) it.copy(visualStyle = style) else it
                }),
            ))
            compose.setContent {
                // Toggle speaker state locally without depending on the device's audio routes.
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    OPPO_Call_ComposeTheme {
                        InCallScreen(
                            number = "13700000008", mode = CallAudioMode.RINGBACK,
                            initialStatusId = waiting.id, configuration = configuration,
                            mediaEntries = listOf(media), onCallFinished = {},
                        )
                    }
                }
            }
            val hold = iconBounds("保持")
            compose.waitUntil(8_000) {
                frame { pixel(hold, 18).let { it.blue - it.green > 0.2f } }
            }
            compose.mainClock.advanceTimeBy(500)
            compose.onNodeWithContentDescription("扬声器").performClick().assertIsSelected()
            compose.onNodeWithContentDescription("录音").performClick().assertIsSelected()
            assertEquals(0.2f, checkButtons("ringback"), 0.05f)

            compose.mainClock.autoAdvance = false
            compose.onNodeWithContentDescription("拨号盘").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithContentDescription("保持").assertIsEnabled()
            assertEquals(0.2f, checkButtons("first connected frame"), 0.05f)
            compose.mainClock.advanceTimeBy(260)
            val midway = checkButtons("midway")
            assertTrue("Expected partial hold opacity, got $midway", midway in 0.3f..0.9f)
            compose.mainClock.advanceTimeBy(350)
            assertEquals(1f, checkButtons("connected"), 0.03f)
        } finally {
            compose.mainClock.autoAdvance = true
            clip.delete()
        }
    }

    private fun checkButtons(stage: String): Float {
        val speaker = iconBounds("扬声器")
        val recording = iconBounds("录音")
        val hold = iconBounds("保持")
        return frame {
            assertEquals("$stage speaker fill", 1f, pixel(speaker, 18, -5).luminance(), 0.05f)
            assertEquals("$stage speaker icon", 0f, pixel(speaker, 12).luminance(), 0.01f)
            assertEquals("$stage recording fill", 1f, pixel(recording, 18, -5).luminance(), 0.05f)
            assertEquals("$stage recording icon", 0f, pixel(recording, 18, 9).luminance(), 0.01f)
            // Recover white icon opacity from the two bars and the gap over the changing background.
            val gap = pixel(hold, 18).red
            val bar = (pixel(hold, 11).red + pixel(hold, 25).red) / 2f
            (bar - gap) / (1f - gap)
        }
    }

    private fun iconBounds(label: String): Rect {
        val node = compose.onNodeWithContentDescription(label, useUnmergedTree = true).fetchSemanticsNode()
        return compose.runOnIdle { Rect(node.layoutInfo.coordinates.localToScreen(Offset.Zero), node.size.toSize()) }
    }

    private fun Bitmap.pixel(icon: Rect, x: Int, y: Int = 18): Color {
        val unit = icon.width / 36f
        return Color(getPixel((icon.left + x * unit).toInt(), (icon.top + y * unit).toInt()))
    }

    private fun <T> frame(read: Bitmap.() -> T): T {
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        return try { bitmap.read() } finally { bitmap.recycle() }
    }
}

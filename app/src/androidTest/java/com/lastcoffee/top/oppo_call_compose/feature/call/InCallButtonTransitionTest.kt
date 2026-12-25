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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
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

    @Test fun preparingAndDialingShareTheFirstWallpaperFrameAndAllNineButtons() {
        val ready = mutableStateOf(false)
        val dialing = CallStatusRule("dial", "正在拨号", CallStage.DIALING)
        val color = Color(0xFFAC56CD)
        compose.mainClock.autoAdvance = false
        try {
            compose.setContent {
                OPPO_Call_ComposeTheme {
                    val backdrop = rememberInCallBackdrop(color)
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        InCallScreen(
                            number = "13700000008",
                            mode = if (ready.value) CallAudioMode.RINGBACK else CallAudioMode.DEFAULT_TONE,
                            initialStatusId = dialing.id, configuration = CallFlowConfiguration(statuses = listOf(dialing)),
                            mediaEntries = emptyList(), backdrop = backdrop,
                            onCancelPreparation = if (ready.value) null else ({}),
                            onCallFinished = {},
                        )
                    }
                }
            }
            fun checkCover() {
                // Sample the side margin, clear of the header and buttons even on short screens.
                val pixels = compose.onRoot().captureToImage().toPixelMap()
                val pixel = pixels[pixels.width / 100, pixels.height / 2]
                assertEquals("Wallpaper color under the 22% scrim", color.red * 0.78f, pixel.red, 0.03f)
                assertEquals("No dark placeholder", color.blue * 0.78f, pixel.blue, 0.03f)
            }
            compose.mainClock.advanceTimeByFrame()
            checkCover()
            val firstFrame = buttonLayout()
            val speaker = compose.onNodeWithContentDescription("扬声器")
            speaker.assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeByFrame()
            speaker.assertIsSelected()
            compose.runOnIdle { ready.value = true }
            compose.mainClock.advanceTimeByFrame()
            checkCover()
            assertEquals(firstFrame, buttonLayout())
            speaker.assertIsSelected()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun hangupDuringPreparationCancelsWithoutSavingACall() {
        var cancellations = 0
        var finished = 0
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                InCallScreen(
                    number = "13700000008", mode = CallAudioMode.DEFAULT_TONE,
                    initialStatusId = "dialing", configuration = CallFlowConfiguration(),
                    mediaEntries = emptyList(),
                    onCancelPreparation = { cancellations++ },
                    onCallFinished = { finished++ },
                )
            }
        }
        compose.onNodeWithContentDescription("挂断").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(1, cancellations)
            assertEquals(0, finished)
        }
    }

    @Test fun speakerLosesWhiteFillOnTheFirstFrameAfterSwitchingOff() {
        val dialing = CallStatusRule("dial", "正在拨号", CallStage.DIALING)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                InCallScreen(
                    number = "13700000008", mode = CallAudioMode.DEFAULT_TONE,
                    initialStatusId = dialing.id, configuration = CallFlowConfiguration(statuses = listOf(dialing)),
                    mediaEntries = emptyList(), backdrop = Modifier.background(Color.Black), onCallFinished = {},
                )
            }
        }
        val speaker = compose.onNodeWithContentDescription("扬声器")
        fun fillLuminance(): Float {
            val pixels = speaker.captureToImage().toPixelMap()
            // Sample above the 36 dp icon, inside the circular button.
            return pixels[pixels.width / 2, pixels.width / 8].luminance()
        }
        speaker.performClick().assertIsSelected()
        assertEquals(1f, fillLuminance(), 0.05f)
        compose.mainClock.autoAdvance = false
        try {
            speaker.performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeByFrame()
            speaker.assertIsNotSelected()
            assertTrue("Unselected speaker still has a white fill", fillLuminance() < 0.2f)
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

    private fun buttonLayout() = CallButtonId.entries.associateWith { button ->
        val node = compose.onNodeWithContentDescription(button.title)
            .assertIsDisplayed().fetchSemanticsNode()
        node.id to node.boundsInRoot
    }

    @Test fun entireGridStaysStillFromTheFirstConnectedFrameWithoutVideo() {
        val talk = CallStatusRule("talk", "通话中", CallStage.ACTIVE)
        val wait = CallStatusRule("wait", "等待接听", CallStage.WAITING)
        val config = CallFlowConfiguration(statuses = listOf(
            wait.copy(buttons = wait.buttons.map {
                if (it.id == CallButtonId.KEYPAD) it.copy(targetStatusId = talk.id) else it
            }),
            talk,
        ))
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                OPPO_Call_ComposeTheme {
                    InCallScreen(
                        number = "10086", mode = CallAudioMode.DEFAULT_TONE,
                        initialStatusId = wait.id, configuration = config, mediaEntries = emptyList(),
                        backdrop = Modifier.background(Color(0xFF78218A)), onCallFinished = {},
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("扬声器").performClick().assertIsSelected()
        val layout = buttonLayout()
        val top = layout.values.minOf { it.second.top }.toInt()
        val bottom = layout.values.maxOf { it.second.bottom }.toInt()
        fun captureGrid(): Bitmap {
            val screen = compose.onRoot().captureToImage().asAndroidBitmap()
            return Bitmap.createBitmap(screen, 0, top, screen.width, bottom - top)
        }
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("拨号盘").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithContentDescription("保持").assertIsEnabled()
            compose.onNodeWithContentDescription("扬声器").assertIsSelected()
            assertEquals(layout, buttonLayout())
            val first = captureGrid()
            for (elapsed in listOf(64L, 200L, 300L, 600L)) {
                compose.mainClock.advanceTimeBy(elapsed)
                assertEquals(layout, buttonLayout())
                assertTrue("The grid changed after pickup", first.sameAs(captureGrid()))
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun ringbackExitKeepsAllControlsInPlaceAndFullyLitAtPickup() {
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
            val layout = buttonLayout()

            compose.mainClock.autoAdvance = false
            compose.onNodeWithContentDescription("拨号盘").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithContentDescription("保持").assertIsEnabled()
            assertEquals(layout, buttonLayout())
            assertEquals(1f, checkButtons("first connected frame"), 0.03f)
            compose.mainClock.advanceTimeBy(260)
            assertEquals(layout, buttonLayout())
            assertEquals(1f, checkButtons("during video exit"), 0.03f)
            compose.mainClock.advanceTimeBy(350)
            assertEquals(layout, buttonLayout())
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

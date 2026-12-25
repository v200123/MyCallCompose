package com.lastcoffee.top.oppo_call_compose.feature.call

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import com.lastcoffee.top.oppo_call_compose.model.CallMediaEntry
import com.lastcoffee.top.oppo_call_compose.data.BadgeAsset
import com.lastcoffee.top.oppo_call_compose.data.BadgeSettings
import com.lastcoffee.top.oppo_call_compose.data.CallPromptType
import com.lastcoffee.top.oppo_call_compose.data.PhoneExtras
import com.lastcoffee.top.oppo_call_compose.R
import com.lastcoffee.top.oppo_call_compose.model.withProgrammedCallFlow
import com.lastcoffee.top.oppo_call_compose.model.CallButtonId
import com.lastcoffee.top.oppo_call_compose.model.CallFlowConfiguration
import com.lastcoffee.top.oppo_call_compose.model.CallStage
import com.lastcoffee.top.oppo_call_compose.model.CallStatusDisplayMode
import com.lastcoffee.top.oppo_call_compose.model.CallStatusRule
import com.lastcoffee.top.oppo_call_compose.model.ManualCall
import com.lastcoffee.top.oppo_call_compose.model.defaultCallStatuses
import com.lastcoffee.top.oppo_call_compose.ui.theme.OPPO_Call_ComposeTheme
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real screen and timers, without a phone call or changes to saved rules. */
@RunWith(AndroidJUnit4::class)
class InCallRuleRuntimeTest {
    @get:Rule val compose = createComposeRule()
    private val finished = AtomicReference<ManualCall?>()
    private val completions = AtomicInteger()

    private fun launch(vararg statuses: CallStatusRule) {
        val configuration = CallFlowConfiguration(initialStatusId = statuses.first().id, statuses = statuses.toList())
        compose.setContent {
            OPPO_Call_ComposeTheme {
                InCallScreen(
                    number = "13800138000", mode = CallAudioMode.DEFAULT_TONE,
                    initialStatusId = configuration.initialStatusId, configuration = configuration,
                    mediaEntries = emptyList(), resolvedLocation = "北京 移动",
                    onCallFinished = { finished.set(it); completions.incrementAndGet() },
                )
            }
        }
    }

    private fun waitForText(text: String, timeoutMillis: Long = 20_000) {
        compose.waitUntil(timeoutMillis) {
            compose.onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.getExternalFilesDir(null), "rule-verification/$name.png")
        file.parentFile!!.mkdirs()
        compose.waitForIdle()
        val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @Test fun ringbackUsesSystemDisabledIconAlphaAndKeepsBadgesClearOfButtons() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val clip = File.createTempFile("contrast-", ".mp4", instrumentation.targetContext.cacheDir)
        try {
            instrumentation.context.assets.open("ringback-loop.mp4").use { input ->
                clip.outputStream().use(input::copyTo)
            }
            val started = AtomicBoolean()
            val media = CallMediaEntry("video", CallAudioMode.RINGBACK, "测试彩铃", clip.path, "video/mp4")
            val preset = BadgeSettings().rules.first { rule ->
                rule.placements.map { it.asset }.containsAll(listOf(BadgeAsset.TWO, BadgeAsset.THREE))
            }
            compose.setContent {
                OPPO_Call_ComposeTheme {
                    InCallScreen(
                        number = "13700000008", mode = CallAudioMode.RINGBACK,
                        initialStatusId = "waiting", configuration = CallFlowConfiguration(),
                        mediaEntries = listOf(media), badgeRule = preset,
                        onRingbackStarted = { started.set(true) }, onCallFinished = {},
                    )
                }
            }
            compose.waitUntil(10_000) { started.get() }
            compose.onNodeWithContentDescription("保持").assertIsNotEnabled()
            fun bounds(description: String) = compose.onNodeWithContentDescription(
                description, useUnmergedTree = true,
            ).fetchSemanticsNode().boundsInRoot
            assertTrue(bounds(BadgeAsset.TWO.title).right < bounds("录音").left)
            assertTrue(bounds(BadgeAsset.THREE.title).top > bounds("拨号盘").bottom)

            // Playback starts before the first texture frame. Wait for the blue fixture,
            // then let the entrance fade finish before measuring the final mask.
            val hold = compose.onNodeWithContentDescription("保持", useUnmergedTree = true)
                .fetchSemanticsNode()
            val origin = compose.runOnIdle { hold.layoutInfo.coordinates.localToScreen(Offset.Zero) }
            val unit = hold.size.width / 36f
            fun Bitmap.sample(x: Int, y: Int = 18) = Color(getPixel(
                (origin.x + x * unit).toInt(), (origin.y + y * unit).toInt(),
            ))
            compose.waitUntil(3_000) {
                val frame = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                try {
                    // The green dialing backdrop itself can have a blue channel above 0.1.
                    val pixel = frame.sample(43, 43)
                    pixel.blue - pixel.green > 0.2f
                } finally {
                    frame.recycle()
                }
            }
            compose.mainClock.advanceTimeBy(500L)
            compose.waitForIdle()
            val frame = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            try {
                // Inside the 66 dp square but outside its 33 dp radius.
                val outside = frame.sample(43, 43)
                assertEquals("Single 40% mask", 0.60f, outside.blue, 0.035f)
                assertEquals("Shadow clipped to circle", 0f, outside.red, 0.025f)
                val gap = frame.sample(18).red
                val bar = (frame.sample(11).red + frame.sample(25).red) / 2f
                assertEquals("Translucent gray circle", 0.16f * 0.60f, gap, 0.035f)
                assertEquals("Disabled white icon", 0.20f, (bar - gap) / (1f - gap), 0.03f)
                val innerGlow = frame.sample(18, -9).red
                val outerGlow = frame.sample(18, -13).red
                assertTrue("Soft light extends inside the rim", innerGlow > gap + 0.06f)
                assertTrue("Rim gets brighter towards the edge", outerGlow > innerGlow + 0.08f)
            } finally {
                frame.recycle()
            }
        } finally {
            clip.delete()
        }
    }

    @Test fun customStatusTextAndTimerAreRenderedAndCanChangeAtHangup() {
        launch(
            CallStatusRule("active", "通话中", CallStage.ACTIVE,
                displayText = "客服已接通", displayMode = CallStatusDisplayMode.TEXT_AND_TIMER),
            CallStatusRule("disconnecting", "正在挂断", CallStage.DISCONNECTING, 3, "end",
                displayText = "服务结束", displayMode = CallStatusDisplayMode.TEXT_ONLY),
            CallStatusRule("end", "已挂断", CallStage.DISCONNECTED),
        )

        waitForText("客服已接通")
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("00:01")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("挂断").performClick()
        waitForText("服务结束")
        compose.onNode(hasText("00:", substring = true)).assertDoesNotExist()
        compose.waitUntil(8_000) { finished.get() != null }
        assertTrue(finished.get()!!.durationSeconds >= 1)
    }

    @Test fun poweredOffStatusShowsTheFullDefaultPrompt() {
        val rule = defaultCallStatuses().first { it.id == "powered_off" }
        launch(rule.copy(mediaEntryId = null))
        waitForText("您拨打的号码已关机")
    }

    @Test fun blockedRingbackUsesToneDurationAndDoesNotCountItAsTalkTime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tone = File.createTempFile("waiting-", ".mp3", context.cacheDir)
        try {
            context.resources.openRawResource(R.raw.audio_call).use { input -> tone.outputStream().use(input::copyTo) }
            val number = "13700000005"
            val configuration = CallFlowConfiguration(statuses = defaultCallStatuses().map { rule ->
                when (rule.id) {
                    "dialing" -> rule.copy(durationSeconds = 1)
                    "waiting" -> rule.copy(ringbackSeconds = 2, toneSeconds = 5)
                    "active" -> rule.copy(displayText = "已接听")
                    else -> rule
                }
            })
            compose.setContent {
                OPPO_Call_ComposeTheme {
                    InCallScreen(
                        number = number, mode = CallAudioMode.RINGBACK, initialStatusId = "dialing",
                        configuration = configuration,
                        mediaEntries = listOf(CallMediaEntry("tone", CallAudioMode.DEFAULT_TONE, "嘟嘟声", tone.path, "audio/mpeg")),
                        extras = PhoneExtras(noRingbackNumbers = setOf(number)),
                        onCallFinished = { finished.set(it) },
                    )
                }
            }
            waitForText("等待接听")
            val started = SystemClock.elapsedRealtime()
            waitForText("已接听", 7_000)
            val duration = SystemClock.elapsedRealtime() - started
            assertTrue("Tone stage lasted ${duration}ms", duration in 4_200L..6_500L)
            compose.onNodeWithText("00:00").assertIsDisplayed()
            compose.onNodeWithContentDescription("挂断").performClick()
            compose.waitUntil(5_000) { finished.get() != null }
            assertTrue(finished.get()!!.durationSeconds < 2)
        } finally {
            tone.delete()
        }
    }

    @Test fun unansweredMusicPlaysBeforeTheOutcomeAndNeverConnects() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val song = File(context.cacheDir, "unanswered-preview-song.mp3")
        val prompt = File(context.cacheDir, "unanswered-preview-prompt.mp3")
        context.resources.openRawResource(R.raw.audio_call).use { input -> song.outputStream().use(input::copyTo) }
        context.resources.openRawResource(R.raw.telephone_hang_up_call).use { input -> prompt.outputStream().use(input::copyTo) }
        val configuration = CallFlowConfiguration().withProgrammedCallFlow().let { defaults ->
            defaults.copy(statuses = defaults.statuses.map { status ->
                when (status.id) {
                    "dialing" -> status.copy(durationSeconds = 1)
                    "waiting" -> status.copy(displayText = "等待响铃")
                    "no_answer" -> status.copy(mediaEntryId = "test-prompt", audioPlayCount = 1)
                    else -> status
                }
            })
        }
        compose.setContent {
            OPPO_Call_ComposeTheme {
                InCallScreen(
                    number = "13700000005", mode = CallAudioMode.MUSIC,
                    initialStatusId = "dialing", configuration = configuration, waitingMediaId = "test-song",
                    mediaEntries = listOf(
                        CallMediaEntry("test-song", CallAudioMode.MUSIC, "测试音乐", song.absolutePath, "audio/mpeg"),
                        CallMediaEntry("test-prompt", CallAudioMode.STATUS_SOUND, "测试提示", prompt.absolutePath, "audio/mpeg"),
                    ),
                    extras = PhoneExtras(promptNumbers = mapOf("13700000005" to CallPromptType.NO_ANSWER)),
                    onCallFinished = { finished.set(it); completions.incrementAndGet() },
                )
            }
        }
        waitForText("等待响铃")
        waitForText("等待接听")
        compose.waitUntil(8_000) { finished.get() != null }
        assertFalse(finished.get()!!.wasConnected)
        assertEquals(0, finished.get()!!.durationSeconds)
        assertEquals(1, completions.get())
    }

    private fun launchTimedNoAnswer(extras: PhoneExtras, dialingSeconds: Int) {
        val defaults = CallFlowConfiguration().withProgrammedCallFlow()
        val configuration = defaults.copy(statuses = defaults.statuses.map { status ->
            when (status.id) {
                "dialing" -> status.copy(durationSeconds = dialingSeconds)
                "waiting" -> status.copy(displayText = "前置等待中")
                "no_answer" -> status.copy(
                    displayText = "无人接听提示", durationSeconds = 3, waitBeforePromptSeconds = 4,
                )
                else -> status
            }
        })
        compose.setContent {
            OPPO_Call_ComposeTheme {
                InCallScreen(
                    number = "13700000007", mode = CallAudioMode.DEFAULT_TONE,
                    initialStatusId = configuration.initialStatusId, configuration = configuration,
                    mediaEntries = emptyList(), extras = extras,
                    onCallFinished = { finished.set(it); completions.incrementAndGet() },
                )
            }
        }
    }

    @Test fun noAnswerCanBeSelectedDuringDialingAndWaitsBeforePlaying() {
        launchTimedNoAnswer(PhoneExtras(), dialingSeconds = 5)

        compose.onNodeWithText("正在拨号").performClick()
        compose.onNodeWithText("无人接听").performClick()
        waitForText("前置等待中")
        compose.onNodeWithText("无人接听提示").assertDoesNotExist()
        waitForText("无人接听提示")
        compose.waitUntil(8_000) { finished.get() != null }
        assertFalse(finished.get()!!.wasConnected)
        assertEquals(1, completions.get())
    }

    @Test fun unansweredNumberPoolUsesTheSameWaitWithoutMedia() {
        launchTimedNoAnswer(PhoneExtras(promptNumbers = mapOf("13700000007" to CallPromptType.NO_ANSWER)), dialingSeconds = 1)

        waitForText("前置等待中")
        compose.onNodeWithText("无人接听提示").assertDoesNotExist()
        waitForText("无人接听提示")
        compose.waitUntil(8_000) { finished.get() != null }
        assertFalse(finished.get()!!.wasConnected)
        assertEquals(1, completions.get())
    }

    @Test fun voicemailOnlyConnectsAfterThirtySecondsOfRingingAndTheBundledGreeting() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun media(id: String, mode: CallAudioMode, raw: Int): CallMediaEntry {
            val file = File(context.cacheDir, "$id.mp3")
            context.resources.openRawResource(raw).use { input -> file.outputStream().use(input::copyTo) }
            return CallMediaEntry(id, mode, id, file.absolutePath, "audio/mpeg")
        }
        val entries = listOf(
            media("builtin_waiting", CallAudioMode.DEFAULT_TONE, R.raw.audio_call),
            media("builtin_voicemail", CallAudioMode.STATUS_SOUND, R.raw.default_voicemail),
        )
        val number = "13700000006"
        val configuration = CallFlowConfiguration().withProgrammedCallFlow()
        compose.setContent {
            OPPO_Call_ComposeTheme {
                InCallScreen(
                    number = number, mode = CallAudioMode.DEFAULT_TONE,
                    initialStatusId = "dialing", configuration = configuration, mediaEntries = entries,
                    extras = PhoneExtras(
                        promptNumbers = mapOf(number to CallPromptType.VOICEMAIL),
                        autoHangUpRules = mapOf(number to 3),
                    ),
                    onCallFinished = { finished.set(it); completions.incrementAndGet() },
                )
            }
        }
        waitForText("等待接听")
        val waiting = SystemClock.elapsedRealtime()
        waitForText("语音留言", timeoutMillis = 36_000)
        val greeting = SystemClock.elapsedRealtime()
        assertTrue("Ringing took ${greeting - waiting}ms", greeting - waiting in 29_000L..34_000L)
        compose.onNode(hasText("00:", substring = true)).assertDoesNotExist()
        compose.onNodeWithContentDescription("保持").assertIsNotEnabled()
        waitForText("留言中")
        val playback = SystemClock.elapsedRealtime() - greeting
        assertTrue("Greeting plus delay took ${playback}ms", playback in 9_600L..12_500L)
        compose.onNodeWithText("00:00").assertIsDisplayed()
        screenshot("voicemail-connected")
        waitForText("通话结束")
        compose.onNodeWithContentDescription("挂断").assertDoesNotExist()
        compose.onNodeWithContentDescription("底部挂断区域").assertDoesNotExist()
        compose.waitUntil(5_000) { finished.get() != null }
        assertTrue(finished.get()!!.wasConnected)
        assertEquals(3, finished.get()!!.durationSeconds)
        assertEquals(1, completions.get())
    }

    @Test fun unansweredHangupKeepsTheCallerAndRemovesAllControls() {
        val configuration = CallFlowConfiguration()
        compose.setContent {
            OPPO_Call_ComposeTheme {
                InCallScreen(
                    number = "10086", mode = CallAudioMode.DEFAULT_TONE, initialStatusId = "waiting",
                    configuration = configuration, mediaEntries = emptyList(),
                    onCallFinished = { finished.set(it); completions.incrementAndGet() },
                )
            }
        }
        waitForText("等待接听")
        val before = compose.onNodeWithText("中国移动").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithContentDescription("挂断").performClick()
        waitForText("通话结束")
        assertEquals(before, compose.onNodeWithText("中国移动").fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithContentDescription("联系人头像").assertIsDisplayed()
        compose.onNodeWithText("10086 服务号码").assertIsDisplayed()
        compose.onNode(hasText("00:", substring = true)).assertDoesNotExist()
        compose.onNodeWithContentDescription("挂断").assertDoesNotExist()
        compose.onNodeWithContentDescription("底部挂断区域").assertDoesNotExist()
        compose.waitUntil(5_000) { finished.get() != null }
        assertFalse(finished.get()!!.wasConnected)
        assertEquals(0, finished.get()!!.durationSeconds)
        assertEquals(1, completions.get())
    }

    @Test fun automaticChainKeepsRunningWhileOrdinaryControlsAreUsed() {
        launch(
            CallStatusRule("dial", "规则自动呼叫", CallStage.DIALING, 1, "wait"),
            CallStatusRule("wait", "规则自动等待", CallStage.WAITING, 2, "talk"),
            CallStatusRule("talk", "规则自动通话", CallStage.ACTIVE, 10, "hold"),
            CallStatusRule("hold", "规则自动保持", CallStage.HOLD, 2, "ending"),
            CallStatusRule("ending", "规则自动挂断", CallStage.DISCONNECTING, 1, "end"),
            CallStatusRule("end", "规则自动结束", CallStage.DISCONNECTED, 1),
        )
        compose.onNodeWithText("接通").assertDoesNotExist()
        waitForText("规则自动通话")
        compose.onNodeWithContentDescription("扬声器").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("静音").performClick().assertIsSelected()
        screenshot("automatic-active")
        compose.onNodeWithContentDescription("拨号盘").performClick()
        compose.onNodeWithText("1").performClick()
        compose.onNodeWithText("2").performClick()
        compose.onNodeWithText("#").performClick()
        compose.onNodeWithText("12#").assertIsDisplayed()
        compose.onNodeWithText("规则自动通话").assertIsDisplayed()
        screenshot("automatic-keypad")
        pressBack()
        waitForText("规则自动保持")
        screenshot("automatic-hold")
        compose.waitUntil(10_000) { finished.get() != null }
        assertTrue(finished.get()!!.wasConnected)
        assertTrue(finished.get()!!.durationSeconds >= 12)
        assertEquals(1, completions.get())
    }

    @Test fun tappingBottomSpaceFinishesTheConnectedCall() {
        launch(
            CallStatusRule("talk", "通话中", CallStage.ACTIVE),
            CallStatusRule("ending", "正在挂断", CallStage.DISCONNECTING, 0, "end"),
            CallStatusRule("end", "已挂断", CallStage.DISCONNECTED),
        )

        compose.onNodeWithContentDescription("底部挂断区域").performTouchInput { click() }
        compose.waitUntil(5_000) { finished.get() != null }
        assertTrue(finished.get()!!.wasConnected)
        assertEquals(1, completions.get())
    }

    @Test fun manualHangupCancelsPendingAutomaticConnection() {
        launch(
            CallStatusRule("wait", "中断前等待", CallStage.WAITING, 6, "talk"),
            CallStatusRule("talk", "不应出现的接通", CallStage.ACTIVE, 20, "end"),
            CallStatusRule("end", "中断后结束", CallStage.DISCONNECTED, 1),
        )
        compose.onNodeWithContentDescription("挂断").performClick()
        compose.waitUntil(8_000) { finished.get() != null }
        // Let the canceled connection deadline pass on the actual device clock.
        SystemClock.sleep(6_500)
        compose.mainClock.advanceTimeBy(7_000)
        compose.onNodeWithText("不应出现的接通").assertDoesNotExist()
        assertFalse(finished.get()!!.wasConnected)
        assertEquals(0, finished.get()!!.durationSeconds)
        assertEquals(1, completions.get())
        screenshot("manual-interruption")
    }

    @Test fun configuredButtonReplacesTheAutomaticBranch() {
        val waiting = CallStatusRule("wait", "分支前等待", CallStage.WAITING, 7, "talk")
        launch(
            waiting.copy(buttons = waiting.buttons.map {
                if (it.id == CallButtonId.SPEAKER) it.copy(targetStatusId = "branch") else it
            }),
            CallStatusRule("talk", "不应进入的原分支", CallStage.ACTIVE),
            CallStatusRule("branch", "操作切换的新分支", CallStage.OUTCOME, 1, "end"),
            CallStatusRule("end", "分支执行结束", CallStage.DISCONNECTED, 1),
        )
        compose.onNodeWithContentDescription("扬声器").performClick()
        waitForText("操作切换的新分支")
        compose.waitUntil(8_000) { finished.get() != null }
        SystemClock.sleep(7_000)
        compose.mainClock.advanceTimeBy(8_000)
        compose.onNodeWithText("不应进入的原分支").assertDoesNotExist()
        assertFalse(finished.get()!!.wasConnected)
        assertEquals(1, completions.get())
    }

}

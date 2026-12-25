package com.lastcoffee.top.oppo_call_compose.feature.call

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.children
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import com.lastcoffee.top.oppo_call_compose.model.CallFlowConfiguration
import com.lastcoffee.top.oppo_call_compose.model.CallMediaEntry
import com.lastcoffee.top.oppo_call_compose.model.CallStage
import com.lastcoffee.top.oppo_call_compose.ui.theme.OPPO_Call_ComposeTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RingbackPlaybackRuntimeTest {
    @Test fun preloadingIsSilentAndLeavingTheScreenReleasesPlayback() = withRingback { scenario, media ->
        val defaults = CallFlowConfiguration()
        val configuration = defaults.copy(statuses = defaults.statuses.map { status ->
            if (status.stage == CallStage.DIALING) status.copy(durationSeconds = 4) else status
        })
        scenario.showCall(media, configuration, "dialing")
        var preloaded: RingbackVideoView? = null
        assertTrue("Dialing prepares the video without playing or displaying it", scenario.awaitVideo(8_000) {
            preloaded = it
            it != null && it.prepared && !it.isPlaying && !it.frameReady
        })
        assertTrue("Waiting plays the preloaded video and delivers a frame", scenario.awaitVideo(7_000) {
            it != null && it === preloaded && it.isPlaying && it.frameReady
        })
        scenario.moveToState(Lifecycle.State.STARTED)
        assertTrue("Leaving the foreground removes the player", scenario.awaitVideo(3_000) {
            it == null && preloaded?.isPlaying == false
        })
        scenario.moveToState(Lifecycle.State.RESUMED)
        assertTrue("Returning delivers a fresh frame", scenario.awaitVideo(4_000) {
            it != null && it !== preloaded && it.isPlaying && it.frameReady
        })
    }

    @Test fun durationOverridesOnePlayAndKeepsShortVideoLoopingUntilPickup() = withRingback { scenario, media ->
        val defaults = CallFlowConfiguration()
        val configuration = defaults.copy(statuses = defaults.statuses.map { status ->
            if (status.stage == CallStage.WAITING) status.copy(audioPlayCount = 1, ringbackSeconds = 10, toneSeconds = 2)
            else status
        })
        scenario.showCall(media, configuration, "waiting")
        assertTrue("Video starts", scenario.awaitVideo(3_000) { it?.isPlaying == true && it.frameReady })
        val started = SystemClock.elapsedRealtime()
        assertTrue("Playback continues beyond 8 seconds", scenario.awaitVideo(9_500) {
            SystemClock.elapsedRealtime() - started >= 8_100 && it?.isPlaying == true
        })
        assertTrue("Pickup removes the video at the configured deadline", scenario.awaitVideo(3_000) { it == null })
    }

    @Test fun configuredRingbackPlaysTwiceBeforePickup() = withRingback { scenario, media ->
        val defaults = CallFlowConfiguration()
        val configuration = defaults.copy(statuses = defaults.statuses.map { status ->
            if (status.stage == CallStage.WAITING) status.copy(audioPlayCount = 2) else status
        })
        scenario.showCall(media, configuration, "waiting")
        assertTrue("The first play advances", scenario.awaitVideo(8_000) {
            it != null && it.isPlaying && it.frameReady && it.currentPosition > 3_500
        })
        assertTrue("The video restarts for the second play", scenario.awaitVideo(4_000) {
            it != null && it.isPlaying && it.currentPosition < 1_000
        })
        assertTrue("The second play continues past eight seconds of waiting", scenario.awaitVideo(5_000) {
            it != null && it.isPlaying && it.currentPosition > 3_500
        })
        assertTrue("Waiting ends after the second play", scenario.awaitVideo(3_000) { it == null })
    }

    private fun ActivityScenario<ComponentActivity>.showCall(
        media: CallMediaEntry,
        configuration: CallFlowConfiguration,
        initialStatusId: String,
    ) {
        onActivity { activity ->
            activity.setContent {
                OPPO_Call_ComposeTheme {
                    InCallScreen(
                        number = "13700000008",
                        mode = CallAudioMode.RINGBACK,
                        initialStatusId = initialStatusId,
                        configuration = configuration,
                        mediaEntries = listOf(media),
                        onCallFinished = {},
                    )
                }
            }
        }
    }

    private fun withRingback(test: (ActivityScenario<ComponentActivity>, CallMediaEntry) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val clip = File.createTempFile("ringback-", ".mp4", instrumentation.targetContext.cacheDir)
        try {
            instrumentation.context.assets.open("ringback-loop.mp4").use { input ->
                clip.outputStream().use(input::copyTo)
            }
            val media = CallMediaEntry("test-video", CallAudioMode.RINGBACK, "测试彩铃", clip.path, "video/mp4")
            ActivityScenario.launch(ComponentActivity::class.java).use { test(it, media) }
        } finally {
            clip.delete()
        }
    }

    private fun ActivityScenario<ComponentActivity>.awaitVideo(
        timeoutMillis: Long,
        matches: (RingbackVideoView?) -> Boolean,
    ): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        do {
            var matched = false
            onActivity { matched = matches(it.window.decorView.findVideo()) }
            if (matched) return true
            SystemClock.sleep(50)
        } while (SystemClock.elapsedRealtime() < deadline)
        return false
    }

    private fun View.findVideo(): RingbackVideoView? = when (this) {
        is RingbackVideoView -> this
        is ViewGroup -> children.firstNotNullOfOrNull { it.findVideo() }
        else -> null
    }
}

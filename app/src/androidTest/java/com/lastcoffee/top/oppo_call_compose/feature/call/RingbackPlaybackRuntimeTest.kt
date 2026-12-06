package com.lastcoffee.top.oppo_call_compose.feature.call

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.children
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
    @Test fun configuredRingbackPlaysTwicePastTheDefaultWaitingDeadline() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val clip = File.createTempFile("ringback-", ".mp4", instrumentation.targetContext.cacheDir)
        try {
            instrumentation.context.assets.open("ringback-loop.mp4").use { input ->
                clip.outputStream().use(input::copyTo)
            }
            val defaults = CallFlowConfiguration()
            val configuration = defaults.copy(statuses = defaults.statuses.map { status ->
                if (status.stage == CallStage.WAITING) status.copy(audioPlayCount = 2) else status
            })
            val media = CallMediaEntry("test-video", CallAudioMode.RINGBACK, "测试彩铃", clip.path, "video/mp4")
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        OPPO_Call_ComposeTheme {
                            InCallScreen(
                                number = "13700000008",
                                mode = CallAudioMode.RINGBACK,
                                initialStatusId = "waiting",
                                configuration = configuration,
                                mediaEntries = listOf(media),
                                onCallFinished = {},
                            )
                        }
                    }
                }

                assertTrue("The first play advances", scenario.awaitVideo(8_000) {
                    it != null && it.isPlaying && it.currentPosition > 3_500
                })
                assertTrue("The video restarts for the second play", scenario.awaitVideo(4_000) {
                    it != null && it.isPlaying && it.currentPosition < 1_000
                })
                assertTrue("The second play continues past eight seconds of waiting", scenario.awaitVideo(5_000) {
                    it != null && it.isPlaying && it.currentPosition > 3_500
                })
                assertTrue("Waiting ends after the second play", scenario.awaitVideo(3_000) { it == null })
            }
        } finally {
            clip.delete()
        }
    }

    private fun ActivityScenario<ComponentActivity>.awaitVideo(
        timeoutMillis: Long,
        matches: (VideoView?) -> Boolean,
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

    private fun View.findVideo(): VideoView? = when (this) {
        is VideoView -> this
        is ViewGroup -> children.firstNotNullOfOrNull { it.findVideo() }
        else -> null
    }
}

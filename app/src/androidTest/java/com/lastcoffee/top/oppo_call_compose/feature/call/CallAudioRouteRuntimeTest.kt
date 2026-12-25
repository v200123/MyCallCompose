package com.lastcoffee.top.oppo_call_compose.feature.call

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.S)
class CallAudioRouteRuntimeTest {
    @Suppress("DEPRECATION")
    @Test fun speakerAndDefaultRouteSwitchWithoutPlayingAudioAndRestoreMode() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val manager = context.getSystemService(AudioManager::class.java)
        val speaker = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        val earpiece = AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
        val initialMode = manager.mode
        assumeTrue("Another call is active", initialMode == AudioManager.MODE_NORMAL)
        assumeFalse("Audio is already in use", manager.isMusicActive || manager.isSpeakerphoneOn)
        val types = manager.availableCommunicationDevices.map { it.type }.toSet()
        assumeTrue("Need speaker and earpiece", speaker in types && earpiece in types)
        val previous = manager.communicationDevice?.id
        val route = CallAudioRoute(context)
        val selected = AtomicBoolean()
        val failed = AtomicBoolean()
        // Each request reports the immediate UI state and subsequently the verified route.
        var updates = CountDownLatch(2)
        fun awaitState(label: String, condition: () -> Boolean) {
            val deadline = SystemClock.elapsedRealtime() + 4_000
            while (!condition()) {
                if (SystemClock.elapsedRealtime() >= deadline) {
                    throw AssertionError("$label: mode=${manager.mode}, device=${manager.communicationDevice?.type}")
                }
                SystemClock.sleep(10)
            }
        }

        try {
            instrumentation.runOnMainSync {
                route.start(false, onReady = {}) {
                    selected.set(it)
                    updates.countDown()
                }
            }
            assertTrue("Initial route confirmation", updates.await(4, TimeUnit.SECONDS))
            // A paired headset may be the default. Never force it off or play a test sound.
            awaitState("Initial non-speaker route") { manager.communicationDevice?.type?.let { it != speaker } == true }
            val defaultRoute = checkNotNull(manager.communicationDevice).type

            for (enabled in listOf(true, false)) {
                var start = 0L
                var uiMillis = 0L
                instrumentation.runOnMainSync {
                    updates = CountDownLatch(2)
                    start = SystemClock.elapsedRealtime()
                    route.setSpeakerEnabled(enabled) { failed.set(true) }
                    uiMillis = SystemClock.elapsedRealtime() - start
                }
                assertEquals("Immediate UI state", enabled, selected.get())
                val target = if (enabled) speaker else defaultRoute
                awaitState("Switch speaker=$enabled") { manager.communicationDevice?.type == target }
                val routeMillis = SystemClock.elapsedRealtime() - start
                val timing = "speaker=$enabled type=$target UI=${uiMillis}ms device=${routeMillis}ms"
                Log.i("CallAudioRouteTest", timing)
                instrumentation.sendStatus(2, Bundle().apply { putString("timing", timing) })
                assertTrue("Route confirmation", updates.await(4, TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
                assertFalse("Unexpected route failure", failed.get())
                assertEquals("Confirmed UI state", enabled, selected.get())
                assertEquals(target, manager.communicationDevice?.type)
            }
        } finally {
            instrumentation.runOnMainSync { route.stop() }
            awaitState("Restore audio") { manager.mode == initialMode && manager.communicationDevice?.id == previous }
        }
    }
}

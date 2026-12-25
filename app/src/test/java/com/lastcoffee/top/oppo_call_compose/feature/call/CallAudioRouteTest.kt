package com.lastcoffee.top.oppo_call_compose.feature.call

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAudioRouteTest {
    private class Queue : CoroutineDispatcher() {
        private val tasks = ArrayDeque<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { tasks.addLast(block) }
        fun drain() {
            while (tasks.isNotEmpty()) tasks.removeFirst().run()
        }
    }

    private class Device : CallAudioDevice {
        val calls = mutableListOf<String>()
        lateinit var notifyChange: (Boolean) -> Unit
        var actual = false
        var accepted = true
        var stuckOnSpeaker = false
        override fun start(onChanged: (Boolean) -> Unit) {
            calls += "start"
            notifyChange = onChanged
        }
        override fun selectSpeaker(enabled: Boolean): Boolean {
            calls += "speaker=$enabled"
            if (accepted) actual = enabled || stuckOnSpeaker
            return accepted
        }
        override fun selectEarpiece(): Boolean {
            calls += "earpiece"
            actual = false
            return true
        }
        override fun speakerEnabled() = actual
        override fun stop() { calls += "stop" }
    }

    private val main = Queue()
    private val worker = Queue()
    private val device = Device()
    private val route = CallAudioRoute(device, worker, main, settleMillis = 0)
    private var ready = 0
    private var selected = false
    private var errors = 0

    private fun start() = route.start(false, onReady = { ready++ }) { selected = it }
    private fun tap() = route.setSpeakerEnabled(!selected) { errors++ }
    private fun settle() {
        worker.drain()
        main.drain()
        worker.drain()
        main.drain()
        worker.drain()
    }

    @Test fun firstTapBeforeStartupIsImmediateAndSupersedesInitialRoute() {
        start()
        tap()
        assertTrue(selected)
        assertTrue(device.calls.isEmpty())
        assertEquals(0, ready)
        settle()
        assertEquals(listOf("start", "speaker=true"), device.calls)
        assertEquals(1, ready)
        assertTrue(selected)
    }

    @Test fun rapidReversalIgnoresPreviousConfirmationAndDeviceCallback() {
        start()
        settle()
        tap()
        worker.drain()
        main.drain()
        worker.drain() // the first confirmation is queued for the UI
        tap()
        device.notifyChange(true)
        assertFalse(selected)
        settle()
        assertFalse(selected)
        assertFalse(device.actual)
        assertEquals(1, ready)
        assertEquals(0, errors)
        device.notifyChange(true)
        assertTrue(selected)
    }

    @Test fun rejectedTapRestoresActualRouteAndReportsOneFailure() {
        start()
        settle()
        device.accepted = false
        tap()
        assertTrue(selected)
        settle()
        assertFalse(selected)
        assertEquals(1, errors)
    }

    @Test fun earpieceIsOnlyRequestedWhenDefaultRouteRemainsOnSpeaker() {
        start()
        settle()
        assertFalse("earpiece" in device.calls)
        tap()
        settle()
        device.stuckOnSpeaker = true
        tap()
        settle()
        assertEquals("earpiece", device.calls.last())
        assertFalse(selected)
        assertEquals(0, errors)
    }

    @Test fun stoppingCancelsPendingTapAndOldCallbacksCannotChangeResumedCall() {
        start()
        settle()
        val oldCallback = device.notifyChange
        tap()
        route.stop()
        start()
        settle()
        oldCallback(true)
        assertFalse(selected)
        assertEquals(listOf("start", "speaker=false", "stop", "start", "speaker=false"), device.calls)
        assertEquals(2, ready)
        assertEquals(0, errors)
    }
}

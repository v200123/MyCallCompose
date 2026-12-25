package com.lastcoffee.top.oppo_call_compose.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialClipboardStateTest {
    @Test fun dialingHidesOnlyThatCopyAcrossRestarts() {
        var savedTime = 0L
        fun reopen() = DialClipboardState(savedTime) { savedTime = it }
        val copy = ClipboardDialNumber("10086", 123L)
        val first = reopen()
        assertFalse(first.wasDialed(copy))
        first.onDial("100-86", copy)
        assertTrue(first.wasDialed(copy))
        assertEquals(123L, savedTime)

        val reopened = reopen()
        assertTrue(reopened.wasDialed(copy))
        assertFalse(reopened.wasDialed(copy.copy(copiedAt = 456L)))
    }

    @Test fun callingAnotherNumberDoesNotConsumeTheCurrentCopy() {
        val state = DialClipboardState(123L) { error("Unrelated call changed the saved copy") }
        val copy = ClipboardDialNumber("12345", 456L)
        state.onDial("10086", copy)
        state.onDial("10086", null)
        assertFalse(state.wasDialed(copy))
    }

    @Test fun missingTimestampDoesNotHideEveryCopy() {
        val state = DialClipboardState(0L) {}
        val copy = ClipboardDialNumber("10086", 0L)
        assertFalse(state.wasDialed(copy))
        state.onDial("10086", copy)
        assertTrue(state.wasDialed(copy))
        assertFalse(state.wasDialed(copy.copy(number = "12345")))
    }
}

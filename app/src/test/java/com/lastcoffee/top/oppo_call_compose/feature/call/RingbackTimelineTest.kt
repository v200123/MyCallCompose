package com.lastcoffee.top.oppo_call_compose.feature.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RingbackTimelineTest {
    private val video = RingbackTimeline(startMillis = 1_000L, clipMillis = 7_400L)

    @Test fun pickupJustAfterTheClipDoesNotFlashTheNextLoop() {
        assertEquals(8_400L, video.visualEndMillis(deadline = 9_000L, playCount = 0))
        assertEquals(15_800L, video.visualEndMillis(deadline = 16_000L, playCount = 0))
    }

    @Test fun earlierPickupAndLongerRepeatsKeepTheirDeadlines() {
        assertEquals(5_000L, video.visualEndMillis(deadline = 5_000L, playCount = 0))
        assertEquals(12_000L, video.visualEndMillis(deadline = 12_000L, playCount = 0))
    }

    @Test fun finiteRepeatsFadeAtTheLastPlayAndUntimedLoopsStayVisible() {
        assertEquals(15_800L, video.visualEndMillis(deadline = null, playCount = 2))
        assertEquals(8_400L, video.visualEndMillis(deadline = 20_000L, playCount = 1))
        assertNull(video.visualEndMillis(deadline = null, playCount = 0))
    }
}

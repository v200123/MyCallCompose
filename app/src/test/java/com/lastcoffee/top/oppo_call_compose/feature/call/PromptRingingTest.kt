package com.lastcoffee.top.oppo_call_compose.feature.call

import com.lastcoffee.top.oppo_call_compose.data.CallPromptType
import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import com.lastcoffee.top.oppo_call_compose.model.CallButtonId
import com.lastcoffee.top.oppo_call_compose.model.CallFlowConfiguration
import com.lastcoffee.top.oppo_call_compose.model.withProgrammedCallFlow
import org.junit.Assert.*
import org.junit.Test

class PromptRingingTest {
    private fun runner(
        type: CallPromptType?,
        mode: CallAudioMode,
        playCount: Int = 0,
        useDefaultWait: Boolean = true,
        waitBeforePromptSeconds: Int? = null,
        ringbackSeconds: Int? = null,
        toneSeconds: Int? = null,
    ) = CallRuleExecutor(
        CallFlowConfiguration().let { defaults ->
            defaults.copy(statuses = defaults.statuses.map { rule ->
                when (rule.id) {
                    "waiting" -> rule.copy(audioPlayCount = playCount, useDefaultPromptWait = useDefaultWait,
                        ringbackSeconds = ringbackSeconds, toneSeconds = toneSeconds)
                    type?.legacyStatusId -> rule.copy(waitBeforePromptSeconds = waitBeforePromptSeconds)
                    else -> rule
                }
            }).withProgrammedCallFlow()
        }, "dialing", 0,
        promptStatusId = type?.legacyStatusId,
        promptRinging = type?.let { promptRinging(it, mode) },
        waitingMediaMode = mode,
    )

    @Test fun unansweredToneRingsFifteenTimesBeforeThePrompt() {
        val call = runner(CallPromptType.NO_ANSWER, CallAudioMode.DEFAULT_TONE)
        assertTrue(call.advanceIfDue(0, 2_000))
        assertEquals("waiting", call.step.rule.id)
        assertEquals(15, call.step.rule.audioPlayCount)
        assertNull(call.remainingMillis(90_000))
        assertTrue(call.audioFinished(1, 40_000))
        assertEquals("no_answer", call.step.rule.id)
        assertEquals(4, call.step.rule.audioPlayCount)
    }

    @Test fun unansweredVideoAndMusicFinishOnePlayRegardlessOfLength() {
        for (mode in listOf(CallAudioMode.RINGBACK, CallAudioMode.MUSIC)) {
            val call = runner(CallPromptType.NO_ANSWER, mode)
            assertTrue(call.advanceIfDue(0, 2_000))
            assertEquals(1, call.step.rule.audioPlayCount)
            assertNull(call.remainingMillis(300_000))
            assertTrue(call.audioFinished(1, 125_000))
            assertEquals("no_answer", call.step.rule.id)
        }
    }

    @Test fun busyToneRingsFourTimesAndMusicAndVideoUseFourSeconds() {
        val tone = runner(CallPromptType.BUSY, CallAudioMode.DEFAULT_TONE)
        assertTrue(tone.advanceIfDue(0, 2_000))
        assertEquals(4, tone.step.rule.audioPlayCount)
        assertNull(tone.remainingMillis(7_000))
        assertTrue(tone.audioFinished(1, 11_000))
        assertEquals("busy", tone.step.rule.id)

        for (mode in listOf(CallAudioMode.MUSIC, CallAudioMode.RINGBACK)) {
            val call = runner(CallPromptType.BUSY, mode)
            assertTrue(call.advanceIfDue(0, 2_000))
            assertEquals(0, call.step.rule.audioPlayCount)
            assertFalse(call.audioFinished(1, 3_000))
            assertFalse(call.advanceIfDue(1, 5_999))
            assertTrue(call.advanceIfDue(1, 6_000))
            assertEquals("busy", call.step.rule.id)
        }
    }

    @Test fun finiteRingbackCountReplacesTheDefaultDeadlineAndPromptPresets() {
        for (type in listOf(null, CallPromptType.NO_ANSWER, CallPromptType.BUSY)) {
            val call = runner(type, CallAudioMode.RINGBACK, playCount = 3)
            assertTrue(call.advanceIfDue(0, 2_000))
            assertEquals("waiting", call.step.rule.id)
            assertEquals(3, call.step.rule.audioPlayCount)
            assertNull(call.remainingMillis(30_000))
            assertTrue(call.audioFinished(1, 30_000))
            assertEquals(type?.legacyStatusId ?: "active", call.step.rule.id)
        }
    }

    @Test fun explicitlyEditedDeadlineStillAppliesToFiniteRingbackPlayback() {
        val call = runner(CallPromptType.NO_ANSWER, CallAudioMode.RINGBACK, playCount = 3, useDefaultWait = false)
        assertTrue(call.advanceIfDue(0, 2_000))
        assertEquals(3, call.step.rule.audioPlayCount)
        assertFalse(call.audioFinished(1, 9_999))
        assertTrue(call.advanceIfDue(1, 10_000))
        assertEquals("no_answer", call.step.rule.id)
    }

    @Test fun timedPromptWaitTakesPriorityOverRingingPresets() {
        val types = listOf(CallPromptType.NO_ANSWER, CallPromptType.POWER_OFF)
        for (type in types) {
            val call = runner(type, CallAudioMode.RINGBACK, playCount = 3, waitBeforePromptSeconds = 6)
            assertTrue(call.advanceIfDue(0, 2_000))
            assertEquals("waiting", call.step.rule.id)
            assertEquals(6_000L, call.remainingMillis(2_000))
            assertFalse(call.audioFinished(1, 3_000))
            assertFalse(call.advanceIfDue(1, 7_999))
            assertTrue(call.advanceIfDue(1, 8_000))
            assertEquals(type.legacyStatusId, call.step.rule.id)
            assertNull(call.timing.connectedAtElapsedMillis)
        }
    }

    @Test fun ordinaryRingbackAndToneLastThirtySecondsUnlessWaitingWasEdited() {
        for (mode in listOf(CallAudioMode.RINGBACK, CallAudioMode.DEFAULT_TONE)) {
            val call = runner(null, mode)
            assertTrue(call.advanceIfDue(0, 2_000))
            assertEquals(0, call.step.rule.audioPlayCount)
            assertFalse(call.advanceIfDue(1, 31_999))
            assertTrue(call.advanceIfDue(1, 32_000))
            assertEquals("active", call.step.rule.id)

            val edited = runner(null, mode, useDefaultWait = false)
            assertTrue(edited.advanceIfDue(0, 2_000))
            assertEquals(8_000L, edited.remainingMillis(2_000))
        }
    }

    @Test fun durationIsSelectedByActualMediaAndLoopsUntilPickupOrPrompt() {
        for (type in listOf(null, CallPromptType.BUSY, CallPromptType.NO_ANSWER)) {
            for ((mode, seconds) in listOf(CallAudioMode.RINGBACK to 46, CallAudioMode.DEFAULT_TONE to 23)) {
                val call = runner(type, mode, playCount = 1, ringbackSeconds = 46, toneSeconds = 23)
                assertTrue(call.advanceIfDue(0, 2_000))
                assertEquals(0, call.step.rule.audioPlayCount)
                assertFalse(call.audioFinished(1, 5_000))
                val deadline = 2_000L + seconds * 1_000L
                assertFalse(call.advanceIfDue(1, deadline - 1))
                assertTrue(call.advanceIfDue(1, deadline))
                assertEquals(type?.legacyStatusId ?: "active", call.step.rule.id)
            }
        }
    }

    @Test fun ringingDurationsPreserveMusicVoicemailAndExplicitPromptWaits() {
        val music = runner(null, CallAudioMode.MUSIC, ringbackSeconds = 40, toneSeconds = 33)
        assertTrue(music.advanceIfDue(0, 2_000))
        assertEquals(8_000L, music.remainingMillis(2_000))
        val voicemail = runner(CallPromptType.VOICEMAIL, CallAudioMode.DEFAULT_TONE, toneSeconds = 33)
        assertTrue(voicemail.advanceIfDue(0, 2_000))
        assertEquals(30_000L, voicemail.remainingMillis(2_000))
        val busy = runner(CallPromptType.BUSY, CallAudioMode.RINGBACK, waitBeforePromptSeconds = 6, ringbackSeconds = 40)
        assertTrue(busy.advanceIfDue(0, 2_000))
        assertEquals(6_000L, busy.remainingMillis(2_000))
        val skip = runner(CallPromptType.POWER_OFF, CallAudioMode.RINGBACK, ringbackSeconds = 40)
        assertTrue(skip.advanceIfDue(0, 2_000))
        assertEquals("powered_off", skip.step.rule.id)
    }

    @Test fun otherPromptsSkipTheRingingStageInEveryMode() {
        for (type in listOf(CallPromptType.POWER_OFF, CallPromptType.EMPTY_NUMBER, CallPromptType.IN_CALL, CallPromptType.UNREACHABLE)) {
            for (mode in CallAudioMode.entries.filter { it.isCallMode }) {
                val call = runner(type, mode)
                assertTrue(call.advanceIfDue(0, 2_000))
                assertEquals(type.legacyStatusId, call.step.rule.id)
                assertNull(call.timing.connectedAtElapsedMillis)
            }
        }
    }

    @Test fun voicemailRingsForThirtySecondsThenConnectsOneSecondAfterTheBeep() {
        for (mode in CallAudioMode.entries.filter { it.isCallMode }) {
            val call = runner(CallPromptType.VOICEMAIL, mode, playCount = 2, waitBeforePromptSeconds = 6)
            assertTrue(call.advanceIfDue(0, 2_000))
            assertEquals("waiting", call.step.rule.id)
            assertEquals(0, call.step.rule.audioPlayCount)
            assertFalse(call.audioFinished(1, 6_000))
            assertFalse(call.advanceIfDue(1, 31_999))
            assertTrue(call.advanceIfDue(1, 32_000))
            assertEquals("voicemail", call.step.rule.id)
            assertEquals(1, call.step.rule.audioPlayCount)
            assertFalse(call.step.rule.buttons.first { it.id == CallButtonId.HOLD }.enabled)
            assertNull(call.remainingMillis(40_000))
            assertNull(call.timing.connectedAtElapsedMillis)
            assertTrue(call.audioFinished(2, 41_048))
            assertFalse(call.audioFinished(2, 41_500))
            assertFalse(call.advanceIfDue(2, 42_047))
            assertNull(call.timing.connectedAtElapsedMillis)
            assertTrue(call.advanceIfDue(2, 42_048))
            assertEquals("voicemail_recording", call.step.rule.id)
            assertEquals(42_048L, call.timing.connectedAtElapsedMillis)
            assertEquals(0, call.timing.elapsedSeconds(42_048))
            assertFalse(call.audioFinished(3, 43_000))
            assertTrue(call.hangup(45_050, fromRemote = true))
            assertEquals(3, call.timing.durationSeconds(99_000))
        }
    }

    @Test fun hangingUpDuringGreetingOrAfterBeepDoesNotSaveConnectedTimeOrResume() {
        for (afterBeep in listOf(false, true)) {
            val call = runner(CallPromptType.VOICEMAIL, CallAudioMode.DEFAULT_TONE)
            assertTrue(call.advanceIfDue(0, 2_000))
            assertTrue(call.advanceIfDue(1, 32_000))
            if (afterBeep) assertTrue(call.audioFinished(2, 41_048))
            assertTrue(call.hangup(41_500))
            assertFalse(call.audioFinished(2, 41_550))
            assertFalse(call.advanceIfDue(2, 42_048))
            assertNull(call.timing.connectedAtElapsedMillis)
            assertEquals(0, call.timing.durationSeconds(45_000))
            assertEquals("disconnecting", call.step.rule.id)
        }
    }
}

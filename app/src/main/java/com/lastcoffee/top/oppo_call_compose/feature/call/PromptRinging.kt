package com.lastcoffee.top.oppo_call_compose.feature.call

import com.lastcoffee.top.oppo_call_compose.data.CallPromptType
import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import com.lastcoffee.top.oppo_call_compose.model.CallStage
import com.lastcoffee.top.oppo_call_compose.model.CallStatusRule
import com.lastcoffee.top.oppo_call_compose.model.DEFAULT_WAITING_SECONDS

/** Ringing before a prompt. A zero duration lets the selected media finish. */
internal data class PromptRinging(
    val durationSeconds: Int = 0,
    val playCount: Int = 1,
    val skipWaiting: Boolean = false,
    val overrideRingbackCount: Boolean = false,
)

internal val voicemailRinging = PromptRinging(durationSeconds = 30, playCount = 0, overrideRingbackCount = true)

private const val DEFAULT_RINGING_SECONDS = 30

internal val CallStatusRule.usesDefaultRingingDuration: Boolean
    get() = stage == CallStage.WAITING && useDefaultPromptWait && durationSeconds == DEFAULT_WAITING_SECONDS &&
        !playSoundOnce && audioPlayCount == 0

internal fun promptRinging(type: CallPromptType, mode: CallAudioMode): PromptRinging = when (type) {
    CallPromptType.VOICEMAIL -> voicemailRinging
    CallPromptType.NO_ANSWER -> PromptRinging(playCount = if (mode == CallAudioMode.DEFAULT_TONE) 15 else 1)
    CallPromptType.BUSY -> if (mode == CallAudioMode.DEFAULT_TONE) PromptRinging(playCount = 4)
        else PromptRinging(durationSeconds = 4, playCount = 0)
    else -> PromptRinging(skipWaiting = true)
}

internal fun CallStatusRule.withWaitingPlayback(mode: CallAudioMode?, prompt: PromptRinging?): CallStatusRule {
    if (stage != CallStage.WAITING) return this
    if (!playSoundOnce && prompt?.overrideRingbackCount != true) {
        val seconds = when (mode) {
            CallAudioMode.RINGBACK -> ringbackSeconds
            CallAudioMode.DEFAULT_TONE -> toneSeconds
            else -> null
        }
        // A selected duration must keep short clips looping until the deadline.
        if (seconds != null) return copy(durationSeconds = seconds, audioPlayCount = 0, useDefaultPromptWait = false)
        if (mode == CallAudioMode.RINGBACK && audioPlayCount > 0) {
            return if (useDefaultPromptWait && durationSeconds == DEFAULT_WAITING_SECONDS) {
                copy(durationSeconds = 0, useDefaultPromptWait = false)
            } else this
        }
        // Leave music, edited rules and the special prompt presets unchanged.
        if (prompt == null && usesDefaultRingingDuration &&
            (mode == CallAudioMode.RINGBACK || mode == CallAudioMode.DEFAULT_TONE)
        ) return copy(durationSeconds = DEFAULT_RINGING_SECONDS)
    }
    return prompt?.let {
        copy(
            durationSeconds = it.durationSeconds,
            audioPlayCount = it.playCount,
            playSoundOnce = false,
            useDefaultPromptWait = false,
        )
    } ?: this
}

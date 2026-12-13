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

internal fun promptRinging(type: CallPromptType, mode: CallAudioMode): PromptRinging = when (type) {
    CallPromptType.VOICEMAIL -> voicemailRinging
    CallPromptType.NO_ANSWER -> PromptRinging(playCount = if (mode == CallAudioMode.DEFAULT_TONE) 15 else 1)
    CallPromptType.BUSY -> if (mode == CallAudioMode.DEFAULT_TONE) PromptRinging(playCount = 4)
        else PromptRinging(durationSeconds = 4, playCount = 0)
    else -> PromptRinging(skipWaiting = true)
}

internal fun CallStatusRule.withWaitingPlayback(mode: CallAudioMode?, prompt: PromptRinging?): CallStatusRule {
    if (stage != CallStage.WAITING) return this
    if (mode == CallAudioMode.RINGBACK && !playSoundOnce && audioPlayCount > 0 && prompt?.overrideRingbackCount != true) {
        // Only the default deadline yields to a finite ringback count.
        return if (useDefaultPromptWait && durationSeconds == DEFAULT_WAITING_SECONDS) {
            copy(durationSeconds = 0, useDefaultPromptWait = false)
        } else this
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

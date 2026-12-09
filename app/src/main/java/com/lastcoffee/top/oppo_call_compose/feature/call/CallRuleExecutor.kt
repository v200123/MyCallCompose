package com.lastcoffee.top.oppo_call_compose.feature.call

import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import com.lastcoffee.top.oppo_call_compose.model.CallFlowConfiguration
import com.lastcoffee.top.oppo_call_compose.model.CallStage
import com.lastcoffee.top.oppo_call_compose.model.CallStatusRule
import com.lastcoffee.top.oppo_call_compose.model.REMOTE_HANGUP_STATUS_ID
import com.lastcoffee.top.oppo_call_compose.model.defaultCallStatuses
import com.lastcoffee.top.oppo_call_compose.model.defaultRemoteHangupRule

/** One rule entry owns its deadline and callbacks. A transition invalidates the previous entry. */
internal class CallRuleExecutor(
    configuration: CallFlowConfiguration,
    initialStatusId: String,
    startedAt: Long,
    promptStatusId: String? = null,
    private val promptWaitSeconds: Int? = null,
    private val promptRinging: PromptRinging? = null,
    waitingMediaMode: CallAudioMode? = null,
) {
    data class Step(val rule: CallStatusRule, val revision: Long, val requestedPromptId: String? = null)

    private val configuredStatuses = configuration.statuses.ifEmpty { defaultCallStatuses() }
    private val poolPrompt = configuredStatuses.firstOrNull { it.id == promptStatusId && it.stage.isPrompt }
    private val waitingRule = configuredStatuses.firstOrNull { it.stage == CallStage.WAITING }
    val statuses = configuredStatuses.map { rule ->
        rule.withWaitingPlayback(waitingMediaMode, promptRinging.takeIf {
            poolPrompt != null && poolPrompt.waitBeforePromptSeconds == null
        })
    }
    private val rules = statuses.associateBy { it.id }
    private val selectedPrompt: CallStatusRule? get() = step.requestedPromptId?.let(rules::get) ?: poolPrompt
    val timing = CallSessionTiming(startedAt)
    var step = Step(rules[initialStatusId] ?: rules[configuration.initialStatusId] ?: rules.values.first(), 0)
        private set
    private var completionClaimed = false

    init { timing.enterStage(step.rule.stage, startedAt) }

    fun isCurrent(revision: Long): Boolean = !completionClaimed && step.revision == revision

    fun moveTo(id: String, now: Long, expectedRevision: Long = step.revision): Boolean {
        if (!isCurrent(expectedRevision)) return false
        val rule = rules[id] ?: return false
        val stage = step.rule.stage
        if (!rule.stage.isPrompt || (stage != CallStage.DIALING && stage != CallStage.WAITING)) {
            return enter(rule, now)
        }

        rule.waitBeforePromptSeconds?.let { waitSeconds ->
            val keepCurrentStep = if (stage == CallStage.DIALING) {
                waitingRule != null && step.rule.durationSeconds > 0
            } else timing.remainingStatusMillis(waitSeconds, now) > 0L
            if (keepCurrentStep) {
                // Keep the current media and the original start of this stage.
                step = step.copy(requestedPromptId = id)
                return true
            }
            if (stage == CallStage.DIALING && waitingRule != null) return enter(waitingRule, now, id)
        }
        return enter(rule, now, id)
    }

    private fun enter(rule: CallStatusRule, now: Long, requestedPromptId: String? = null): Boolean {
        // Ending a call cannot be undone by an old button/media callback.
        if (step.rule.stage == CallStage.DISCONNECTED ||
            (step.rule.stage == CallStage.DISCONNECTING && rule.stage != CallStage.DISCONNECTED)) return false
        timing.enterStage(rule.stage, now)
        step = Step(rule, step.revision + 1, requestedPromptId)
        return true
    }

    fun hangup(now: Long, expectedRevision: Long = step.revision, fromRemote: Boolean = false): Boolean {
        if (!isCurrent(expectedRevision) || step.rule.stage in setOf(CallStage.DISCONNECTING, CallStage.DISCONNECTED)) return false
        val ending = if (fromRemote) {
            rules[REMOTE_HANGUP_STATUS_ID] ?: defaultRemoteHangupRule
        } else {
            rules["disconnecting"]
                ?: rules.values.firstOrNull { it.stage == CallStage.DISCONNECTING && it.id != REMOTE_HANGUP_STATUS_ID }
                ?: CallStatusRule("__ending", "正在挂断", CallStage.DISCONNECTING, durationSeconds = 1)
        }
        return enter(ending, now)
    }

    private fun nextRule(): CallStatusRule? {
        val prompt = selectedPrompt
        if (step.rule.stage == CallStage.DIALING && prompt != null) {
            if (prompt.waitBeforePromptSeconds != null) return waitingRule ?: prompt
            if (promptRinging?.skipWaiting == true) return prompt
        }
        if (step.rule.stage == CallStage.WAITING && prompt != null) return prompt
        val configured = step.rule.timeoutTargetId?.let(rules::get)
        return if (step.rule.stage == CallStage.DISCONNECTING) {
                configured?.takeIf { it.stage == CallStage.DISCONNECTED }
                    ?: rules.values.firstOrNull { it.stage == CallStage.DISCONNECTED }
                    ?: CallStatusRule("__ended", "已挂断", CallStage.DISCONNECTED, durationSeconds = 1)
            } else configured
    }

    /** A zero duration means no timer, except terminal cleanup which always completes. */
    fun remainingMillis(now: Long): Long? {
        val rule = step.rule
        val terminal = rule.stage in setOf(CallStage.DISCONNECTING, CallStage.DISCONNECTED)
        val duration = durationFor(rule)
        if (!terminal && (duration <= 0 || nextRule() == null)) return null
        return timing.remainingStatusMillis(duration, now)
    }

    private fun durationFor(rule: CallStatusRule): Int {
        if (rule.stage == CallStage.WAITING) {
            val prompt = selectedPrompt
            prompt?.waitBeforePromptSeconds?.let { return it }
            if (rule.id == "waiting" && rule.useDefaultPromptWait && prompt != null) {
                return promptWaitSeconds ?: rule.durationSeconds
            }
        }
        return rule.durationSeconds
    }

    fun advanceIfDue(revision: Long, now: Long): Boolean {
        if (!isCurrent(revision) || step.rule.stage == CallStage.DISCONNECTED) return false
        if (remainingMillis(now) != 0L) return false
        return enterNext(now)
    }

    /** Audio may advance an untimed step, but never override an explicit timed rule. */
    fun audioFinished(revision: Long, now: Long): Boolean {
        if (!isCurrent(revision) || durationFor(step.rule) > 0) return false
        if (step.rule.stage == CallStage.ACTIVE || step.rule.stage == CallStage.HOLD) return false
        return enterNext(now)
    }

    private fun enterNext(now: Long): Boolean {
        val target = nextRule() ?: return false
        val requestedPrompt = step.requestedPromptId?.takeIf { target.stage == CallStage.WAITING || target.id == it }
        return enter(target, now, requestedPrompt)
    }

    fun claimCompletion(revision: Long, now: Long): Boolean {
        if (!isCurrent(revision) || step.rule.stage != CallStage.DISCONNECTED || remainingMillis(now) != 0L) return false
        completionClaimed = true
        return true
    }
}

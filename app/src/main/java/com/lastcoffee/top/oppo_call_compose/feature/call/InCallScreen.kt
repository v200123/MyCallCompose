package com.lastcoffee.top.oppo_call_compose.feature.call

import android.app.Activity
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaPlayer
import java.io.File
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.lastcoffee.top.oppo_call_compose.R
import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import com.lastcoffee.top.oppo_call_compose.model.CallButtonId
import com.lastcoffee.top.oppo_call_compose.model.CallButtonRule
import com.lastcoffee.top.oppo_call_compose.model.CallFlowConfiguration
import com.lastcoffee.top.oppo_call_compose.model.CallScreenVariant
import com.lastcoffee.top.oppo_call_compose.model.CallMediaEntry
import com.lastcoffee.top.oppo_call_compose.model.CallStage
import com.lastcoffee.top.oppo_call_compose.model.CallStatusRule
import com.lastcoffee.top.oppo_call_compose.model.CallVisualStyle
import com.lastcoffee.top.oppo_call_compose.model.CallKind
import com.lastcoffee.top.oppo_call_compose.model.ManualCall
import com.lastcoffee.top.oppo_call_compose.model.ContactMatch
import com.lastcoffee.top.oppo_call_compose.data.PhoneExtras
import com.lastcoffee.top.oppo_call_compose.data.CallPromptType
import com.lastcoffee.top.oppo_call_compose.data.BadgeRule
import com.lastcoffee.top.oppo_call_compose.data.normalizePhoneNumber
import com.lastcoffee.top.oppo_call_compose.ui.common.CALL_BUTTON_REVEAL_MS
import com.lastcoffee.top.oppo_call_compose.ui.common.InCallButtonGroup
import com.lastcoffee.top.oppo_call_compose.ui.common.InCallButtonSurface
import com.lastcoffee.top.oppo_call_compose.ui.common.inCallPreviewBackdrop
import com.lastcoffee.top.oppo_call_compose.ui.common.rememberDialpadTone
import com.lastcoffee.top.oppo_call_compose.ui.common.rememberDialpadToneInteractionSource
import com.lastcoffee.top.oppo_call_compose.model.defaultCallStatuses
import com.lastcoffee.top.oppo_call_compose.model.defaultButtons
import com.lastcoffee.top.oppo_call_compose.model.statusDisplay
import com.lastcoffee.top.oppo_call_compose.ui.theme.OPPO_Call_ComposeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class CallSessionState {
    DIALING, WAITING_FOR_ANSWER, PLAYING_OUTCOME, ACTIVE, ON_HOLD, DISCONNECTING, DISCONNECTED
}

private fun CallStage.toSessionState() = when (this) {
    CallStage.DIALING -> CallSessionState.DIALING
    CallStage.WAITING -> CallSessionState.WAITING_FOR_ANSWER
    CallStage.OUTCOME, CallStage.VOICEMAIL -> CallSessionState.PLAYING_OUTCOME
    CallStage.ACTIVE -> CallSessionState.ACTIVE
    CallStage.HOLD -> CallSessionState.ON_HOLD
    CallStage.DISCONNECTING -> CallSessionState.DISCONNECTING
    CallStage.DISCONNECTED -> CallSessionState.DISCONNECTED
}

/** In-app call preview with local state transitions. */
@Composable
internal fun InCallScreen(
    number: String,
    mode: CallAudioMode,
    initialStatusId: String,
    configuration: CallFlowConfiguration,
    mediaEntries: List<CallMediaEntry>,
    waitingMediaId: String? = null,
    extras: PhoneExtras = PhoneExtras(),
    resolvedLocation: String? = null,
    simSlot: Int = 1,
    screenVariant: CallScreenVariant = CallScreenVariant.forNumber(number),
    resolvedContact: ContactMatch? = null,
    badgeRule: BadgeRule? = null,
    backdrop: Modifier = Modifier.inCallPreviewBackdrop(),
    onRingbackStarted: (String) -> Unit = {},
    onCallFinished: suspend (ManualCall) -> Unit,
) {
    val promptType = extras.promptFor(number)
        ?: CallPromptType.entries.firstOrNull { it.legacyStatusId == extras.statusFor(number) }
    val requestedPromptId = promptType?.let { extras.promptRuleFor(it) } ?: extras.statusFor(number)
    val promptRuleId = configuration.statuses.firstOrNull {
        it.id == requestedPromptId && it.stage.isPrompt
    }?.id ?: configuration.statuses.firstOrNull { it.id == promptType?.legacyStatusId }?.id
    val waitingRule = configuration.statuses.firstOrNull { it.stage == CallStage.WAITING }
    val waitingMedia = remember(number, mode, waitingMediaId, waitingRule?.mediaEntryId, mediaEntries, extras) {
        val available = mediaEntries.filter { it.mode.acceptsMimeType(it.mimeType) && File(it.filePath).isFile }
        val configured = available.firstOrNull { it.id == waitingRule?.mediaEntryId && it.mode.isCallMode }
            ?.takeUnless { it.mimeType.startsWith("video/") && extras.blocksRingback(number) }
        val bound = available.firstOrNull { it.id == waitingMediaId }
            ?.takeUnless { it.mimeType.startsWith("video/") && extras.blocksRingback(number) }
        val fromPool = if (mode == CallAudioMode.RINGBACK) {
            if (extras.blocksRingback(number)) null
            else available.firstOrNull { it.id == extras.ringbackBindings[normalizePhoneNumber(number)] }
                ?: available.firstOrNull { it.id == extras.defaultRingbackId }
                ?: available.filter { it.mode == mode }.randomOrNull()
        } else available.firstOrNull { it.mode == mode }
        configured ?: bound ?: fromPool ?: available.firstOrNull(::isAvailableDefaultTone)
    }
    val waitingMediaMode = waitingMedia?.mode
    val ringingPlan = promptType?.let { promptRinging(it, waitingMediaMode ?: CallAudioMode.DEFAULT_TONE) }
    val executor = remember(number, configuration, initialStatusId, promptRuleId, ringingPlan, waitingMediaMode) {
        CallRuleExecutor(
            configuration, initialStatusId, SystemClock.elapsedRealtime(), promptRuleId,
            promptRinging = ringingPlan, waitingMediaMode = waitingMediaMode,
        )
    }
    var executionStep by remember(executor) { mutableStateOf(executor.step) }
    val stepRevision = executionStep.revision
    val activeRule = executionStep.rule
    val activeStatusId = activeRule.id
    val callState = activeRule.stage.toSessionState()
    val sessionTiming = executor.timing
    val connectedAt = sessionTiming.connectedAtElapsedMillis
    var muted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recordingStartedAt by remember { mutableStateOf<Long?>(null) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var dialpadOpen by remember { mutableStateOf(false) }
    var dtmfDigits by remember { mutableStateOf("") }
    var displayedStatusSeconds by remember { mutableIntStateOf(0) }
    val callStartedAtMillis = remember(number) { System.currentTimeMillis() }
    val context = LocalContext.current
    val playbackScope = rememberCoroutineScope()
    var ringbackVideoError by remember(stepRevision) { mutableStateOf(false) }
    val isPreview = LocalInspectionMode.current
    val audioRoute = remember(context, isPreview) { if (isPreview) null else CallAudioRoute(context) }
    val lifecycleOwner = context as? LifecycleOwner
    var isResumed by remember { mutableStateOf(lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: true) }
    val noAnswerType = CallPromptType.NO_ANSWER
    val noAnswerRuleId = executor.statuses.firstOrNull {
        it.id == extras.promptRuleFor(noAnswerType) && noAnswerType.acceptsRule(it)
    }?.id ?: executor.statuses.firstOrNull { it.id == noAnswerType.legacyStatusId }?.id
    val manualNoAnswer = noAnswerRuleId != null && executionStep.requestedPromptId == noAnswerRuleId
    val voicemailGreeting = activeRule.stage == CallStage.VOICEMAIL
    val activePromptType = when {
        voicemailGreeting -> CallPromptType.VOICEMAIL
        manualNoAnswer -> noAnswerType
        else -> promptType
    }
    val activePromptId = if (manualNoAnswer) noAnswerRuleId else promptRuleId
    val promptRuleActive = activeStatusId == activePromptId || voicemailGreeting
    val callOutcome = activeRule.outcome?.let { value -> CallOutcome.entries.firstOrNull { it.name == value } }
        ?: if (promptRuleActive) when (activePromptType) {
            CallPromptType.POWER_OFF -> CallOutcome.POWERED_OFF
            CallPromptType.EMPTY_NUMBER -> CallOutcome.EMPTY_NUMBER
            CallPromptType.BUSY -> CallOutcome.BUSY
            CallPromptType.UNREACHABLE -> CallOutcome.UNREACHABLE
            CallPromptType.NO_ANSWER -> CallOutcome.NO_ANSWER
            CallPromptType.IN_CALL -> CallOutcome.IN_CALL
            CallPromptType.VOICEMAIL, null -> null
        } else null
    val location = extras.locationFor(number) ?: resolvedLocation ?: resolvedContact?.location ?: "未知归属地"
    val currentMedia = remember(activeRule, mediaEntries, waitingMedia, promptRuleActive, activePromptType) {
        val selectedMedia = mediaEntries.firstOrNull {
            it.id == activeRule.mediaEntryId && (it.mode.isCallMode ||
                    (activeRule.stage in setOf(CallStage.OUTCOME, CallStage.VOICEMAIL, CallStage.ACTIVE) && it.mode == CallAudioMode.STATUS_SOUND)) && it.mode.acceptsMimeType(it.mimeType) &&
                File(it.filePath).isFile && (!extras.blocksRingback(number) || !it.mimeType.startsWith("video/"))
        }
        if (activeRule.playSoundOnce) null
        else if (selectedMedia != null) selectedMedia
        else if (activeRule.stage == CallStage.WAITING) waitingMedia
        else if (promptRuleActive) mediaEntries.firstOrNull {
            it.id == activePromptType?.defaultMediaId && File(it.filePath).isFile
        } else null
    }
    val currentSound = remember(activeRule.soundEntryId, activeRule.playSoundOnce, activeRule.soundMuted, mediaEntries) {
        if (!activeRule.playSoundOnce || activeRule.soundMuted) null else mediaEntries.firstOrNull {
            it.id == activeRule.soundEntryId && it.mimeType.startsWith("audio/") && File(it.filePath).exists()
        }
    }
    var playingStatusSoundCount by remember { mutableIntStateOf(0) }
    val statusSoundPlayers = remember { mutableListOf<MediaPlayer>() }
    val promptUsesRuleAudio = promptRuleActive && ((activeRule.playSoundOnce && activeRule.soundMuted) || currentSound != null ||
        (currentMedia != null && (!currentMedia.mimeType.startsWith("video/") || !ringbackVideoError)))

    fun refreshExecution() {
        executionStep = executor.step
        displayedStatusSeconds = sessionTiming.statusDisplaySeconds(SystemClock.elapsedRealtime())
        if (executionStep.rule.stage in setOf(CallStage.DISCONNECTING, CallStage.DISCONNECTED)) {
            recording = false
            recordingStartedAt = null
            recordingSeconds = 0
            dialpadOpen = false
            dtmfDigits = ""
        }
    }

    fun transitionToStatus(id: String, expectedRevision: Long = stepRevision) {
        if (executor.moveTo(id, SystemClock.elapsedRealtime(), expectedRevision)) refreshExecution()
    }

    fun onStepAudioFinished(revision: Long) {
        if (executor.audioFinished(revision, SystemClock.elapsedRealtime())) refreshExecution()
    }

    fun onConfiguredButton(id: CallButtonId, defaultAction: () -> Unit) {
        if (!executor.isCurrent(stepRevision)) return
        val rule = activeRule.buttons.firstOrNull { it.id == id }
            ?: defaultButtons(activeRule.stage).first { it.id == id }
        if (!rule.enabled) return
        val targetId = rule.targetStatusId
        if (id == CallButtonId.SPEAKER) defaultAction()
        if (targetId != null) transitionToStatus(targetId) else if (id != CallButtonId.SPEAKER) defaultAction()
    }

    fun unavailableAction(label: String) {
        Toast.makeText(context, "$label 暂不可用", Toast.LENGTH_SHORT).show()
    }

    fun requestHangup(expectedRevision: Long = stepRevision) {
        if (executor.hangup(SystemClock.elapsedRealtime(), expectedRevision)) refreshExecution()
    }

    fun requestRemoteHangup() {
        if (!executor.hangup(SystemClock.elapsedRealtime(), stepRevision, fromRemote = true)) return
        refreshExecution()
        if (!isPreview) runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            if (vibrator?.hasVibrator() == true) {
                vibrator.vibrate(VibrationEffect.createOneShot(230L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    BackHandler {
        if (dialpadOpen) dialpadOpen = false else requestHangup()
    }

    val autoHangUpSeconds = extras.autoHangUpSecondsFor(number)
    LaunchedEffect(number, connectedAt, autoHangUpSeconds, stepRevision) {
        val connectedAtMillis = connectedAt ?: return@LaunchedEffect
        val delaySeconds = autoHangUpSeconds ?: return@LaunchedEffect
        if (callState != CallSessionState.ACTIVE && callState != CallSessionState.ON_HOLD) return@LaunchedEffect
        val remainingMillis = (connectedAtMillis + delaySeconds * 1_000L - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        delay(remainingMillis)
        requestHangup()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) isResumed = true
            if (event == Lifecycle.Event.ON_PAUSE) isResumed = false
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    DisposableEffect(audioRoute, isResumed, callState == CallSessionState.DISCONNECTED) {
        if (audioRoute != null && isResumed && callState != CallSessionState.DISCONNECTED) {
            val activity = context as? Activity
            val previousVolumeStream = activity?.volumeControlStream
            activity?.volumeControlStream = AudioManager.STREAM_VOICE_CALL
            audioRoute.start(speakerOn) { speakerOn = it }
            onDispose {
                audioRoute.stop()
                if (previousVolumeStream != null) activity?.volumeControlStream = previousVolumeStream
            }
        } else onDispose { }
    }

    val playStep = isResumed && executionStep.voicemailConnectAtMillis == null
    DisposableEffect(stepRevision, callOutcome, currentMedia?.filePath, promptRuleActive, isResumed) {
        val outcome = callOutcome
        if (callState == CallSessionState.PLAYING_OUTCOME && outcome != null && currentMedia == null && isResumed && !activeRule.playSoundOnce && !promptRuleActive) {
            val player = CallOutcomePlayer(
                context = context,
                outcome = outcome,
                scope = playbackScope,
                onCycle = {},
                onFinished = { onStepAudioFinished(stepRevision) },
            )
            onDispose { player.stop() }
        } else {
            onDispose { }
        }
    }

    val fallbackAudio = when {
        activeRule.stage == CallStage.WAITING && ringingPlan == voicemailRinging &&
            (currentMedia == null || ringbackVideoError) -> R.raw.audio_call
        !promptRuleActive || promptUsesRuleAudio -> null
        else -> when (activePromptType) {
            CallPromptType.POWER_OFF -> R.raw.legacy_power_off
            CallPromptType.EMPTY_NUMBER -> R.raw.audio_empty_number
            CallPromptType.BUSY -> R.raw.audio_user_busy
            CallPromptType.UNREACHABLE -> R.raw.audio_busy
            CallPromptType.NO_ANSWER, null -> R.raw.audio_no_response
            CallPromptType.IN_CALL -> R.raw.default_busy
            CallPromptType.VOICEMAIL -> R.raw.default_voicemail
        }
    }
    DisposableEffect(stepRevision, fallbackAudio, playStep) {
        val player = if (fallbackAudio != null && playStep) {
            runCatching { MediaPlayer.create(context, fallbackAudio, callAudioAttributes, 0) }.getOrNull()
        } else null
        if (player != null) {
            player.isLooping = activeRule.stage == CallStage.WAITING
            player.setOnCompletionListener { onStepAudioFinished(stepRevision) }
            player.setOnErrorListener { _, _, _ -> onStepAudioFinished(stepRevision); true }
            runCatching { player.start() }.onFailure { onStepAudioFinished(stepRevision) }
        } else if (playStep && (fallbackAudio != null ||
                (voicemailGreeting && activeRule.playSoundOnce && activeRule.soundMuted))) {
            onStepAudioFinished(stepRevision)
        }
        onDispose {
            player?.setOnCompletionListener(null)
            player?.setOnErrorListener(null)
            player?.release()
        }
    }

    // Changing the requested prompt can update the deadline without restarting the current media.
    LaunchedEffect(executor, executionStep) {
        val revision = stepRevision
        while (executor.isCurrent(revision)) {
            val remaining = executor.remainingMillis(SystemClock.elapsedRealtime()) ?: return@LaunchedEffect
            if (remaining > 0) {
                delay(remaining)
                // A scheduler wakeup does not guarantee that the monotonic
                // deadline has passed. Recheck instead of losing this entry.
                continue
            }
            val now = SystemClock.elapsedRealtime()
            if (executor.claimCompletion(revision, now)) {
                onCallFinished(ManualCall(number = number, kind = CallKind.OUTGOING,
                    durationSeconds = sessionTiming.durationSeconds(now), timeMillis = callStartedAtMillis,
                    wasConnected = sessionTiming.connectedAtElapsedMillis != null))
            } else if (executor.advanceIfDue(revision, now)) refreshExecution()
            return@LaunchedEffect
        }
    }

    LaunchedEffect(stepRevision, currentMedia?.filePath, activeRule.audioPlayCount, playStep) {
        val media = currentMedia
        if (media != null && media.mimeType.startsWith("audio/") && playStep) {
            val player = MediaPlayer()
            val playCount = activeRule.audioPlayCount.coerceIn(0, 99)
            var completedPlays = 0
            runCatching {
                player.setAudioAttributes(callAudioAttributes)
                player.setDataSource(media.filePath)
                player.isLooping = playCount == 0
                if (playCount > 0) player.setOnCompletionListener {
                    completedPlays++
                    if (completedPlays < playCount) {
                        it.seekTo(0)
                        it.start()
                    } else onStepAudioFinished(stepRevision)
                }
                player.setOnErrorListener { _, _, _ ->
                    onStepAudioFinished(stepRevision)
                    true
                }
                player.setOnPreparedListener { it.start() }
                player.prepareAsync()
            }.onFailure {
                player.release()
                onStepAudioFinished(stepRevision)
                return@LaunchedEffect
            }
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                player.setOnCompletionListener(null)
                player.setOnPreparedListener(null)
                player.setOnErrorListener(null)
                runCatching { if (player.isPlaying) player.stop() }
                runCatching { player.release() }
            }
        }
    }

    DisposableEffect(stepRevision, playStep) {
        onDispose {
            statusSoundPlayers.toList().forEach { player ->
                runCatching { player.setOnCompletionListener(null); player.setOnErrorListener(null); player.setOnPreparedListener(null) }
                runCatching { if (player.isPlaying) player.stop() }
                runCatching { player.release() }
            }
            statusSoundPlayers.clear()
            playingStatusSoundCount = 0
        }
    }

    LaunchedEffect(stepRevision, currentSound?.filePath, playStep) {
        val sound = currentSound
        if (sound == null || !playStep) return@LaunchedEffect
        val player = MediaPlayer()
        var released = false
        statusSoundPlayers += player
        playingStatusSoundCount += 1
        fun finish() {
            if (!released) {
                released = true
                statusSoundPlayers.remove(player)
                playingStatusSoundCount = (playingStatusSoundCount - 1).coerceAtLeast(0)
                runCatching { player.release() }
            }
        }
        runCatching {
            player.setAudioAttributes(callAudioAttributes)
            player.setDataSource(sound.filePath)
            player.isLooping = false
            player.setOnCompletionListener { finish(); onStepAudioFinished(stepRevision) }
            player.setOnErrorListener { _, _, _ -> finish(); onStepAudioFinished(stepRevision); true }
            player.setOnPreparedListener { it.start() }
            player.prepareAsync()
        }.onFailure { finish(); onStepAudioFinished(stepRevision) }
    }

    val statusDisplay = activeRule.statusDisplay(hasConnected = connectedAt != null)
    val isOutgoing = callState == CallSessionState.DIALING || callState == CallSessionState.WAITING_FOR_ANSWER
    val canHangUp = callState != CallSessionState.DISCONNECTING && callState != CallSessionState.DISCONNECTED
    val showEndedCall = !canHangUp
    LaunchedEffect(stepRevision, statusDisplay.showsTimer, showEndedCall) {
        if (!statusDisplay.showsTimer || showEndedCall) return@LaunchedEffect
        while (true) {
            displayedStatusSeconds = sessionTiming.statusDisplaySeconds(SystemClock.elapsedRealtime())
            delay(250)
        }
    }

    LaunchedEffect(recording, recordingStartedAt) {
        val start = recordingStartedAt ?: return@LaunchedEffect
        if (recording) {
            while (true) {
                recordingSeconds = ((SystemClock.elapsedRealtime() - start).coerceAtLeast(0L) / 1_000L).toInt()
                delay(200)
            }
        }
    }

    val statusSeconds = displayedStatusSeconds.takeIf { statusDisplay.showsTimer }
    val videoSource = currentMedia
        ?.takeIf { playStep && !showEndedCall && !ringbackVideoError && it.mimeType.startsWith("video/") }
    val overVideo = videoSource != null
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val compactHeight = screenHeight < 600 || (overVideo && screenHeight < 700)
    fun ruleFor(id: CallButtonId) = activeRule.buttons.firstOrNull { it.id == id }
        ?: defaultButtons(activeRule.stage).first { it.id == id }
    val canSelectNoAnswer = isOutgoing && connectedAt == null && noAnswerRuleId != null &&
        promptType != noAnswerType && !manualNoAnswer
    var showPromptMenu by remember(executor, canSelectNoAnswer) { mutableStateOf(false) }
    val navigationPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hangupAreaHeight = if (dialpadOpen) 48.dp else 84.dp

    Surface(color = Color.Transparent, modifier = Modifier.fillMaxSize()) {
      Box(modifier = Modifier.fillMaxSize().then(backdrop)) {
        if (isResumed) {
            // Preloading without a playback request keeps the dialing step silent.
            val preload = waitingMedia?.takeIf {
                it.mimeType.startsWith("video/") && executor.willPlayWaitingMedia()
            }
            val playback = if (videoSource == null) null else RingbackPlayback(
                revision = stepRevision,
                playCount = activeRule.audioPlayCount,
                deadlineMillis = remember(executor, executionStep) {
                    val now = SystemClock.elapsedRealtime()
                    executor.remainingMillis(now)?.let { now + it }
                },
                onFinished = { onStepAudioFinished(stepRevision) },
                onError = {
                    if (executor.isCurrent(stepRevision)) {
                        ringbackVideoError = true
                        if (!promptRuleActive) onStepAudioFinished(stepRevision)
                    }
                },
                onStarted = { if (executor.isCurrent(stepRevision) && isOutgoing) onRingbackStarted(number) },
            )
            RingbackVideoLayer(
                path = (videoSource ?: preload)?.filePath,
                playback = playback,
                badgeRule = badgeRule.takeIf { isOutgoing },
                compactHeader = compactHeight || dialpadOpen,
            )
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(WindowInsets.statusBars.asPaddingValues())
                .padding(bottom = navigationPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CallHeader(
                number = number,
                contact = resolvedContact,
                location = location,
                screenVariant = screenVariant,
                activeRule = activeRule,
                compactHeight = compactHeight,
                connected = connectedAt != null,
                dialpadOpen = dialpadOpen,
                avatarPath = extras.avatarPhotoFor(number),
            ) {
                Box {
                    val statusAction = if (canSelectNoAnswer) Modifier.clickable(
                        interactionSource = null,
                        indication = null,
                        onClickLabel = "通话操作",
                        role = Role.Button,
                        onClick = { showPromptMenu = true },
                    ) else Modifier
                    CallStatusLine(
                        statusText = statusDisplay.text,
                        statusSeconds = statusSeconds,
                        modifier = statusAction,
                        simSlot = simSlot.takeIf { extras.dualSimDisplayEnabled },
                        ended = showEndedCall,
                    )
                    if (canSelectNoAnswer) {
                        DropdownMenu(expanded = showPromptMenu, onDismissRequest = { showPromptMenu = false }) {
                            DropdownMenuItem(text = { Text("无人接听") }, onClick = {
                                showPromptMenu = false
                                noAnswerRuleId?.let { transitionToStatus(it) }
                            })
                        }
                    }
                }
                if (isOutgoing && ringbackVideoError) {
                    Text("彩铃视频无法播放，请重新选择", color = Color(0xFFFFC9C9), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }

            if (showEndedCall) return@Column
            if (dialpadOpen) {
                InCallDtmfPad(
                    digits = dtmfDigits,
                    overVideo = overVideo,
                    onDigit = { dtmfDigits = (dtmfDigits + it).take(256) },
                    toneEnabled = extras.dialpadToneEnabled,
                    compactHeight = compactHeight,
                )
            } else {
                val buttonRows = listOf(
                    listOf(CallButtonId.RECORD, CallButtonId.HOLD, CallButtonId.ADD_CALL),
                    listOf(CallButtonId.MUTE, CallButtonId.VIDEO_CALL, CallButtonId.AI_CALL_ASSISTANT),
                    listOf(CallButtonId.SPEAKER, CallButtonId.HANGUP, CallButtonId.KEYPAD),
                )
                InCallButtonGroup(overVideo, Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    buttonRows.forEachIndexed { rowIndex, ids ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            ids.forEach { id ->
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                                    val rule = ruleFor(id)
                                    if (id == CallButtonId.HANGUP) {
                                            InCallHangup(rule, rule.enabled && canHangUp, overVideo) {
                                                onConfiguredButton(CallButtonId.HANGUP) { requestHangup() }
                                            }
                                    } else {
                                            val selected = when (id) {
                                                CallButtonId.RECORD -> recording
                                                CallButtonId.HOLD -> callState == CallSessionState.ON_HOLD
                                                CallButtonId.MUTE -> muted
                                                CallButtonId.SPEAKER -> speakerOn
                                                CallButtonId.KEYPAD -> dialpadOpen
                                                else -> false
                                            }
                                            val iconId = when (id) {
                                                CallButtonId.RECORD -> if (recording) R.drawable.incall_btn_record_call_selected else R.drawable.incall_btn_record_call
                                                CallButtonId.HOLD -> if (selected) R.drawable.incall_btn_hold_call_selected else R.drawable.incall_btn_hold_call
                                                CallButtonId.ADD_CALL -> R.drawable.incall_btn_add_call
                                                CallButtonId.MUTE -> if (muted) R.drawable.incall_btn_mute_call_selected else R.drawable.incall_btn_mute_call
                                                CallButtonId.VIDEO_CALL -> R.drawable.incall_btn_change_to_video
                                                CallButtonId.AI_CALL_ASSISTANT -> R.drawable.call_asst
                                                CallButtonId.SPEAKER -> if (speakerOn) R.drawable.incall_btn_audiomode_speaker_selected else R.drawable.incall_btn_audiomode_speaker
                                                else -> if (dialpadOpen) R.drawable.incall_btn_dialpad_selected else R.drawable.incall_btn_dialpad
                                            }
                                            InCallAction(
                                                id = id,
                                                label = if (id == CallButtonId.RECORD && recording) {
                                                    "%02d:%02d".format(recordingSeconds / 60, recordingSeconds % 60)
                                                } else rule.label?.takeIf { it.isNotBlank() } ?: id.title,
                                                accessibilityLabel = rule.label?.takeIf { it.isNotBlank() } ?: id.title,
                                                icon = painterResource(iconId),
                                                selected = selected,
                                                enabled = rule.enabled,
                                                overVideo = overVideo,
                                                visualStyle = rule.visualStyle,
                                            ) {
                                                onConfiguredButton(id) {
                                                    when (id) {
                                                        CallButtonId.RECORD -> {
                                                            recording = !recording
                                                            recordingSeconds = 0
                                                            recordingStartedAt = if (recording) SystemClock.elapsedRealtime() else null
                                                        }
                                                        CallButtonId.HOLD -> {
                                                            val targetStage = if (callState == CallSessionState.ON_HOLD) CallStage.ACTIVE else CallStage.HOLD
                                                            executor.statuses.firstOrNull { it.stage == targetStage }?.let { transitionToStatus(it.id) }
                                                        }
                                                        CallButtonId.MUTE -> muted = !muted
                                                        CallButtonId.SPEAKER -> {
                                                            if (isPreview) speakerOn = !speakerOn
                                                            else if (audioRoute?.setSpeakerEnabled(!speakerOn) != true) {
                                                                Toast.makeText(context, "音频输出切换失败", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                        CallButtonId.KEYPAD -> dialpadOpen = !dialpadOpen
                                                        else -> unavailableAction(id.title)
                                                    }
                                                }
                                            }
                                    }
                                }
                            }
                        }
                        if (rowIndex < buttonRows.lastIndex) Spacer(modifier = Modifier.height(22.dp))
                    }
                }
            }
            Spacer(
                modifier = Modifier.fillMaxWidth().height(hangupAreaHeight)
                    .semantics { contentDescription = "底部挂断区域" }
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        enabled = canHangUp,
                        onClickLabel = "模拟对方挂断",
                        role = Role.Button,
                        onClick = ::requestRemoteHangup,
                    ),
            )
        }
      }
    }
}

/** Show the caller and a working cancel button without waiting for rule or media setup. */
@Composable
internal fun PreparingCallScreen(
    backdrop: Modifier,
    number: String,
    contact: ContactMatch?,
    location: String?,
    screenVariant: CallScreenVariant,
    dialingRule: CallStatusRule,
    simSlot: Int?,
    onCancel: () -> Unit,
) {
    BackHandler(onBack = onCancel)
    Box(Modifier.fillMaxSize().then(backdrop)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(WindowInsets.statusBars.asPaddingValues())
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 84.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CallHeader(
                number = number,
                contact = contact,
                location = location ?: contact?.location ?: "未知归属地",
                screenVariant = screenVariant,
                activeRule = dialingRule,
                compactHeight = LocalConfiguration.current.screenHeightDp < 600,
            ) {
                val display = dialingRule.statusDisplay(hasConnected = false)
                CallStatusLine(display.text, 0.takeIf { display.showsTimer }, simSlot = simSlot)
            }
            val hangup = dialingRule.buttons.first { it.id == CallButtonId.HANGUP }
            InCallHangup(hangup, enabled = hangup.enabled, overVideo = false, onClick = onCancel)
        }
    }
}

@Composable
private fun ColumnScope.CallHeader(
    number: String,
    contact: ContactMatch?,
    location: String,
    screenVariant: CallScreenVariant,
    activeRule: CallStatusRule,
    compactHeight: Boolean,
    connected: Boolean = false,
    dialpadOpen: Boolean = false,
    avatarPath: String? = null,
    status: @Composable () -> Unit,
) {
    val displayName = contact?.name ?: if (normalizePhoneNumber(number) == "10086") "中国移动" else number
    val displayNumber = contact?.number
    // An avatar belongs to the caller identity, not to the call's connection state.
    val hasCallerAvatar = screenVariant == CallScreenVariant.WITH_AVATAR
    val headerTop = when {
        compactHeight -> 12.dp
        dialpadOpen -> 24.dp
        else -> 72.dp
    }
    val statusTop = when {
        compactHeight -> 8.dp
        hasCallerAvatar -> 23.dp
        else -> 25.dp
    }
    Column(
        modifier = Modifier.fillMaxWidth().weight(1f).padding(start = 16.dp, end = 16.dp, top = headerTop),
        horizontalAlignment = if (!hasCallerAvatar) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        if (!hasCallerAvatar) {
            Text(
                formatOutgoingNumber(displayName),
                color = activeRule.callerNameStyle.textColor(Color.White),
                fontSize = activeRule.callerNameStyle.fontSizeSp?.sp ?: 36.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                if (!connected) location else displayNumber ?: location,
                color = activeRule.locationTextStyle.textColor(Color.White),
                fontSize = activeRule.locationTextStyle.fontSizeSp?.sp ?: 16.sp,
                modifier = Modifier.padding(top = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(displayName, color = activeRule.callerNameStyle.textColor(Color.White), fontSize = activeRule.callerNameStyle.fontSizeSp?.sp ?: 36.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(displayNumber ?: if (number == "10086") "10086 服务号码" else location,
                        color = activeRule.callerNumberStyle.textColor(Color.White), fontSize = activeRule.callerNumberStyle.fontSizeSp?.sp ?: 18.sp,
                        modifier = Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(modifier = Modifier.padding(start = 12.dp).size(70.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    val avatar by produceState<Bitmap?>(null, avatarPath) {
                        value = avatarPath?.let { withContext(Dispatchers.IO) { decodeAvatarFile(it) } }
                    }
                    val avatarBitmap = avatar
                    if (avatarBitmap != null) Image(avatarBitmap.asImageBitmap(), contentDescription = "联系人头像",
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Filled.Person, contentDescription = "联系人头像", tint = Color(0xFF535353), modifier = Modifier.size(46.dp))
                }
            }
        }
        Spacer(Modifier.height(statusTop))
        status()
    }
}

@Composable
private fun CallStatusLine(
    statusText: String?,
    statusSeconds: Int?,
    modifier: Modifier = Modifier,
    simSlot: Int? = null,
    ended: Boolean = false,
) {
    val weight = if (ended) FontWeight.Medium else FontWeight.Normal
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (simSlot != null) SimBadge(simSlot)
        if (statusText != null) {
            Text(statusText, modifier = Modifier.weight(1f, fill = false),
                color = Color.White, fontSize = if (ended) 20.sp else 18.sp, fontWeight = weight,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (statusSeconds != null) {
            Text("%02d:%02d".format(statusSeconds / 60, statusSeconds % 60),
                color = Color.White, fontSize = 20.sp, fontWeight = weight, maxLines = 1)
        }
    }
}

private fun formatOutgoingNumber(value: String): String {
    val digits = value.filter(Char::isDigit)
    return if (digits.length == 11 && value.all { it.isDigit() || it == ' ' || it == '-' }) {
        "${digits.take(3)} ${digits.substring(3, 7)} ${digits.takeLast(4)}"
    } else value
}

@Composable
private fun ChinaMobileLogo() {
    Canvas(modifier = Modifier.size(62.dp)) {
        val w = size.width
        val h = size.height
        fun wave(points: FloatArray, color: Color, width: Float) {
            val path = Path().apply {
                moveTo(points[0] * w, points[1] * h)
                cubicTo(points[2] * w, points[3] * h, points[4] * w, points[5] * h, points[6] * w, points[7] * h)
            }
            drawPath(path, color, style = Stroke(width = width * w, cap = StrokeCap.Round))
        }
        val blue = Color(0xFF3186C5)
        wave(floatArrayOf(.11f,.45f,.40f,.13f,.62f,.14f,.90f,.43f), blue, .052f)
        wave(floatArrayOf(.17f,.51f,.41f,.25f,.60f,.25f,.84f,.49f), blue, .055f)
        wave(floatArrayOf(.15f,.55f,.37f,.78f,.47f,.78f,.69f,.52f), Color(0xFF91BF41), .072f)
        wave(floatArrayOf(.11f,.60f,.36f,.89f,.61f,.89f,.88f,.58f), blue, .048f)
        wave(floatArrayOf(.16f,.66f,.39f,.90f,.60f,.81f,.83f,.61f), blue, .036f)
    }
}

@Composable
private fun SimBadge(slot: Int) {
    Box(
        modifier = Modifier.size(width = 12.dp, height = 15.dp)
            .background(Color.White, RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(slot.toString(), color = Color(0xFF102018), fontSize = 9.sp, fontWeight = FontWeight.Bold, lineHeight = 10.sp)
    }
}

@Composable
private fun InCallHangup(rule: CallButtonRule, enabled: Boolean, overVideo: Boolean, onClick: () -> Unit) {
    val label = rule.label?.takeIf { it.isNotBlank() } ?: "挂断"
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val dimGroup = overVideo && !enabled
    Column(
        modifier = Modifier.width(88.dp).offset(rule.visualStyle.offsetXdp.dp, rule.visualStyle.offsetYdp.dp)
            .alpha(if (dimGroup) 0.3f else 1f)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        InCallButtonSurface(
            pressed = pressed,
            enabled = enabled,
            overVideo = overVideo,
            customColor = Color.Transparent,
            glowColor = if (overVideo) Color(0xFFEB3B2F) else Color(0xFFFF766C),
        ) {
            if (rule.visualStyle.backgroundColorArgb == null && rule.visualStyle.textColorArgb == null) {
                Image(painterResource(R.drawable.incall_btn_reject), contentDescription = label,
                    modifier = Modifier.size(68.dp), alpha = if (enabled || dimGroup) 1f else 0.4f)
            } else {
                Box(modifier = Modifier.size(66.dp).background(
                    rule.visualStyle.backgroundColorArgb?.let { Color(it.toULong()) } ?: Color(0xFFE8424D), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.CallEnd, contentDescription = label,
                        tint = rule.visualStyle.textColor(if (enabled || dimGroup) Color.White else Color(0x66FFFFFF)), modifier = Modifier.size(36.dp))
                }
            }
        }
        InCallButtonLabel(label, rule.visualStyle, dimLabel = !enabled && !dimGroup)
    }
}

private fun isAvailableDefaultTone(entry: CallMediaEntry): Boolean =
    entry.mode == CallAudioMode.DEFAULT_TONE && entry.mode.acceptsMimeType(entry.mimeType) && File(entry.filePath).isFile

@Composable
private fun InCallAction(
    id: CallButtonId,
    label: String,
    icon: Painter,
    selected: Boolean,
    enabled: Boolean,
    overVideo: Boolean,
    visualStyle: CallVisualStyle,
    accessibilityLabel: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // A running recording or speaker route stays visible even if the next rule disables its toggle.
    val activeToggle = selected && (id == CallButtonId.SPEAKER || id == CallButtonId.RECORD)
    val dimGroup = overVideo && !enabled && !activeToggle && (id == CallButtonId.SPEAKER || id == CallButtonId.KEYPAD)
    val isAssistant = id == CallButtonId.AI_CALL_ASSISTANT
    val iconAlpha by animateFloatAsState(
        targetValue = when {
            enabled || dimGroup || activeToggle -> 1f
            overVideo -> 0.2f
            else -> 0.3f
        },
        animationSpec = tween(if (enabled) CALL_BUTTON_REVEAL_MS else 150, easing = EaseInOutSine),
        label = "call action icon",
    )
    val iconColor = if (activeToggle) Color.Black
        else visualStyle.textColor(if (selected && enabled) Color.Black else Color.White)
    Column(modifier = Modifier.width(88.dp).offset(visualStyle.offsetXdp.dp, visualStyle.offsetYdp.dp)
        .alpha(if (dimGroup) 0.3f else 1f)
        .semantics { this.selected = selected }
        .clickable(enabled = enabled, role = Role.Button, interactionSource = interactionSource, indication = null, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        InCallButtonSurface(
            selected = activeToggle || (enabled && selected),
            pressed = pressed,
            enabled = enabled,
            overVideo = overVideo,
            customColor = if (activeToggle) null else visualStyle.backgroundColorArgb?.let { Color(it.toULong()) },
        ) {
            Image(
                icon, contentDescription = accessibilityLabel, modifier = Modifier.size(if (isAssistant) 66.dp else 36.dp),
                alpha = if (activeToggle) 1f else iconAlpha,
                colorFilter = if (isAssistant) null else ColorFilter.tint(iconColor),
            )
        }
        InCallButtonLabel(label, visualStyle, dimLabel = !enabled && !dimGroup && !activeToggle)
    }
}

@Composable
private fun InCallButtonLabel(label: String, visualStyle: CallVisualStyle, dimLabel: Boolean) {
    val labelColor by animateColorAsState(
        targetValue = visualStyle.textColor(if (dimLabel) Color(0x4DFFFFFF) else Color.White),
        animationSpec = tween(if (dimLabel) 150 else CALL_BUTTON_REVEAL_MS, easing = EaseInOutSine),
        label = "call action label",
    )
    Text(
        label,
        modifier = Modifier.padding(top = 6.dp),
        color = labelColor,
        fontSize = visualStyle.fontSizeSp?.sp ?: 12.sp,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
    )
}

private fun CallVisualStyle.textColor(fallback: Color): Color = textColorArgb?.let { Color(it.toULong()) } ?: fallback

@Composable
private fun InCallDtmfPad(
    digits: String,
    overVideo: Boolean,
    onDigit: (String) -> Unit,
    toneEnabled: Boolean,
    compactHeight: Boolean,
) {
    val playTone = rememberDialpadTone(toneEnabled, inCall = true)
    val keys = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "*" to "", "0" to "+", "#" to "")
    InCallButtonGroup(overVideo, Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(digits, color = Color.White, fontSize = 40.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(19.dp))
        keys.chunked(3).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = if (compactHeight) 4.dp else 8.dp)) {
                row.forEach { (digit, letters) ->
                    val interactionSource = rememberDialpadToneInteractionSource(digit, playTone)
                    val pressed by interactionSource.collectIsPressedAsState()
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        InCallButtonSurface(
                            modifier = Modifier.clickable(interactionSource = interactionSource, indication = null, role = Role.Button) { onDigit(digit) },
                            pressed = pressed,
                            overVideo = overVideo,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(digit, color = Color.White, fontSize = 32.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium)
                                if (letters.isNotEmpty()) Text(letters, color = Color.White, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF25282D, widthDp = 540, heightDp = 1176)
@Composable
private fun InCallScreenPreview() {
    val statuses = remember {
        defaultCallStatuses().map { status ->
            if (status.id == "active") status.copy(durationSeconds = 0) else status
        }
    }
    OPPO_Call_ComposeTheme(darkTheme = true, dynamicColor = false) {
        InCallScreen(
            number = "10086",
            mode = CallAudioMode.DEFAULT_TONE,
            initialStatusId = "active",
            configuration = CallFlowConfiguration(initialStatusId = "active", statuses = statuses),
            mediaEntries = emptyList(),
            onCallFinished = {},
        )
    }
}

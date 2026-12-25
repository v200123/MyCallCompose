package com.lastcoffee.top.oppo_call_compose.feature.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Audio from the simulated call uses the call volume and communication output route. */
internal val callAudioAttributes: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()

/** Public actions and route notifications arrive on Main. Only the latest tap can update the UI. */
internal class CallAudioRoute(
    private val device: CallAudioDevice,
    worker: CoroutineDispatcher = audioDispatcher,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val settleMillis: Long = 450L,
) {
    constructor(context: Context) : this(AndroidCallAudioDevice(context))

    private companion object {
        // Serialize even across screens so restoring an old call cannot override the next call.
        val audioDispatcher = Dispatchers.IO.limitedParallelism(1)
    }

    private class Session(
        var confirmed: Boolean,
        val onReady: () -> Unit,
        val onChanged: (Boolean) -> Unit,
    ) {
        var ready = false
        fun report(speaker: Boolean) {
            confirmed = speaker
            onChanged(speaker)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + worker)
    private var session: Session? = null
    private var request: Job? = null

    fun start(speakerEnabled: Boolean, onReady: () -> Unit, onChanged: (Boolean) -> Unit) {
        if (session != null) return
        val current = Session(speakerEnabled, onReady, onChanged)
        session = current
        scope.launch {
            runCatching {
                device.start { speaker ->
                    // Delayed notifications for an earlier tap must not undo a newer selection.
                    if (session === current && request == null) current.report(speaker)
                }
            }
        }
        setSpeakerEnabled(speakerEnabled)
    }

    fun setSpeakerEnabled(enabled: Boolean, onFailure: () -> Unit = {}) {
        val current = session ?: return onFailure()
        request?.cancel()
        current.onChanged(enabled)
        request = scope.launch {
            val accepted = runCatching { device.selectSpeaker(enabled) }.getOrDefault(false)
            withContext(main) {
                if (!current.ready) {
                    current.ready = true
                    current.onReady()
                }
            }
            // Android accepts the request before changing the device. Reconcile off the UI thread
            // after the change, including on older phones that never send device callbacks.
            if (accepted) delay(settleMillis)
            var actual = runCatching { device.speakerEnabled() }.getOrNull()
            ensureActive()
            if (!enabled && actual == true && runCatching { device.selectEarpiece() }.getOrDefault(false)) {
                delay(settleMillis)
                actual = runCatching { device.speakerEnabled() }.getOrNull()
            }
            withContext(main) {
                request = null
                current.report(actual ?: current.confirmed)
                if (current.confirmed != enabled) onFailure()
            }
        }
    }

    fun stop() {
        if (session == null) return
        session = null
        request?.cancel()
        request = null
        scope.launch { runCatching { device.stop() } }
    }
}

internal interface CallAudioDevice {
    fun start(onChanged: (Boolean) -> Unit)
    fun selectSpeaker(enabled: Boolean): Boolean
    fun selectEarpiece(): Boolean
    fun speakerEnabled(): Boolean
    fun stop()
}

@Suppress("DEPRECATION")
private class AndroidCallAudioDevice(context: Context) : CallAudioDevice {
    private val manager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private var previousMode = AudioManager.MODE_NORMAL
    private var previousSpeaker = false
    private var deviceListener: AudioManager.OnCommunicationDeviceChangedListener? = null

    override fun start(onChanged: (Boolean) -> Unit) {
        previousMode = manager.mode
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) previousSpeaker = manager.isSpeakerphoneOn
        manager.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = AudioManager.OnCommunicationDeviceChangedListener { device ->
                if (device != null) onChanged(device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
            }
            manager.addOnCommunicationDeviceChangedListener(mainExecutor, listener)
            deviceListener = listener
        }
    }

    override fun selectSpeaker(enabled: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            manager.isSpeakerphoneOn = enabled
            return true
        }
        if (!enabled) {
            // Prefer Android's default route, including any connected headset.
            manager.clearCommunicationDevice()
            return true
        }
        return manager.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?.let(manager::setCommunicationDevice) ?: false
    }

    override fun selectEarpiece(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return manager.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
            ?.let(manager::setCommunicationDevice) ?: false
    }

    override fun speakerEnabled(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.communicationDevice?.let { return it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        }
        return manager.isSpeakerphoneOn
    }

    override fun stop() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                deviceListener?.let { runCatching { manager.removeOnCommunicationDeviceChangedListener(it) } }
                deviceListener = null
                manager.clearCommunicationDevice()
            } else {
                manager.isSpeakerphoneOn = previousSpeaker
            }
        } finally {
            if (manager.mode == AudioManager.MODE_IN_COMMUNICATION) manager.mode = previousMode
        }
    }
}

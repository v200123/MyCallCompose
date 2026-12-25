package com.lastcoffee.top.oppo_call_compose.feature.home

import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

internal data class ClipboardDialNumber(val number: String, val copiedAt: Long)

private const val DIALED_COPY_TIME = "dialed_copy_time"

@Composable
internal fun rememberDialClipboardState(): DialClipboardState {
    val context = LocalContext.current
    return remember(context) {
        DialClipboardState(context.getSharedPreferences("dial_clipboard", Context.MODE_PRIVATE))
    }
}

// Persist the copy event only. The number stays in memory and a fresh copy can be suggested again.
internal class DialClipboardState(
    private val restoredCopyTime: Long,
    private val saveCopyTime: (Long) -> Unit,
) {
    constructor(preferences: SharedPreferences) : this(
        preferences.getLong(DIALED_COPY_TIME, 0L),
        { time -> preferences.edit().putLong(DIALED_COPY_TIME, time).apply() },
    )

    private var dialedClip by mutableStateOf<ClipboardDialNumber?>(null)

    fun wasDialed(clip: ClipboardDialNumber): Boolean =
        dialedClip?.let { it == clip } ?: (clip.copiedAt > 0L && clip.copiedAt == restoredCopyTime)

    fun onDial(number: String, clip: ClipboardDialNumber?) {
        if (clip != null && clip.number == qualifiedClipboardDialNumber(number)) {
            dialedClip = clip
            saveCopyTime(clip.copiedAt)
        }
    }
}

@Composable
internal fun rememberClipboardDialNumber(clipboard: ClipboardManager?, enabled: Boolean): ClipboardDialNumber? {
    if (!enabled || clipboard == null) return null

    var number by remember(clipboard) { mutableStateOf<ClipboardDialNumber?>(null) }
    // Read immediately on entry, then keep the visible suggestion in sync with the clipboard.
    DisposableEffect(clipboard) {
        val listener = ClipboardManager.OnPrimaryClipChangedListener {
            number = clipboard.readDialNumber()
        }
        clipboard.addPrimaryClipChangedListener(listener)
        listener.onPrimaryClipChanged()
        onDispose { clipboard.removePrimaryClipChangedListener(listener) }
    }
    return number
}

internal fun ClipboardManager.readDialNumber(): ClipboardDialNumber? {
    val clip = primaryClip ?: return null
    val item = clip.getItemAt(0)
    val text = item.text?.toString()
        ?: item.uri?.takeIf { it.scheme.equals("tel", ignoreCase = true) }?.toString()
    val number = text?.let(::qualifiedClipboardDialNumber) ?: return null
    return ClipboardDialNumber(number, clip.description.timestamp)
}

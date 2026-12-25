package com.lastcoffee.top.oppo_call_compose.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lastcoffee.top.oppo_call_compose.feature.call.withWaitingPlayback
import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import com.lastcoffee.top.oppo_call_compose.model.CallStatusRule
import com.lastcoffee.top.oppo_call_compose.model.MAX_STATUS_DURATION_SECONDS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun CallStatusRule.playbackLabel(mode: CallAudioMode): String {
    val rule = withWaitingPlayback(mode, null)
    return when {
        rule.playSoundOnce -> "按提示音规则"
        rule.audioPlayCount > 0 && rule.durationSeconds > 0 -> "按播放规则"
        rule.audioPlayCount > 0 -> "${rule.audioPlayCount} 次"
        rule.durationSeconds > 0 -> "${rule.durationSeconds} 秒"
        else -> "不限时"
    }
}

internal fun CallStatusRule.ringingSummary() =
    "彩铃 ${playbackLabel(CallAudioMode.RINGBACK)} · 嘟嘟声 ${playbackLabel(CallAudioMode.DEFAULT_TONE)}"

@Composable
internal fun RingingDurationSettings(rule: CallStatusRule, onSave: suspend (Int?, Int?) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)
            .background(Color.White, RoundedCornerShape(20.dp))
            .clickable { editing = true }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("彩铃和嘟嘟声时长", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(rule.ringingSummary(), fontSize = 14.sp, color = Color(0xFF707782))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF858585))
    }
    if (!editing) return
    val scope = rememberCoroutineScope()
    var video by remember { mutableStateOf(rule.ringbackSeconds?.toString().orEmpty()) }
    var tone by remember { mutableStateOf(rule.toneSeconds?.toString().orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val defaults = rule.copy(ringbackSeconds = null, toneSeconds = null)
    fun valid(input: String) = input.isEmpty() || (input.toIntOrNull() ?: 0) in 1..MAX_STATUS_DURATION_SECONDS
    AlertDialog(
        onDismissRequest = { if (!saving) editing = false },
        title = { Text("彩铃和嘟嘟声时长") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("从等待接听开始计时，短片段会循环播放。留空沿用原规则。")
                DurationField("彩铃", video, defaults.playbackLabel(CallAudioMode.RINGBACK), valid(video), !saving) { video = it }
                DurationField("嘟嘟声", tone, defaults.playbackLabel(CallAudioMode.DEFAULT_TONE), valid(tone), !saving) { tone = it }
                Text(
                    if (rule.playSoundOnce) "当前仅播放一次提示音。请先在等待接听规则中关闭提示音模式。"
                    else "也适用于忙线和无人接听。单独设置的前置等待和语音留言优先。",
                    color = Color(0xFF707782), fontSize = 13.sp,
                )
                if (failed) Text("保存失败，请重试", color = Color(0xFFB3261E))
            }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = { editing = false }) { Text("取消") } },
        confirmButton = {
            TextButton(enabled = !saving && valid(video) && valid(tone), onClick = {
                saving = true
                failed = false
                scope.launch {
                    try {
                        onSave(video.toIntOrNull(), tone.toIntOrNull())
                        editing = false
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        saving = false
                    }
                }
            }) { Text("保存") }
        },
    )
}

@Composable
private fun DurationField(name: String, input: String, fallback: String, valid: Boolean, enabled: Boolean, onEdit: (String) -> Unit) {
    OutlinedTextField(
        value = input,
        onValueChange = { if (it.all(Char::isDigit)) onEdit(it) },
        label = { Text("$name（秒）") },
        supportingText = { Text(if (valid) "留空时采用 $fallback" else "请输入 1–$MAX_STATUS_DURATION_SECONDS 秒或留空") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        isError = !valid,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}

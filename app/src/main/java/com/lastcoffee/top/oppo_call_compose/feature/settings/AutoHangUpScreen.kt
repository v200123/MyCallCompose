package com.lastcoffee.top.oppo_call_compose.feature.settings

import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lastcoffee.top.oppo_call_compose.data.PhoneExtras
import com.lastcoffee.top.oppo_call_compose.data.PhoneExtrasStore
import com.lastcoffee.top.oppo_call_compose.data.normalizePhoneNumber

@Composable
fun AutoHangUpScreen(settings: PhoneExtras, store: PhoneExtrasStore, onBack: () -> Unit) {
    var editing by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var clearAll by remember { mutableStateOf(false) }
    val rules = settings.autoHangUpRules.toList().sortedBy { it.first }

    ExtrasFrame("自动挂断号码", onBack) {
        Text("输入或粘贴一个号码，设置接通多少秒后自动挂断。", color = Color.Gray, modifier = Modifier.padding(16.dp))
        Button(onClick = { editing = null; showEditor = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("添加号码")
        }
        Text(if (rules.isEmpty()) "暂无自动挂断号码" else "已配置 ${rules.size} 个号码",
            color = Color.Gray, modifier = Modifier.padding(16.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(rules, key = { it.first }) { (number, seconds) ->
                ExtrasRow(number, "接通后 $seconds 秒自动挂断",
                    onClick = { editing = number to seconds; showEditor = true },
                    onDelete = { deleting = number to seconds })
            }
        }
        if (settings.autoHangUpRules.isNotEmpty()) TextButton(onClick = { clearAll = true }, modifier = Modifier.fillMaxWidth()) { Text("清空所有规则") }
    }
    if (showEditor) AutoHangUpEditor(editing, settings.autoHangUpRules.keys, onDismiss = { showEditor = false }) { number, seconds ->
        store.saveAutoHangUpRule(number, seconds, oldNumber = editing?.first)
        showEditor = false
    }
    deleting?.let { (number, seconds) -> ConfirmDelete("删除 $number 的规则？接通后 $seconds 秒将不再自动挂断。", { deleting = null }) {
        store.deleteAutoHangUpRule(number); deleting = null
    } }
    if (clearAll) ConfirmDelete("清空所有自动挂断号码？", { clearAll = false }) { store.clearAutoHangUpRules(); clearAll = false }
}

private val phoneNumberFormat = Regex("""\+?[0-9 ()（）\u00A0\u202F-]+""")

@Composable
private fun AutoHangUpEditor(existing: Pair<String, Int>?, numbers: Set<String>, onDismiss: () -> Unit, onSave: (String, Int) -> Unit) {
    val context = LocalContext.current
    var number by remember(existing) { mutableStateOf(existing?.first.orEmpty()) }
    var secondsText by remember(existing) { mutableStateOf(existing?.second?.toString().orEmpty()) }
    val entered = number.trim()
    val normalized = normalizePhoneNumber(entered)
    val seconds = secondsText.toIntOrNull()
    val validNumber = normalized.length in 3..20 && entered.matches(phoneNumberFormat)
    val duplicate = normalized != existing?.first && normalized in numbers
    val validSeconds = seconds != null && seconds in 1..3600
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "添加自动挂断号码" else "编辑自动挂断号码") },
        text = { Column {
            OutlinedTextField(number, { number = it },
                label = { Text("电话号码") },
                trailingIcon = {
                    TextButton(onClick = {
                        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                        val pasted = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.trim()
                        if (pasted.isNullOrEmpty()) Toast.makeText(context, "剪贴板中没有号码", Toast.LENGTH_SHORT).show()
                        else number = pasted
                    }) { Text("粘贴") }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true,
                modifier = Modifier.fillMaxWidth())
            if (number.isNotBlank() && !validNumber) Text("请输入一个 3–20 位的号码", color = Color.Red)
            else if (duplicate) Text("该号码已添加，可在列表中点击修改", color = Color.Red)
            OutlinedTextField(secondsText, { secondsText = it },
                label = { Text("接通后挂断秒数（1–3600）") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            if (secondsText.isNotBlank() && !validSeconds) Text("请输入 1–3600 秒", color = Color.Red)
        } },
        confirmButton = {
            TextButton(onClick = { seconds?.let { onSave(normalized, it) } },
                enabled = validNumber && !duplicate && validSeconds) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

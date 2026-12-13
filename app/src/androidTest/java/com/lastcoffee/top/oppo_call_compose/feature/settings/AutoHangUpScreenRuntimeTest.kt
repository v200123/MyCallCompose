package com.lastcoffee.top.oppo_call_compose.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.lastcoffee.top.oppo_call_compose.data.CallPromptType
import com.lastcoffee.top.oppo_call_compose.data.PhoneExtrasStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class AutoHangUpScreenRuntimeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun pasteEditAndDeleteWithoutANumberPool() {
        val app = compose.activity.applicationContext
        val prefix = "auto_hang_up_${UUID.randomUUID()}_"
        val context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                super.getSharedPreferences(prefix + name, mode)
        }
        val store = PhoneExtrasStore(context)
        compose.setContent {
            val settings by store.settings.collectAsState()
            AutoHangUpScreen(settings, store, onBack = {})
        }
        compose.waitUntil(10_000) { compose.activity.hasWindowFocus() }
        val clipboard = app.getSystemService(ClipboardManager::class.java)!!
        val original = compose.runOnIdle { clipboard.primaryClip }
        try {
            compose.runOnIdle { clipboard.setPrimaryClip(ClipData.newPlainText("test", "100-86")) }
            compose.onNodeWithText("搜索号码").assertDoesNotExist()
            compose.onNodeWithText("添加号码").performClick()
            compose.onNodeWithText("粘贴").performClick()
            val seconds = compose.onNodeWithText("接通后挂断秒数（1–3600）")
            seconds.performTextReplacement("3601")
            compose.onNodeWithText("保存").assertIsNotEnabled()
            seconds.performTextReplacement("15")
            compose.onNodeWithText("保存").performClick()
            compose.onNodeWithText("接通后 15 秒自动挂断").assertIsDisplayed()
            val reloaded = PhoneExtrasStore(context).settings.value
            assertEquals(15, reloaded.autoHangUpSecondsFor("100 86"))
            assertTrue(reloaded.configuredNumbers().isEmpty())

            compose.onNodeWithText("10086").performClick()
            compose.onNodeWithText("电话号码").performTextReplacement("138 0013 8000")
            seconds.performTextReplacement("30")
            compose.onNodeWithText("保存").performClick()
            compose.onNodeWithText("接通后 30 秒自动挂断").assertIsDisplayed()
            assertEquals(mapOf("13800138000" to 30), PhoneExtrasStore(context).settings.value.autoHangUpRules)

            compose.runOnIdle { store.savePromptNumber("13800138000", CallPromptType.POWER_OFF) }
            compose.onNodeWithContentDescription("删除").performClick()
            compose.onNodeWithText("确定").performClick()
            compose.onNodeWithText("暂无自动挂断号码").assertIsDisplayed()
            val remaining = PhoneExtrasStore(context).settings.value
            assertTrue(remaining.autoHangUpRules.isEmpty())
            assertEquals(CallPromptType.POWER_OFF, remaining.promptFor("13800138000"))
        } finally {
            compose.runOnIdle {
                if (original != null) clipboard.setPrimaryClip(original)
                else if (Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip()
                else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
            app.deleteSharedPreferences(prefix + "phone_extras")
        }
    }
}

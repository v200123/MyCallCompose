package com.lastcoffee.top.oppo_call_compose.feature.settings

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.lastcoffee.top.oppo_call_compose.data.PhoneExtrasStore
import com.lastcoffee.top.oppo_call_compose.feature.home.OppoDialPad
import com.lastcoffee.top.oppo_call_compose.ui.theme.OPPO_Call_ComposeTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class DialpadToneRuntimeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun switchPersistsAndTravelsWithConfigurationWhileOldPackagesStaySilent() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "dialpad_tone_test_${UUID.randomUUID()}_"
        val isolatedContext = object : ContextWrapper(appContext) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                super.getSharedPreferences(prefix + name, mode)
        }
        try {
            val store = PhoneExtrasStore(isolatedContext)
            compose.setContent {
                val settings by store.settings.collectAsState()
                OPPO_Call_ComposeTheme(darkTheme = false, dynamicColor = false) {
                    DialpadToneSettingsRow(settings.dialpadToneEnabled, store::setDialpadToneEnabled)
                }
            }
            compose.onNodeWithText("播放拨号音").assertIsOff().performClick().assertIsOn()
            compose.runOnIdle {
                assertTrue(PhoneExtrasStore(isolatedContext).settings.value.dialpadToneEnabled)
                val exported = store.exportSettings()
                store.setDialpadToneEnabled(false)
                store.replaceSettings(exported)
                assertTrue(store.settings.value.dialpadToneEnabled)
                store.replaceSettings(JSONObject(exported).apply { remove("dialpadToneEnabled"); remove("dialpadToneMediaId") }.toString())
                assertFalse(store.settings.value.dialpadToneEnabled)
            }
            compose.onNodeWithText("播放拨号音").assertIsOff()
        } finally {
            appContext.getSharedPreferences(prefix + "phone_extras", Context.MODE_PRIVATE).edit().clear().commit()
            appContext.deleteSharedPreferences(prefix + "phone_extras")
        }
    }

    @Test
    fun systemToneKeysKeepClickLongPressAndDeleteInputBehavior() {
        var entered = ""
        compose.setContent {
            var number by remember { mutableStateOf("") }
            OPPO_Call_ComposeTheme(darkTheme = false, dynamicColor = false) {
                OppoDialPad(number, onNumberChange = { number = it; entered = it },
                    onDial = {}, onDismiss = {}, dialpadToneEnabled = true)
            }
        }
        compose.onNodeWithText("1", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText("2", useUnmergedTree = true).performTouchInput { click() }
        compose.runOnIdle { assertEquals("12", entered) }
        compose.onNodeWithText("0", useUnmergedTree = true).performTouchInput { longClick() }
        compose.runOnIdle { assertEquals("12+", entered) }
        compose.onNodeWithContentDescription("*", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithContentDescription("#", useUnmergedTree = true).performTouchInput { click() }
        compose.runOnIdle { assertEquals("12+*#", entered) }
        compose.onNodeWithContentDescription("删除号码，长按清空").performTouchInput { click() }
        compose.runOnIdle { assertEquals("12+*", entered) }
        compose.onNodeWithContentDescription("删除号码，长按清空").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals("", entered) }
    }

    @Test
    fun switchWorksWithoutAudioUpload() {
        compose.setContent {
            var enabled by remember { mutableStateOf(false) }
            OPPO_Call_ComposeTheme(darkTheme = false, dynamicColor = false) {
                DialpadToneSettingsRow(enabled, onEnabledChange = { enabled = it })
            }
        }
        compose.onNodeWithText("播放拨号音").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText("试听").assertDoesNotExist()
        compose.onNodeWithText("上传音频").assertDoesNotExist()
        compose.onNodeWithText("更换音频").assertDoesNotExist()
        compose.onNodeWithText("播放拨号音").performClick().assertIsOff()
    }
}

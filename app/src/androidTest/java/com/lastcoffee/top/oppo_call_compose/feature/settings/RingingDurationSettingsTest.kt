package com.lastcoffee.top.oppo_call_compose.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.lastcoffee.top.oppo_call_compose.model.defaultCallStatuses
import org.junit.Rule
import org.junit.Test

class RingingDurationSettingsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun editValidateAndResetOneDuration() {
        var waiting by mutableStateOf(defaultCallStatuses().first { it.id == "waiting" })
        compose.setContent {
            RingingDurationSettings(waiting) { video, tone ->
                waiting = waiting.copy(ringbackSeconds = video, toneSeconds = tone)
            }
        }
        compose.onNodeWithText("彩铃 30 秒 · 嘟嘟声 30 秒").performClick()
        val video = compose.onNodeWithText("彩铃（秒）")
        val tone = compose.onNodeWithText("嘟嘟声（秒）")
        video.performTextReplacement("0")
        compose.onNodeWithText("保存").assertIsNotEnabled()
        video.performTextReplacement("45")
        tone.performTextReplacement("86401")
        compose.onNodeWithText("保存").assertIsNotEnabled()
        tone.performTextReplacement("20")
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText("彩铃 45 秒 · 嘟嘟声 20 秒").assertIsDisplayed().performClick()
        video.performTextReplacement("")
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText("彩铃 30 秒 · 嘟嘟声 20 秒").assertIsDisplayed()
    }
}

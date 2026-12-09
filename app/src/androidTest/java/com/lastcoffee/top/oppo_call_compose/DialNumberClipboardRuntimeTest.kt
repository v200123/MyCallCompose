package com.lastcoffee.top.oppo_call_compose

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.lastcoffee.top.oppo_call_compose.feature.home.PhoneHomeScreen
import com.lastcoffee.top.oppo_call_compose.ui.theme.OPPO_Call_ComposeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

class DialNumberClipboardRuntimeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun pasteShortcutFollowsClipboardChangesAndFillsTheDialField() {
        var isDialPageActive by mutableStateOf(true)
        compose.setContent {
            OPPO_Call_ComposeTheme(darkTheme = false, dynamicColor = false) {
                PhoneHomeScreen(
                    records = emptyList(),
                    locationFor = { null },
                    onShowDetail = {},
                    onShowContact = {},
                    onStartCall = { _, _ -> fail("Pasting must leave dialing to the user") },
                    onOpenSearch = {},
                    onOpenSettings = {},
                    pendingDialNumber = null,
                    onDialRequestConsumed = {},
                    onClearCalls = { true },
                    onDial = { fail("Pasting must leave dialing to the user") },
                    isActive = isDialPageActive,
                )
            }
        }
        compose.waitUntil(10_000) { compose.activity.hasWindowFocus() }
        val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)!!
        val original = compose.runOnIdle { clipboard.primaryClip }
        val paste = compose.onAllNodesWithText("点击粘贴")

        try {
            compose.runOnIdle { clipboard.clearForTest() }
            compose.waitUntil(5_000) { paste.fetchSemanticsNodes().isEmpty() }

            whileDialpadUnfocused {
                clipboard.setPrimaryClip(ClipData.newPlainText("test", "100-86"))
            }
            compose.waitUntil(5_000) { paste.fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("10086").assertIsDisplayed()
            compose.onNodeWithContentDescription("关闭号码粘贴提示").performClick()
            compose.waitUntil(5_000) { paste.fetchSemanticsNodes().isEmpty() }
            assertEquals("100-86", compose.runOnIdle { clipboard.primaryClip?.getItemAt(0)?.text?.toString() })

            compose.onNodeWithContentDescription("收起拨号盘").performClick()
            compose.onNodeWithText("点击粘贴").assertDoesNotExist()
            compose.onNodeWithContentDescription("打开拨号盘").performClick()
            compose.waitUntil(5_000) { paste.fetchSemanticsNodes().isNotEmpty() }

            compose.onNodeWithContentDescription("关闭号码粘贴提示").performClick()
            whileDialpadUnfocused {}
            compose.waitUntil(5_000) { paste.fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("10086").performClick()
            compose.waitUntil(5_000) { paste.fetchSemanticsNodes().isEmpty() }
            onView(withContentDescription("电话号码")).check(matches(withText("10086")))

            compose.runOnIdle { isDialPageActive = false }
            compose.runOnIdle { clipboard.setPrimaryClip(ClipData.newPlainText("test", "12345")) }
            compose.onNodeWithText("点击粘贴").assertDoesNotExist()
            compose.runOnIdle { isDialPageActive = true }
            compose.waitUntil(5_000) { paste.fetchSemanticsNodes().isNotEmpty() }
            compose.runOnIdle { clipboard.setPrimaryClip(ClipData.newPlainText("test", "编号 10086")) }
            compose.waitUntil(5_000) { paste.fetchSemanticsNodes().isEmpty() }
            onView(withContentDescription("电话号码")).check(matches(withText("10086")))
        } finally {
            compose.runOnIdle {
                if (original == null) clipboard.clearForTest() else clipboard.setPrimaryClip(original)
            }
        }
    }

    private fun whileDialpadUnfocused(action: () -> Unit) {
        val dialog = compose.runOnIdle { Dialog(compose.activity).apply { show() } }
        try {
            compose.waitUntil(5_000) { !compose.activity.hasWindowFocus() }
            compose.runOnIdle(action)
        } finally {
            compose.runOnIdle { dialog.dismiss() }
        }
    }

    private fun ClipboardManager.clearForTest() {
        if (Build.VERSION.SDK_INT >= 28) clearPrimaryClip() else setPrimaryClip(ClipData.newPlainText("", ""))
    }
}

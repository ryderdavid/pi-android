package app.pi.ui.screens

import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.models.ModelPill
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Another app finds one "Send" in the chat's message box, also while the chat works (openspec steer-is-send). */
@RunWith(AndroidJUnit4::class)
class SteerIsSendTest {
    @get:Rule val rule = createComposeRule()

    @Test fun steerIsTheSendButtonWhileTheChatWorks() {
        var working by mutableStateOf(false)
        var draft by mutableStateOf("Use the other file")
        val pressed = mutableListOf<String>()
        rule.setContent {
            PiTheme(dark = true) {
                Composer(
                    draft = draft, onDraftChange = {}, thinkingLevel = "off",
                    streaming = working, canFollowUp = working && draft.isNotBlank(), canSteer = working && draft.isNotBlank(),
                    model = ModelPill("model", "model", "anthropic"),
                    onOpenModel = {}, onCycleModel = {}, onCycleThinking = {}, onPickThinking = {},
                    onOpenPalette = {}, onOpenBash = {}, onOpenBashExcluded = {}, onOpenMention = {}, onPickAttachment = {},
                    contextUsage = null, onOpenContext = {}, canClear = draft.isNotBlank(), onClear = {},
                    onSteer = { pressed += "steer" }, onFollowUp = { pressed += "follow-up" },
                    onSend = { pressed += "send" }, onStop = { pressed += "stop" },
                )
            }
        }
        val auto = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun all(n: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> = if (n == null) emptyList() else listOf(n) + (0 until n.childCount).flatMap { all(n.getChild(it)) }
        fun sends() = all(auto.rootInActiveWindow).filter { it.contentDescription?.toString() == "Send" }
        fun clickLabel(n: AccessibilityNodeInfo) = n.actionList.first { it.id == AccessibilityNodeInfo.ACTION_CLICK }.label?.toString()
        fun press(action: String) {
            rule.waitUntil(5_000) { sends().singleOrNull()?.let { it.isEnabled && clickLabel(it) == action } == true }
            val send = sends().single()
            assertEquals("android.widget.Button", send.className)
            assertTrue(send.isClickable)
            assertTrue(send.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        }

        press("Send")
        rule.waitUntil(5_000) { pressed == listOf("send") }
        working = true
        press("Steer")
        rule.waitUntil(5_000) { pressed == listOf("send", "steer") }
        // Nothing to send: Stop alone.
        draft = ""
        rule.waitUntil(5_000) { sends().isEmpty() }
    }
}

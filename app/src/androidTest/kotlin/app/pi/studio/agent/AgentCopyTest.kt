package app.pi.studio.agent

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec select-text-in-agent-chat: press and hold, as in every other chat. */
@RunWith(AndroidJUnit4::class)
class AgentCopyTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val answers = mutableListOf<String>()

    private fun clip(): String {
        var text = ""
        rule.runOnUiThread { text = rule.activity.getSystemService(Context.CLIPBOARD_SERVICE).let { it as ClipboardManager }.primaryClip?.getItemAt(0)?.text?.toString().orEmpty() }
        return text
    }
    private fun show(message: AgentMessage) = rule.setContent {
        PiTheme(dark = false) { Column { AgentMessageView(message, busy = false, onAnswer = { _, answer, _ -> answers += answer }, onOpenRakazo = {}) } }
    }

    @Test fun aReplyCanBeCopiedWholeOrInPart() {
        show(AgentMessage(id = "m", seq = 1.0, role = "agent", at = 1, blocks = listOf(AgentBlock(kind = "text", text = "The gate code is 4711 today."))))
        rule.onNodeWithText("gate code", substring = true).performTouchInput { longClick() }
        rule.onNodeWithText("Copy all").performClick()
        rule.waitForIdle()
        assertEquals("The gate code is 4711 today.", clip())

        rule.onNodeWithText("gate code", substring = true).performTouchInput { longClick() }
        rule.onNodeWithText("Select & copy").performClick()
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetSelection) and hasText("gate code", substring = true)).performSemanticsAction(SemanticsActions.SetSelection) { it(17, 21, false) }
        rule.onNodeWithText("Copy selected").performClick()
        rule.waitForIdle()
        assertEquals("4711", clip())
    }

    @Test fun aQuestionCanBeCopiedAndItsAnswersStillWork() {
        show(AgentMessage(id = "q", seq = 1.0, role = "agent", at = 1, blocks = listOf(AgentBlock(kind = "question", text = "Shall I move the dentist?", state = "pending",
            options = listOf(AgentOption("yes", "Move it"), AgentOption("no", "Leave it"))))))
        rule.onNodeWithText("Shall I move the dentist?").performTouchInput { longClick() }
        rule.onNodeWithText("Copy all").performClick()
        rule.waitForIdle()
        assertEquals("Shall I move the dentist?", clip())
        rule.onNodeWithTag("agent-option:yes", useUnmergedTree = true).performClick()
        assertEquals(listOf("yes"), answers)
    }
}

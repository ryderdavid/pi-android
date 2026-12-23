package app.pi.ui.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.layout.Column
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The drawer's top section and the number on the Sessions button (openspec chat-attention). */
@RunWith(AndroidJUnit4::class)
class AttentionSectionTest {
    @get:Rule val rule = createComposeRule()

    private fun chat(id: String, kind: AttentionKind) =
        ChatAttention(id, kind, 1L, "A chat about $id with a name long enough to be cut off at the end", "Text of $id", "repo:reader", "/s/2026_$id.jsonl")

    private fun show(kinds: List<AttentionKind>, opened: MutableList<String> = mutableListOf(), cleared: () -> Unit = {}) {
        val chats = kinds.map { chat(it.wire, it) }
        rule.setContent {
            PiTheme(dark = true) {
                Column {
                    AttentionCount(chats)
                    AttentionSection(chats.map { AttentionRow(it, it.row(), null) }, total = chats.size, showPath = false,
                        pinnedKeys = emptySet(), onClear = cleared, onOpen = { opened += it.chat.id }, onActions = {})
                }
            }
        }
    }

    @Test fun everyKindSaysWhyAndOpens() {
        val opened = mutableListOf<String>()
        var clears = 0
        show(AttentionKind.entries, opened) { clears++ }
        rule.onAllNodesWithTag(SlimRowTags.NOTE, useUnmergedTree = true).assertCountEquals(4)
        rule.onNodeWithText("Failed", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("New reply", useUnmergedTree = true).assertIsDisplayed()
        // Three wait on the owner; the unread reply is not counted with them.
        rule.onNodeWithTag("attention-count", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Text of failed", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Mark all read").performClick()
        rule.runOnIdle { assertEquals(listOf("failed"), opened); assertEquals(1, clears) }
    }

    @Test fun aLoneQuestionCannotBeMarkedRead() {
        show(listOf(AttentionKind.Question))
        rule.onNodeWithText("Needs you", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Mark all read").assertDoesNotExist()
    }
}

package app.pi.ui.screens

import app.pi.protocol.AssistantText
import app.pi.protocol.ToolCall
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.ui.chat.activity.ActivityGroupProjector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a long answer is read from (openspec add-research-tab). */
class AnswerBeginsTest {
    private var n = 0
    private fun asked() = UserMessage("u${n++}", 0, "?", emptyList())
    private fun said() = AssistantText("a${n++}", 0, "text")
    private fun step() = ToolCall("t${n++}", 0, "t$n", "read")
    private fun begins(vararg items: TranscriptItem) = answerBegins(ActivityGroupProjector.project(items.toList()))

    @Test fun `with the line that says what was read`() = assertEquals(1, begins(asked(), step(), step(), said()))
    @Test fun `with the text where nothing was read`() = assertEquals(1, begins(asked(), said()))
    @Test fun `with the last text when it spoke between its steps`() = assertEquals(3, begins(asked(), said(), asked(), step(), said()).let { it }.also { assertEquals(3, begins(asked(), step(), said(), step(), said())) })
    @Test fun `nowhere while there is no answer yet`() { assertNull(begins(asked(), said(), asked(), step())); assertNull(begins()) }
    @Test fun `with the picture that is being made for it`() {
        fun chart() = ToolCall("t${n++}", 0, "t$n", "chart")
        assertEquals(3, begins(asked(), step(), said(), chart())); assertEquals("and with the same one once the answer has it", 3, begins(asked(), step(), said(), chart(), said()))
        assertEquals("steps that make none change nothing", 1, begins(asked(), step(), said(), step()))
    }
}

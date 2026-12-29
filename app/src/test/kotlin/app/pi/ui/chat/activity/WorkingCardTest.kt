package app.pi.ui.chat.activity

import app.pi.protocol.AssistantText
import app.pi.protocol.ThinkingBlock
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec working-in-activity-card */
class WorkingCardTest {
    private val sent = UserMessage("u", 1, "go")
    private fun tool(key: String, status: ToolStatus) = ToolCall(key, 2, key, "bash", status = status)
    private fun running(vararg items: TranscriptItem, foldThinking: Boolean = true) =
        ActivityGroupProjector.whileRunning(ActivityGroupProjector.project(items.toList()), foldThinking)
    private fun works(rows: List<ChatRow>) = ActivityGroupProjector.showsWork(rows.lastOrNull())

    @Test fun `nothing shows work after the owner's message or a finished paragraph`() {
        assertFalse(works(running(sent)))
        assertFalse(works(running(sent, AssistantText("a", 2, "First I will look.", streaming = false))))
        assertFalse("an empty reply shows nothing yet", works(running(sent, AssistantText("a", 2, "", streaming = true))))
        assertTrue(works(running(sent, AssistantText("a", 2, "First", streaming = true))))
    }

    @Test fun `the card keeps running between tools and names a tool while one runs`() {
        val between = running(sent, tool("t1", ToolStatus.Success), tool("t2", ToolStatus.Error), tool("t3", ToolStatus.Success)).last() as ChatRow.ActivityGroup
        assertTrue(between.summary.isRunning)
        assertEquals(ActiveStepKind.Waiting, between.summary.activeStepKind)
        assertTrue(formatActivityHeadline(between.summary).contains("3"))
        val busy = running(sent, tool("t1", ToolStatus.Success), tool("t2", ToolStatus.Pending)).last() as ChatRow.ActivityGroup
        assertEquals(ActiveStepKind.Shell, busy.summary.activeStepKind)
        assertEquals("the same card throughout", between.key, busy.key)
    }

    @Test fun `the step number stands apart from the command only while a tool runs`() {
        val first = running(sent, tool("t1", ToolStatus.Pending)).last() as ChatRow.ActivityGroup
        assertNull(activeStepSuffix(first.summary))
        val second = running(sent, tool("t1", ToolStatus.Success), tool("t2", ToolStatus.Pending)).last() as ChatRow.ActivityGroup
        val suffix = activeStepSuffix(second.summary)!!
        assertTrue(suffix.contains("2"))
        assertTrue(formatActivityHeadline(second.summary).endsWith(suffix))
        val between = running(sent, tool("t1", ToolStatus.Success), tool("t2", ToolStatus.Success)).last() as ChatRow.ActivityGroup
        assertNull(activeStepSuffix(between.summary))
    }

    @Test fun `thinking before the first tool is already that card`() {
        val thinking = ThinkingBlock("th", 2, "hm", streaming = true)
        val alone = running(sent, thinking).last() as ChatRow.ActivityGroup
        assertEquals(ActiveStepKind.Thinking, alone.summary.activeStepKind)
        assertEquals(alone.key, running(sent, thinking.copy(streaming = false), tool("t1", ToolStatus.Pending)).last().key)
        assertTrue("open thinking keeps its own box", running(sent, thinking, foldThinking = false).last() is ChatRow.Single)
    }

    @Test fun `earlier cards stay settled`() {
        val rows = ActivityGroupProjector.project(listOf(sent, tool("t1", ToolStatus.Success), AssistantText("a", 3, "Done."), UserMessage("u2", 4, "more")))
        assertSame(rows, ActivityGroupProjector.whileRunning(rows, true))
    }
}

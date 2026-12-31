package app.pi.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

/** openspec draw-assistant-packages D1: the final text of a message wins over what was streamed. */
class FinalTextTest {
    private val r = TranscriptReducer { 1_000L }
    private fun on(json: String) = r.onEvent(PiEvents.parse(json))
    private fun delta(i: Int, s: String) = on("""{"type":"message_update","assistantMessageEvent":{"type":"text_delta","contentIndex":$i,"delta":"$s"}}""")
    private fun end(i: Int, s: String) = on("""{"type":"message_update","assistantMessageEvent":{"type":"text_end","contentIndex":$i,"content":"$s"}}""")
    private fun done(content: String, stop: String = "stop") = on("""{"type":"message_end","message":{"role":"assistant","stopReason":"$stop","content":$content}}""")
    private val texts get() = r.transcript.filterIsInstance<AssistantText>().map { it.text }

    @Test fun `a replaced text takes the place of the streamed one`() {
        on("""{"type":"agent_start"}""")
        delta(0, "Look: [[space:a-1]]"); end(0, "Look: [[space:a-1]]")
        assertEquals(TranscriptChange.Updated(0), done("""[{"type":"text","text":"Look: CARD"}]"""))
        assertEquals(listOf("Look: CARD"), texts)
        assertFalse((r.transcript[0] as AssistantText).streaming)
    }

    @Test fun `without text_end it is replaced as well`() {
        delta(0, "[[space:a-1]]")
        done("""[{"type":"text","text":"CARD"}]""")
        assertEquals(listOf("CARD"), texts)
    }

    @Test fun `the same text changes nothing`() {
        delta(0, "Hello"); end(0, "Hello")
        done("""[{"type":"text","text":"Hello"}]""")
        val row = r.transcript[0]
        assertEquals(TranscriptChange.None, done("""[{"type":"text","text":"Other"}]"""))
        assertSame(row, r.transcript[0])
    }

    @Test fun `each block has its own row, with a tool between them`() {
        delta(0, "One"); end(0, "One")
        on("""{"type":"message_update","assistantMessageEvent":{"type":"toolcall_start","contentIndex":1,"partial":{"content":[{"type":"text","text":"One"},{"type":"toolCall","id":"t1","name":"read","arguments":{}}]}}}""")
        delta(2, "Two [[x]]"); end(2, "Two [[x]]")
        done("""[{"type":"text","text":"One"},{"type":"toolCall","id":"t1","name":"read","arguments":{}},{"type":"text","text":"Two CARD"}]""")
        assertEquals(listOf("One", "Two CARD"), texts)
    }

    @Test fun `a stopped answer keeps what was streamed, and the next message keeps its own rows`() {
        delta(0, "Half"); end(0, "Half")
        done("""[{"type":"text","text":"Other"}]""", "aborted")
        assertEquals("Half", texts.first())
        on("""{"type":"message_start","message":{"role":"assistant"}}""")
        delta(0, "Next"); end(0, "Next")
        done("""[{"type":"text","text":"Next CARD"}]""")
        assertEquals(listOf("Half", "Next CARD"), texts)
    }

    @Test fun `text that was put in at the end stands before the tool, and the tool still gets its result`() {
        fun tool(id: String, at: Int) = on("""{"type":"message_update","assistantMessageEvent":{"type":"toolcall_start","contentIndex":$at,"id":"$id","toolName":"plate"}}""")
        on("""{"type":"message_start","message":{"role":"assistant"}}""")
        tool("t0", 0); done("""[{"type":"toolCall","id":"t0","name":"read","arguments":{}}]""", "toolUse")
        on("""{"type":"message_start","message":{"role":"assistant"}}""")
        tool("t1", 0)
        done("""[{"type":"text","text":"Short."},{"type":"toolCall","id":"t1","name":"plate","arguments":{}}]""", "toolUse")
        assertEquals(listOf("t0", "Short.", "t1"), r.transcript.map { (it as? AssistantText)?.text ?: (it as ToolCall).toolCallId })
        for (id in listOf("t1", "t0")) on("""{"type":"tool_execution_end","toolCallId":"$id","toolName":"x","result":{"content":[{"type":"text","text":"of $id"}]}}""")
        assertEquals(listOf("t0" to "of t0", "t1" to "of t1"), r.transcript.filterIsInstance<ToolCall>().map { it.toolCallId to it.output })
        done("""[{"type":"text","text":"Short."}]"""); assertEquals("once", listOf("Short."), texts)
    }
}

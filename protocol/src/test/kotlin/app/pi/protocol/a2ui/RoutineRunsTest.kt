package app.pi.protocol.a2ui

import app.pi.protocol.AssistantText
import app.pi.protocol.ErrorText
import app.pi.protocol.HookMessage
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class RoutineRunsTest {
    private fun run(k: String) = HookMessage("run-$k", 0, "routine", "Routine is due")
    private fun tool(k: String, name: String, args: String = "{}", status: ToolStatus = ToolStatus.Success) =
        ToolCall("tool-$k", 0, "tool-$k", name, Json.parseToJsonElement(args) as JsonObject, status)
    private fun result(k: String, changed: Boolean, status: ToolStatus = ToolStatus.Success) = tool(k, "routine", """{"action":"result","changed":$changed}""", status)
    private fun say(k: String) = AssistantText("say-$k", 0, "…")

    @Test fun `a quiet run is left out, a change stays`() {
        val items: List<TranscriptItem> = listOf(
            UserMessage("u1", 0, "Watch it"), say("0"),
            run("1"), tool("1a", "web_search"), result("1b", false), say("1"),
            run("2"), result("2b", true), say("2"),
            run("3"), result("3b", false), say("3"),
            UserMessage("u2", 0, "Thanks"), say("4"),
        )
        val runs = RoutineRuns.of(items)
        assertEquals(setOf("run-1", "tool-1a", "tool-1b", "say-1", "run-3", "tool-3b", "say-3"), runs.quiet)
        assertEquals(3, runs.finished)
    }

    @Test fun `without a result, with a failed one, or still running, everything shows`() {
        assertEquals(emptySet<String>(), RoutineRuns.of(listOf(run("1"), say("1"))).quiet)
        assertEquals(emptySet<String>(), RoutineRuns.of(listOf(run("1"), result("1", false, ToolStatus.Error), say("1"))).quiet)
        assertEquals(emptySet<String>(), RoutineRuns.of(listOf(run("1"), result("1", false, ToolStatus.Pending))).quiet)
    }

    @Test fun `an error in a quiet run is shown, and other chats cost nothing`() {
        val error = ErrorText("e", 0, "Lost the connection")
        assertEquals(setOf("run-1", "tool-1"), RoutineRuns.of(listOf(run("1"), result("1", false), error)).quiet)
        assertSame(RoutineRuns.NONE, RoutineRuns.of(listOf(UserMessage("u", 0, "Hi"), result("x", false))))
    }
}

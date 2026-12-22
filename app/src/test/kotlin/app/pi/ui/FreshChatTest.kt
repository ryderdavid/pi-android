package app.pi.ui

import app.pi.protocol.UserMessage
import app.pi.ui.PiSessionViewModel.EngineMeta
import app.pi.ui.PiSessionViewModel.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** openspec instant-new-chat. */
class FreshChatTest {
    private val old = UiState(
        boot = Boot.Idle,
        transcript = listOf(UserMessage("old", 1L, "old message")),
        streaming = true,
        queueSteering = 1,
        queueSteeringTexts = listOf("queued"),
        meta = EngineMeta(sessionName = "Old", sessionId = "a", sessionFile = "a.jsonl", messageCount = 3, compacting = true, thinkingLevel = "high"),
    )

    @Test fun stateIsUntouchedWithoutAFreshChat() = assertSame(old, old.withFreshChat())

    @Test fun nothingOfTheOldConversationShows() {
        val sent = UserMessage("fresh", 2L, "hello")
        val shown = old.copy(fresh = FreshChat(1L, "repo:x", old.meta, idea = false, sent = listOf(sent))).withFreshChat()
        assertEquals(listOf(sent), shown.transcript)
        assertEquals(Boot.Ready, shown.boot)
        assertFalse(shown.streaming)
        assertFalse(shown.meta.compacting)
        assertEquals(0, shown.queueSteering)
        assertEquals(emptyList<String>(), shown.queueSteeringTexts)
        assertNull(shown.meta.sessionName)
        assertNull(shown.meta.sessionId)
        assertNull(shown.meta.sessionFile)
        assertEquals("high", shown.meta.thinkingLevel)
        assertEquals(false, shown.ext.ideaMode)
    }

    @Test fun heldInputIsDeliveredOnceInOrder() {
        val hold = FreshChatHold()
        val ran = mutableListOf<String>()
        hold.hold { ran += "model" }
        hold.holdMessage("one", emptyList()) { ran += "one"; hold.hold { ran += "late" } }
        hold.deliver()
        assertEquals(listOf("model", "one"), ran)
        hold.deliver()
        assertEquals(listOf("model", "one", "late"), ran)
        hold.deliver()
        assertEquals(3, ran.size)
        assertEquals("" to emptyList<Any>(), hold.giveBack("", emptyList()))
    }

    @Test fun unsentMessagesComeBackAheadOfTheDraftAndNeverRun() {
        val hold = FreshChatHold()
        var ran = false
        hold.holdMessage("one", emptyList()) { ran = true }
        hold.holdMessage("two", emptyList()) { ran = true }
        assertEquals("one\n\ntwo\n\ntyping", hold.giveBack("typing", emptyList()).first)
        hold.deliver()
        assertFalse(ran)
    }
}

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

    @Test fun anOpeningConversationShowsItsOwnRowsTitleAndModel() {
        val row = UserMessage("b1", 3L, "from b")
        val own = EngineMeta(thinkingLevel = "low", sessionName = "stale")
        val shown = old.copy(fresh = FreshChat(1L, "repo:x", own, idea = null,
            existing = FreshChat.Existing("B", "/s/b.jsonl", listOf(row)))).withFreshChat()
        assertEquals(listOf(row), shown.transcript)
        assertEquals("B", shown.meta.sessionName)
        assertEquals("/s/b.jsonl", shown.meta.sessionFile)
        assertEquals("low", shown.meta.thinkingLevel)
    }

    @Test fun onlyTheMostRecentConversationsAreRemembered() {
        RecentRows.clear()
        fun rows(n: Int) = List(n) { UserMessage("$it", 0L, "$it") }
        for (i in 1..4) RecentRows.keep("/mac/s$i.jsonl", rows(100), old.meta)
        RecentRows.keep("/mac/s1.jsonl", rows(2), old.meta)
        RecentRows.keep("/mac/s5.jsonl", rows(1), old.meta)
        RecentRows.keep("/mac/empty.jsonl", emptyList(), old.meta)
        assertNull(RecentRows.of("/mac/s2.jsonl"))
        assertNull(RecentRows.of("/mac/empty.jsonl"))
        assertEquals(2, RecentRows.of("/other/spelling/s1.jsonl")!!.rows.size)
        assertEquals("99", RecentRows.of("/mac/s3.jsonl")!!.rows.last().key)
        assertEquals(80, RecentRows.of("/mac/s3.jsonl")!!.rows.size)
        RecentRows.clear()
        assertNull(RecentRows.of("/mac/s1.jsonl"))
    }
}

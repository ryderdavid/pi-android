package app.pi.studio.agent

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who comes out of the Team icon, and the order of its list (openspec mocks-are-specs D7). */
class TeamIconTest {
    private val now = 10_000_000_000L
    private val members = listOf("shellington" to "Shellington", "peso" to "Peso", "tweak" to "Tweak", "inkling" to "Professor Inkling", "finances" to "Dashi").map { (id, name) -> CrewMember(id, name, "Work") }
    private fun t(who: String, state: String, id: String = "cr-$who", waits: Boolean = false, at: Long = now - 1000) = CrewThread(id, who, "Work", state, at = at, waits = waits)
    /** As the Mac gives them: the newest first. */
    private fun crew(vararg oldestFirst: CrewThread) = AgentCrew(members, oldestFirst.toList().asReversed())

    @Test fun onlyWhoeverHasSomethingComesOut() {
        val c = crew(t("peso", "needs_owner"), t("tweak", "finished", waits = true), t("shellington", "running"), t("inkling", "finished"), t("finances", "finished", waits = true))
        assertEquals("the one who asks stands next to the icon", listOf("tweak", "finances", "peso"), TeamIconRules.news(c, "", now).map { it.who })
        assertEquals(listOf(false, false, true), TeamIconRules.news(c, "", now).map { it.asks })
        assertEquals("not the one he is with", listOf("finances", "peso"), TeamIconRules.news(c, "tweak", now).map { it.who })
        assertEquals("an old question is not for ever", 0, TeamIconRules.news(crew(t("peso", "needs_owner", at = now - 25 * 3600_000L)), "", now).size)
        val twice = TeamIconRules.news(crew(t("peso", "needs_owner", id = "asks"), t("peso", "finished", id = "done", waits = true)), "", now)
        assertEquals("one for each, and the question first", listOf("asks"), twice.map { it.thread })
    }
    @Test fun theListBeginsWithWhoeverNeedsHim() {
        val c = crew(t("shellington", "finished", waits = true), t("peso", "needs_owner"), t("inkling", "running"))
        assertEquals(listOf("peso", "shellington", "tweak", "", "inkling", "finances"), TeamIconRules.order(c, "tweak", TeamIconRules.news(c, "tweak", now)))
        val off = c.copy(members = members.map { if (it.id == "finances" || it.id == "peso") it.copy(off = true) else it })
        assertEquals("who gets no work is left out, unless there is something from him", listOf("peso", "shellington", "", "inkling", "tweak"), TeamIconRules.order(off, "", TeamIconRules.news(off, "", now)))
        assertEquals(listOf("inkling"), TeamIconRules.busy(c, "").map { it.who }); assertTrue(TeamIconRules.busy(c, "inkling").isEmpty())
    }
    @Test fun theyNeverReachTheMiddle() {
        // From a small phone to a tablet, and in a pane of an unfolded one.
        for (width in listOf(320, 360, 384, 411, 435, 444, 600, 840)) for (n in 2..5) {
            val left = width.dp - 50.dp - (36.dp * n - TeamIconRules.overlap(n, width.dp) * (n - 1))
            assertTrue("$n on $width: $left", left >= width.dp / 2 + 28.dp)
        }
        assertEquals("as on the board", 10.dp, TeamIconRules.overlap(3, 444.dp))
    }
    @Test fun shortNames() = assertEquals(listOf("Barnacles", "Inkling", "Peso", "Mary Ann", "Dr"), listOf("Cpt. Barnacles", "Professor Inkling", "Peso", "Mary Ann", "Dr").map(TeamIconRules::short))

    private fun said(id: String, vararg blocks: AgentBlock) = AgentMessage(id = id, role = "agent", at = 5, blocks = blocks.toList())
    @Test fun theLineNamesWhoeverAnsweredOnce() {
        val report = said("r", AgentBlock(kind = "crew", id = "cr-tweak", who = "tweak", label = "Work", report = true), AgentBlock(kind = "text", text = "Two fit."))
        fun last(vararg m: AgentMessage) = itemsOf(m.toList(), emptyList(), "", emptyList()).last() as AgentItem.Said
        assertTrue(last(said("l", AgentBlock(kind = "turn", who = "tweak", why = "answered")), report).named)
        assertEquals("without a line it is named by itself", false, last(said("m", AgentBlock(kind = "text", text = "Tweak looks.")), report).named)
        assertEquals(false, last(said("l", AgentBlock(kind = "turn", who = "peso", why = "answered")), report).named)
    }
    @Test fun pronouns() { assertEquals("she is running", Spoken.of("she").isRunning); assertEquals("they are running", Spoken.of("they").isRunning); assertEquals(Spoken.He, Spoken.of(null)); assertEquals(Spoken.He, Spoken.of("other")) }
}

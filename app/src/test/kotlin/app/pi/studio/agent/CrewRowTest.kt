package app.pi.studio.agent

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** openspec crew-in-the-row D1 and D2. */
class CrewRowTest {
    private val now = 1_000_000_000L; private val minute = 60_000L
    private val members = listOf("tweak", "peso", "shell", "ink", "dashi").map { CrewMember(it, it) }
    /** Newest first, as the Mac sends them. */
    private fun crew(vararg t: CrewThread) = AgentCrew(members, t.toList())
    private fun t(who: String, state: String, ago: Long = 0, id: String = who) = CrewThread(id, who, "x", state, at = now - ago)
    private fun who(c: AgentCrew) = CrewRowRules.spots(c, now).map { it.who }

    @Test fun whoeverWorksIsThereAndLeavesAWhileAfterTheEnd() {
        assertEquals(listOf("tweak", "peso"), who(crew(t("peso", "running"), t("tweak", "running", 9 * minute))))
        assertEquals(listOf("peso"), who(crew(t("peso", "finished", 4 * minute), t("tweak", "finished", 6 * minute), t("shell", "stopped"), t("gone", "running"))))
        assertEquals(listOf("ink"), who(crew(t("ink", "needs_owner", 600 * minute), t("peso", "needs_owner", 1500 * minute))))
        assertEquals(emptyList<String>(), who(AgentCrew(members)))
    }
    @Test fun oneThatNeedsHimIsFirstAndEachIsThereOnce() {
        assertEquals(listOf("shell", "tweak", "peso"), who(crew(t("shell", "needs_owner"), t("peso", "running"), t("tweak", "running"))))
        val twice = CrewRowRules.spots(crew(t("peso", "finished", id = "new"), t("peso", "running", id = "old")), now)
        assertEquals(listOf("old" to "running"), twice.map { it.thread to it.state })
    }
    @Test fun theyStandInTheMiddleAtEqualDistances() {
        val w = 444.dp; val step = CrewRowRules.step(w); fun first(people: Int) = CrewRowRules.first(w, people, team = true).value
        for (people in 1..4) assertEquals("centred with $people", 222f, first(people) + step.value * (people - 1) / 2, 0.01f)
        // With three beside him Team is one step further, and with four the row begins at the edge.
        assertEquals(444f - 36f, first(4) + step.value * 4, 0.01f); assertEquals(36f, first(5), 0.01f); assertEquals(444f - 36f, first(5) + step.value * 5, 0.01f)
        assertEquals(84f, CrewRowRules.step(900.dp).value, 0f)
    }
    @Test fun namesWithoutTitles() {
        assertEquals(listOf("Barnacles", "Inkling", "Peso", "Mary Ann", "Dr"), listOf("Cpt. Barnacles", "Professor Inkling", "Peso", "Mary Ann", "Dr").map(CrewRowRules::short))
    }
}

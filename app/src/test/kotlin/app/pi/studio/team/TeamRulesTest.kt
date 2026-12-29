package app.pi.studio.team

import app.pi.studio.agent.AgentJson
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeamRulesTest {
    @Test fun aNameInTheRowIsShort() {
        assertEquals("Reed", TeamRules.short("Professor Reed", "Boats", "Captain Oak"))
        assertEquals("Maple", TeamRules.short("Maple", "Gardens", "Captain Oak"))
        // Work that the assistant does under his own name is told apart by its field.
        assertEquals("Money", TeamRules.short("Captain Oak", "Money", "Captain Oak"))
    }

    @Test fun theOpeningHasNoHeadings() = assertEquals("You know plants.\n- Name the month.", TeamRules.opening("# Your work\n\nYou know plants.\n\n## Plan\n- Name the month."))

    @Test fun whatTheMacSaysIsRead() {
        val s = AgentJson.decodeFromString<TeamState>("""{"members":[{"id":"maple","name":"Maple","role":"Gardens","when":"Plants.","text":"You know plants.","base":"ab","on":false,"model":null,"artwork":null,"undo":true,"notes":[{"at":"2026-12-21","fact":"The gate opens at 5."}]}],
            "suggest":false,"atOnce":3,"looks":[{"id":"willow","artwork":"v1"}],"models":[{"id":"m1","name":"Big","by":"Somebody"}],"refused":"It was changed meanwhile.","moved":true,"later":1}""")
        val m = s.members.single()
        assertEquals("Plants.", m.`when`); assertTrue(!m.on && m.undo && s.moved); assertNull(m.model); assertEquals("The gate opens at 5.", m.notes.single().fact)
        assertEquals("willow", s.looks.single().id); assertEquals("Big", s.models.single().name)
    }

    @Test fun aChangeTouchesOnlyItsMember() {
        val s = TeamState(members = listOf(TeamMember("maple"), TeamMember("reed")))
        assertEquals(listOf(true, false), TeamRules.with(s, "reed") { it.copy(on = false) }.members.map { it.on })
    }
}

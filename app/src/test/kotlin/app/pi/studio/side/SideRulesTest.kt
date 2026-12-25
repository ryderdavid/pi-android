package app.pi.studio.side

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SideRulesTest {
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject
    private fun view(text: String) = SideRules.view(json(text))!!

    @Test fun readsTheHostsStateAndIgnoresWhatItDoesNotKnow() {
        val v = view("""{"sessionId":"s","items":[{"id":"a","role":"owner","text":"Q","at":1},{"id":"b","role":"side","text":"A","at":2,"new":1},
            {"id":"c","role":"pin","at":3,"pin":{"state":"choose","title":"T","note":"N","projects":["reader"]}}],
            "running":true,"writing":"wr","doing":{"tool":"read","target":"src/Db.kt"},"unread":true,"pins":{"available":true,"board":null},"later":{}}""")
        assertEquals(listOf("owner", "side", "pin"), v.items.map { it.role })
        assertEquals(listOf("reader"), v.items.last().pin!!.projects)
        assertEquals("src/Db.kt", v.doing!!.target)
        assertTrue(v.unread && v.pins.available)
        assertNull(v.pins.board)
        assertNull(SideRules.view(null))
    }

    @Test fun onlyTheNewestAnswerOffersItsActions() {
        val answered = view("""{"items":[{"id":"a","role":"owner","text":"Q"},{"id":"b","role":"side","text":"A"}]}""")
        assertEquals("b", answered.lastAnswer)
        assertNull(view("""{"items":[{"id":"b","role":"side","text":"","error":"no"}]}""").lastAnswer)
        assertNull(view("""{"items":[{"id":"b","role":"side","text":"A"},{"id":"c","role":"pin","pin":{"state":"saved"}}]}""").lastAnswer)
    }

    @Test fun aQuestionWithoutAnAnswerIsInterruptedOnceNothingRuns() {
        val asked = """"items":[{"id":"a","role":"owner","text":"Q"}]"""
        assertTrue(view("{$asked}").interrupted)
        assertFalse(view("""{$asked,"running":true}""").interrupted)
        assertFalse(view("{}").interrupted)
    }

    @Test fun btwInTheMessageBox() {
        assertEquals("why?", SideRules.command("/btw  why? "))
        assertEquals("two\nlines", SideRules.command("/btw\ntwo\nlines"))
        assertEquals("", SideRules.command("/btw"))
        assertNull(SideRules.command("/btween"))
        assertNull(SideRules.command("say /btw"))
    }

    @Test fun startingAnIdeaNamesItsIssue() {
        val text = SideRules.start(PinnedIdea("rdr-42", "Search inside highlights"))
        assertTrue("rdr-42" in text && "Search inside highlights" in text)
    }

    @Test fun damagedPinsAreLeftOut() {
        assertEquals(listOf("a-1"), SideRules.pins(json("""{"pins":[{"id":"a-1","title":"T","from":null},{"title":"no id"},3]}""")).map { it.id })
    }
}

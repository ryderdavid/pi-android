package app.pi.ui.a2ui

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElementBookTest {
    private fun about(current: Int, rev: Int = 1, name: String = "WeekAgenda") = Json.parseToJsonElement(
        """{"name":"$name","purpose":"A week","current":$current,"versions":[{"version":1,"from":0},{"version":2,"from":1,"words":"make the days smaller"}],"style":{"rev":$rev,"undo":true,"lines":[{"id":"s1","line":"The next thing large","words":"bigger please"}]}}""",
    )

    @Test fun `only the newest card of a kind says that it was changed`() {
        val cards = listOf(Triple("a", "WeekAgenda", 1), Triple("b", "Pantry", 1), Triple("c", "WeekAgenda", 2), Triple("d", "Pantry", 1))
        assertEquals(1, changedFrom(cards, "c"))
        assertNull("an older one", changedFrom(cards, "a")); assertNull("the same version again", changedFrom(cards, "d")); assertNull(changedFrom(cards, "x"))
        assertNull("the first of its kind", changedFrom(cards.take(2), "b"))
        assertNull("shown once more", changedFrom(cards + Triple("e", "WeekAgenda", 2), "c"))
    }

    @Test fun `names are read as words`() { assertEquals("Week agenda", ElementAbout.title("WeekAgenda")); assertEquals("Pantry", ElementAbout.title("Pantry")) }

    @Test fun `an answer without what is needed is no answer`() {
        assertNull(ElementAbout.read(Json.parseToJsonElement("""{"name":"X"}"""))); assertNull(ElementAbout.read(null))
        assertEquals(listOf(2, 1), ElementAbout.read(about(2))!!.versions.map { it.version })
    }

    @Test fun `undo says which version it saw, and a refusal shows what holds now`() = runBlocking {
        val asked = ArrayList<Pair<String, JsonObject>>()
        var current = 2; var refuse = false
        val book = ElementBook { name, args ->
            asked += name to args
            if (refuse && name != "elementAbout") A2uiSessionStore.CallOutcome.Failed("rejected", "It was changed meanwhile")
            else { if (name == "elementUse") current = args["version"].toString().toInt(); A2uiSessionStore.CallOutcome.Value(about(current)) }
        }
        book.read("WeekAgenda")
        assertTrue(book.use(book.known["WeekAgenda"]!!, 1))
        assertEquals("""{"name":"WeekAgenda","version":1,"base":2}""", asked.last().second.toString()); assertEquals(1, book.known["WeekAgenda"]!!.current)
        refuse = true; current = 3
        assertFalse(book.use(book.known["WeekAgenda"]!!, 2))
        assertEquals("It was changed meanwhile", book.problem); assertEquals(3, book.known["WeekAgenda"]!!.current); assertFalse(book.busy)
    }

    @Test fun `without the package nothing is offered, and the lines are one list for all cards`() = runBlocking {
        val none = ElementBook { _, _ -> A2uiSessionStore.CallOutcome.Failed("not_found", "function not registered") }
        none.read("WeekAgenda"); assertTrue(none.known.isEmpty())
        var rev = 1
        val book = ElementBook { _, args -> A2uiSessionStore.CallOutcome.Value(about(1, rev, args.str("name")!!)) }
        book.read("WeekAgenda"); book.read("Pantry"); rev = 2
        book.style(book.known["Pantry"]!!, "remove", "s1")
        assertEquals(2, book.known["WeekAgenda"]!!.rev)
    }
}

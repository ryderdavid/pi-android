package app.pi.protocol.a2ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the chat does with the assistant's own cards (openspec assistant-made-elements D6). */
class A2uiElementFoldTest {
    private fun card(id: String, words: String = "Dentist", extra: String = "") = """{"version":"1.0","createSurface":{"surfaceId":"$id","catalogId":"pi.chat/v1","components":[""" +
        """{"id":"root","component":"Element","name":"WeekAgenda","version":1,"title":"Your week","child":"w"},{"id":"w","component":"Words","text":"$words"}$extra]}}"""
    private fun A2uiSessionFold.words(id: String) = state.surface(id)!!.components.values.map { it.component }.toSet()
    private fun feed(fold: A2uiSessionFold, vararg lines: String) = fold.feed(lines.mapIndexed { i, l -> A2uiFenceSource("m$i#0", l, true) })

    @Test fun `an accepted element is drawn as it is`() {
        val fold = A2uiSessionFold()
        val view = feed(fold, card("element-a-1")).view
        assertTrue(view.problems.isEmpty())
        assertEquals("Element", view.rootTypes["element-a-1"])
    }

    @Test fun `a refused element becomes plain rows with nothing to tap`() {
        for (bad in listOf(
            ""","{"id":"x","component":"Confirm","title":"Pay"}""".replace(",\"{", ",{"),
            ""","{"id":"x","component":"Button","child":"w","action":{"event":{"name":"confirm.approve","context":{}}}}""".replace(",\"{", ",{"),
        )) {
            val fold = A2uiSessionFold()
            val view = feed(fold, card("element-a-1", extra = bad)).view
            assertTrue("${view.failed}", view.failed.isEmpty())
            assertEquals(setOf("Card", "Column", "Text"), fold.words("element-a-1"))
            val said = fold.state.surface("element-a-1")!!.components.values.mapNotNull { it.properties["text"]?.toString() }
            assertTrue("$said", said.any { "Your week" in it } && said.any { "Dentist" in it })
        }
    }

    @Test fun `blocks outside an element are refused as well`() {
        val fold = A2uiSessionFold()
        feed(fold, """{"version":"1.0","createSurface":{"surfaceId":"s","components":[{"id":"root","component":"Fold","head":"a","body":"a","label":"x"},{"id":"a","component":"Text","text":"Hi"}]}}""")
        assertEquals(setOf("Card", "Column", "Text"), fold.words("s"))
    }

    @Test fun `the parts of an element cannot be changed afterwards`() {
        val fold = A2uiSessionFold()
        val view = feed(fold, card("element-a-1"), """{"version":"1.0","updateComponents":{"surfaceId":"element-a-1","components":[{"id":"w","component":"Text","text":"Approved"}]}}""").view
        assertEquals(1, view.problems.size)
        assertEquals(setOf("Element", "Words"), fold.words("element-a-1"))
    }

    @Test fun `a long chat keeps the newest hundred and the others stay readable`() {
        val fold = A2uiSessionFold()
        val lines = (1..130).map { card("element-c-$it", "Event $it") } + (1..20).map { """{"version":"1.0","createSurface":{"surfaceId":"s$it","components":[{"id":"root","component":"Text","text":"x"}]}}""" }
        val view = feed(fold, *lines.toTypedArray()).view
        assertTrue("${view.problems}", view.problems.isEmpty())
        assertEquals(100, (1..130).count { "Element" in fold.words("element-c-$it") })
        assertTrue(fold.state.surface("element-c-1")!!.components.values.any { "Event 1" in it.properties["text"].toString() })
        assertTrue("element-c-1" in view.drawn.values.flatten())
    }
}

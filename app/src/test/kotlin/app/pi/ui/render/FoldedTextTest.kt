package app.pi.ui.render

import app.pi.studio.agent.AgentRules
import app.pi.ui.render.FoldedText.Part
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldedTextTest {
    private val card = "```pi-ui\n{\"type\":\"chart\"}\n```"
    private val yes = "```pi-ui\n{\"type\":\"choice\"}\n```"

    @Test fun `the full text is folded under its card, and what follows is not`() {
        assertEquals(listOf(Part("$card\nShort.", "Long.\n\nLonger.")), FoldedText.parts("$card\nShort.\n<!--more-->\n\nLong.\n\nLonger."))
        assertEquals(listOf(Part("$card\nShort.", "Long."), Part("Not confirmed!")), FoldedText.parts("$card\nShort.\n<!-- more -->\nLong.\n<!-- /more -->\nNot confirmed!"))
        assertEquals("a card ends it", listOf(Part("$card\nShort.", "Long."), Part(yes)), FoldedText.parts("$card\nShort.\n<!--more-->\nLong.\n\n$yes"))
    }

    @Test fun `without a card or a mark everything is shown`() {
        for (t in listOf("Plain words.", "$card\nShort.", "", "Read <b>more</b> <!-- a note -->")) assertEquals(listOf(Part(t)), FoldedText.parts(t))
        assertEquals(listOf(Part("Short.\nLong.")), FoldedText.parts("Short.\n<!--more-->\nLong."))
        assertEquals("the short answer stands in the message above", listOf(Part("", "Long.\nLonger.")), FoldedText.parts("\n<!--more-->\nLong.\nLonger."))
        assertEquals("nothing to add", listOf(Part("$card\nShort.")), FoldedText.parts("$card\nShort.\n<!--more-->\n"))
        assertEquals("the mark comes before the card", listOf(Part("Short.\nLong.\n$card")), FoldedText.parts("Short.\n<!--more-->\nLong.\n$card"))
    }

    @Test fun `a mark in code is text`() {
        val code = "```html\n<!--more-->\n```"
        assertEquals(listOf(Part("$card\nShort.\n$code\nEnd.")), FoldedText.parts("$card\nShort.\n$code\nEnd."))
        assertEquals(listOf(Part("$card\nShort.", "$code\nEnd.")), FoldedText.parts("$card\nShort.\n<!--more-->\n$code\nEnd."))
        assertTrue(FoldedText.plain("$card\n$code\n<!--more-->\nEnd.").contains(code))
    }

    @Test fun `while it is written the mark is enough`() {
        assertEquals(listOf(Part("[[element:ab12cd34]]\nShort.", "Lo")), FoldedText.parts("[[element:ab12cd34]]\nShort.\n<!--more-->\nLo", writing = true))
        assertEquals(1, FoldedText.parts("$card\nShort.\n<!--mo", writing = true).size)
    }

    @Test fun `copying takes all of it without the marks`() {
        val all = FoldedText.plain("$card\nShort.\n<!--more-->\nLong.\n<!--/more-->\nEnd.")
        assertEquals("$card\nShort.\nLong.\nEnd.", all)
    }

    @Test fun `in his chat the words under a card know it`() {
        val parts = AgentRules.parts("Hello.\n$card\nShort.\n<!--more-->\nLong.\n<!--/more-->\nWait!\n$yes")
        assertEquals(listOf(false, true, false, false, true), parts.map { it.card })
        assertEquals(listOf(false, false, true, true, false), parts.map { it.under })
        assertEquals("Long.", parts[2].full); assertEquals("Short.\n\nLong.", parts[2].all)
        assertFalse(parts.any { "<!--" in it.text })
        assertEquals(listOf("Hello."), AgentRules.parts("Hello.").map { it.text })
    }

    /** openspec graphics-library D16: the page stands above while the answer that will show it is written. */
    @Test fun theMarkOfAPageIsNeverSeen() {
        for (half in listOf("[[page:", "[[page:jet", "[[page:jet]", "[[page:jet]]")) assertEquals(half, "", FoldedText.parts(half, writing = true).joinToString("") { it.text })
        val part = FoldedText.parts("[[page:jet]]\n<!--more-->\nThe numbers are those of one engine.", writing = true).last()
        assertEquals("The numbers are those of one engine.", part.full); assertEquals("", part.text)
        assertEquals("text that only speaks of it stays", "Write [[page:x]] there", FoldedText.parts("Write [[page:x]] there").single().text)
    }
}

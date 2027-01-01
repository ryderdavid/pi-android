package app.pi.ui.a2ui

import app.pi.ui.a2ui.A2uiSessionStore.CallOutcome
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec graphics-library 2: his thumb on a graphic, and what the Mac says to it. */
class GraphicVerdictsTest {
    private fun says(verdict: String, words: String = "") = CallOutcome.Value(JsonObject(mapOf("verdict" to JsonPrimitive(verdict), "words" to JsonPrimitive(words))))

    @Test fun `phone and Mac call a graphic by the same name`() {
        // The same value stands in pi-remote-daemon/test/graphics-library.test.ts.
        assertEquals("95482e1757145624cdab7d94", GraphicVerdicts.key("<p>two</p>")); assertEquals(GraphicVerdicts.key("<p>two</p>"), GraphicVerdicts.key("\n<p>two</p>\n "))
    }

    @Test fun `a Mac that keeps no verdicts shows no thumbs`() = runBlocking {
        val v = GraphicVerdicts { _, _ -> CallOutcome.Failed("unsupported") }
        v.load("k", null); assertFalse(v.of("k").known)
    }

    @Test fun `it stands as the Mac has it, and is asked once`() = runBlocking {
        val asked = ArrayList<Pair<String, JsonObject>>()
        val v = GraphicVerdicts { name, args -> asked += name to args; says("disliked", "Too much text") }
        val look = Json.parseToJsonElement("""{"dark":true}""") as JsonObject
        v.load("k", look); v.load("k", look)
        v.of("k").let { assertTrue(it.known); assertEquals(false, it.liked); assertEquals("Too much text", it.words) }
        assertEquals(listOf("graphicLoad" to JsonObject(mapOf("key" to JsonPrimitive("k"), "look" to look))), asked)
    }

    @Test fun `a tap shows at once, and is taken back when it was not kept`() = runBlocking {
        var up = true
        val v = GraphicVerdicts { _, args -> if (up) says(args.str("verdict")!!, args.str("words").orEmpty()) else CallOutcome.Failed("io") }
        assertTrue(v.rate("k", true, "The sky is the chart")); assertEquals(true, v.of("k").liked); assertEquals("The sky is the chart", v.of("k").words)
        up = false
        assertFalse(v.rate("k", false)); assertEquals(true, v.of("k").liked); assertEquals("The sky is the chart", v.of("k").words)
        up = true
        assertTrue(v.rate("k", null)); assertNull(v.of("k").liked)
    }

    @Test fun `of two taps the last one counts`() = runBlocking {
        val v = GraphicVerdicts { _, args -> delay(if (args.str("verdict") == "liked") 30 else 1); says(args.str("verdict")!!) }
        listOf(async { v.rate("k", true) }, async { v.rate("k", false) }).awaitAll()
        assertEquals(false, v.of("k").liked)
    }
}

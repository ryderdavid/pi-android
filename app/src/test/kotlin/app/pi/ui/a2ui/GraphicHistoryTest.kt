package app.pi.ui.a2ui

import app.pi.ui.a2ui.A2uiSessionStore.CallOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec redraw-with-note 2.1: the versions of a graphic, as the Mac tells them. */
class GraphicHistoryTest {
    private class Mac { var state = "idle"; val versions = ArrayList<Pair<String, String>>(); var away = false; val asked = ArrayList<String>()
        fun answer(name: String, args: JsonObject): CallOutcome {
            asked += name + (args.str("words")?.let { " $it from ${args.str("from")}" } ?: if ("stop" in args) " stop" else "")
            if (away) return CallOutcome.Failed("io")
            if (name == "graphicPage") return CallOutcome.Value(Json.parseToJsonElement("""{"html":"<p>${args.str("key")}</p>"}"""))
            if (name == "graphicRedraw") state = if ("stop" in args) "idle" else "busy"
            return CallOutcome.Value(Json.parseToJsonElement("""{"state":"$state","versions":[${versions.joinToString(",") { """{"key":"${it.first}","words":"${it.second}"}""" }}]}"""))
        } }
    private fun CoroutineScope.history(mac: Mac) = GraphicHistory("one", "<p>one</p>", this, every = 10) { name, args -> mac.answer(name, args) }

    private fun run(test: suspend CoroutineScope.() -> Unit) = runBlocking { test(); coroutineContext.cancelChildren() }
    /** Long enough for what was begun to be sent, or for some rounds of asking. */
    private suspend fun aWhile() = delay(60)
    private suspend fun until(ok: () -> Boolean) = withTimeout(5000) { while (!ok()) delay(5) }

    @Test fun `an old Mac offers nothing`() = run {
        val h = history(Mac().apply { away = true }); h.load(); h.offer("Too busy")
        assertFalse(h.known); assertEquals(Redraw.None, h.redraw)
    }

    @Test fun `it is redrawn only after his tap, and the new one takes its place`() = run {
        val mac = Mac(); val h = history(mac); h.load()
        h.offer("Too busy"); aWhile(); assertEquals(Redraw.Offered, h.redraw); assertEquals(listOf("graphicVersions"), mac.asked)
        h.again(); aWhile(); assertEquals(Redraw.Busy, h.redraw); assertEquals("graphicRedraw Too busy from one", mac.asked.first { it.startsWith("graphicRedraw") })
        assertEquals(Redraw.Busy, h.redraw); assertEquals("<p>one</p>", h.shown.html)
        mac.versions += "two" to "Too busy"; mac.state = "idle"; until { h.redraw != Redraw.Busy }
        assertEquals("it says so once it can be seen", Redraw.Arriving, h.redraw); h.arrived(); assertEquals(Redraw.Done, h.redraw); assertEquals("<p>two</p>", h.shown.html); assertEquals(1, h.at); assertEquals("two", h.fresh); assertFalse(h.behind)
        h.see(0, null); assertTrue(h.behind); assertEquals("<p>one</p>", h.shown.html)
        // The next one starts from the version he looks at.
        h.again("Bigger"); aWhile(); assertTrue("graphicRedraw Bigger from one" in mac.asked)
    }

    @Test fun `it can be stopped and tried again`() = run {
        val mac = Mac(); val h = history(mac); h.load(); h.offer("x"); h.again(); aWhile()
        h.stop(); aWhile(); assertEquals(Redraw.Stopped, h.redraw); assertEquals("graphicRedraw stop", mac.asked.last())
        h.again(); aWhile(); mac.state = "failed"; until { h.redraw != Redraw.Busy }; assertEquals(Redraw.Failed, h.redraw); assertEquals(1, h.versions.size)
        h.again(); aWhile(); assertEquals(3, mac.asked.count { it == "graphicRedraw x from one" }); assertEquals(Redraw.Busy, h.redraw)
    }

    @Test fun `a lost connection does not end it`() = run {
        val mac = Mac(); val h = history(mac); h.load(); h.offer("x"); h.again(); aWhile()
        mac.away = true; aWhile(); assertEquals(Redraw.Busy, h.redraw)
        mac.away = false; mac.versions += "two" to "x"; mac.state = "idle"; until { h.redraw != Redraw.Busy }; assertEquals(1, h.at)
    }

    @Test fun `another day the newest stands there`() = run {
        val mac = Mac().apply { versions += "two" to "x"; versions += "three" to "y" }; val h = history(mac); h.load()
        assertEquals(2, h.at); assertEquals("<p>three</p>", h.shown.html); assertEquals(Redraw.None, h.redraw); assertEquals(null, h.fresh)
    }
}

package app.pi.ui.a2ui

import app.pi.ui.a2ui.A2uiHandOver.Draft
import app.pi.ui.a2ui.A2uiSessionStore.CallOutcome
import app.pi.ui.components.piDayHours
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec draw-assistant-packages: what the three package cards decide without drawing. */
class PackageCardsTest {
    private fun json(s: String) = Json.parseToJsonElement(s)
    private val encode = { s: String -> java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20") }
    private fun draft(channel: String, to: List<String>, start: String? = null, end: String? = null, around: List<Triple<String, String, String>> = emptyList()) = Draft(
        "d", "p", channel, to, null, "Plumber & tap", "Friday?\nThanks", A2uiHandOver.instant(start), A2uiHandOver.instant(end), "Home",
        around.map { (t, a, b) -> Triple(t, A2uiHandOver.instant(a)!!, A2uiHandOver.instant(b)!!) },
    )

    // ------------------------------------------------------------------ changes to a space

    /** One thread, as in the app; whatever still waits is dropped at the end. */
    private fun live(body: suspend CoroutineScope.() -> Unit) = runBlocking { body(); coroutineContext.cancelChildren() }
    private suspend fun until(what: () -> Boolean) = withTimeout(5000) { while (!what()) delay(2) }

    @Test fun `changes go in order, wait for the connection, and keep their name`() = live {
        val connected = MutableStateFlow(true)
        val sent = mutableListOf<JsonObject>()
        var up = false
        val saves = A2uiSpaceSaves(this, connected, 60_000, 1) { args -> sent += args; if (up) CallOutcome.Value(JsonNull) else CallOutcome.Failed("io") }
        saves.save("s", json("""[{"op":"set","path":"/a","value":1}]"""))
        saves.save("s", json("""{"op":"set","path":"/a","value":2}"""))
        val s = saves.of("s")
        until { s.held }
        assertEquals(2, s.waiting); assertNull(s.savedAt)
        assertFalse(saves.settle("s", 20))
        connected.value = false; up = true; delay(60)
        assertEquals("nothing is sent without a connection", 1, sent.size)
        connected.value = true
        assertTrue(saves.settle("s", 5000))
        assertEquals(0, s.waiting); assertFalse(s.held); assertTrue(s.savedAt != null)
        assertEquals("the first is repeated under its name", sent[0]["from"], sent[1]["from"])
        assertEquals(listOf("1", "2"), sent.drop(1).map { ((it["ops"] as JsonArray)[0] as JsonObject)["value"].toString() })
    }

    @Test fun `what the Mac refuses is told, and a timeout is not a refusal`() = live {
        val answers = ArrayDeque(listOf(CallOutcome.Failed("rejected", "There is nothing at /x."), CallOutcome.Failed("rejected", "timeout"), CallOutcome.Value(JsonNull)))
        val saves = A2uiSpaceSaves(this, MutableStateFlow(true), 30, 1) { answers.removeFirst() }
        val s = saves.of("s")
        saves.save("s", json("""[{"op":"remove","path":"/x"}]""")); saves.settle("s", 5000)
        assertEquals("There is nothing at /x.", s.refused); assertEquals(0, s.waiting)
        saves.save("s", json("""[{"op":"set","path":"/y","value":1}]"""))
        until { s.held }
        assertTrue(saves.settle("s", 5000))
        assertNull(s.refused); assertTrue(answers.isEmpty())
    }

    @Test fun `many changes are sent in parts, and one too large is told`() = live {
        val sizes = mutableListOf<Int>()
        val saves = A2uiSpaceSaves(this, MutableStateFlow(true)) { sizes += it.toString().length; CallOutcome.Value(JsonNull) }
        saves.save("s", json("[" + (1..3).joinToString(",") { """{"op":"set","path":"/n$it","value":"${"x".repeat(2000)}"}""" } + "]")); saves.settle("s", 5000)
        assertEquals(3, sizes.size); assertTrue(sizes.all { it < 4096 })
        saves.save("s", json("""[{"op":"set","path":"/n","value":"${"x".repeat(5000)}"}]""")); saves.settle("s", 5000)
        assertEquals("too large", saves.of("s").refused); assertEquals(3, sizes.size)
    }

    @Test fun `a page gets its data safely, and only its own pictures`() {
        val html = A2uiSpace.document("s", "<p>Hi</p>", json("""{"t":"</script><script>alert(1)</script>"}"""), CanvasColors("#000000", "#FFFFFF", true))
        assertEquals(1, Regex("</script>").findAll(html).count())
        assertEquals("saturn-0a1b.jpg", A2uiSpace.pictureFile("https://space.invalid/pictures/saturn-0a1b.jpg"))
        for (u in listOf("https://space.invalid/pictures/../x.jpg", "https://evil.example/pictures/a.jpg", "https://space.invalid/pictures/a.jpg?q=1", "https://space.invalid/a.jpg", null)) assertNull(u, A2uiSpace.pictureFile(u))
    }

    // ------------------------------------------------------------------ his own app

    @Test fun `a text goes to every number and to nothing else`() {
        val o = A2uiHandOver.outgoing(draft("text", listOf("+1 (555) 010-2030", "5550102031")), encode)!!
        assertEquals("smsto:+15550102030;5550102031", o.data)
        assertEquals("Friday?\nThanks", o.texts["sms_body"])
        assertNull(A2uiHandOver.outgoing(draft("text", listOf("maya@home.example")), encode))
        assertNull(A2uiHandOver.outgoing(draft("fax", listOf("5550102031")), encode))
    }

    @Test fun `an email can't carry more than it shows`() {
        val o = A2uiHandOver.outgoing(draft("email", listOf("lee@home.example")), encode)!!
        assertEquals("mailto:lee%40home.example?subject=Plumber%20%26%20tap&body=Friday%3F%0AThanks", o.data)
        assertNull(A2uiHandOver.outgoing(draft("email", listOf("lee@home.example?bcc=eve@x.example")), encode))
        assertNull(A2uiHandOver.outgoing(draft("email", emptyList()), encode))
    }

    @Test fun `an invitation has its times, and the day has what is already there`() {
        val d = draft(
            "invite", listOf("maya@home.example"), "2027-01-08T08:00:00-07:00", "2027-01-08T10:00:00-07:00",
            listOf(Triple("Call", "2027-01-08T10:30:00-07:00", "2027-01-08T11:15:00-07:00"), Triple("Holiday", "2027-01-08T00:00:00-07:00", "2027-01-09T00:00:00-07:00"), Triple("Other day", "2027-01-09T10:30:00-07:00", "2027-01-09T11:15:00-07:00")),
        )
        val o = A2uiHandOver.outgoing(d, encode)!!
        assertEquals(7_200_000L, o.times["endTime"]!! - o.times["beginTime"]!!)
        val day = A2uiHandOver.day(d, ZoneId.of("America/Phoenix"), "Home")
        assertEquals(listOf("Plumber & tap", "Call"), day.map { it.title })
        assertEquals(listOf(8f, 10f, 10.5f, 11.25f), day.flatMap { listOf(it.from, it.to) })
        assertEquals(7 to 13, piDayHours(day))
        assertNull(A2uiHandOver.outgoing(d.copy(end = null), encode))
    }

    // ------------------------------------------------------------------ a watch

    @Test fun `a fall is good news only when lower is better`() {
        fun view(better: String, vararg v: Int) = A2uiWatching.view(json("""{"title":"T","unit":"$","better":"$better","runs":[${v.joinToString { """{"at":"2026-12-20T07:30:00Z","value":$it}""" }}]}"""))!!
        assertTrue(view("lower", 267, 249, 213).best); assertEquals(249.0, view("lower", 267, 249, 213).before!!, 0.0)
        assertFalse(view("higher", 267, 249, 213).best); assertFalse(view("lower", 267, 213, 249).best); assertFalse(view("lower", 267, 267).best); assertFalse(view("lower", 267).best)
        assertNull(A2uiWatching.view(JsonPrimitive("x")))
        assertEquals("18.5 °C", A2uiWatching.amount(18.5, "°C")); assertEquals("$213", A2uiWatching.amount(213.0, "$"))
    }

    @Test fun `past checks are read, and an older package has none`() {
        val v = A2uiWatching.view(json("""{"title":"T","checking":"soon","runs":[],"past":[{"at":"2026-12-26T12:00:00Z","value":249,"changed":true,"summary":"Down"},{"at":"2026-12-25T12:00:00Z","failed":true,"summary":"it gave no result"},{"at":"bad"},{"at":"2026-12-24T12:00:00Z","value":267,"started":true}]}"""))!!
        assertEquals("soon", v.checking)
        assertEquals(listOf(Triple(249.0, true, false), Triple(null, false, true), Triple(267.0, false, false)), v.past!!.map { Triple(it.value, it.changed, it.failed) })
        assertTrue(v.past!!.last().started)
        assertNull(A2uiWatching.view(json("""{"title":"T"}"""))!!.past)
    }
}

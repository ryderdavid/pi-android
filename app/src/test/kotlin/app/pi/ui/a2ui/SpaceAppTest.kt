package app.pi.ui.a2ui

import app.pi.ui.a2ui.A2uiSessionStore.CallOutcome
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec spaces-in-the-timeline: what a space decides without drawing. */
class SpaceAppTest {
    private fun json(s: String) = Json.parseToJsonElement(s)
    private val folder: File = Files.createTempDirectory("spaces").toFile()
    @After fun clean() { folder.deleteRecursively() }

    /** One thread, as in the app; whatever still waits is dropped at the end. */
    private fun live(body: suspend CoroutineScope.() -> Unit) = runBlocking { body(); coroutineContext.cancelChildren() }
    private suspend fun until(what: () -> Boolean) = withTimeout(5000) { while (!what()) delay(2) }

    /** The Mac: it holds the data, and counts a change that arrives twice once. */
    private inner class Mac(var data: JsonElement = json("""{"list":[{"id":"a","done":false}]}""")) {
        var rev = 1
        var up = true
        var html = "<p>1</p>"
        val taken = mutableListOf<String>()
        val calls = mutableListOf<String>()
        var beforeAnswer: suspend (String) -> Unit = {}
        suspend fun call(name: String, args: JsonObject): CallOutcome {
            calls += name
            if (!up) return CallOutcome.Failed("io")
            if (name == "spaceSave" && args.str("from")!! !in taken) { taken += args.str("from")!!; data = A2uiSpaceOps.apply(data, args["ops"]!!)!!; rev++ }
            val answer = JsonObject(mapOf("rev" to JsonPrimitive(rev), "data" to data) + if (name == "spaceLoad") mapOf("html" to JsonPrimitive(html)) else emptyMap())
            beforeAnswer(name)
            return CallOutcome.Value(answer)
        }
    }
    private fun CoroutineScope.apps(mac: Mac, connected: MutableStateFlow<Boolean> = MutableStateFlow(true)): A2uiSpaceApps {
        lateinit var apps: A2uiSpaceApps
        val saves = A2uiSpaceSaves(this, connected, 20, 1, A2uiSpaceWaiting(folder), { s, v -> apps.of(s).settled(v) }) { mac.call("spaceSave", it) }
        apps = A2uiSpaceApps(this, saves, now = { 0L }) { name, args -> mac.call(name, args) }
        return apps
    }
    private val tick = """[{"op":"set","path":"/list/id=a/done","value":true}]"""

    @Test fun `a change of the owner's does not load the page again`() = live {
        val mac = Mac(); val app = apps(mac).of("s-1")
        app.refresh(); until { app.html != null }
        assertEquals(1, app.version)
        app.changed(json(tick)); app.changed(json("""{"op":"add","path":"/list/-","value":{"id":"b"}}"""))
        assertEquals("the copy has it at once", json("""{"list":[{"id":"a","done":true},{"id":"b"}]}"""), app.data)
        until { app.saving.waiting == 0 }
        assertEquals(mac.data, app.data); assertEquals(1, app.version)
    }

    @Test fun `what the agent changed meanwhile is shown`() = live {
        val mac = Mac(); val app = apps(mac).of("s-1")
        app.refresh(); until { app.html != null }
        mac.data = json("""{"list":[{"id":"a","done":false},{"id":"new"}]}"""); mac.rev = 7
        app.changed(json(tick)); until { app.saving.waiting == 0 }
        assertEquals(2, app.version); assertEquals(json("""{"list":[{"id":"a","done":true},{"id":"new"}]}"""), app.data)
        // A card with a later revision than the last answer asks again; an older one doesn't.
        val asked = mac.calls.size
        app.expect(8); delay(20); assertEquals(asked, mac.calls.size)
        mac.html = "<p>2</p>"; app.expect(9); until { app.html == "<p>2</p>" }
        assertEquals(3, app.version)
    }

    @Test fun `an answer that a change overtook is thrown away`() = live {
        val mac = Mac(); val app = apps(mac).of("s-1")
        app.refresh(); until { app.html != null }
        var once = true
        mac.beforeAnswer = { if (it == "spaceLoad" && once) { once = false; app.changed(json(tick)) } }
        app.refresh(force = true); until { mac.calls.count { it == "spaceLoad" } == 3 }; delay(20)
        assertEquals("the tick never went back", 1, app.version); assertEquals(mac.data, app.data)
    }

    @Test fun `a change on its way while the page was replaced is drawn`() = live {
        val mac = Mac(); val app = apps(mac).of("s-1")
        app.refresh(); until { app.html != null }
        app.changed(json(tick), from = 0)
        assertEquals(2, app.version)
    }

    @Test fun `waiting changes survive a restart, go first, and count once`() {
        val mac = Mac()
        live {
            val app = apps(mac).of("s-1"); app.refresh(); until { app.html != null }
            mac.up = false
            app.changed(json(tick)); app.changed(json("""[{"op":"add","path":"/list/-","value":{"id":"b"}}]"""))
            until { app.saving.held }
            // The first one arrived, and only its answer was lost.
            mac.up = true
            A2uiSpaceWaiting(folder).of("s-1").first().let { mac.call("spaceSave", it) }
        }
        live {
            val app = apps(mac).of("s-1")
            assertEquals(2, app.saving.waiting)
            app.refresh(); until { app.html != null }
            assertEquals(json("""{"list":[{"id":"a","done":true},{"id":"b"}]}"""), app.data)
            assertEquals(2, mac.taken.size); assertEquals(0, app.saving.waiting)
        }
        assertTrue(A2uiSpaceWaiting(folder).of("s-1").isEmpty())
        val odd = A2uiSpaceWaiting(folder); odd.add("../x", JsonObject(mapOf("from" to JsonPrimitive("f"))))
        assertTrue("no other folder is touched", odd.of("../x").isEmpty())
    }

    @Test fun `without the Mac it says so, and shows the page when the changes got through`() = live {
        val mac = Mac(); mac.up = false
        val app = apps(mac).of("s-1")
        app.refresh(); until { app.problem != null }
        assertNull(app.html)
        app.changed(json("""[{"op":"set","path":"/x","value":1}]""")); until { app.saving.held }
        mac.up = true
        until { app.html != null }
        assertNull(app.problem); assertEquals(mac.data, app.data)
    }

    @Test fun `one place has the page, the full screen first`() = live {
        val app = apps(Mac()).of("s-1")
        val upper = A2uiSpacePlace(); val lower = A2uiSpacePlace(); val screen = A2uiSpacePlace()
        app.enter(lower, 900f); app.enter(upper, 100f)
        assertSame(lower, app.host)
        app.take(upper); assertSame(upper, app.host)
        app.enter(screen, Float.MAX_VALUE); assertSame(screen, app.host)
        val late = A2uiSpacePlace(); app.enter(late, 1500f); assertSame("a card can't take it from the full screen", screen, app.host)
        app.leave(screen); app.leave(late); assertSame("back to where it was", upper, app.host)
        app.leave(upper); assertSame(lower, app.host)
        app.leave(lower); assertNull(app.host)
    }

    @Test fun `changes are applied as pi-spaces does`() {
        val d = json("""{"a":[1,2,{"id":7,"n":0}],"o":{"x/y":1}}""")
        fun after(ops: String) = A2uiSpaceOps.apply(d, json(ops))
        assertEquals(json("""{"a":[0,1,2,{"id":7,"n":0}],"o":{"x/y":1}}"""), after("""{"op":"add","path":"/a/0","value":0}"""))
        assertEquals(json("""{"a":[1,2,{"id":7,"n":0},3],"o":{"x/y":1}}"""), after("""{"op":"add","path":"/a","value":3}"""))
        assertEquals(json("""{"a":[1,2,{"id":7,"n":5}],"o":{}}"""), after("""[{"op":"set","path":"/a/id=7/n","value":5},{"op":"remove","path":"/o/x~1y"}]"""))
        assertEquals(json("[]"), after("""{"op":"set","path":"","value":[]}"""))
        for (bad in listOf("""{"op":"set","path":"/a/9","value":1}""", """{"op":"set","path":"/q/r","value":1}""", """{"op":"remove","path":"/a/id=8"}""", """{"op":"set","path":"a","value":1}""")) assertNull(bad, after(bad))
    }

    @Test fun `a page that measures itself by the window is recognised`() {
        for (y in listOf("min-height:100vh", "height: 50dvh;", "calc(100svh - 4px)")) assertTrue(y, A2uiSpaceApp.VIEWPORT.containsMatchIn(y))
        for (n in listOf("width:100vw", "4 vhs", "height:100%")) assertTrue(n, !A2uiSpaceApp.VIEWPORT.containsMatchIn(n))
        assertEquals(12, A2uiSpace.revision("space-list-86ae-12")); assertEquals(0, A2uiSpace.revision("space"))
    }

    // ------------------------------------------------------------------ openspec space-screen-glass

    @Test fun `the note says what the answer to his wish is`() {
        val old = SpaceSaid("m1", "Here is your list.")
        assertEquals(SpaceNote.Working, SpaceNote.of("m1", began = false, busy = false, old))
        assertEquals(SpaceNote.Working, SpaceNote.of("m1", began = true, busy = true, SpaceSaid("m2", "Let me look.")))
        assertNull("stopped without an answer", SpaceNote.of("m1", began = true, busy = false, old))
        fun said(text: String, asks: Boolean = false) = SpaceNote.of("m1", began = true, busy = false, SpaceSaid("m2", text, asks))
        assertEquals(SpaceNote.Said("Added two things. See the list."), said("**Added** two things.\n\n- See [the list](https://x.example).\n\n```a2ui\n{\"components\":[{\"component\":\"Space\"}]}\n```\n[[space:a-0a1b]]"))
        assertEquals(SpaceNote.InChat, said("Which one?\n```pi-ui\n{\"type\":\"choice\"}\n```"))
        assertEquals(SpaceNote.InChat, SpaceNote.of("m1", began = true, busy = true, SpaceSaid("m2", "Shall I?", asks = true)))
        assertNull("only the space again", said("```a2ui\n{\"component\":\"Space\"}\n```"))
        assertTrue(spaceMessage(" Add milk ", "List", "list-0a1b").let { it.startsWith("Add milk\n\n") && "list-0a1b" in it })
    }

    @Test fun `the page's colour is read, and nothing else is`() {
        assertEquals(0x07090F, A2uiSpace.colour("rgb(7, 9, 15)")); assertEquals(0xFFFFFF, A2uiSpace.colour("rgba(255, 255, 255, 0.5)"))
        for (bad in listOf("", "transparent", "rgb(300, 0, 0)", "red", "rgb(1, 2, 3);x")) assertNull(bad, A2uiSpace.colour(bad))
        for (y in listOf("position:fixed", "position: sticky;")) assertTrue(A2uiSpaceApp.FIXED.containsMatchIn(y))
    }

    @Test fun `glass is only given up when most frames are slow`() {
        val pace = app.pi.ui.components.PiGlassPace
        assertTrue(pace.tooSlow(List(48) { 30f })); assertTrue(!pace.tooSlow(List(20) { 90f })); assertTrue(!pace.tooSlow(List(40) { 9f } + List(20) { 80f }))
    }

    @Test fun `a page in an answer asks the Mac for nothing, and is the same page in every place`() = live {
        val mac = Mac(); val apps = apps(mac); val html = """<img src="pictures/trout-0a1b2c3d.jpg"><p>1</p>"""
        val app = apps.page(html)
        app.refresh(); app.refresh(force = true); delay(20)
        assertEquals(html, app.html); assertEquals(0, app.version); assertTrue(mac.calls.isEmpty())
        assertSame(app, apps.page(html)); assertSame("the full screen finds it by its name", app, apps.of(app.space))
        assertTrue(A2uiPage.isKey(app.space)); assertTrue(!A2uiPage.isKey("page-1")); assertTrue(apps.page("$html<p>2</p>") !== app); assertSame("an empty end makes no other page", app, apps.page("$html "))
        assertEquals(listOf("trout-0a1b2c3d.jpg"), A2uiPage.pictures(html + html)); assertEquals("still being written", emptyList<String>(), A2uiPage.pictures("<img src=\"pictures/trout-0a1b"))
        val doc = A2uiPage.document(html, CanvasColors("#000000", "#ffffff", true, "--ground:#010203"), "<style>:root{--ground:#fff}</style>")
        assertTrue(doc.contains("class=\"dark\"")); assertTrue("the theme stands after the kit", doc.indexOf("--ground:#010203") > doc.indexOf("--ground:#fff"))
    }

    @Test fun `a page that is being drawn becomes the page of the answer`() = live {
        val mac = Mac(); val apps = apps(mac); val whole = "<svg><rect/><circle/></svg><script>1</script>"
        val app = apps.growing("call-1", "<svg><rect/>"); assertSame(app, apps.growing("call-1", "<svg>")); assertTrue(!app.grows)
        app.grow("<svg><rect/>", false); app.grow("<svg><rect/><circle/></svg>", false); assertTrue(app.grows); assertEquals("<svg><rect/><circle/></svg>", app.html); assertEquals("it is not loaded again", 0, app.version)
        app.grow(whole, true); apps.grown(app, whole)
        assertSame("the answer goes on with it", app, apps.page(whole)); assertSame("and so does the full screen", app, apps.of(app.space)); assertEquals(0, app.version); assertTrue(mac.calls.isEmpty())
        val other = apps.growing("call-2", "<style>.a{}</style><svg><rect/>"); other.grow("<style>.a{}</style><svg><rect/>", false); other.grow("<div><svg viewBox=\"0 0 3 3\"><path/></svg>", false); assertEquals("another designer began anew", 1, other.version)
        assertTrue("nothing runs, so nothing is taken over", !app.handOver(A2uiSpacePlace()))
    }

    @Test fun `an answer that begins with its page gives the page and its text apart`() {
        assertEquals("<svg/>\n<p>1</p>" to "<!--more-->\nMore.", A2uiPage.leading("\n```page\n<svg/>\n<p>1</p>\n```\n<!--more-->\nMore."))
        assertEquals("<svg/>" to "", A2uiPage.leading("```page\n<svg/>\n```")); assertEquals("still being written", null, A2uiPage.leading("```page\n<svg/>\n"))
        assertEquals("words come first", null, A2uiPage.leading("So:\n```page\n<svg/>\n```")); assertEquals(null, A2uiPage.leading("Plain words."))
    }
}

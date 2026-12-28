package app.pi.protocol.a2ui

import dev.ynagai.a2ui.core.protocol.CreateSurfaceMessage
import dev.ynagai.a2ui.core.protocol.DataBinding
import dev.ynagai.a2ui.core.protocol.DeleteSurfaceMessage
import dev.ynagai.a2ui.core.protocol.UpdateComponentsMessage
import dev.ynagai.a2ui.core.protocol.UpdateDataModelMessage
import dev.ynagai.a2ui.core.surface.JsonPointer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class A2uiSessionFoldTest {
    private val create = """{"version":"1.0","createSurface":{"surfaceId":"trip","catalogId":"pi.chat/v1","dataModel":{"trip":{"guests":2}}}}"""
    private val comps = """{"version":"1.0","updateComponents":{"surfaceId":"trip","components":[{"id":"root","component":"Column","children":["name","go"]},{"id":"name","component":"TextField","label":"Name","value":{"@path":"/trip/name"},"@checks":[{"condition":{"@call":"required","args":{"value":{"@path":"/trip/name"}}},"message":"Name is required"}]},{"id":"go","component":"Button","child":"goLabel","action":{"event":{"name":"trip.submit","context":{"name":{"@path":"/trip/name"}}}}},{"id":"goLabel","component":"Text","text":"Send"}]}}"""

    private fun fold(vararg fences: A2uiFenceSource) = A2uiSessionFold().also { it.feed(fences.toList()) }

    @Test fun `current v1_0 spelling is normalised for the pinned renderer`() {
        val line = A2uiWire.parse(comps) as A2uiWire.Line.Message
        val msg = line.message as UpdateComponentsMessage
        val field = msg.components.first { it.id == "name" }
        assertEquals(JsonPrimitive("/trip/name"), field.properties["value"]!!.jsonObject["path"])
        assertTrue("@checks is read as checks", "checks" in field.properties)
        val cond = field.properties["checks"].toString()
        assertTrue(cond.contains("\"call\":\"required\""))
    }

    @Test fun `draft version and pi dot notation are accepted`() {
        val line = A2uiWire.parse("""{"version":"v1.0","updateComponents":{"surfaceId":"s","components":[{"id":"root","component":"pi.Card"}]}}""")
        val msg = (line as A2uiWire.Line.Message).message as UpdateComponentsMessage
        assertEquals("Card", msg.components.single().component)
    }

    private fun part(json: String) = ((A2uiWire.parse("""{"version":"1.0","updateComponents":{"surfaceId":"s","components":[$json]}}""") as A2uiWire.Line.Message)
        .message as UpdateComponentsMessage).components.single().properties
    private fun name(action: Any?) = (action as JsonObject)["event"]!!.jsonObject["name"]!!.jsonPrimitive.content

    @Test fun `actions that a card has in a group are lifted, and nothing else is made up`() {
        val watch = part("""{"id":"root","component":"Watch","title":"Rates","watch":{"start":{"event":{"name":"watch.start","context":{"a":1}}},"decline":{}}}""")
        assertEquals("watch.start", name(watch["start"]))
        assertEquals("""{"a":1}""", watch["start"]!!.jsonObject["event"]!!.jsonObject["context"].toString())
        assertEquals("watch.decline", name(watch["decline"]))
        assertFalse("a button that was left out stays out", "stop" in watch)
        // What is right already, and a part whose own words happen to be the same, stay as they are.
        val right = """{"id":"root","component":"Watch","start":{"event":{"name":"mine"}},"watch":{"start":{"event":{"name":"other"}}}}"""
        assertEquals("mine", name(part(right)["start"]))
        assertFalse("act" in part("""{"id":"root","component":"Text","text":"x"}"""))
        assertEquals("mail.act", name(part("""{"id":"root","component":"MailReview","items":[]}""")["act"]))
    }

    @Test fun `missing version is malformed`() {
        assertTrue(A2uiWire.parse("""{"createSurface":{"surfaceId":"x"}}""") is A2uiWire.Line.Malformed)
        assertTrue(A2uiWire.parse("not json") is A2uiWire.Line.Malformed)
        assertTrue(A2uiWire.parse("[1,2]") is A2uiWire.Line.Malformed)
    }

    @Test fun `splitter reads JSONL and pretty printed objects and holds a streaming tail`() {
        val body = "$create\n{\n  \"version\": \"1.0\",\n  \"deleteSurface\": {\"surfaceId\": \"trip\"}\n}\n{\"version\":\"1.0\",\"upd"
        assertEquals(2, A2uiWire.split(body, complete = false).size)
        assertEquals(3, A2uiWire.split(body, complete = true).size)
        // Braces inside strings do not count.
        assertEquals(1, A2uiWire.split("""{"a":"}{"}""", complete = false).size)
    }

    @Test fun `a fence creates and draws its surface`() {
        val f = fold(A2uiFenceSource("m1#0", "$create\n$comps", closed = true))
        val view = f.view()
        assertEquals("m1#0", view.owners["trip"])
        assertEquals(listOf("trip"), view.drawn["m1#0"])
        assertTrue(view.problems.isEmpty())
        assertEquals("Column", view.rootTypes["trip"])
        val surface = f.state.surface("trip")!!
        assertEquals(4, surface.components.size)
        assertEquals(PiChatCatalog.ID, surface.catalogId)
    }

    @Test fun `streaming applies each complete line once and never re-applies`() {
        val fold = A2uiSessionFold()
        val d1 = fold.feed(listOf(A2uiFenceSource("m1#0", create.dropLast(5), closed = false)))
        assertEquals(0, d1.messages.size)
        val d2 = fold.feed(listOf(A2uiFenceSource("m1#0", "$create\n", closed = false)))
        assertEquals(1, d2.messages.size)
        assertTrue(d2.messages.single() is CreateSurfaceMessage)
        assertFalse(d2.reset)
        val d3 = fold.feed(listOf(A2uiFenceSource("m1#0", "$create\n$comps", closed = false)))
        assertEquals(1, d3.messages.size)
        val d4 = fold.feed(listOf(A2uiFenceSource("m1#0", "$create\n$comps", closed = true)))
        assertEquals(0, d4.messages.size)
        assertFalse(d4.reset)
    }

    @Test fun `a missing createSurface catalog defaults to pi_chat`() {
        val f = fold(A2uiFenceSource("a#0", """{"version":"1.0","createSurface":{"surfaceId":"s"}}""", true))
        assertEquals(PiChatCatalog.ID, f.state.surface("s")!!.catalogId)
    }

    @Test fun `a later answer updates the surface in its original row and draws nothing itself`() {
        val update = """{"version":"1.0","updateDataModel":{"surfaceId":"trip","path":"/trip/guests","value":5}}"""
        val f = fold(
            A2uiFenceSource("m1#0", "$create\n$comps", true),
            A2uiFenceSource("m2#0", update, true),
        )
        val view = f.view()
        assertEquals("m1#0", view.owners["trip"])
        assertNull(view.drawn["m2#0"])
        assertEquals(1, view.remoteRevisions["trip"])
        assertEquals(5, f.state.surface("trip")!!.dataModel.jsonObject["trip"]!!.jsonObject["guests"]!!.jsonPrimitive.content.toInt())
    }

    @Test fun `unknown component fails the surface and records the problem`() {
        val bad = """{"version":"1.0","updateComponents":{"surfaceId":"trip","components":[{"id":"root","component":"Marquee"}]}}"""
        val fold = A2uiSessionFold()
        val delta = fold.feed(listOf(A2uiFenceSource("m1#0", "$create\n$bad", true)))
        assertEquals(A2uiProblem.Kind.UnknownComponent, fold.view().failed["trip"]!!.kind)
        assertEquals(1, delta.newProblems.size)
        assertEquals("trip", delta.newProblems.single().second.surfaceId)
    }

    @Test fun `a valid resent surface replaces the failed one in the same row`() {
        val bad = """{"version":"1.0","updateComponents":{"surfaceId":"trip","components":[{"id":"root","component":"Marquee"}]}}"""
        val fold = A2uiSessionFold()
        fold.feed(listOf(A2uiFenceSource("m1#0", "$create\n$bad", true)))
        val delta = fold.feed(
            listOf(
                A2uiFenceSource("m1#0", "$create\n$bad", true),
                A2uiFenceSource("m2#0", "$create\n$comps", true),
            ),
        )
        assertTrue(delta.messages.first() is DeleteSurfaceMessage)
        assertNull(fold.view().failed["trip"])
        assertEquals("m1#0", fold.view().owners["trip"])
        assertEquals("Column", fold.view().rootTypes["trip"])
    }

    @Test fun `update for an unknown surface is an error`() {
        val f = fold(A2uiFenceSource("m1#0", """{"version":"1.0","updateDataModel":{"surfaceId":"ghost","value":{}}}""", true))
        assertEquals(A2uiProblem.Kind.UnknownSurface, f.view().problems["m1#0"]!!.single().kind)
    }

    @Test fun `creating a live surface twice is an error`() {
        val f = fold(A2uiFenceSource("m1#0", "$create\n$create", true))
        assertEquals(A2uiProblem.Kind.SurfaceExists, f.view().problems["m1#0"]!!.single().kind)
    }

    @Test fun `a space may be shown again as it is`() {
        fun show(root: String) = """{"version":"1.0","createSurface":{"surfaceId":"space-a-1","catalogId":"${PiChatCatalog.ID}","components":[{"id":"root","component":"$root","title":"A","space":"a"}]}}"""
        val f = fold(A2uiFenceSource("m1#0", show("Space"), true), A2uiFenceSource("m2#0", show("Space"), true), A2uiFenceSource("m3#0", show("Canvas"), true))
        assertEquals(listOf("space-a-1"), f.view().drawn["m1#0"]); assertEquals(listOf("space-a-1"), f.view().drawn["m2#0"])
        assertNull(f.view().problems["m2#0"])
        assertEquals("anything else is still an error", A2uiProblem.Kind.SurfaceExists, f.view().problems["m3#0"]!!.single().kind)
    }

    @Test fun `unknown catalog is refused`() {
        val f = fold(A2uiFenceSource("m1#0", """{"version":"1.0","createSurface":{"surfaceId":"s","catalogId":"evil/v9"}}""", true))
        assertEquals(A2uiProblem.Kind.UnknownCatalog, f.view().problems["m1#0"]!!.single().kind)
        assertNull(f.state.surface("s"))
    }

    @Test fun `basic catalog surfaces refuse pi components`() {
        val custom = PiChatCatalog.CUSTOM.firstOrNull()?.name ?: return
        val body = """{"version":"1.0","createSurface":{"surfaceId":"s","catalogId":"${PiChatCatalog.BASIC_ID}","components":[{"id":"root","component":"$custom"}]}}"""
        val f = fold(A2uiFenceSource("m1#0", body, true))
        assertEquals(A2uiProblem.Kind.UnknownComponent, f.view().failed["s"]!!.kind)
    }

    @Test fun `limits clip components fences and live surfaces`() {
        val limits = A2uiLimits(maxFenceBytes = 600, maxComponentsPerSurface = 3, maxLiveSurfaces = 2)
        val fold = A2uiSessionFold(limits)
        val many = (1..5).joinToString(",") { """{"id":"t$it","component":"Text","text":"x"}""" }
        val body = """{"version":"1.0","createSurface":{"surfaceId":"a","components":[$many]}}"""
        fold.feed(listOf(A2uiFenceSource("m#0", body, true)))
        assertEquals(3, fold.state.surface("a")!!.components.size)
        assertEquals(A2uiProblem.Kind.Limit, fold.view().problems["m#0"]!!.single().kind)

        val fold2 = A2uiSessionFold(limits)
        val three = (1..3).joinToString("\n") { """{"version":"1.0","createSurface":{"surfaceId":"s$it"}}""" }
        fold2.feed(listOf(A2uiFenceSource("m#0", three, true)))
        assertEquals(2, fold2.state.surfaces.size)
        assertTrue(fold2.view().problems["m#0"]!!.any { it.kind == A2uiProblem.Kind.Limit })

        val fold3 = A2uiSessionFold(limits)
        val big = """{"version":"1.0","createSurface":{"surfaceId":"b"}}""" + "\n" + "x".repeat(2000)
        fold3.feed(listOf(A2uiFenceSource("m#0", big, true)))
        assertTrue(fold3.view().problems["m#0"]!!.any { it.kind == A2uiProblem.Kind.Limit && it.detail.contains("KiB") })
        assertTrue(fold3.state.surface("b") != null)
    }

    @Test fun `a branch switch resets the fold`() {
        val fold = A2uiSessionFold()
        fold.feed(listOf(A2uiFenceSource("m1#0", "$create\n$comps", true)))
        val delta = fold.feed(listOf(A2uiFenceSource("other#0", create, true)))
        assertTrue(delta.reset)
        assertEquals("other#0", delta.view.owners["trip"])
        assertEquals(0, fold.state.surface("trip")!!.components.size)
    }

    @Test fun `delete is recorded so Change can be hidden`() {
        val f = fold(A2uiFenceSource("m1#0", "$create\n" + """{"version":"1.0","deleteSurface":{"surfaceId":"trip"}}""", true))
        assertTrue("trip" in f.view().deleted)
        assertNull(f.state.surface("trip"))
    }

    @Test fun `data model writes through bindings resolve`() {
        val f = fold(A2uiFenceSource("m1#0", "$create\n$comps", true))
        val surface = f.state.surface("trip")!!
        val written = surface.withDataModel(JsonPointer.parse("/trip/name"), JsonPrimitive("Ada"))
        assertEquals("Ada", written.read(JsonPointer.parse("/trip/name"), dev.ynagai.a2ui.core.surface.EvaluationScope.Root)!!.jsonPrimitive.content)
        val button = surface.components["go"]!!
        assertTrue(button.properties["action"].toString().contains("\"path\":\"/trip/name\""))
        assertTrue(DataBinding("/x").path == "/x")
    }

    @Test fun `fence scan finds closed and streaming a2ui fences only`() {
        val md = "Intro\n```pi-ui\n{}\n```\n```a2ui\n$create\n```\nMore\n````a2ui\n$comps\n"
        val fences = A2uiFenceScan.scan(md)
        assertEquals(2, fences.size)
        assertTrue(fences[0].closed)
        assertFalse(fences[1].closed)
        assertEquals(listOf("trip"), A2uiFenceScan.createdSurfaceIds(fences[0].body))
        assertTrue(A2uiFenceScan.scan("no fences").isEmpty())
    }

    @Test fun `utf8 clipping never splits a character`() {
        val s = "a\u00e9\uD83D\uDE00b"
        assertEquals(8, A2uiSessionFold.utf8Length(s))
        assertEquals("a\u00e9", A2uiSessionFold.clipUtf8(s, 5))
        assertEquals("a\u00e9\uD83D\uDE00", A2uiSessionFold.clipUtf8(s, 7))
    }

    @Test fun `update data model message is forwarded verbatim`() {
        val fold = A2uiSessionFold()
        fold.feed(listOf(A2uiFenceSource("m#0", create, true)))
        val d = fold.feed(
            listOf(
                A2uiFenceSource("m#0", create, true),
                A2uiFenceSource("n#0", """{"version":"1.0","updateDataModel":{"surfaceId":"trip","path":"/final","value":true}}""", true),
            ),
        )
        val msg = d.messages.single() as UpdateDataModelMessage
        assertEquals("/final", msg.path)
        assertTrue(isFinal(fold.state.surface("trip")!!.dataModel))
        assertFalse(isFinal(JsonObject(emptyMap())))
    }
}

package app.pi.protocol.a2ui

import app.pi.protocol.AssistantText
import app.pi.protocol.HookMessage
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class A2uiPoliciesTest {
    private fun receiptDetails(id: String, surface: String, supersedes: String? = null, summary: String = "Picked Tue") = buildJsonObject {
        put("id", id)
        put("name", "slot.book")
        put("surfaceId", surface)
        put("sourceComponentId", "book")
        put("summary", summary)
        supersedes?.let { put("supersedes", it) }
        put("context", buildJsonObject { put("slot", "tue-1030") })
    }

    @Test fun `D13 only exact tool-result URLs load without a tap`() {
        val urls = setOf("https://img.example.com/a.jpg")
        assertTrue(A2uiOutbound.autoLoads("https://img.example.com/a.jpg", urls))
        assertFalse(A2uiOutbound.autoLoads("https://img.example.com/a.jpg?q=secret", urls))
        assertFalse(A2uiOutbound.autoLoads("https://attacker.example/?q=private", urls))
        assertFalse("http never loads by itself", A2uiOutbound.autoLoads("http://img.example.com/a.jpg", setOf("http://img.example.com/a.jpg")))
        assertEquals("attacker.example", A2uiOutbound.host("https://attacker.example/?q=x"))
        assertNull(A2uiOutbound.host("javascript:alert(1)"))
    }

    @Test fun `tool output URLs are indexed, assistant text URLs are not`() {
        val index = A2uiTranscriptIndex()
        val items = listOf(
            ToolCall("t1", 0, "c1", "knowledge_search", status = ToolStatus.Success,
                output = """{"items":[{"thumb":"https://cdn.example.com/x.png","citation":"https://site.example/a"}]}"""),
            AssistantText("a1", 1, "See https://not-a-tool.example/y.png\n```a2ui\n{\"version\":\"1.0\",\"createSurface\":{\"surfaceId\":\"s\"}}\n```"),
        )
        val p = index.project(items)
        assertTrue("https://cdn.example.com/x.png" in p.toolUrls)
        assertTrue("https://site.example/a" in p.toolUrls)
        assertFalse("https://not-a-tool.example/y.png" in p.toolUrls)
        assertEquals(listOf("a1#0"), p.fences.map { it.key })
        assertEquals(listOf("a1#0"), p.fencesByItem["a1"]!!.map { it.key })
    }

    @Test fun `receipts resolve answers and superseding`() {
        val index = A2uiTranscriptIndex()
        val items = listOf(
            HookMessage("h1", 0, A2uiActions.ACTION_TYPE, "A2UI action: {}", receiptDetails("r1", "slots")),
            HookMessage("h2", 1, A2uiActions.ACTION_TYPE, "A2UI action: {}", receiptDetails("r2", "slots", supersedes = "r1", summary = "Picked Wed")),
            HookMessage("h3", 2, "other", "x", null),
        )
        val book = index.project(items).receipts
        assertEquals(2, book.receipts.size)
        assertEquals(setOf("r1"), book.superseded)
        assertEquals("Picked Wed", book.answered["slots"]!!.summary)
        assertTrue(book.isAnswered("slots"))
        assertFalse(book.isAnswered("other"))
    }

    @Test fun `a receipt without an id is not a receipt`() {
        assertNull(A2uiActions.receipt("k", JsonObject(mapOf("name" to JsonPrimitive("x")))))
        assertNotNull(A2uiActions.receipt("k", receiptDetails("r", "s")))
    }

    @Test fun `outgoing actions carry only declared context and respect limits`() {
        val ok = A2uiActions.Outgoing(
            name = "trip.submit", surfaceId = "trip", sourceComponentId = "go",
            context = buildJsonObject { put("name", "Ada") }, userMessage = null,
            summary = "Sent Ada", supersedes = "r1", steer = false, timestamp = "2026-12-17T00:00:00Z",
        )
        assertNull(ok.violation())
        val args = ok.commandArgs()
        assertEquals(JsonPrimitive("r1"), args["supersedes"])
        assertEquals(setOf("name", "surfaceId", "sourceComponentId", "context", "summary", "supersedes", "steer", "timestamp"), args.keys)
        val huge = ok.copy(context = buildJsonObject { put("blob", "x".repeat(A2uiActions.MAX_CONTEXT_BYTES)) })
        assertNotNull(huge.violation())
    }

    @Test fun `repair budget is two automatic attempts per surface then manual`() {
        val budget = A2uiRepairBudget()
        val p = A2uiProblem(A2uiProblem.Kind.UnknownComponent, "Marquee", "s")
        assertEquals(1, budget.next("m1#0", p))
        assertNull("the same fence never reports twice", budget.next("m1#0", p))
        assertEquals(2, budget.next("m2#0", p))
        assertNull("no third automatic attempt", budget.next("m3#0", p))
        assertTrue(budget.exhausted("s"))
        budget.manual("s")
        assertEquals(3, budget.used("s"))
        val noSurface = A2uiProblem(A2uiProblem.Kind.Malformed, "not JSON")
        assertEquals(1, budget.next("m4#0", noSurface))
    }

    @Test fun `error payload names the surface, attempt and clipped source`() {
        val args = A2uiErrors.commandArgs("m1#0", listOf(A2uiProblem(A2uiProblem.Kind.UnknownComponent, "Marquee", "s")), "x".repeat(20_000), 2)
        assertEquals(JsonPrimitive("s"), args["surfaceId"])
        assertEquals(JsonPrimitive(2), args["attempt"])
        assertTrue((args["errors"] as JsonArray).single().toString().contains("Marquee"))
        assertTrue(args["source"].toString().length <= 8 * 1024 + 2)
    }

    @Test fun `D11 debounce, cancel, slow caption and timeouts`() {
        var n = 0
        val t = A2uiCallTracker(newId = { "c${++n}" })
        assertNull(t.type("an", 0).send)
        assertNull("still debouncing", t.tick(100).send)
        val first = t.tick(250).send!!
        assertEquals("an", first.query)
        // A newer query cancels the older call.
        assertEquals(first.callId, t.type("ann", 300).cancel)
        val second = t.tick(550).send!!
        assertFalse(t.result(first.callId, JsonArray(emptyList())))
        assertTrue(t.result(second.callId, JsonArray(listOf(JsonPrimitive("Ann")))))
        assertTrue(t.phase is A2uiCallTracker.Phase.Done)
        // Last results stay, dimmed, under a newer query.
        t.type("anna", 600)
        assertTrue(t.dimmed)
        val third = t.tick(850).send!!
        t.tick(850 + 10_000)
        assertTrue((t.phase as A2uiCallTracker.Phase.Pending).slow)
        assertEquals(third.callId, t.tick(850 + 60_000).cancel)
        assertEquals(A2uiCallTracker.Reason.Timeout, (t.phase as A2uiCallTracker.Phase.Unavailable).reason)
        // Retry reruns the same query.
        val retry = t.retry(70_000).send!!
        assertEquals("anna", retry.query)
        assertTrue(t.disconnected())
        assertEquals(A2uiCallTracker.Reason.Disconnected, (t.phase as A2uiCallTracker.Phase.Unavailable).reason)
        val again = t.retry(71_000).send!!
        assertTrue(t.error(again.callId))
        assertEquals(A2uiCallTracker.Reason.Error, (t.phase as A2uiCallTracker.Phase.Unavailable).reason)
    }

    @Test fun `catalog tables agree`() {
        assertTrue(PiChatCatalog.BASIC.all { it in PiChatCatalog.COMPONENTS })
        assertFalse("Video" in PiChatCatalog.COMPONENTS)
        assertFalse("AudioPlayer" in PiChatCatalog.COMPONENTS)
        assertTrue(PiChatCatalog.renders("Text", null))
        assertTrue(PiChatCatalog.renders("Text", PiChatCatalog.BASIC_ID))
        assertFalse(PiChatCatalog.renders("Marquee", null))
        assertFalse(PiChatCatalog.steers("Button"))
        for (spec in PiChatCatalog.CUSTOM) {
            assertTrue(spec.minHeightDp >= 40)
            assertTrue(PiChatCatalog.renders(spec.name, null))
            assertFalse("custom components are not in the basic catalog", PiChatCatalog.renders(spec.name, PiChatCatalog.BASIC_ID))
        }
        assertEquals(PiChatCatalog.CUSTOM.size, PiChatCatalog.CUSTOM.map { it.name }.toSet().size)
    }
}

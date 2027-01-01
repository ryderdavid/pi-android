package app.pi.studio.changes

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class ChangeRulesTest {
    @Test fun filterAndDotAreIndependent() {
        val page = ChangeRules.page(Json.parseToJsonElement("""{"revision":1,"needs":1,"requests":["a","b"],"total":1,"future":42,"items":[{"id":"123","name":"one","project":"demo","title":"One","stage":"installed","needs":2}]}""").jsonObject)
        assertEquals(1, page.needs)
        assertEquals(2, page.items.single().needs)
        assertTrue(ChangeRules.fresh(page.requests, setOf("a")))
        assertFalse(ChangeRules.fresh(page.requests, page.requests))
        assertFalse(ChangeRules.fresh(emptySet(), page.requests))
        assertTrue(ChangeRules.fresh(setOf("new"), page.requests))
    }

    @Test fun onlyVerifiedMatchingDeliveryOffersInlineApproval() {
        val c = Change("x", "task", "Task", "reader", "installed", lane = "delivered", tests = "passed",
            required = listOf("destination:Web", "daemon"), verified = listOf("destination:Web", "daemon"),
            installed = true, left = listOf("check"), checks = 2)
        assertTrue(c.needsReview)
        assertTrue(c.copy(checks = 0, canRequest = true).needsReview)
        assertFalse(c.copy(checks = 0).needsReview)
        assertFalse(c.copy(verified = listOf("daemon")).needsReview)
        assertTrue(c.copy(tests = "unknown").needsReview)
        assertTrue(c.copy(ready = "r").needsReview)
        assertTrue(c.copy(checks = 0, asking = true).needsReview)
        assertFalse(c.copy(tests = "failed").needsReview)
        assertFalse(c.copy(build = "b").needsReview)
        assertFalse(c.copy(lane = "pending").needsReview)
        assertFalse(c.copy(fixing = true).needsReview)
        assertFalse(c.copy(left = listOf("unknown", "check")).needsReview)
        assertFalse(c.copy(lane = "closed").needsReview)
    }

    @Test fun filtersCanRevealWithoutLosingFoldsAndTheLastColumnStaysOpen() {
        val state = ChangesState("demo")
        assertEquals(setOf("closed"), state.folded)
        assertEquals(emptySet<String>(), ChangeRules.folded(listOf("closed"), state.folded))
        state.toggle("pending", ChangeRules.lanes)
        state.toggle("work", ChangeRules.lanes)
        state.toggle("delivered", ChangeRules.lanes)
        assertEquals(listOf("delivered"), ChangeRules.lanes - state.folded)
        state.toggle("work", ChangeRules.lanes)
        assertEquals(setOf("pending", "closed"), state.folded)
        state.choose(Filter("closed"))
        assertEquals(setOf("pending", "closed"), state.folded)
    }

    @Test fun returnRestoresSelectionAndPagingAndBackClosesDocumentFirst() {
        val source = ChangeReturn("demo", Filter("closed", "pi", "plans"), "one", ChangeRules.lanes.associateWith { Position(6, 24) }, setOf("one"), 2, setOf("closed"), "pending", "sessions", true)
        val state = ChangesState("demo", source)
        assertEquals(source, state.save())
        state.document = "tasks.md"
        assertTrue(state.back()); assertEquals("one", state.selected)
        assertTrue(state.back()); assertNull(state.selected)
        assertTrue(state.back()); assertEquals("", state.filter.query)
        assertFalse(state.back())
    }
}

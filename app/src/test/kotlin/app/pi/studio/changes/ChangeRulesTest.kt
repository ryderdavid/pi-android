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

    @Test fun searchRevealsQuietWorkAndQueuedIsNotSigned() {
        val row = Change("abc", "demo", "Demo", "test", "main", folded = "quiet")
        assertEquals("quiet", ChangeRules.group(row, Filter()))
        assertEquals("main", ChangeRules.group(row, Filter(query = "demo")))
        assertEquals("main", ChangeRules.group(row, Filter(scope = "needs")))
        assertEquals("queue", ChangeRules.group(row.copy(queue = "building"), Filter()))
        assertFalse(row.built)
        assertFalse(row.installed)
    }

    @Test fun returnRestoresSelectionAndPagingAndBackClosesDocumentFirst() {
        val source = ChangeReturn("demo", Filter("closed", "pi", "plans"), "one", 6, 24, setOf("main"), 2)
        val state = ChangesState("demo", source)
        assertEquals(source, state.save())
        state.document = "tasks.md"
        assertTrue(state.back()); assertEquals("one", state.selected)
        assertTrue(state.back()); assertNull(state.selected)
        assertTrue(state.back()); assertEquals("", state.filter.query)
        assertFalse(state.back())
    }
}

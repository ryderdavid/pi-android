package app.pi.ui.a2ui

import androidx.compose.runtime.mutableStateOf
import app.pi.protocol.a2ui.A2uiFenceSource
import app.pi.protocol.a2ui.A2uiSessionFold
import app.pi.protocol.a2ui.PiChatCatalog
import dev.ynagai.a2ui.compose.A2uiRenderer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class A2uiSurfaceLogicTest {
    @Test fun `final canvas resolves when markdown catches up after the last store emission`() {
        val json = """{"version":"1.0","createSurface":{"surfaceId":"drawer","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Canvas","title":"Sessions","kind":"viz","html":"<main>Search</main>"}]}}"""
        val source = A2uiFenceSource("message#0", json, true)
        val sources = listOf(source)
        val indexed = A2uiStoreView(
            fold = A2uiSessionFold().feed(sources).view,
            fencesByItem = mapOf("message" to sources),
        )
        val store = mutableStateOf(A2uiStoreView())
        val body = mutableStateOf(json.take(110) + "▍")
        val row = fenceRowState(store, "message", body)
        assertTrue(row.value.drawn.isEmpty())
        store.value = indexed
        assertTrue(row.value.drawn.isEmpty())
        body.value = json
        assertEquals(listOf("drawer"), row.value.drawn)
        store.value = A2uiStoreView()
        assertTrue(row.value.drawn.isEmpty())
        store.value = indexed
        assertEquals(listOf("drawer"), row.value.drawn)
    }

    private fun rendererWith(vararg fences: String): A2uiRenderer {
        val fold = A2uiSessionFold()
        val delta = fold.feed(fences.mapIndexed { i, b -> A2uiFenceSource("m$i#0", b, true) })
        val renderer = A2uiRenderer(PiChatCatalogDefinition.config { })
        delta.messages.forEach { renderer.apply(it) }
        return renderer
    }

    @Test fun `receipt summary is the label and the plain values sent`() {
        val ctx = JsonObject(mapOf("name" to JsonPrimitive("Ada"), "guests" to JsonPrimitive(2), "tags" to JsonArray(listOf(JsonPrimitive("a"), JsonPrimitive("b")))))
        assertEquals("Send: Ada · 2 · a, b", summarize("Send", ctx))
        assertEquals("Send", summarize("Send", JsonObject(emptyMap())))
        assertTrue(summarize("x", JsonObject(mapOf("t" to JsonPrimitive("y".repeat(500))))).length <= 160)
    }

    @Test fun `live label counts steps through a binding and updates in place`() {
        val create = """{"version":"1.0","createSurface":{"surfaceId":"task","components":[{"id":"root","component":"Steps","items":{"@path":"/steps"}}],"dataModel":{"steps":[{"label":"a","state":"done"},{"label":"b","state":"active"},{"label":"c","state":"todo"}]}}}"""
        val tick = """{"version":"1.0","updateDataModel":{"surfaceId":"task","path":"/steps/1/state","value":"done"}}"""
        assertEquals("Steps · 1 of 3", liveLabel(rendererWith(create), "task"))
        assertEquals("Steps · 2 of 3", liveLabel(rendererWith(create, tick), "task"))
    }

    @Test fun `surface title is its first heading`() {
        val create = """{"version":"1.0","createSurface":{"surfaceId":"s","components":[{"id":"root","component":"Column","children":["h"]},{"id":"h","component":"Text","text":"## Pick a slot"}]}}"""
        assertEquals("Pick a slot", surfaceTitle(rendererWith(create), "s"))
    }

    @Test fun `every custom component keeps a skeleton height`() {
        for (spec in PiChatCatalog.CUSTOM) assertTrue(spec.name, PiChatCatalog.minHeightDp(spec.name) >= 40)
    }
}

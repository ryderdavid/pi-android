package app.pi.protocol.a2ui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The golden gallery's fixtures (task 5.3, D10): every one folds with no problem, uses only
 * catalog components, and every pi.chat/v1 component appears in at least one. The
 * screenshots at 412 and 840 dp, light and dark, are reviewed by hand from these.
 */
class A2uiGoldenGalleryTest {
    private val gallery: JsonArray = Json.parseToJsonElement(
        javaClass.getResource("/a2ui-golden/gallery.json")!!.readText(),
    ) as JsonArray

    @Test fun `every fixture folds cleanly`() {
        assertTrue(gallery.size >= 30)
        for (entry in gallery) {
            val o = entry as JsonObject
            val name = o["name"]!!.jsonPrimitive.content
            val fold = A2uiSessionFold()
            fold.feed(listOf(A2uiFenceSource("$name#0", o["fence"]!!.jsonPrimitive.content, closed = true)))
            assertTrue("$name: ${fold.view().problems}", fold.view().problems.isEmpty())
            assertTrue(name, fold.view().drawn.isNotEmpty())
        }
    }

    @Test fun `every custom component is in the gallery`() {
        val used = HashSet<String>()
        for (entry in gallery) {
            val o = entry as JsonObject
            val fold = A2uiSessionFold()
            fold.feed(listOf(A2uiFenceSource("g#0", o["fence"]!!.jsonPrimitive.content, closed = true)))
            fold.state.surfaces.values.forEach { s -> s.components.values.forEach { used += it.component } }
        }
        for (spec in PiChatCatalog.CUSTOM) assertTrue(spec.name, spec.name in used)
    }
}

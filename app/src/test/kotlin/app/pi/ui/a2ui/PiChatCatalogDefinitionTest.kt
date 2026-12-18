package app.pi.ui.a2ui

import app.pi.protocol.a2ui.A2uiFenceSource
import app.pi.protocol.a2ui.A2uiSessionFold
import app.pi.protocol.a2ui.PiChatCatalog
import dev.ynagai.a2ui.compose.BasicCatalog
import dev.ynagai.a2ui.core.surface.ChildReference
import dev.ynagai.a2ui.core.validation.CatalogChildResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PiChatCatalogDefinitionTest {
    private val surface = """{"version":"1.0","createSurface":{"surfaceId":"s","catalogId":"pi.chat/v1","components":[""" +
        """{"id":"root","component":"Column","children":["card","list"]},""" +
        """{"id":"card","component":"Card","child":"t"},{"id":"t","component":"Text","text":"Hi"},""" +
        """{"id":"list","component":"List","children":{"path":"/items","componentId":"row"}},{"id":"row","component":"Text","text":{"@path":"name"}}""" +
        """],"dataModel":{"items":[{"name":"a"},{"name":"b"}]}}}"""

    @Test fun `pi_chat declares exactly the components Pi draws`() {
        val def = PiChatCatalogDefinition.definition
        assertEquals(PiChatCatalog.ID, def.catalogId)
        assertEquals(PiChatCatalog.COMPONENTS, def.components.keys)
        assertTrue("basic functions are reused", "required" in def.functions && "formatCurrency" in def.functions)
    }

    @Test fun `children resolve under pi_chat for basic layout components`() {
        val fold = A2uiSessionFold()
        fold.feed(listOf(A2uiFenceSource("m#0", surface, true)))
        val model = fold.state.surface("s")!!
        val resolver = CatalogChildResolver.of(listOf(BasicCatalog.definition, PiChatCatalogDefinition.definition), model.catalogId)
        val rootKids = resolver.childrenOf(model.components["root"]!!)
        assertEquals(listOf("card", "list"), rootKids.flatMap { (it as ChildReference.Fixed).ids })
        assertEquals("t", (resolver.childrenOf(model.components["card"]!!).single() as ChildReference.Single).id)
        assertEquals("row", (resolver.childrenOf(model.components["list"]!!).single() as ChildReference.Template).componentId)
    }

    @Test fun `every catalog component has a Pi renderer and nothing else does`() {
        assertEquals(PiChatCatalog.COMPONENTS, PiA2uiRegistry.registry.types)
    }

    @Test fun `refill finds the data model paths an action bound its context from`() {
        val fold = A2uiSessionFold()
        val body = """{"version":"1.0","createSurface":{"surfaceId":"s","components":[{"id":"root","component":"Button","child":"l","action":{"event":{"name":"go","context":{"when":{"@path":"/slot"},"fixed":"x","rel":{"@path":"item"}}}}},{"id":"l","component":"Text","text":"Go"}]}}"""
        fold.feed(listOf(A2uiFenceSource("m#0", body, true)))
        val paths = A2uiRefill.paths(fold.state.surface("s")!!.components["root"], "go")
        assertEquals(listOf("when"), paths.map { it.first })
        assertEquals(listOf("slot"), paths.single().second.toString().trim('/').split('/'))
        assertTrue(A2uiRefill.paths(fold.state.surface("s")!!.components["root"], "other").isEmpty())
    }
}

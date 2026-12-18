package app.pi.ui.a2ui

import app.pi.protocol.a2ui.PiChatCatalog
import dev.ynagai.a2ui.compose.A2uiRendererConfig
import dev.ynagai.a2ui.compose.BasicCatalog
import dev.ynagai.a2ui.core.function.UrlOpener
import dev.ynagai.a2ui.core.function.systemLocaleFormatter
import dev.ynagai.a2ui.core.protocol.CatalogDefinition
import dev.ynagai.a2ui.core.protocol.ComponentDefinition
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * `pi.chat/v1` as the renderer reads it (D4): the basic catalog's components and functions
 * (without Video and AudioPlayer), plus one schema per custom component in [PiChatCatalog].
 * A custom schema only declares `component` and the properties that hold children — that
 * is all the child resolver needs; Pi's own renderers read every other property.
 */
internal object PiChatCatalogDefinition {

    val definition: CatalogDefinition by lazy {
        val basic = BasicCatalog.definition
        val components = LinkedHashMap<String, ComponentDefinition>()
        for ((name, def) in basic.components) if (name in PiChatCatalog.BASIC) components[name] = def
        for (spec in PiChatCatalog.CUSTOM) components[spec.name] = ComponentDefinition(schema = schemaFor(spec))
        CatalogDefinition(
            catalogId = PiChatCatalog.ID,
            protocolVersion = basic.protocolVersion,
            title = "Pi Chat",
            components = components,
            functions = basic.functions,
            // The basic catalog's `$defs` (its function union) are reused; its `$id` is not, so
            // the two catalogs never answer for the same document.
            schemaKeywords = basic.schemaKeywords.filterKeys { it != "\$id" && it != "\$schema" },
        )
    }

    private fun schemaFor(spec: PiChatCatalog.Spec): JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("component") { put("const", spec.name) }
            for ((prop, kind) in spec.children) {
                putJsonObject(prop) {
                    val def = if (kind == PiChatCatalog.ChildKind.Single) "Child" else "ChildList"
                    put("\$ref", JsonPrimitive("common_types.json#/\$defs/$def"))
                }
            }
        }
        put("required", kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("component"))))
    }

    /** Renderer settings: both catalogs, the device locale, and an [urlOpener] that asks first (D13). */
    fun config(urlOpener: UrlOpener): A2uiRendererConfig = A2uiRendererConfig.Default
        .withCatalogs(listOf(BasicCatalog.definition, definition))
        .withLocale(systemLocaleFormatter())
        .withUrlOpener(urlOpener)
}

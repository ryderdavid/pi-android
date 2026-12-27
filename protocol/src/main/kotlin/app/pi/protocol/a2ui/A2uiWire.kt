package app.pi.protocol.a2ui

import dev.ynagai.a2ui.core.A2ui
import dev.ynagai.a2ui.core.protocol.A2uiJson
import dev.ynagai.a2ui.core.protocol.AgentToRendererMessage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The `a2ui` fence's wire format: A2UI v1.0 messages, one JSON object each
 * (`openspec/changes/add-a2ui-chat-surfaces/design.md` D1).
 *
 * ## Why a normalisation step exists
 *
 * The pinned renderer (`dev.ynagai.a2ui` 0.3.0, the newest published release) reads the
 * v1.0 *draft* wire format: `"version":"v1.0"`, bindings as `{"path":…}`, calls as
 * `{"call":…}`. The model is taught the current v1.0 format (`"version":"1.0"`,
 * `{"@path":…}`, `{"@call":…}`), which is what the A2UI specification and every other SDK
 * emit. This adapter rewrites the current spelling into the draft one before the library
 * sees a line, so the dependency stays unforked and replaceable: once a release reads the
 * current format, [normalize] shrinks to the identity.
 *
 * The rewrite also accepts two spellings Pi's own design library uses: `@checks` for
 * `checks`, and the catalog notation `pi.Name` for a `pi.chat/v1` component `Name`
 * (catalog entity names may not contain a dot under UAX #31, so the catalog is the
 * namespace and the prefix is dropped).
 */
object A2uiWire {
    const val FENCE_LANGUAGE = "a2ui"

    /** The version every message must carry (current spelling; the draft `v1.0` is accepted too). */
    const val VERSION = "1.0"

    private val KEY_ALIASES = mapOf("@path" to "path", "@call" to "call", "@checks" to "checks")

    /** [obj] rewritten from current v1.0 spelling into the draft the pinned renderer reads. */
    fun normalize(obj: JsonObject): JsonObject {
        val out = LinkedHashMap<String, JsonElement>(obj.size)
        for ((key, value) in obj) {
            val name = KEY_ALIASES[key] ?: key
            out[name] = when {
                key == "version" && value is JsonPrimitive && value.isString &&
                    (value.content == VERSION || value.content == A2ui.PROTOCOL_VERSION) ->
                    JsonPrimitive(A2ui.PROTOCOL_VERSION)
                key == "component" && value is JsonPrimitive && value.isString ->
                    JsonPrimitive(componentName(value.content))
                else -> normalizeElement(value)
            }
        }
        mendActions(out)
        return JsonObject(out)
    }

    /**
     * The model sometimes groups a card's actions, `"watch":{"start":…,"decline":…}`, where the card reads `start` and
     * `decline` on itself (pia-8zm). They are lifted, for the cards that are taught action by action only. An action that
     * is not there at all stays away: its button is then left out on purpose. `mail.act` is the exception, because a
     * mail card without it has nothing to tap; the daemon adds it for Rakazo in the same way.
     */
    private fun mendActions(part: MutableMap<String, JsonElement>) {
        val card = (part["component"] as? JsonPrimitive)?.contentOrNull?.let(PiChatCatalog::spec) ?: return
        if (card.phase != EVERYDAY) return
        for (action in card.actions) {
            val (group, name) = action.split('.')
            if ((part[name] as? JsonObject)?.isAction() == true) continue
            val inside = (part[group] as? JsonObject)?.get(name)
            if (inside == null && action != "mail.act") continue
            part[name] = (inside as? JsonObject)?.takeIf { it.isAction() }
                ?: JsonObject(mapOf("event" to JsonObject(mapOf("name" to JsonPrimitive(action), "context" to JsonObject(emptyMap())))))
        }
    }

    private fun JsonObject.isAction() = "event" in this || "functionCall" in this

    private fun normalizeElement(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> normalize(element)
        is JsonArray -> JsonArray(element.map(::normalizeElement))
        else -> element
    }

    /** `pi.Steps` → `Steps`; every other name unchanged. */
    fun componentName(raw: String): String =
        if (raw.startsWith(PiChatCatalog.NOTATION_PREFIX)) raw.removePrefix(PiChatCatalog.NOTATION_PREFIX) else raw

    /**
     * Splits a fence body into messages. One object per line is the format, but a model that
     * pretty-prints an object over several lines is still read: text accumulates until the
     * braces balance outside strings. [complete] is false while the fence is still streaming,
     * in which case a trailing object that has not closed yet is left out (it is not an error
     * yet). Returns the chunks in order.
     */
    fun split(body: String, complete: Boolean): List<String> {
        val out = ArrayList<String>()
        val current = StringBuilder()
        var depth = 0
        var inString = false
        var escaped = false
        for (ch in body) {
            if (depth == 0 && !inString && current.isEmpty() && (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n')) {
                continue
            }
            current.append(ch)
            if (inString) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{', '[' -> depth++
                '}', ']' -> {
                    depth--
                    if (depth <= 0) {
                        out += current.toString()
                        current.setLength(0)
                        depth = 0
                    }
                }
                '\n' -> if (depth == 0) {
                    // A bare line outside any object (garbage, or a scalar): keep it as one chunk
                    // so it is reported as malformed rather than glued to the next object.
                    val text = current.toString().trim()
                    if (text.isNotEmpty()) out += text
                    current.setLength(0)
                }
            }
        }
        val tail = current.toString().trim()
        if (tail.isNotEmpty() && complete) out += tail
        return out
    }

    /** One chunk read as a message. */
    sealed interface Line {
        data class Message(val message: AgentToRendererMessage, val raw: JsonObject) : Line
        data class Malformed(val reason: String) : Line
    }

    fun parse(chunk: String): Line {
        val element = runCatching { A2uiJson.strict.parseToJsonElement(chunk) }.getOrElse {
            return Line.Malformed("not JSON: ${it.message?.take(MAX_REASON) ?: "parse error"}")
        }
        val obj = element as? JsonObject ?: return Line.Malformed("not a JSON object")
        val version = (obj["version"] as? JsonPrimitive)?.contentOrNull
        if (version != VERSION && version != A2ui.PROTOCOL_VERSION) {
            return Line.Malformed("missing or unsupported \"version\" (expected \"$VERSION\")")
        }
        val normalized = normalize(obj)
        return runCatching {
            Line.Message(A2uiJson.strict.decodeFromJsonElement(AgentToRendererMessage.serializer(), normalized), obj)
        }.getOrElse { Line.Malformed(it.message?.take(MAX_REASON) ?: "not an A2UI message") }
    }

    private const val MAX_REASON = 240

    /** [PiChatCatalog.Spec.phase] of the agent's everyday cards. */
    private const val EVERYDAY = 5
}

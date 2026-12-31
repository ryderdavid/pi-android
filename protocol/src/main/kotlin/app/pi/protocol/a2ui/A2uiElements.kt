package app.pi.protocol.a2ui

import dev.ynagai.a2ui.core.protocol.Component
import java.text.Normalizer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Cards the assistant makes himself (openspec assistant-made-elements): what they may be made of, and the app's own
 * check of a finished one. The extension on the Mac has the same rules; the app does not rely on it.
 *
 * `protocol/src/test/resources/elements/contract.json` says the same for the extension, and `cases.json` holds cards
 * that both must judge alike. Tests compare them with this file.
 *
 * A property is written as `type`, or `*type` when the part needs it:
 * `text` words, may be bound · `words` words that stand in the card itself · `number:a..b` may be bound · `int:a..b` ·
 * `flag` · `one:a|b` · `part`, `parts`, `tabs` other parts · `state` a place under /ui · `value` a plain value or a
 * binding · `when` a condition · `time` · `zone` · `link` a web address, written out · `action` · `blocks`, `shapes` · `any` read by the part itself.
 */
object A2uiElements {
    const val FRAME = "Element"
    const val VERSION = 1

    /** The frame and its blocks (D4; `Link`: openspec open-links-from-elements). */
    val BLOCKS: Map<String, Map<String, String>> = linkedMapOf(
        FRAME to mapOf("name" to "*words", "version" to "*int:1..100000", "title" to "*text", "icon" to "words", "meta" to "text", "child" to "*part"),
        "Words" to mapOf("text" to "*text", "role" to "one:$ROLES", "tone" to "one:$TONES", "strike" to "flag", "lines" to "int:1..8", "align" to "one:start|center|end"),
        "Moment" to mapOf("at" to "*time", "to" to "time", "zone" to "zone", "show" to "*one:clock|weekday|date|span|until", "role" to "one:$ROLES", "tone" to "one:$TONES"),
        "Box" to mapOf("child" to "*part", "tone" to "one:plain|inset|accent|success|warning|error", "shape" to "one:card|inner|pill", "pad" to "one:none|small|normal"),
        "Grid" to mapOf("children" to "*parts", "columns" to "*int:1..7", "least" to "int:40..240"),
        "Press" to mapOf("child" to "*part", "set" to "*state", "to" to "*value", "toggle" to "flag", "selected" to "when", "label" to "*text"),
        "Show" to mapOf("when" to "*when", "then" to "*part", "else" to "part"),
        "Fold" to mapOf("head" to "*part", "body" to "*part", "open" to "flag", "label" to "*text"),
        "Badge" to mapOf("text" to "*text", "tone" to "one:$TONES"),
        "Meter" to mapOf("value" to "*number:0..1000000000", "of" to "number:0..1000000000", "style" to "one:bar|ring", "tone" to "one:$TONES", "label" to "*text"),
        "TimeTrack" to mapOf("from" to "*int:0..23", "to" to "*int:1..24", "blocks" to "*blocks", "day" to "time", "zone" to "zone", "now" to "flag", "unknown" to "flag", "hours" to "flag", "label" to "*text"),
        "Draw" to mapOf("width" to "*int:8..360", "height" to "*int:8..360", "shapes" to "*shapes", "label" to "*text"),
        "Link" to mapOf("child" to "*part", "url" to "*link", "label" to "*text"),
    )

    /** Parts the app already had that may stand in an element. What is not here is refused, whatever it is. */
    val PARTS: Map<String, Map<String, String>> = linkedMapOf(
        "Text" to mapOf("text" to "*text", "variant" to "one:caption|body"),
        "Icon" to mapOf("name" to "*text"),
        "Image" to mapOf("url" to "*text", "description" to "*text", "variant" to "one:icon|avatar|smallFeature|mediumFeature|largeFeature|header"),
        "Row" to mapOf("children" to "*parts", "justify" to "one:$JUSTIFY", "align" to "one:start|center|end|stretch"),
        "Column" to mapOf("children" to "*parts", "justify" to "one:$JUSTIFY", "align" to "one:start|center|end|stretch"),
        "List" to mapOf("children" to "*parts", "direction" to "one:vertical|horizontal"),
        "Card" to mapOf("child" to "*part"),
        "Tabs" to mapOf("tabs" to "*tabs"),
        "Modal" to mapOf("trigger" to "*part", "content" to "*part"),
        "Divider" to mapOf("axis" to "one:horizontal|vertical"),
        "Button" to mapOf("child" to "*part", "action" to "action", "variant" to "one:default|primary|borderless", "checks" to "any"),
        "TextField" to mapOf("label" to "*text", "value" to "*value", "placeholder" to "text", "variant" to "one:shortText|longText|number", "checks" to "any"),
        "CheckBox" to mapOf("label" to "*text", "value" to "*value", "checks" to "any"),
        "ChoicePicker" to mapOf("label" to "*text", "options" to "*any", "value" to "*any", "variant" to "one:mutuallyExclusive|multipleSelection", "displayStyle" to "one:checkbox|chips", "checks" to "any"),
        "Slider" to mapOf("label" to "*text", "value" to "*value", "min" to "number:-1000000000..1000000000", "max" to "*number:-1000000000..1000000000", "steps" to "int:0..100", "checks" to "any"),
        "DateTimeInput" to mapOf("label" to "*text", "value" to "*value", "enableDate" to "flag", "enableTime" to "flag", "min" to "text", "max" to "text", "checks" to "any"),
        "Chart" to mapOf("title" to "text", "kind" to "*one:bar|line|scatter", "points" to "*any", "unit" to "text", "xLabel" to "text", "yLabel" to "text", "note" to "text"),
    )

    /** `formatString` is not here: its text can call every other function. */
    val FUNCTIONS: Set<String> = linkedSetOf("formatNumber", "formatCurrency", "formatDate", "pluralize", "required", "regex", "length", "numeric", "email", "and", "or", "not")

    val LIMITS: Map<String, Int> = linkedMapOf(
        "parts" to 200, "drawn" to 800, "depth" to 16, "children" to 60, "tabs" to 8, "blocks" to 24, "shapes" to 40,
        "words" to 2000, "path" to 1000, "partBytes" to 64 * 1024, "dataBytes" to 64 * 1024,
    )

    /** What no button of an element says. It is one safeguard of several: no card is ever an approval (D6). */
    val CONSENT: List<String> = listOf(
        "approve", "approved", "authorize", "authorise", "allow", "permit", "grant", "consent", "agree", "pay", "payment", "buy", "purchase", "order now", "place order",
        "checkout", "check out", "send", "transfer", "sign in", "signin", "log in", "login", "password", "passcode", "verification code",
        "批准", "同意", "授权", "允许", "付款", "支付", "购买", "下单", "发送", "转账", "登录", "登入", "密码", "验证码",
    )

    /** Null when the app draws these parts as an element, else the first reason not to. */
    fun refusal(parts: Collection<Component>, data: JsonElement?): String? = try {
        Check(parts, data).run()
        null
    } catch (e: Refused) {
        e.message
    }

    /** What is drawn instead of a refused element: why, then its words in plain rows. It has nothing to tap. */
    fun plain(parts: Collection<Component>, why: String): List<Component> {
        val title = parts.firstOrNull { it.id == "root" }?.properties?.get("title").words() ?: "Card"
        val rows = parts.asSequence().filter { it.id != "root" }
            .flatMap { p -> listOf("text", "label", "title").asSequence().mapNotNull { p.properties[it].words() }.take(1) }
            .distinct().toList()
        val shown = listOf("# ${title.trimStart('#', ' ').take(80)}" to false, "Shown as plain lines: ${why.take(200)}" to true) +
            rows.take(PLAIN).map { it.trimStart('#', ' ').take(300) to false } +
            if (rows.size > PLAIN) listOf("${rows.size - PLAIN} more not shown" to true) else emptyList()
        val texts = shown.mapIndexed { i, (t, small) ->
            Component(id = "plain$i", component = "Text", properties = buildMap { put("text", JsonPrimitive(t)); if (small) put("variant", JsonPrimitive("caption")) })
        }
        return listOf(
            Component(id = "root", component = "Card", properties = mapOf("child" to JsonPrimitive("plain"))),
            Component(id = "plain", component = "Column", properties = mapOf("children" to JsonArray(texts.map { JsonPrimitive(it.id) }))),
        ) + texts
    }
    private const val PLAIN = 50
    private fun JsonElement?.words(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    /** True for a name that an element may have: its own, and none that a card of the app has or looks like. */
    fun freeName(name: String): Boolean = NAME.matches(name) && plain(name) !in TAKEN

    private val NAME = Regex("[A-Z][A-Za-z0-9]{2,39}")
    private fun plain(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
    private val TAKEN: Set<String> by lazy {
        (PiChatCatalog.COMPONENTS + BLOCKS.keys + listOf("Approval", "Approve", "Wallet", "Payment", "Login", "SignIn", "Password", "Outbox", "Permission")).mapTo(HashSet(), ::plain)
    }

    private class Refused(why: String) : Exception(why)

    private class Check(parts: Collection<Component>, private val data: JsonElement?) {
        private val byId = parts.associateBy { it.id }
        private val count = parts.size
        private val kids = HashMap<String, MutableList<String>>()
        private lateinit var name: String
        private var live = false

        fun run() {
            if (count > limit("parts")) no("more than ${limit("parts")} parts")
            if (byId.size != count) no("two parts have the same id")
            val root = byId["root"] ?: no("there is no root")
            if (root.component != FRAME) no("the root is not $FRAME")
            name = text(root.properties["name"]) ?: no("the element has no name")
            live = root.properties["live"] == JsonPrimitive(true)
            if (!freeName(name)) no("the name \"${name.take(40)}\" is taken or not allowed")
            var bytes = 0
            for (part in byId.values) {
                bytes += A2uiSessionFold.utf8Length(part.properties.toString())
                if (bytes > limit("partBytes")) no("the parts are larger than ${limit("partBytes") / 1024} KB")
                part(part)
            }
            if (data != null && A2uiSessionFold.utf8Length(data.toString()) > limit("dataBytes")) no("the data is larger than ${limit("dataBytes") / 1024} KB")
            measure("root", HashMap(), HashSet())
            for (link in byId.values) if (link.component == LINK) still(link.id, link.id)
        }

        private fun part(p: Component) {
            val at = "${p.component.take(40)} \"${p.id.take(40)}\""
            val base = BLOCKS[p.component] ?: PARTS[p.component] ?: no("$at is not a part of elements")
            if (live && p.component == "Button") no("$at cannot submit from a local view")
            val spec = when {
                live && p.component == FRAME -> base + ("live" to "flag")
                live && p.component == "Words" -> base + mapOf("calc" to "formula", "format" to "one:number|cents|degrees|percent|hours")
                else -> base
            }
            if (p.component == FRAME && p.id != "root") no("$at: an element inside an element")
            if (p.catalogId != null && p.catalogId != PiChatCatalog.ID) no("$at names another catalog")
            for ((key, value) in p.properties) {
                if (key == "component" || key == "id") continue
                if (key == "weight") { number(value, 0.01..100.0, "$at: weight"); continue }
                val type = spec[key] ?: no("$at has no property \"${key.take(40)}\"")
                calls(value, at)
                property(p, key, type.removePrefix("*"), value, "$at: $key")
            }
            for ((key, type) in spec) if (type.startsWith("*") && (p.properties[key] ?: JsonNull) == JsonNull) no("$at needs \"$key\"")
            if (live && p.component == "Chart") {
                val points = p.properties["points"] as? JsonArray ?: no("$at needs literal points")
                if (points.size !in 1..40 || points.any { point ->
                    val v = (point as? JsonObject)?.get("value")
                    v == null || !AnswerMath.valid(v)
                }) no("$at needs 1 to 40 bounded points")
            }
            if (p.component == "Button") button(p, at)
        }

        private fun property(p: Component, key: String, type: String, value: JsonElement, at: String) {
            when (type.substringBefore(':')) {
                "text" -> if (!bound(value)) text(value) ?: no("$at is not text")
                "words" -> text(value) ?: no("$at is not text")
                "flag" -> if ((value as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == null) no("$at is not true or false")
                "one" -> if (text(value) !in type.substringAfter(':').split('|')) no("$at is none of ${type.substringAfter(':').replace("|", ", ")}")
                "int" -> { val r = range(type); if ((value as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.toDouble()?.let { it in r } != true) no("$at is not a whole number in ${type.substringAfter(':')}") }
                "formula" -> if (!AnswerMath.valid(value)) no("$at is not a bounded calculation")
                "number" -> if (live && value is JsonObject && "op" in value && (p.component == "Meter" || p === PLACE)) {
                    if (!AnswerMath.valid(value)) no("$at is not a bounded calculation")
                } else if (!bound(value)) number(value, range(type), at)
                "value" -> if (!bound(value) && (value !is JsonPrimitive || value.content.length > limit("words"))) no("$at is not a plain value")
                "part" -> child(p, value, at)
                "parts" -> list(value, "children", at).forEach { child(p, it, at) }
                "tabs" -> list(value, "tabs", at).forEach { tab ->
                    val o = tab as? JsonObject ?: no("$at: a tab is not an object")
                    if (!bound(o["title"]) && text(o["title"]) == null) no("$at: a tab has no title")
                    child(p, o["child"], at)
                }
                "state" -> if (!STATE.matches(text(value).orEmpty())) no("$at is not a place under /ui")
                "when" -> condition(value, at)
                "time" -> if (!bound(value) && !TIME.matches(text(value).orEmpty())) no("$at is not a time such as 2026-12-31T16:00:00-07:00")
                "zone" -> if (!bound(value) && !ZONE.matches(text(value).orEmpty())) no("$at is not a time zone")
                "link" -> if (!opens(text(value).orEmpty())) no("$at is not a plain https address")
                "blocks" -> if (!bound(value)) list(value, "blocks", at).forEach { fields(it, TRACK, at) }
                "shapes" -> list(value, "shapes", at).forEach { shape(it, at) }
                "action" -> action(value, at)
                "any" -> Unit
                else -> error("unknown type $type")
            }
        }

        private fun child(p: Component, value: JsonElement?, at: String) {
            val id = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: no("$at does not name a part")
            if (id !in byId) no("$at names \"${id.take(40)}\", which is not there")
            kids.getOrPut(p.id) { ArrayList() } += id
        }

        /** Conditions compare; they never compute. */
        private fun condition(value: JsonElement, at: String) {
            val o = value as? JsonObject ?: no("$at is not a condition")
            val how = o.keys - "value"
            val key = how.singleOrNull() ?: no("$at needs one of eq, not, before, after")
            when (key) {
                "eq", "not" -> { if (!bound(o["value"])) no("$at has no bound value"); if (o[key] !is JsonPrimitive) no("$at compares with something that is not a plain value") }
                "before", "after" -> { if ("value" in o) no("$at: $key looks at the clock and takes no value"); property(PLACE, key, "time", o.getValue(key), at) }
                else -> no("$at needs one of eq, not, before, after")
            }
        }

        private fun shape(value: JsonElement, at: String) {
            val o = value as? JsonObject ?: no("$at: a shape is not an object")
            val spec = SHAPES[text(o["kind"])] ?: no("$at: a shape is none of ${SHAPES.keys.joinToString()}")
            fields(o, spec + PAINT, at)
            text(o["d"])?.let { if (it.length > limit("path") || !PATH.matches(it)) no("$at: a path is too long or has other signs than a path") }
        }

        private fun fields(value: JsonElement, spec: Map<String, String>, at: String) {
            val o = value as? JsonObject ?: no("$at holds something that is not an object")
            for ((k, v) in o) property(PLACE, k, (spec[k] ?: no("$at has no field \"${k.take(40)}\"")).removePrefix("*"), v, "$at.$k")
            for ((k, t) in spec) if (t.startsWith("*") && k !in o) no("$at needs the field \"$k\"")
        }

        private fun action(value: JsonElement, at: String) {
            val o = value as? JsonObject ?: no("$at is not an action")
            val event = o["event"] as? JsonObject
            if (event == null || o.size != 1) no("$at may only send an event")
            val sent = text(event["name"]).orEmpty()
            if (!sent.startsWith("element.$name.") || !ACT.matches(sent.removePrefix("element.$name."))) no("$at is not called element.$name.<act>")
            event["context"]?.let { if (it !is JsonObject) no("$at has a context that is not an object") }
        }

        /** The words of a button that sends something stand in the card, where they can be read and judged. */
        private fun button(p: Component, at: String) {
            if (p.properties["action"] == null) return
            val label = (p.properties["child"] as? JsonPrimitive)?.contentOrNull?.let(byId::get)
            val words = label?.takeIf { it.component == "Text" || it.component == "Words" }?.properties?.get("text")?.let(::text) ?: no("$at needs words of its own, not from the data")
            if (consents(words)) no("$at says \"${words.take(40)}\". Consent, payment, sending and signing in are asked for by the app, never by an element")
        }

        private fun calls(value: JsonElement, at: String) {
            when (value) {
                is JsonObject -> {
                    if ("functionCall" in value) no("$at calls a function as its action")
                    value["call"]?.let { if (text(it) !in FUNCTIONS) no("$at calls \"${text(it).orEmpty().take(40)}\", which elements cannot") }
                    value.values.forEach { calls(it, at) }
                }
                is JsonArray -> value.forEach { calls(it, at) }
                else -> Unit
            }
        }

        /** What is inside a link opens the page and nothing else. */
        private fun still(id: String, link: String) {
            for (kid in kids[id].orEmpty()) {
                val what = byId.getValue(kid).component
                if (what in TAPPED) no("$LINK \"${link.take(40)}\" holds $what, which can be tapped itself")
                still(kid, link)
            }
        }

        /** How many parts are drawn when shared ones count each time. Found by adding up, not by walking them all. */
        private fun measure(id: String, known: HashMap<String, Pair<Int, Int>>, open: HashSet<String>): Pair<Int, Int> {
            known[id]?.let { return it }
            if (!open.add(id)) no("\"${id.take(40)}\" holds itself")
            if (open.size > limit("depth")) no("more than ${limit("depth")} deep")
            var drawn = 1; var depth = 0
            for (kid in kids[id].orEmpty()) {
                val (d, h) = measure(kid, known, open)
                drawn += d; depth = maxOf(depth, h)
                if (drawn > limit("drawn")) no("more than ${limit("drawn")} parts to draw")
            }
            open -= id
            if (depth + 1 > limit("depth")) no("more than ${limit("depth")} deep")
            return (drawn to depth + 1).also { known[id] = it }
        }

        private fun list(value: JsonElement, what: String, at: String): JsonArray {
            val l = value as? JsonArray ?: no("$at is not a list written out")
            if (l.size > limit(what)) no("$at has more than ${limit(what)} entries")
            return l
        }

        private fun number(value: JsonElement, range: ClosedFloatingPointRange<Double>, at: String) {
            if ((value as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.let { it in range } != true) no("$at is not a number in its range")
        }

        private fun text(value: JsonElement?): String? = (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.also { if (it.length > limit("words")) no("a text is longer than ${limit("words")} characters") }
        private fun bound(value: JsonElement?) = value is JsonObject && ("path" in value || "call" in value)
        private fun range(type: String) = type.substringAfter(':').split("..").let { it[0].toDouble()..it[1].toDouble() }
        private fun limit(name: String) = LIMITS.getValue(name)
        private fun no(why: String): Nothing = throw Refused(why)
    }

    private const val LINK = "Link"
    private val TAPPED = setOf(LINK, "Press", "Fold", "Button", "Tabs", "Modal", "TextField", "CheckBox", "ChoicePicker", "Slider", "DateTimeInput")
    private val ADDRESS = Regex("https://((?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\\.)+[A-Za-z][A-Za-z0-9-]*[A-Za-z0-9])(?:[/?#][\\x21-\\x7E]*)?", RegexOption.IGNORE_CASE)

    /** An address that an element may open: https, a plain host name, nothing before or behind it. */
    fun opens(url: String): Boolean = url.length <= 2000 && ADDRESS.matches(url) && url.none { it in "\"<>\\^`{|}" }

    /** The host of [url] as the owner reads it. */
    fun host(url: String): String = ADDRESS.matchEntire(url)?.groupValues?.get(1)?.lowercase()?.removePrefix("www.").orEmpty()

    /** True when [url] could carry something nobody meant to send: [found] are the addresses that a web tool returned. */
    fun carries(url: String, found: Set<String>): Boolean = url !in found && (url.length > 200 || '?' in url || '#' in url)

    /** True when [words] ask for consent, a payment, sending or signing in, also with odd or unseen characters. */
    fun consents(words: String): Boolean {
        val seen = Normalizer.normalize(words, Normalizer.Form.NFKC).filter { Character.getType(it) != Character.FORMAT.toInt() }.lowercase()
        val scripts = seen.filter { it.isLetter() }.mapTo(HashSet()) { Character.UnicodeScript.of(it.code) }
        // One word out of two alphabets that look alike is there to be misread.
        if (Character.UnicodeScript.LATIN in scripts && (Character.UnicodeScript.CYRILLIC in scripts || Character.UnicodeScript.GREEK in scripts)) return true
        val spaced = " " + seen.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim() + " "
        return CONSENT.any { if (it[0].code < 128) " $it " in spaced else it in seen }
    }

    val TRACK: Map<String, String> = linkedMapOf("start" to "*time", "end" to "time", "state" to "one:sure|unsure", "label" to "text")
    val SHAPES: Map<String, Map<String, String>> = linkedMapOf(
        "line" to mapOf("x" to XY, "y" to XY, "x2" to XY, "y2" to XY),
        "circle" to mapOf("x" to XY, "y" to XY, "r" to SIZE),
        "ellipse" to mapOf("x" to XY, "y" to XY, "rx" to SIZE, "ry" to SIZE),
        "arc" to mapOf("x" to XY, "y" to XY, "r" to SIZE, "start" to "*number:-360..360", "sweep" to "*number:-360..360", "wedge" to "flag"),
        "path" to mapOf("d" to "*words"),
    )
    val PAINT: Map<String, String> = linkedMapOf("kind" to "*words", "fill" to "one:$INKS", "stroke" to "one:$INKS", "thick" to "number:0.5..24")

    private val PLACE = Component(id = "-", component = "-", properties = JsonObject(emptyMap()))
    private val STATE = Regex("/ui/[a-z][A-Za-z0-9]{0,30}")
    private val ACT = Regex("[a-z][A-Za-z0-9]{0,30}")
    private val TIME = Regex("\\d{4}-\\d{2}-\\d{2}(T\\d{2}:\\d{2}(:\\d{2}(\\.\\d{1,3})?)?(Z|[+-]\\d{2}:\\d{2})?)?")
    private val ZONE = Regex("UTC|[A-Z][A-Za-z_]+(/[A-Za-z0-9_+-]+){1,2}")
    private val PATH = Regex("[MmLlHhVvCcSsQqTtAaZz0-9 .,+-]*")
}

private const val TONES = "text|muted|accent|success|warning|error"
private const val INKS = "none|$TONES|line|track"
private const val ROLES = "figure|display|title|heading|body|caption|label"
private const val JUSTIFY = "start|center|end|spaceBetween|spaceAround|spaceEvenly|stretch"
private const val XY = "*number:-360..720"
private const val SIZE = "*number:0..360"

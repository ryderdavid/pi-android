package app.pi.ui.genui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Reads one `pi-ui` fence into a [GenParse]. Pure Kotlin, never throws.
 *
 * The rules, from `docs/design/chat-mode/IMPLEMENTATION.md` ("`pi-ui` grammar"):
 *
 *  - While the fence is still streaming ([closed] false) the answer is always
 *    [GenParse.Pending]; its type is sniffed from the partial text when the model has
 *    already written `"type":"…"`.
 *  - A closed fence must hold one JSON object with a known `type` and that type's
 *    required fields, with the right JSON types. Anything else is [GenParse.Failed].
 *  - Optional fields are lenient: missing, `null` **or of the wrong JSON type** reads as
 *    absent, so a stray `"note": 5` costs the note and not the whole block.
 *  - Limits are enforced by clipping silently: 12 columns, 40 rows, 24 options,
 *    200 points, 40 nodes, 60 elements (and the bounds in [GenLimits] for the lists the
 *    contract does not name). A body over 64 KiB, or nested deeper than any block needs,
 *    is refused before it reaches the JSON parser.
 *  - Strings are plain text: control characters other than newline and tab are removed
 *    and every string is clipped, so nothing a block draws can be unbounded.
 */
fun parseGenBlock(body: String, closed: Boolean): GenParse {
    return try {
        if (!closed) GenParse.Pending(sniffGenType(body)) else parseClosed(body)
    } catch (e: StackOverflowError) {
        GenParse.Failed("Block is nested too deeply")
    } catch (e: Exception) {
        GenParse.Failed("Could not read block: ${e.javaClass.simpleName}")
    }
}

/** Every `type` the grammar knows. */
val GEN_BLOCK_TYPES: Set<String> =
    setOf("comparison", "steps", "choice", "chart", "flow", "sketch", "brief", "sources", "move", "board")

/** The limits of the contract, plus bounds for the lists it does not name. */
object GenLimits {
    const val MAX_BYTES = 64 * 1024
    const val MAX_DEPTH = 16
    const val COLUMNS = 12
    const val ROWS = 40
    const val OPTIONS = 24
    const val POINTS = 200
    const val NODES = 40
    const val ELEMENTS = 60
    const val EDGES = 80
    const val STEPS = 40
    const val LIST_ITEMS = 40
    const val SOURCES = 40
    const val CHIPS = 12
    const val SKETCH_LINES = 4
    const val TITLE_CHARS = 200
    const val TEXT_CHARS = 1_000
    const val LONG_TEXT_CHARS = 4_000
}

/** Sketch element kinds, as documented on [GenBlock.Sketch.Element.el]. */
val GEN_SKETCH_ELEMENTS: Set<String> =
    setOf("bar", "search", "text", "row", "button", "chips", "image", "divider", "field")

/** Source kinds the UI draws an icon for; anything else is `other`. */
val GEN_SOURCE_KINDS: Set<String> = setOf("notes", "web", "mail", "calendar", "other")

private val TYPE_SNIFF = Regex(""""type"\s*:\s*"([A-Za-z]{1,24})"""")

/** The block type a partial fence has already declared, or null. */
internal fun sniffGenType(partial: String): String? {
    val head = if (partial.length > 4096) partial.substring(0, 4096) else partial
    val word = TYPE_SNIFF.find(head)?.groupValues?.getOrNull(1)?.lowercase() ?: return null
    return word.takeIf { it in GEN_BLOCK_TYPES }
}

private val JSON = Json { isLenient = false }

private class Invalid(message: String) : Exception(message)

private fun fail(message: String): Nothing = throw Invalid(message)

private fun parseClosed(body: String): GenParse {
    val text = body.trim()
    if (text.isEmpty()) return GenParse.Failed("Empty block")
    if (utf8Size(text) > GenLimits.MAX_BYTES) return GenParse.Failed("Block is larger than 64 KiB")
    if (nestingDepth(text) > GenLimits.MAX_DEPTH) return GenParse.Failed("Block is nested too deeply")
    val root = try {
        JSON.parseToJsonElement(text)
    } catch (e: Exception) {
        return GenParse.Failed("Not valid JSON")
    }
    val obj = root as? JsonObject ?: return GenParse.Failed("Expected one JSON object")
    val type = (obj["type"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.lowercase()
        ?: return GenParse.Failed("Missing \"type\"")
    return try {
        val block = when (type) {
            "comparison" -> comparison(obj)
            "steps" -> steps(obj)
            "choice" -> choice(obj)
            "chart" -> chart(obj)
            "flow" -> flow(obj)
            "sketch" -> sketch(obj)
            "brief" -> brief(obj, briefFingerprint(body))
            "sources" -> sources(obj)
            "move" -> move(obj)
            "board" -> board(obj)
            else -> return GenParse.Failed("Unknown type \"${clip(type, 40)}\"")
        }
        GenParse.Ok(block)
    } catch (e: Invalid) {
        GenParse.Failed(e.message ?: "Invalid block")
    }
}

// ------------------------------------------------------------------ the eight types

private fun comparison(o: JsonObject): GenBlock.Comparison {
    val columns = requireArray(o, "columns").take(GenLimits.COLUMNS).mapIndexed { i, e ->
        cellText(e) ?: fail("columns[$i] must be a string")
    }
    if (columns.isEmpty()) fail("\"columns\" is empty")
    val rows = requireArray(o, "rows").take(GenLimits.ROWS).mapIndexed { i, e ->
        // Taught form: ["label", cell, cell…]. The object form {label, cells} is still read.
        val label: String
        val raw: List<JsonElement>
        if (e is JsonArray) {
            label = e.firstOrNull()?.let { cellText(it) }?.takeIf { it.isNotBlank() }
                ?: fail("rows[$i] must start with its label")
            raw = e.drop(1)
        } else {
            val row = e as? JsonObject ?: fail("rows[$i] must be an array")
            label = requireString(row, "label", "rows[$i].label")
            raw = (row["cells"] as? JsonArray) ?: fail("rows[$i].cells must be an array")
        }
        val cells = raw.take(columns.size).map { cellText(it) ?: "" }
        GenBlock.Comparison.Row(label, cells + List(columns.size - cells.size) { "" })
    }
    if (rows.isEmpty()) fail("\"rows\" is empty")
    val recommended = optInt(o, "recommended")?.takeIf { it in columns.indices }
    return GenBlock.Comparison(
        title = optTitle(o),
        columns = columns,
        rows = rows,
        recommended = recommended,
        note = optText(o, "note"),
        sources = optCitations(o),
    )
}

private fun steps(o: JsonObject): GenBlock.Steps {
    val items = requireArray(o, "items").take(GenLimits.STEPS).mapIndexed { i, e ->
        val item = e as? JsonObject ?: fail("items[$i] must be an object")
        val state = when (optString(item, "state")?.trim()?.lowercase()) {
            "done", "complete", "completed" -> GenBlock.Steps.State.Done
            "active", "current", "doing" -> GenBlock.Steps.State.Active
            else -> GenBlock.Steps.State.Todo
        }
        GenBlock.Steps.Item(
            label = requireString(item, "label", "items[$i].label"),
            state = state,
            detail = optText(item, "detail"),
        )
    }
    if (items.isEmpty()) fail("\"items\" is empty")
    return GenBlock.Steps(optTitle(o), items)
}

private fun choice(o: JsonObject): GenBlock.Choice {
    val options = requireArray(o, "options").take(GenLimits.OPTIONS).mapIndexed { i, e ->
        when {
            e is JsonPrimitive && e.isString -> GenBlock.Choice.Option(clean(e.content, GenLimits.TEXT_CHARS), null)
            e is JsonObject -> GenBlock.Choice.Option(
                label = requireString(e, "label", "options[$i].label"),
                detail = optText(e, "detail"),
                fact = optText(e, "fact"),
                image = optText(e, "image")?.takeIf { it.startsWith("https://") },
            )
            else -> fail("options[$i] must be an object")
        }
    }.filter { it.label.isNotBlank() }
    if (options.isEmpty()) fail("\"options\" is empty")
    return GenBlock.Choice(optTitle(o), optBoolean(o, "multi") ?: false, options)
}

private fun chart(o: JsonObject): GenBlock.Chart {
    val kind = when (val k = optString(o, "kind")?.trim()?.lowercase()) {
        null, "", "bar" -> GenBlock.Chart.Kind.Bar
        "line" -> GenBlock.Chart.Kind.Line
        "scatter" -> GenBlock.Chart.Kind.Scatter
        else -> fail("Unknown chart kind \"${clip(k.orEmpty(), 40)}\"")
    }
    val points = requireArray(o, "points").take(GenLimits.POINTS).mapIndexed { i, e ->
        val p = e as? JsonObject ?: fail("points[$i] must be an object")
        val value = finiteNumber(p["value"]) ?: fail("points[$i].value must be a number")
        val x = finiteNumber(p["x"])
        if (kind == GenBlock.Chart.Kind.Scatter && x == null) fail("points[$i].x must be a number")
        GenBlock.Chart.Point(
            label = optString(p, "label")?.let { clean(it, GenLimits.TITLE_CHARS) } ?: "",
            value = value,
            x = x,
            highlight = optBoolean(p, "highlight") ?: false,
        )
    }
    if (points.isEmpty()) fail("\"points\" is empty")
    return GenBlock.Chart(
        title = optTitle(o),
        kind = kind,
        unit = optString(o, "unit")?.let { clean(it, 24) }?.takeIf { it.isNotBlank() },
        xLabel = optString(o, "xLabel")?.let { clean(it, GenLimits.TITLE_CHARS) }?.takeIf { it.isNotBlank() },
        yLabel = optString(o, "yLabel")?.let { clean(it, GenLimits.TITLE_CHARS) }?.takeIf { it.isNotBlank() },
        points = points,
        note = optText(o, "note"),
    )
}

private fun flow(o: JsonObject): GenBlock.Flow {
    val seen = HashSet<String>()
    val nodes = requireArray(o, "nodes").take(GenLimits.NODES).mapIndexedNotNull { i, e ->
        val n = e as? JsonObject ?: fail("nodes[$i] must be an object")
        val id = idOf(n["id"]) ?: fail("nodes[$i].id must be a string")
        if (!seen.add(id)) return@mapIndexedNotNull null
        GenBlock.Flow.Node(
            id = id,
            label = requireString(n, "label", "nodes[$i].label"),
            detail = optText(n, "detail"),
            highlight = optBoolean(n, "highlight") ?: false,
        )
    }
    if (nodes.isEmpty()) fail("\"nodes\" is empty")
    val edges = (o["edges"] as? JsonArray).orEmpty().take(GenLimits.EDGES).mapNotNull { e ->
        val edge = e as? JsonObject ?: return@mapNotNull null
        val from = idOf(edge["from"]) ?: return@mapNotNull null
        val to = idOf(edge["to"]) ?: return@mapNotNull null
        if (from !in seen || to !in seen) return@mapNotNull null
        GenBlock.Flow.Edge(from, to, optString(edge, "label")?.let { clean(it, GenLimits.TITLE_CHARS) }?.takeIf { it.isNotBlank() })
    }
    return GenBlock.Flow(optTitle(o), nodes, edges)
}

private fun sketch(o: JsonObject): GenBlock.Sketch {
    val raw = requireArray(o, "elements")
    val elements = raw.asSequence().mapIndexedNotNull { i, e ->
        val el = e as? JsonObject ?: fail("elements[$i] must be an object")
        val kind = requireString(el, "el", "elements[$i].el").trim().lowercase()
        if (kind !in GEN_SKETCH_ELEMENTS) return@mapIndexedNotNull null
        GenBlock.Sketch.Element(
            el = kind,
            text = optString(el, "text")?.let { clean(it, GenLimits.TITLE_CHARS) }?.takeIf { it.isNotBlank() },
            items = optStrings(el, "items", GenLimits.CHIPS, GenLimits.TITLE_CHARS),
            lines = (optInt(el, "lines") ?: 1).coerceIn(1, GenLimits.SKETCH_LINES),
            thumb = optBoolean(el, "thumb") ?: false,
            primary = optBoolean(el, "primary") ?: false,
        )
    }.take(GenLimits.ELEMENTS).toList()
    if (elements.isEmpty()) fail("\"elements\" has nothing to draw")
    return GenBlock.Sketch(optTitle(o), elements, optText(o, "note"))
}

/**
 * SHA-256 of a card's text without indentation, quote marks and empty lines. The same rule as
 * `handoff-spec.ts` `fingerprint`: it finds the tapped card in the conversation on the Mac.
 */
internal fun briefFingerprint(body: String): String {
    val text = body.lines()
        .map { line -> line.trimStart(' ', '\t', '>').trimEnd(' ', '\t') }
        .filter { it.isNotEmpty() }
        .joinToString("\n")
    return java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

private fun brief(o: JsonObject, fingerprint: String): GenBlock.Brief {
    val title = requireString(o, "title", "title").let { clip(it, GenLimits.TITLE_CHARS) }
    if (title.isBlank()) fail("\"title\" is empty")
    return GenBlock.Brief(
        title = title,
        repo = optString(o, "repo")?.let { clean(it, GenLimits.TITLE_CHARS) }?.takeIf { it.isNotBlank() },
        change = optString(o, "change")?.let { clean(it, GenLimits.TITLE_CHARS) }?.takeIf { it.isNotBlank() },
        summary = optString(o, "summary")?.let { clean(it, GenLimits.LONG_TEXT_CHARS) }?.takeIf { it.isNotBlank() },
        decisions = optStrings(o, "decisions", GenLimits.LIST_ITEMS, GenLimits.TEXT_CHARS),
        tasks = optStrings(o, "tasks", GenLimits.LIST_ITEMS, GenLimits.TEXT_CHARS),
        sources = optCitations(o),
        fingerprint = fingerprint,
    )
}

private fun sources(o: JsonObject): GenBlock.Sources {
    val seen = HashSet<Int>()
    val items = requireArray(o, "items").take(GenLimits.SOURCES).mapIndexedNotNull { i, e ->
        val s = e as? JsonObject ?: fail("items[$i] must be an object")
        val n = optInt(s, "n") ?: fail("items[$i].n must be a whole number")
        if (n < 0 || !seen.add(n)) return@mapIndexedNotNull null
        val kind = optString(s, "kind")?.trim()?.lowercase()?.takeIf { it in GEN_SOURCE_KINDS } ?: "other"
        GenSource(
            n = n,
            title = requireString(s, "title", "items[$i].title").let { clip(it, GenLimits.TITLE_CHARS) },
            kind = kind,
            ref = optString(s, "ref")?.let { clean(it, GenLimits.TEXT_CHARS) } ?: "",
            excerpt = optString(s, "excerpt")?.let { clean(it, GenLimits.TEXT_CHARS) }?.takeIf { it.isNotBlank() },
        )
    }
    if (items.isEmpty()) fail("\"items\" is empty")
    return GenBlock.Sources(optTitle(o), items)
}

private fun move(o: JsonObject): GenBlock.Move {
    val project = requireString(o, "project", "project").let { clean(it, GenLimits.TITLE_CHARS) }.trim()
    if (project.isEmpty()) fail("\"project\" is empty")
    return GenBlock.Move(
        title = optTitle(o),
        project = project,
        reason = optString(o, "reason")?.let { clean(it, GenLimits.TEXT_CHARS) }?.takeIf { it.isNotBlank() },
    )
}

private fun board(o: JsonObject): GenBlock.Board {
    val path = app.pi.studio.board.BoardFormat.boardPath(requireString(o, "path", "path"))
        ?: fail("\"path\" must be design/boards/ and a board name")
    return GenBlock.Board(title = optTitle(o), path = path)
}

// ------------------------------------------------------------------ field readers

private fun requireArray(o: JsonObject, key: String): JsonArray =
    o[key] as? JsonArray ?: fail("\"$key\" must be an array")

private fun requireString(o: JsonObject, key: String, path: String): String {
    val p = o[key] as? JsonPrimitive
    if (p == null || p is JsonNull || !p.isString) fail("\"$path\" must be a string")
    return clean(p.content, GenLimits.TEXT_CHARS)
}

/** A string field, or null when it is missing, `null` or not a string. */
private fun optString(o: JsonObject, key: String): String? {
    val p = o[key] as? JsonPrimitive ?: return null
    if (p is JsonNull || !p.isString) return null
    return p.content
}

private fun optText(o: JsonObject, key: String): String? =
    optString(o, key)?.let { clean(it, GenLimits.TEXT_CHARS) }?.takeIf { it.isNotBlank() }

private fun optTitle(o: JsonObject): String? =
    optString(o, "title")?.let { clean(it, GenLimits.TITLE_CHARS) }?.takeIf { it.isNotBlank() }

private fun optBoolean(o: JsonObject, key: String): Boolean? {
    val p = o[key] as? JsonPrimitive ?: return null
    if (p is JsonNull || p.isString) return null
    return p.booleanOrNull
}

/** A whole number that fits an Int, or null. `2.0` counts; `2.5`, `"2"` and `1e99` do not. */
private fun optInt(o: JsonObject, key: String): Int? = wholeNumber(o[key])

private fun wholeNumber(e: JsonElement?): Int? {
    val d = finiteNumber(e) ?: return null
    if (d != Math.floor(d) || d < Int.MIN_VALUE || d > Int.MAX_VALUE) return null
    return d.toInt()
}

/** A finite JSON number (not a string, not NaN or an infinity), or null. */
private fun finiteNumber(e: JsonElement?): Double? {
    val p = e as? JsonPrimitive ?: return null
    if (p is JsonNull || p.isString) return null
    val d = p.doubleOrNull ?: return null
    return d.takeIf { it.isFinite() }
}

private fun optStrings(o: JsonObject, key: String, maxItems: Int, maxChars: Int): List<String> =
    (o[key] as? JsonArray).orEmpty().asSequence()
        .mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull && p.isString }?.content }
        .map { clean(it, maxChars) }
        .filter { it.isNotBlank() }
        .take(maxItems)
        .toList()

private fun optCitations(o: JsonObject): List<Int> =
    (o["sources"] as? JsonArray).orEmpty().asSequence()
        .mapNotNull { wholeNumber(it) }
        .filter { it >= 0 }
        .distinct()
        .take(GenLimits.LIST_ITEMS)
        .toList()

/** A table cell or column name: a string, or a number / boolean written as text. */
private fun cellText(e: JsonElement): String? {
    val p = e as? JsonPrimitive ?: return null
    if (p is JsonNull) return ""
    if (p.isString) return clean(p.content, GenLimits.TITLE_CHARS)
    p.booleanOrNull?.let { return if (it) "yes" else "no" }
    val d = finiteNumber(p) ?: return null
    return formatGenNumber(d)
}

private fun idOf(e: JsonElement?): String? {
    val p = e as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    val raw = if (p.isString) p.content else wholeNumber(p)?.toString() ?: return null
    return clip(raw.trim(), 80).takeIf { it.isNotEmpty() }
}

// ------------------------------------------------------------------ text hygiene

/** Removes control characters (keeping newline and tab) and clips to [max] characters. */
internal fun clean(s: String, max: Int): String {
    val clipped = clip(s, max)
    var needs = false
    for (c in clipped) if (c < ' ' && c != '\n' && c != '\t' || c == '\u007F') { needs = true; break }
    if (!needs) return clipped.trim()
    val sb = StringBuilder(clipped.length)
    for (c in clipped) if (!(c < ' ' && c != '\n' && c != '\t' || c == '\u007F')) sb.append(c)
    return sb.toString().trim()
}

/** Clips to [max] characters without splitting a surrogate pair, adding `…` when cut. */
internal fun clip(s: String, max: Int): String {
    if (s.length <= max) return s
    var end = max - 1
    if (end > 0 && Character.isHighSurrogate(s[end - 1])) end--
    return s.substring(0, end.coerceAtLeast(0)) + "…"
}

/** `3` for 3.0, `2.5`, `0.33` — at most two decimals, no exponent, no trailing zeros. */
fun formatGenNumber(d: Double): String {
    if (!d.isFinite()) return ""
    val absolute = kotlin.math.abs(d)
    if (absolute >= 1e15) return d.toString()
    if (d == Math.rint(d)) return d.toLong().toString()
    if (absolute >= 1e13) return Math.round(d).toString()
    val scaled = Math.round(d * 100.0)
    val negative = scaled < 0
    val abs = kotlin.math.abs(scaled)
    val whole = abs / 100
    val frac = (abs % 100).toInt()
    val fracText = when {
        frac == 0 -> ""
        frac % 10 == 0 -> "." + (frac / 10)
        else -> "." + frac.toString().padStart(2, '0')
    }
    return (if (negative) "-" else "") + whole + fracText
}

private fun utf8Size(s: String): Int {
    var bytes = 0
    var i = 0
    while (i < s.length) {
        val c = s[i]
        bytes += when {
            c.code < 0x80 -> 1
            c.code < 0x800 -> 2
            Character.isHighSurrogate(c) && i + 1 < s.length && Character.isLowSurrogate(s[i + 1]) -> { i++; 4 }
            else -> 3
        }
        if (bytes > GenLimits.MAX_BYTES) return bytes
        i++
    }
    return bytes
}

/** The deepest `{`/`[` nesting outside strings; stops counting once past the limit. */
private fun nestingDepth(s: String): Int {
    var depth = 0
    var max = 0
    var inString = false
    var escaped = false
    for (c in s) {
        if (inString) {
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> inString = false
            }
            continue
        }
        when (c) {
            '"' -> inString = true
            '{', '[' -> {
                depth++
                if (depth > max) max = depth
                if (max > GenLimits.MAX_DEPTH) return max
            }
            '}', ']' -> if (depth > 0) depth--
        }
    }
    return max
}

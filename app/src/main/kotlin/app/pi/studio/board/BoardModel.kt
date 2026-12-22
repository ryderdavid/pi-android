package app.pi.studio.board

import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * A rendered design board as the Mac wrote it (`design/boards/<name>/.renders/manifest.json`). The format
 * belongs to `pi-design-boards` in pi-studio-extensions (openspec add-design-boards); this only reads it.
 */
@Immutable
internal data class DesignBoard(
    val title: String,
    /** True when the board shows an existing product, redrawn. Otherwise it is a concept. */
    val recreation: Boolean,
    val revision: Int,
    val revisions: List<Int>,
    val directions: List<BoardDirection>,
    val tweaks: List<BoardTweak>,
    val screens: List<BoardScreen>,
) {
    fun screensOf(direction: String): List<BoardScreen> = screens.filter { it.direction == direction }
    fun directionName(id: String): String = directions.firstOrNull { it.id == id }?.name ?: id
}

@Immutable internal data class BoardDirection(val id: String, val name: String)

@Immutable
internal data class BoardTweak(val id: String, val label: String, val cssVar: String, val min: Float, val max: Float, val step: Float, val unit: String)

@Immutable
internal data class BoardScreen(
    val direction: String,
    val id: String,
    val title: String,
    val device: String,
    /** CSS pixels. */
    val width: Int,
    val height: Int,
    /** Paths inside `.renders/`; null when the screen could not be drawn. */
    val image: String?,
    val preview: String?,
    val elements: String?,
    val page: String?,
    val values: Map<String, String>,
    val error: String?,
) {
    val key: String get() = "$direction/$id"
}

/** One addressable part of a screen, in CSS pixels. */
@Immutable
internal data class BoardElement(val id: String, val label: String, val text: String?, val x: Float, val y: Float, val w: Float, val h: Float)

internal object BoardFormat {
    const val MAX_SCREENS = 144
    const val MAX_ELEMENTS = 400
    private val PATH = Regex("design/boards/[a-z0-9][a-z0-9-]{0,63}")
    private val RENDER = Regex("""[1-9]\d{0,5}/[a-z0-9][a-z0-9-]{0,140}\.(png|jpg|json|html)""")
    private val CSS_VAR = Regex("--[A-Za-z0-9_-]{1,60}")

    /** The board path of a `board` block, or null when it does not name a board folder. */
    fun boardPath(raw: String): String? = raw.trim().removePrefix("./").trimEnd('/').takeIf { PATH.matches(it) }

    /** Null when the file is not a board manifest. Entries that make no sense are dropped, never guessed. */
    fun board(text: String): DesignBoard? {
        val o = parse(text) ?: return null
        val directions = o.rows("directions").mapNotNull { d ->
            val id = d.text("id") ?: return@mapNotNull null
            BoardDirection(id, d.text("name")?.take(60) ?: id)
        }.distinctBy { it.id }
        val screens = o.rows("screens").take(MAX_SCREENS).mapNotNull(::screen)
            .filter { s -> directions.any { it.id == s.direction } }.distinctBy { it.key }
        val revision = o.int("revision") ?: return null
        if (directions.isEmpty() || screens.isEmpty() || revision < 1) return null
        return DesignBoard(
            title = o.text("title")?.take(200) ?: return null,
            recreation = o.text("fidelity") == "recreation",
            revision = revision,
            revisions = (o["revisions"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull }
                .filter { it > 0 }.plus(revision).distinct().sorted(),
            directions = directions,
            tweaks = o.rows("tweaks").mapNotNull(::tweak),
            screens = screens,
        )
    }

    private fun screen(o: JsonObject): BoardScreen? {
        val width = o.int("width") ?: return null
        val height = o.int("height") ?: return null
        if (width !in 40..4000 || height !in 40..8000) return null
        fun file(key: String, ext: String) = o.text(key)?.takeIf { RENDER.matches(it) && it.endsWith(ext) }
        val id = o.text("id") ?: return null
        val image = file("png", ".png")
        return BoardScreen(
            direction = o.text("direction") ?: return null, id = id, title = o.text("title")?.take(60) ?: id,
            device = o.text("device").orEmpty(), width = width, height = height, image = image,
            preview = file("preview", ".jpg") ?: image, elements = file("elements", ".json"), page = file("html", ".html"),
            values = (o["values"] as? JsonObject).orEmpty().mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }.toMap(),
            error = o.text("error")?.take(300),
        )
    }

    private fun tweak(o: JsonObject): BoardTweak? {
        val name = o.text("var")?.takeIf(CSS_VAR::matches) ?: return null
        val min = o.float("min") ?: return null
        val max = o.float("max") ?: return null
        if (min >= max) return null
        return BoardTweak(
            id = o.text("id") ?: return null, label = o.text("label")?.take(40) ?: name, cssVar = name, min = min, max = max,
            step = o.float("step")?.takeIf { it > 0f } ?: 1f,
            unit = o.text("unit").orEmpty().takeIf { it in UNITS } ?: "",
        )
    }

    private val UNITS = setOf("", "px", "rem", "em", "%", "deg", "ms", "s")

    fun elements(text: String): List<BoardElement> = parse(text)?.rows("elements").orEmpty().take(MAX_ELEMENTS).mapNotNull { o ->
        val id = o.text("id")?.take(200) ?: return@mapNotNull null
        BoardElement(
            id = id, label = o.text("label")?.take(80) ?: id, text = o.text("text")?.take(200),
            x = o.float("x") ?: return@mapNotNull null, y = o.float("y") ?: return@mapNotNull null,
            w = o.float("w") ?: return@mapNotNull null, h = o.float("h") ?: return@mapNotNull null,
        )
    }

    private fun parse(text: String): JsonObject? = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
    private fun JsonObject.rows(key: String): List<JsonObject> = (this[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    private fun JsonElement?.prim(): JsonPrimitive? = this as? JsonPrimitive
    private fun JsonObject.text(key: String): String? = this[key].prim()?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
    private fun JsonObject.int(key: String): Int? = this[key].prim()?.intOrNull
    private fun JsonObject.float(key: String): Float? = this[key].prim()?.doubleOrNull?.toFloat()?.takeIf { it.isFinite() }
}

/**
 * The part of a screen under a tap at ([x], [y]) CSS pixels: the smallest box that holds the point. Small
 * parts are hard to hit when a screen is drawn small, so [slop] CSS pixels around a box count when nothing
 * holds the point itself. A box that covers nearly the whole screen is the screen, not a part.
 */
internal fun elementAt(elements: List<BoardElement>, screen: BoardScreen, x: Float, y: Float, slop: Float = 0f): BoardElement? {
    val limit = screen.width.toFloat() * screen.height * 0.92f
    fun hit(grow: Float) = elements.filter {
        it.w * it.h < limit && x >= it.x - grow && x <= it.x + it.w + grow && y >= it.y - grow && y <= it.y + it.h + grow
    }.minByOrNull { it.w * it.h }
    return hit(0f) ?: if (slop > 0f) hit(slop) else null
}

/** The number in a CSS value such as `18px`, when it carries the [tweak]'s own unit. */
internal fun tweakValue(tweak: BoardTweak, css: String?): Float? =
    css?.trim()?.takeIf { it.endsWith(tweak.unit) }?.removeSuffix(tweak.unit)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() }

internal fun cssNumber(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString() else java.math.BigDecimal(value.toDouble()).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

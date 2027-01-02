package app.pi.ui.a2ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Density
import app.pi.ui.components.PiDepth
import app.pi.ui.components.piFloatingCapsule
import app.pi.ui.components.piHairline
import app.pi.ui.components.piSurface
import app.pi.ui.components.piThumbShadow
import app.pi.ui.components.piUpwardShadow
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import java.lang.reflect.Modifier as JavaModifier
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * The values of the running theme as CSS, for design/kit (openspec generated-mockup-kits). They are read from the theme's own objects and
 * from the modifiers that the components use: no value is written here. Text sizes are for a text size of 100 % and follow `--ts`.
 */
internal object KitTokens {
    private var read: JsonObject? = null
    fun take(): JsonObject? = read.also { read = null }

    @Composable
    fun Read() {
        val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme; val dark = PiTheme.isDark; val density = LocalDensity.current
        val look = LinkedHashMap<String, String>(); val measurer = rememberTextMeasurer()
        for ((name, color) in members<PiPalette>(palette, Long::class.java)) look["color-$name"] = css(color as Long)
        for ((name, color) in members<ColorScheme>(scheme, Long::class.java)) if (name.startsWith("surface") || name.startsWith("on-") || name.startsWith("outline") || name == "background") look["scheme-$name"] = css(color as Long)
        look["color-hairline"] = css(piHairline())
        look["color-on-accent"] = css(palette.contrastOn(palette.accent))
        look["color-on-warning"] = css(palette.contrastOn(palette.warning))
        look["shadow-upward"] = shadows(Modifier.piUpwardShadow(CircleShape, dark), density)
        look["shadow-thumb"] = shadows(Modifier.piThumbShadow(CircleShape, dark), density)
        for (depth in PiDepth.entries) if (depth != PiDepth.Flat) look["shadow-${depth.name.lowercase()}"] = shadows(Modifier.piSurface(depth), density)
        for ((name, lifted) in listOf("capsule" to false, "capsule-lifted" to true)) {
            val capsule = Modifier.piFloatingCapsule(CircleShape, lifted)
            look["shadow-$name"] = shadows(capsule, density)
            val brushes = brushes(capsule)
            check(brushes.size == 2) { "A capsule has a fill and a rim, not ${brushes.size} gradients" }
            look["fill-$name"] = brushes[0]; look["rim-$name"] = brushes[1]
        }
        brushes(Modifier.piSurface(PiDepth.Card)).let { b -> check(b.size == 2) { "A card has a fill and a rim, not ${b.size} gradients" }; look["fill-card"] = b[0]; look["rim-card"] = b[1] }
        val all = LinkedHashMap<String, String>()
        for ((name, dp) in members<PiSpacing>(PiSpacing, Float::class.java)) all["space-$name"] = px(dp as Float)
        for ((name, shape) in members<PiShapes>(PiShapes, RoundedCornerShape::class.java)) {
            shape as RoundedCornerShape
            // A corner in per cent is half of the height, whatever that is.
            val big = Size(10_000f, 10_000f)
            all["radius-$name"] = listOf(shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart).map { it.toPx(big, density) / density.density }.map { if (it > 1000f) "999px" else px(it) }.let { if (it.distinct().size == 1) it[0] else it.joinToString(" ") }
        }
        for ((name, style) in kitType) type(name, style(), all, measurer, density)
        // The words on the app's buttons.
        type("button", MaterialTheme.typography.labelLarge, all, measurer, density)
        all["fade-soft"] = fade("SOFT_EDGE"); all["fade-hard"] = fade("HARD_EDGE")
        fun json(from: Map<String, String>) = buildJsonObject { from.forEach { (k, v) -> put(k, JsonPrimitive(v)) } }
        read = buildJsonObject { put("all", json(all)); put(if (dark) "dark" else "light", json(look)) }
    }

    private fun kebab(name: String) = name.replace(Regex("([a-z0-9])([A-Z])"), "$1-$2").lowercase()
    /** What an object offers of one type, by its getters: `getGap-D9Ej5fM` is gap. */
    private inline fun <reified T : Any> members(of: T, type: Class<*>) = T::class.java.methods
        .filter { it.parameterCount == 0 && it.returnType == type && it.name.startsWith("get") && !JavaModifier.isStatic(it.modifiers) }
        .map { kebab(it.name.removePrefix("get").substringBefore('-').replaceFirstChar(Char::lowercaseChar)) to it.invoke(of)!! }.sortedBy { it.first }.also { check(it.isNotEmpty()) { "Nothing of ${type.simpleName} in ${T::class.simpleName}" } }

    private fun number(value: Float) = String.format(Locale.ROOT, "%.3f", value).trimEnd('0').trimEnd('.').let { if (it == "-0") "0" else it }
    private fun px(value: Float) = number(value) + "px"
    private fun css(value: Long) = css(Color(value.toULong()))
    private fun css(color: Color) = color.toArgb().let { c -> if (color.alpha == 1f) String.format(Locale.ROOT, "#%06x", c and 0xFFFFFF) else "rgba(${c shr 16 and 255}, ${c shr 8 and 255}, ${c and 255}, ${number(color.alpha)})" }

    private fun fields(of: Any) = generateSequence<Class<*>>(of.javaClass) { it.superclass }.flatMap { it.declaredFields.asSequence() }.filter { !JavaModifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }.map { it.name to it.get(of) }
    private fun elements(modifier: Modifier) = modifier.foldIn(emptyList<Modifier.Element>()) { list, element -> list + element }

    /** Android's blur of a radius is a Gaussian of 0.57735 r + 0.5 pixels; CSS names twice the Gaussian. */
    private fun shadows(modifier: Modifier, density: Density): String {
        val found = elements(modifier).flatMap { e -> fields(e).mapNotNull { it.second as? Shadow }.toList() }
        check(found.isNotEmpty()) { "This modifier has no shadow" }
        return found.joinToString(", ") { s -> with(density) { "${px(s.offset.x.value)} ${px(s.offset.y.value)} ${px(2 * (0.57735f * s.radius.toPx() + 0.5f) / this.density)} ${px(s.spread.value)} ${css(s.color.copy(alpha = s.color.alpha * s.alpha))}" } }
    }

    private fun brushes(modifier: Modifier) = elements(modifier).flatMap { e -> fields(e).mapNotNull { it.second as? Brush }.filter { it.javaClass.simpleName == "LinearGradient" }.toList() }.map { brush ->
        val parts = fields(brush).toMap()
        @Suppress("UNCHECKED_CAST") val colors = parts.getValue("colors") as List<Color>
        @Suppress("UNCHECKED_CAST") val stops = parts["stops"] as List<Float>? ?: colors.indices.map { it / (colors.size - 1f) }
        "linear-gradient(${colors.zip(stops) { c, at -> "${css(c)} ${number(at * 100)}%" }.joinToString(", ")})"
    }

    /** The steps of a fade, as the stops of a gradient that is used as a mask: from the edge of the screen to where nothing covers. */
    private fun fade(name: String): String {
        val steps = Class.forName("app.pi.ui.components.PiMaterialKt").getDeclaredField(name).apply { isAccessible = true }.get(null) as List<*>
        return steps.joinToString(", ") { step -> (step as Pair<*, *>).let { "rgba(0, 0, 0, ${number(it.second as Float)}) ${number(it.first as Float * 100)}%" } }
    }

    /**
     * Android gives every letter a width of whole pixels, and a browser does not. Small text becomes up to 2 % narrower by that, enough to
     * break a line elsewhere. This is the difference for each letter of ordinary words, in the size that the kit is drawn in.
     */
    private fun narrower(style: TextStyle, measurer: TextMeasurer, density: Density): Float {
        fun wide(motion: TextMotion) = measurer.measure(WORDS, style.copy(textMotion = motion), softWrap = false, maxLines = 1).getLineRight(0)
        return (wide(TextMotion.Static) - wide(TextMotion.Animated)) / WORDS.length / density.density
    }
    private const val WORDS = "The peak is on Sunday evening, and the last frames of the night were a little dimmer than those of August. I can plot them by filter."

    private fun type(name: String, style: TextStyle, into: MutableMap<String, String>, measurer: TextMeasurer, density: Density) {
        into["type-$name"] = "${style.fontWeight?.weight ?: 400} calc(${px(style.fontSize.value)} * var(--ts)) / calc(${px(style.lineHeight.value)} * var(--ts)) var(--font)"
        into["tracking-$name"] = "calc(${px(style.letterSpacing.value.takeIf { !it.isNaN() } ?: 0f)} * var(--ts) + ${px(narrower(style, measurer, density))})"
    }
}

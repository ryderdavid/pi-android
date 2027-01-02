package app.pi.ui.a2ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.a2ui.AnswerMath
import androidx.compose.runtime.mutableStateMapOf
import app.pi.protocol.a2ui.A2uiElements
import app.pi.ui.components.PiEvenGrid
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiShare
import app.pi.ui.components.PiTimeTrack
import app.pi.ui.components.PiTrackBlock
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piFigureStyle
import app.pi.ui.components.piTrackColor
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.theme.PiContrast
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.StateChip
import app.pi.ui.theme.StateTone
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.RenderChild
import dev.ynagai.a2ui.compose.rememberChildren
import dev.ynagai.a2ui.compose.rememberString
import dev.ynagai.a2ui.core.surface.JsonPointer
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * The frame and the blocks of the assistant's own cards (openspec assistant-made-elements D4). A card gets here
 * only after [A2uiElements.refusal] accepted it, so its properties have the types they should have.
 */
internal object A2uiElementCards {
    val renderers: Map<String, ComponentRenderer> = mapOf(
        A2uiElements.FRAME to ComponentRenderer { s, m -> Frame(s, m) },
        "Words" to ComponentRenderer { s, m -> Words(s, m) },
        "Moment" to ComponentRenderer { s, m -> Moment(s, m) },
        "Box" to ComponentRenderer { s, m -> Ground(s, m) },
        "Grid" to ComponentRenderer { s, m -> Grid(s, m) },
        "Press" to ComponentRenderer { s, m -> Press(s, m) },
        "Show" to ComponentRenderer { s, m -> Show(s, m) },
        "Fold" to ComponentRenderer { s, m -> Fold(s, m) },
        "Badge" to ComponentRenderer { s, m -> Badge(s, m) },
        "Meter" to ComponentRenderer { s, m -> Meter(s, m) },
        "TimeTrack" to ComponentRenderer { s, m -> Track(s, m) },
        "Draw" to ComponentRenderer { s, m -> Drawing(s, m) },
        "Link" to ComponentRenderer { s, m -> Link(s, m) },
    )

    /** What the extension is told (D3). */
    val client = JsonObject(mapOf("blocks" to JsonObject(A2uiElements.BLOCKS.keys.associateWith { JsonPrimitive(A2uiElements.VERSION) })))
}

/** The colour behind the words, so that quiet words stay readable on a toned surface. */
internal val LocalAnswerDrag = compositionLocalOf<MutableMap<String, Double>?> { null }

private val LocalGround = compositionLocalOf<Color?> { null }
/** The present minute of the card, or null outside of one. It moves only while something reads it. */
private val LocalMinute = compositionLocalOf<State<Instant>?> { null }

@Composable
private fun minute(): Instant = (LocalMinute.current ?: remember { mutableStateOf(Instant.now()) }).value

private fun A2uiComponentScope.flag(name: String) = (property(name) as? JsonPrimitive)?.contentOrNull == "true"
private fun A2uiComponentScope.whole(name: String) = (property(name) as? JsonPrimitive)?.intOrNull
private fun A2uiComponentScope.number(value: JsonElement?): Double? = (value as? JsonPrimitive ?: value?.let { JsonPrimitive(dynamicString(it)) })?.contentOrNull?.toDoubleOrNull()?.takeIf { it.isFinite() }

@Composable
private fun tone(name: String?, rest: Color): Color {
    val p = PiTheme.palette
    val color = when (name) { "text" -> p.text; "muted" -> p.muted; "accent" -> p.accent; "success" -> p.success; "warning" -> p.warning; "error" -> p.error; else -> rest }
    val ground = LocalGround.current ?: p.cardBg
    return remember(color, ground) { PiContrast.ensure(color, ground, 4.5) }
}

@Composable
private fun role(name: String?): TextStyle = when (name) {
    "figure" -> piFigureStyle()
    "display" -> PiType.display
    "title" -> PiType.screenTitle
    "heading" -> PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold)
    "caption" -> PiType.caption
    "label" -> PiType.label
    else -> PiType.body
}

@Composable
private fun Frame(scope: A2uiComponentScope, modifier: Modifier) {
    val child = scope.rememberChildren("child").firstOrNull()
    val time = produceState(Instant.now()) { while (true) { value = Instant.now(); delay(60_000 - System.currentTimeMillis() % 60_000) } }
    val transient = if (scope.flag("live")) remember(scope) { mutableStateMapOf<String, Double>() } else null
    GenBlockCard(a2uiIcon(scope.literal("icon")), scope.rememberString("title").orEmpty(), scope.rememberString("meta"), modifier) {
        CompositionLocalProvider(LocalMinute provides time, LocalAnswerDrag provides transient) { if (child != null) scope.RenderChild(child, Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun Say(text: String, scope: A2uiComponentScope, modifier: Modifier, strike: Boolean = false, lines: Int = Int.MAX_VALUE) {
    val role = scope.literal("role")
    val quiet = role == "caption" || role == "label" || strike
    val color = tone(scope.literal("tone"), if (quiet) PiTheme.palette.muted else PiTheme.palette.text)
    val said = tr("$text，已划去", "$text, crossed out")
    Text(
        text, modifier.semantics { if (role in HEADS) heading(); if (strike) contentDescription = said },
        style = role(role).let { if (strike) it.copy(textDecoration = TextDecoration.LineThrough) else it }, color = LocalA2uiOnFill.current ?: color, maxLines = lines, overflow = TextOverflow.Ellipsis,
        textAlign = when (scope.literal("align")) { "center" -> TextAlign.Center; "end" -> TextAlign.End; else -> null },
    )
}
private val HEADS = setOf("display", "title", "heading")

@Composable
private fun Words(scope: A2uiComponentScope, modifier: Modifier) {
    val template = scope.rememberString("text").orEmpty()
    val expression = scope.property("calc")
    val drag = LocalAnswerDrag.current
    val text = if (expression == null || drag == null) template else {
        val n = scope.answerNumber(expression, drag)
        val formatted = when {
            n == null -> "—"
            scope.literal("format") == "cents" -> java.text.NumberFormat.getCurrencyInstance(java.util.Locale.US).format(n / 100)
            scope.literal("format") == "hours" -> {
                val minutes = n.toInt()
                listOfNotNull(if (minutes >= 60) "${minutes / 60} h" else null, if (minutes % 60 != 0 || minutes == 0) "${minutes % 60} min" else null).joinToString(" ")
            }
            else -> java.text.NumberFormat.getNumberInstance().format(n) + when (scope.literal("format")) {
                "degrees" -> "°"
                "percent" -> "%"
                else -> ""
            }
        }
        template.replaceFirst("{}", formatted)
    }
    Say(text, scope, modifier, scope.flag("strike"), scope.whole("lines") ?: Int.MAX_VALUE)
}

internal fun A2uiComponentScope.answerNumber(value: JsonElement?, drag: Map<String, Double>?): Double? {
    if (drag == null || value !is JsonObject || ("op" !in value && AnswerMath.path(value) == null)) return number(value)
    return AnswerMath.evaluate(value) { leaf ->
        drag[AnswerMath.path(leaf)] ?: when (val raw = dynamicString(leaf)) {
            "true" -> 1.0
            "false" -> 0.0
            else -> raw?.toDoubleOrNull()
        }
    }
}

@Composable
private fun Moment(scope: A2uiComponentScope, modifier: Modifier) {
    val zone = ElementTime.zone(scope.rememberString("zone"))
    val at = ElementTime.read(scope.rememberString("at"), zone) ?: return
    val show = scope.literal("show")
    Say(ElementTime.words(show, at, ElementTime.read(scope.rememberString("to"), zone), if (show == "until") minute() else Instant.EPOCH), scope, modifier)
}

/** [content] on a surface of [color], or on the card if there is none. */
@Composable
private fun On(color: Color?, content: @Composable () -> Unit) {
    if (color == null) return content()
    CompositionLocalProvider(LocalGround provides color.compositeOver(LocalGround.current ?: PiTheme.palette.cardBg), content = content)
}

@Composable
private fun Ground(scope: A2uiComponentScope, modifier: Modifier) {
    val child = scope.rememberChildren("child").firstOrNull() ?: return
    val p = PiTheme.palette
    val color = when (scope.literal("tone")) {
        "inset" -> p.pageBg
        "accent" -> p.accent.copy(alpha = 0.14f)
        "success" -> p.success.copy(alpha = 0.14f)
        "warning" -> p.warning.copy(alpha = 0.14f)
        "error" -> p.error.copy(alpha = 0.14f)
        else -> null
    }
    val shape = when (scope.literal("shape")) { "card" -> PiShapes.card; "pill" -> PiShapes.chip; else -> PiShapes.cardInner }
    val pad = when (scope.literal("pad")) { "none" -> 0.dp; "small" -> PiSpacing.small; else -> PiSpacing.cardPadding }
    Box(modifier.clip(shape).then(if (color == null) Modifier else Modifier.background(color)).padding(pad)) { On(color) { scope.RenderChild(child) } }
}

@Composable
private fun Grid(scope: A2uiComponentScope, modifier: Modifier) {
    val children = scope.rememberChildren("children")
    PiEvenGrid(scope.whole("columns") ?: 1, (scope.whole("least") ?: 48).dp, modifier.fillMaxWidth()) { for (child in children) Box { scope.RenderChild(child, Modifier.fillMaxWidth()) } }
}

/** A comparison with a value of the card, or with the time. */
@Composable
private fun A2uiComponentScope.holds(name: String): Boolean {
    val o = property(name) as? JsonObject ?: return false
    val time = o.str("before") != null || o.str("after") != null || o["before"] is JsonObject || o["after"] is JsonObject
    val now = rememberUpdatedState(if (time) minute() else Instant.EPOCH)
    val result by remember(this, name) {
        derivedStateOf {
            fun instant(key: String) = o[key]?.let { ElementTime.read(dynamicString(it), ElementTime.zone(null)) }?.time?.toInstant()
            when {
                "before" in o -> instant("before")?.let { now.value.isBefore(it) } == true
                "after" in o -> instant("after")?.let { !now.value.isBefore(it) } == true
                else -> {
                    val have = o["value"]?.let { dynamicString(it) }.orEmpty()
                    if ("eq" in o) same(have, o["eq"]) else !same(have, o["not"])
                }
            }
        }
    }
    return result
}
private fun same(have: String, want: JsonElement?): Boolean {
    val other = (want as? JsonPrimitive)?.contentOrNull.orEmpty()
    return have == other || have.toDoubleOrNull()?.let { it == other.toDoubleOrNull() } == true
}

@Composable
private fun Press(scope: A2uiComponentScope, modifier: Modifier) {
    val child = scope.rememberChildren("child").firstOrNull() ?: return
    val label = scope.rememberString("label").orEmpty()
    val chosen = if (scope.property("selected") != null) scope.holds("selected") else false
    val fill = if (chosen) PiTheme.palette.accent.copy(alpha = 0.15f) else null
    Box(
        modifier.clip(PiShapes.cardInner).then(if (fill == null) Modifier else Modifier.background(fill))
            .piClickable(role = Role.Button, haptic = PiHaptic.Tick) {
                val place = scope.literal("set") ?: return@piClickable
                val to = scope.value("to") ?: JsonNull
                val now = scope.dynamicString(JsonObject(mapOf("path" to JsonPrimitive(place)))).orEmpty()
                scope.write(JsonPointer.parse(place), if (scope.flag("toggle") && same(now, to)) JsonNull else to)
            }
            .semantics { contentDescription = label; selected = chosen }.heightIn(min = 48.dp).padding(vertical = PiSpacing.tiny),
        contentAlignment = Alignment.Center,
    ) { CompositionLocalProvider(LocalCardPictures provides null) { On(fill) { scope.RenderChild(child) } } }
}

/** Opens a web page (openspec open-links-from-elements D3). It sends nothing, so it works on every card, also an old one. */
@Composable
private fun Link(scope: A2uiComponentScope, modifier: Modifier) {
    val child = scope.rememberChildren("child").firstOrNull() ?: return
    val url = scope.literal("url")?.takeIf(A2uiElements::opens) ?: return scope.RenderChild(child, modifier)
    val host = A2uiElements.host(url)
    val label = scope.rememberString("label").orEmpty()
    val env = LocalA2uiEnv.current
    val uri = LocalUriHandler.current
    val said = tr("$label，打开 $host", "$label, opens $host")
    Column(
        modifier.clip(PiShapes.cardInner).piClickable(role = Role.Button, onClickLabel = tr("打开网页", "Open the page")) {
            val store = env?.agent
            if (store != null && A2uiElements.carries(url, env.toolUrls)) store.pendingUrl = url else runCatching { uri.openUri(url) }
        }.semantics { contentDescription = said }.heightIn(min = 48.dp).padding(vertical = PiSpacing.small),
        verticalArrangement = Arrangement.spacedBy(PiSpacing.small, Alignment.CenterVertically),
    ) {
        CompositionLocalProvider(LocalCardPictures provides null) { scope.RenderChild(child) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            Text(host, Modifier.weight(1f, fill = false), style = PiType.caption, color = tone("accent", PiTheme.palette.accent), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(PiIcons.OpenInNew, null, Modifier.size(14.dp), tint = tone("accent", PiTheme.palette.accent))
        }
    }
}

@Composable
private fun Show(scope: A2uiComponentScope, modifier: Modifier) {
    val child = scope.rememberChildren(if (scope.holds("when")) "then" else "else").firstOrNull() ?: return
    scope.RenderChild(child, modifier)
}

@Composable
private fun Fold(scope: A2uiComponentScope, modifier: Modifier) {
    val head = scope.rememberChildren("head").firstOrNull() ?: return
    val body = scope.rememberChildren("body").firstOrNull()
    val drawnOpen = LocalDrawnState.current?.folds == true
    var open by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(drawnOpen || scope.flag("open")) }
    val fill = if (open) PiTheme.palette.accent.copy(alpha = 0.10f) else null
    val state = if (open) tr("已展开", "Expanded") else tr("已收起", "Collapsed")
    val label = scope.rememberString("label")
    Column(modifier.fillMaxWidth().clip(PiShapes.cardInner).then(if (fill == null) Modifier else Modifier.background(fill))) {
        On(fill) {
            Row(
                Modifier.fillMaxWidth().piClickable(role = Role.Button, onClickLabel = label, haptic = PiHaptic.Tick) { open = !open }.semantics { stateDescription = state }.heightIn(min = 48.dp).padding(vertical = PiSpacing.small),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
            ) {
                val wide = Modifier.weight(1f)
                CompositionLocalProvider(LocalCardPictures provides null) { scope.RenderChild(head, wide) }
                Icon(if (open) PiIcons.ExpandLess else PiIcons.ExpandMore, null, Modifier.padding(end = PiSpacing.tiny).size(18.dp), tint = PiTheme.palette.muted)
            }
            if (open && body != null) Box(Modifier.fillMaxWidth().padding(start = PiSpacing.cardPadding, end = PiSpacing.cardPadding, top = PiSpacing.inline, bottom = PiSpacing.cardPadding)) { scope.RenderChild(body, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun Badge(scope: A2uiComponentScope, modifier: Modifier) {
    val tone = when (scope.literal("tone")) { "accent" -> StateTone.Accent; "success" -> StateTone.Success; "warning" -> StateTone.Warning; "error" -> StateTone.Error; else -> StateTone.Muted }
    StateChip(scope.rememberString("text").orEmpty(), tone, modifier, dot = tone != StateTone.Muted)
}

@Composable
private fun Meter(scope: A2uiComponentScope, modifier: Modifier) {
    val drag = LocalAnswerDrag.current
    val value = scope.answerNumber(scope.property("value"), drag) ?: 0.0
    val of = scope.answerNumber(scope.property("of"), drag)?.takeIf { it > 0 } ?: 1.0
    PiShare((value / of).toFloat(), scope.literal("style") == "ring", tone(scope.literal("tone"), PiTheme.palette.accent), scope.rememberString("label").orEmpty(), modifier, exact = drag != null)
}

@Composable
private fun Track(scope: A2uiComponentScope, modifier: Modifier) {
    val zone = ElementTime.zone(scope.rememberString("zone"))
    val first = scope.whole("from") ?: 0
    val last = (scope.whole("to") ?: 24).coerceAtLeast(first + 1)
    val list = scope.rememberArray("blocks")
    val times = remember(scope, list, zone) {
        list.mapNotNull { b -> ElementTime.read(b["start"]?.let(scope::dynamicString), zone)?.let { Triple(it, ElementTime.read(b["end"]?.let(scope::dynamicString), zone), b.str("state") != "unsure") } }
    }
    val day = ElementTime.read(scope.rememberString("day"), zone)?.time?.toLocalDate() ?: times.firstOrNull()?.first?.time?.toLocalDate()
    val now = if (scope.flag("now") && day != null) minute().atZone(zone).takeIf { it.toLocalDate() == day }?.let { ElementTime.hours(it, day) } else null
    // An event of the whole day fills the line instead of sitting at midnight.
    val blocks = if (day == null) emptyList() else times.map { (at, to, sure) ->
        if (at.day) PiTrackBlock(first.toFloat(), last.toFloat(), sure) else PiTrackBlock(ElementTime.hours(at.time, day), to?.let { ElementTime.hours(it.time, day) }, sure)
    }
    PiTimeTrack(first, last, blocks, now, scope.flag("unknown"), if (scope.flag("hours")) ElementTime::hour else null, scope.rememberString("label").orEmpty(), modifier)
}

@Composable
private fun Drawing(scope: A2uiComponentScope, modifier: Modifier) {
    val wide = scope.whole("width") ?: return; val tall = scope.whole("height") ?: return
    val shapes = remember(scope) { (scope.property("shapes") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty() }
    val paths = remember(shapes) { shapes.map { s -> s.str("d")?.let { d -> runCatching { PathParser().parsePathString(d).toPath() }.getOrNull() } ?: Path() } }
    val label = scope.rememberString("label").orEmpty()
    val p = PiTheme.palette
    val line = MaterialTheme.colorScheme.outlineVariant; val track = piTrackColor()
    fun ink(name: String?): Color? = when (name) { "text" -> p.text; "muted" -> p.muted; "accent" -> p.accent; "success" -> p.success; "warning" -> p.warning; "error" -> p.error; "line" -> line; "track" -> track; else -> null }
    val drag = LocalAnswerDrag.current
    val bounds = if (drag == null) modifier else modifier.clipToBounds()
    Canvas(bounds.width(wide.dp).height(tall.dp).then(if (label.isBlank()) Modifier else Modifier.semantics { contentDescription = label })) {
        val fit = minOf(size.width / wide.dp.toPx(), size.height / tall.dp.toPx())
        // One unit of a shape is one dp, or less where there is no room.
        scale(density * fit, Offset.Zero) {
            shapes.forEachIndexed { i, s ->
                fun n(key: String) = (scope.answerNumber(s[key], drag) ?: 0.0).let {
                    if (drag == null) it else when (key) {
                        "r", "rx", "ry" -> it.coerceIn(0.0, 720.0)
                        else -> it.coerceIn(-720.0, 720.0)
                    }
                }.toFloat()
                val at = Offset(n("x"), n("y"))
                val stroke = Stroke((scope.number(s["thick"]) ?: 2.0).toFloat(), cap = StrokeCap.Round)
                fun paint(color: Color, how: DrawStyle) {
                    when (s.str("kind")) {
                        "line" -> drawLine(color, at, Offset(n("x2"), n("y2")), stroke.width, StrokeCap.Round)
                        "circle" -> drawCircle(color, n("r"), at, style = how)
                        "ellipse" -> drawOval(color, at - Offset(n("rx"), n("ry")), Size(n("rx") * 2, n("ry") * 2), style = how)
                        "arc" -> drawArc(color, n("start"), n("sweep"), (s["wedge"] as? JsonPrimitive)?.contentOrNull == "true", at - Offset(n("r"), n("r")), Size(n("r") * 2, n("r") * 2), style = how)
                        "path" -> drawPath(paths[i], color, style = how)
                    }
                }
                val fill = ink(s.str("fill")); val edge = ink(s.str("stroke"))
                if (fill != null && s.str("kind") != "line") paint(fill, Fill)
                if (edge != null) paint(edge, stroke) else if (s.str("fill") == null && s.str("stroke") == null) paint(p.text, stroke)
            }
        }
    }
}

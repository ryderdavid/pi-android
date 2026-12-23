package app.pi.ui.a2ui

import com.composables.icons.lucide.Circle
import com.composables.icons.lucide.CircleDot
import com.composables.icons.lucide.ListFilter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSlider
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.ListOrdered
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.ThumbsDown
import com.composables.icons.lucide.ThumbsUp
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.rememberAction
import dev.ynagai.a2ui.compose.rememberNumber
import dev.ynagai.a2ui.compose.rememberString
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Input composites (task 3.1). Values are written to their bound paths as they change, so
 * a Button elsewhere in the surface can send them; components with their own submit add
 * what they collected to its context. Drags never trap the chat's scroll (D15): reorder
 * starts only from a grip, placement only from a long-press, both keep a 24 dp gutter and
 * keep arrow buttons for TalkBack and precise moves.
 */
internal object A2uiInputs {
    val renderers: Map<String, ComponentRenderer> = mapOf(
        "Stepper" to ComponentRenderer { s, m -> A2Stepper(s, m) },
        "RangeSlider" to ComponentRenderer { s, m -> A2RangeSlider(s, m) },
        "Rating" to ComponentRenderer { s, m -> A2Rating(s, m) },
        "Rank" to ComponentRenderer { s, m -> A2Rank(s, m) },
        "Quadrant" to ComponentRenderer { s, m -> A2Quadrant(s, m) },
        "Allocate" to ComponentRenderer { s, m -> A2Allocate(s, m) },
        "Shortlist" to ComponentRenderer { s, m -> A2Shortlist(s, m) },
        "Recurrence" to ComponentRenderer { s, m -> A2Recurrence(s, m) },
        "DateRange" to ComponentRenderer { s, m -> A2DateRange(s, m) },
    )
}

private val GUTTER = 24.dp

internal fun num(v: Double): JsonPrimitive = if (v % 1.0 == 0.0 && kotlin.math.abs(v) < 1e15) JsonPrimitive(v.toLong()) else JsonPrimitive(v)

@Composable
private fun Label(text: String?) {
    if (!text.isNullOrBlank()) Text(text, style = PiType.label, color = PiTheme.palette.muted, modifier = Modifier.padding(bottom = PiSpacing.small))
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .piClickable(enabled = enabled, role = Role.Button, onClickLabel = label, haptic = PiHaptic.Tick, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) PiTheme.palette.text else PiTheme.palette.dim, modifier = Modifier.size(18.dp))
    }
}

// --------------------------------------------------------------------------- Stepper

@Composable
private fun A2Stepper(scope: A2uiComponentScope, modifier: Modifier) {
    val value = scope.rememberNumber("value") ?: 0.0
    val min = scope.rememberNumber("min") ?: 0.0
    val max = scope.rememberNumber("max") ?: Double.MAX_VALUE
    val step = (scope.rememberNumber("step") ?: 1.0).takeIf { it > 0 } ?: 1.0
    val unit = scope.rememberString("unit")
    val editable = LocalA2uiEnv.current?.interactive == true
    fun set(v: Double) = scope.writeValue("value", num(v.coerceIn(min, max)))
    Column(modifier.fillMaxWidth()) {
        Label(scope.text("label"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
            RoundButton(PiIcons.Remove, tr("减少", "Decrease"), editable && value - step >= min) { set(value - step) }
            Text(
                text = listOfNotNull(num(value).content, unit).joinToString(" "),
                style = PiType.title,
                color = PiTheme.palette.text,
                modifier = Modifier.width(96.dp).semantics { contentDescription = listOfNotNull(num(value).content, unit).joinToString(" ") },
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            RoundButton(PiIcons.Add, tr("增加", "Increase"), editable && value + step <= max) { set(value + step) }
        }
    }
}

// ----------------------------------------------------------------------- RangeSlider

@Composable
private fun A2RangeSlider(scope: A2uiComponentScope, modifier: Modifier) {
    val min = (scope.rememberNumber("min") ?: 0.0).toFloat()
    val max = (scope.rememberNumber("max") ?: 100.0).toFloat().let { if (it <= min) min + 1f else it }
    val step = (scope.rememberNumber("step") ?: 0.0).toFloat()
    val minGap = (scope.rememberNumber("minGap") ?: 0.0).toFloat()
    val low = (scope.rememberNumber("low") ?: min.toDouble()).toFloat()
    val high = (scope.rememberNumber("high") ?: max.toDouble()).toFloat()
    val unit = scope.rememberString("unit")
    val editable = LocalA2uiEnv.current?.interactive == true
    val view = LocalView.current
    val palette = PiTheme.palette
    var dragging by remember { mutableStateOf<ClosedFloatingPointRange<Float>?>(null) }
    val shown = dragging ?: (low..high)
    val steps = if (step > 0f) ((max - min) / step).roundToInt() - 1 else 0
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(scope.text("label").orEmpty(), style = PiType.label, color = palette.muted, modifier = Modifier.weight(1f))
            Text("${num(shown.start.toDouble()).content} – ${num(shown.endInclusive.toDouble()).content}${unit?.let { " $it" }.orEmpty()}", style = PiType.numeric, color = palette.text)
        }
        // Material 3's own range slider, in Pi colours: it drags horizontally, so no handle is needed (D15).
        RangeSlider(
            value = shown,
            onValueChange = { r -> if (r.endInclusive - r.start >= minGap) dragging = r },
            valueRange = min..max,
            steps = steps.coerceAtLeast(0),
            enabled = editable,
            onValueChangeFinished = {
                val r = dragging ?: return@RangeSlider
                PiTactile.tick(view)
                scope.writeValue("low", num(r.start.toDouble()))
                scope.writeValue("high", num(r.endInclusive.toDouble()))
                dragging = null
            },
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                activeTickColor = palette.contrastOn(palette.accent),
                inactiveTickColor = palette.dim,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        )
    }
}

// ------------------------------------------------------------------------ Shortlist

/** "€118", "118 ms": a currency sign goes in front, any other unit behind. */
internal fun amountText(value: Double, unit: String?): String {
    val n = num(value).content
    return when {
        unit.isNullOrBlank() -> n
        unit.length == 1 && Character.getType(unit[0]) == Character.CURRENCY_SYMBOL.toInt() -> unit + n
        unit == "%" -> "$n%"
        else -> "$n $unit"
    }
}

/**
 * Options that dim as the owner drags a limit below their amount (openspec add-live-bench D13).
 * Nothing is sent while dragging, and an option over the limit can still be chosen.
 */
@Composable
private fun A2Shortlist(scope: A2uiComponentScope, modifier: Modifier) {
    val items = scope.rememberArray("items").take(12)
    val min = (scope.rememberNumber("min") ?: 0.0).toFloat()
    val max = (scope.rememberNumber("max") ?: 100.0).toFloat().let { if (it <= min) min + 1f else it }
    val step = (scope.rememberNumber("step") ?: 0.0).toFloat()
    val stored = (scope.rememberNumber("limit") ?: max.toDouble()).toFloat().coerceIn(min, max)
    val chosen = scope.rememberString("value")
    val unit = scope.rememberString("unit")
    val submit = scope.rememberAction("submit")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val palette = PiTheme.palette
    var dragging by remember { mutableStateOf<Float?>(null) }
    val limit = (dragging ?: stored).let { if (step > 0f) (min + ((it - min) / step).roundToInt() * step).coerceIn(min, max) else it }.toDouble()
    val picked = items.firstOrNull { it.str("id") == chosen }
    GenBlockCard(glyph = Lucide.ListFilter, name = scope.text("title") ?: tr("候选", "Shortlist"), meta = null, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(scope.text("label") ?: tr("上限", "Up to"), style = PiType.body, color = palette.text, modifier = Modifier.weight(1f))
            Text(amountText(limit, unit), style = PiType.numeric, color = palette.accent)
        }
        app.pi.ui.components.PiSlider(
            value = limit.toFloat(),
            onValueChange = { dragging = it },
            valueRange = min..max,
            enabled = editable,
            onValueChangeFinished = {
                if (dragging != null) { PiTactile.tick(view); scope.writeValue("limit", num(limit)); dragging = null }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { stateDescription = amountText(limit, unit) },
        )
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(PiSpacing.tiny)) {
            for (item in items) {
                val id = item.str("id") ?: continue
                val amount = (item["amount"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
                val over = amount?.minus(limit)?.takeIf { it > 0 }
                val on = id == chosen
                Row(
                    Modifier.fillMaxWidth().clip(PiShapes.cardInner)
                        .background(if (on) palette.selectedBg else androidx.compose.ui.graphics.Color.Transparent)
                        .selectable(selected = on, enabled = editable, role = Role.RadioButton) { PiTactile.tick(view); scope.writeValue("value", JsonPrimitive(id)) }
                        .heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(if (on) Lucide.CircleDot else Lucide.Circle, null, tint = if (on) palette.accent else palette.muted, modifier = Modifier.size(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.str("label").orEmpty(), style = PiType.body.copy(fontWeight = FontWeight.Medium), color = if (over != null) palette.muted else palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        item.str("detail")?.let { Text(it, style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                    if (amount != null) Column(horizontalAlignment = Alignment.End) {
                        Text(amountText(amount, unit), style = PiType.body.copy(fontWeight = FontWeight.Medium), color = if (over != null) palette.muted else palette.text)
                        if (over != null) amountText(over, unit).let { Text(tr("超出 $it", "$it over"), style = PiType.caption, color = palette.error) }
                    }
                }
            }
        }
        if (editable && submit != null) {
            val label = picked?.str("label").orEmpty()
            PiPrimaryButton(
                if (picked == null) tr("先选一个", "Pick one") else tr("选 $label", "Use $label"),
                enabled = picked != null && env?.canSend == true,
                modifier = Modifier.fillMaxWidth().padding(top = PiSpacing.inline),
                onClick = { scope.fire(submit, label, env, view, mapOf("id" to JsonPrimitive(chosen.orEmpty()), "limit" to num(limit))) },
            )
            A2uiSendCaption(env)
        }
    }
}

// --------------------------------------------------------------------------- Rating

@Composable
private fun A2Rating(scope: A2uiComponentScope, modifier: Modifier) {
    val thumbs = scope.literal("style") == "thumbs"
    val max = (scope.rememberNumber("max") ?: 5.0).toInt().coerceIn(1, 10)
    val value = (scope.rememberNumber("value") ?: 0.0).toInt()
    val rate = scope.rememberAction("rate")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val palette = PiTheme.palette
    fun pick(v: Int, label: String) {
        PiTactile.tick(view)
        scope.writeValue("value", JsonPrimitive(v))
        if (rate != null) scope.fire(rate, label, env, view, mapOf(if (thumbs) "up" to JsonPrimitive(v > 0) else "stars" to JsonPrimitive(v)))
    }
    Column(modifier) {
        Label(scope.text("label"))
        Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.small), verticalAlignment = Alignment.CenterVertically) {
            if (thumbs) {
                for ((v, icon, label) in listOf(Triple(1, Lucide.ThumbsUp, tr("有用", "Helpful")), Triple(-1, Lucide.ThumbsDown, tr("没用", "Not helpful")))) {
                    val on = value == v
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .background(if (on) palette.selectedBg else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .piClickable(enabled = editable, role = Role.Button, onClickLabel = label, haptic = PiHaptic.None) { pick(v, label) }
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, null, tint = if (on) palette.accent else palette.muted, modifier = Modifier.size(20.dp)) }
                }
            } else {
                for (i in 1..max) {
                    val label = tr("$i 星", "$i of $max")
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .piClickable(enabled = editable, role = Role.Button, onClickLabel = label, haptic = PiHaptic.None) { pick(i, tr("评分 $i / $max", "Rated $i of $max")) }
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.Star, null, tint = if (i <= value) palette.warning else palette.dim, modifier = Modifier.size(24.dp)) }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------- Rank

@Composable
private fun A2Rank(scope: A2uiComponentScope, modifier: Modifier) {
    val items = scope.rememberArray("items").take(8)
    val bound by remember(scope) { derivedStateOf { (scope.value("order") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } } }
    val submit = scope.rememberAction("submit")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val density = LocalDensity.current
    val ids = items.mapIndexed { i, o -> o.str("id") ?: "i$i" }
    val labels = ids.zip(items.map { it.str("label").orEmpty() }).toMap()
    val order = (bound.orEmpty().filter { it in ids }).let { kept -> kept + ids.filter { it !in kept } }
    fun write(next: List<String>) = scope.writeValue("order", JsonArray(next.map { JsonPrimitive(it) }))
    fun move(id: String, delta: Int) {
        val i = order.indexOf(id); val j = i + delta
        if (i < 0 || j !in order.indices) return
        PiTactile.tick(view)
        write(order.toMutableList().also { it.add(j, it.removeAt(i)) })
    }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    val rowPx = with(density) { 56.dp.toPx() }
    GenBlockCard(glyph = Lucide.ListOrdered, name = scope.text("title") ?: tr("排序", "Rank"), meta = tr("拖动或用箭头", "drag or use arrows"), modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            order.forEachIndexed { index, id ->
                val dragging = draggingId == id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .graphicsLayer { translationY = if (dragging) dragDy else 0f; shadowElevation = if (dragging) 8f else 0f }
                        .clip(PiShapes.cardInner)
                        .background(if (dragging) PiTheme.palette.selectedBg else PiTheme.palette.pageBg)
                        .padding(end = GUTTER),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The grip is the only place a drag starts.
                    Box(
                        Modifier
                            .size(44.dp, 48.dp)
                            .then(
                                if (editable) Modifier.pointerInput(id, order) {
                                    detectDragGestures(
                                        onDragStart = { PiTactile.tick(view); draggingId = id; dragDy = 0f },
                                        onDragEnd = { draggingId = null; dragDy = 0f },
                                        onDragCancel = { draggingId = null; dragDy = 0f },
                                    ) { change, amount ->
                                        change.consume()
                                        dragDy += amount.y
                                        val cur = order.indexOf(id)
                                        if (dragDy > rowPx * 0.6f && cur < order.lastIndex) { move(id, 1); dragDy -= rowPx }
                                        else if (dragDy < -rowPx * 0.6f && cur > 0) { move(id, -1); dragDy += rowPx }
                                    }
                                } else Modifier,
                            ),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.GripVertical, null, tint = PiTheme.palette.dim, modifier = Modifier.size(18.dp)) }
                    Text("${index + 1}", style = PiType.numeric, color = PiTheme.palette.accent, modifier = Modifier.width(24.dp))
                    Text(labels[id].orEmpty(), style = PiType.body.copy(fontWeight = FontWeight.Medium), color = PiTheme.palette.text, modifier = Modifier.weight(1f))
                    if (editable) {
                        ArrowButton(Lucide.ArrowUp, tr("上移 ${labels[id]}", "Move ${labels[id]} up"), index > 0) { move(id, -1) }
                        ArrowButton(Lucide.ArrowDown, tr("下移 ${labels[id]}", "Move ${labels[id]} down"), index < order.lastIndex) { move(id, 1) }
                    }
                }
            }
            if (editable && submit != null) {
                Row(Modifier.fillMaxWidth().padding(top = PiSpacing.inline), horizontalArrangement = Arrangement.End) {
                    PiPrimaryButton(tr("就这个顺序", "Use this order"), compact = true, enabled = env?.canSend == true, onClick = {
                        scope.fire(submit, order.mapNotNull { labels[it] }.joinToString(" › "), env, view, mapOf("order" to JsonArray(order.map { JsonPrimitive(it) })))
                    })
                }
                A2uiSendCaption(env)
            }
        }
    }
}

@Composable
private fun ArrowButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp, 48.dp).clip(PiShapes.tag)
            .piClickable(enabled = enabled, role = Role.Button, onClickLabel = label, haptic = PiHaptic.None, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) PiTheme.palette.muted else PiTheme.palette.dim.copy(alpha = 0.35f), modifier = Modifier.size(16.dp)) }
}

// ------------------------------------------------------------------------- Quadrant

@Composable
private fun A2Quadrant(scope: A2uiComponentScope, modifier: Modifier) {
    val items = scope.rememberArray("items").take(12)
    val positions by remember(scope) { derivedStateOf { scope.value("positions") as? JsonObject } }
    val submit = scope.rememberAction("submit")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true && (scope.value("input") as? JsonPrimitive)?.contentOrNull != "false"
    val view = LocalView.current
    val palette = PiTheme.palette
    val ids = items.mapIndexed { i, o -> o.str("id") ?: "q$i" }
    fun pos(i: Int): Pair<Float, Float> {
        val p = positions?.get(ids[i]) as? JsonObject
        val x = (p?.get("x") as? JsonPrimitive)?.doubleOrNull ?: (items[i]["x"] as? JsonPrimitive)?.doubleOrNull ?: 0.5
        val y = (p?.get("y") as? JsonPrimitive)?.doubleOrNull ?: (items[i]["y"] as? JsonPrimitive)?.doubleOrNull ?: 0.5
        return x.toFloat().coerceIn(0f, 1f) to y.toFloat().coerceIn(0f, 1f)
    }
    fun place(i: Int, x: Float, y: Float) {
        val map = LinkedHashMap<String, JsonElement>(positions ?: emptyMap())
        map[ids[i]] = JsonObject(mapOf("x" to JsonPrimitive((x * 100).roundToInt() / 100.0), "y" to JsonPrimitive((y * 100).roundToInt() / 100.0)))
        scope.writeValue("positions", JsonObject(map))
    }
    var boardW by remember { mutableFloatStateOf(1f) }
    var boardH by remember { mutableFloatStateOf(1f) }
    val dot = with(LocalDensity.current) { 28.dp.toPx() }
    GenBlockCard(glyph = PiIcons.Tune, name = scope.text("title") ?: tr("二维定位", "Place on the grid"), meta = if (editable) tr("长按拖动", "long-press to move") else null, modifier = modifier) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(PiShapes.cardInner)
                        .background(palette.pageBg)
                        .border(PiSpacing.hairlineThin, MaterialTheme.colorScheme.outlineVariant, PiShapes.cardInner)
                        .onSizeChanged { boardW = it.width.toFloat(); boardH = it.height.toFloat() },
                ) {
                    Box(Modifier.align(Alignment.Center).fillMaxWidth().height(PiSpacing.hairlineThin).background(MaterialTheme.colorScheme.outlineVariant))
                    Box(Modifier.align(Alignment.Center).width(PiSpacing.hairlineThin).height(240.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    items.forEachIndexed { i, item ->
                        val (x, y) = pos(i)
                        var live by remember(ids[i]) { mutableStateOf<Pair<Float, Float>?>(null) }
                        val (px, py) = live ?: (x to y)
                        val label = item.str("label").orEmpty()
                        val step = 0.1f
                        Row(
                            modifier = Modifier
                                .offset { IntOffset((px * (boardW - dot)).roundToInt(), ((1f - py) * (boardH - dot)).roundToInt()) }
                                .then(
                                    if (editable) Modifier.pointerInput(ids[i]) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { PiTactile.tick(view); live = x to y },
                                            onDragEnd = { live?.let { (lx, ly) -> place(i, lx, ly) }; live = null },
                                            onDragCancel = { live = null },
                                        ) { change, amount ->
                                            change.consume()
                                            val (lx, ly) = live ?: (x to y)
                                            live = (lx + amount.x / (boardW - dot)).coerceIn(0f, 1f) to (ly - amount.y / (boardH - dot)).coerceIn(0f, 1f)
                                        }
                                    } else Modifier,
                                )
                                .semantics {
                                    contentDescription = label
                                    if (editable) customActions = listOf(
                                        CustomAccessibilityAction(tr("右移", "Move right")) { place(i, x + step, y); true },
                                        CustomAccessibilityAction(tr("左移", "Move left")) { place(i, x - step, y); true },
                                        CustomAccessibilityAction(tr("上移", "Move up")) { place(i, x, y + step); true },
                                        CustomAccessibilityAction(tr("下移", "Move down")) { place(i, x, y - step); true },
                                    )
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(if (live != null) palette.accent else palette.selectedBg), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", style = PiType.label, color = if (live != null) palette.contrastOn(palette.accent) else palette.accent)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = PiSpacing.small)) {
                    Text(scope.text("xLabel").orEmpty() + " →", style = PiType.caption, color = palette.muted, modifier = Modifier.weight(1f))
                    Text("↑ " + scope.text("yLabel").orEmpty(), style = PiType.caption, color = palette.muted)
                }
            }
            // The scroll gutter: nothing here can start a drag (D15).
            Spacer(Modifier.width(GUTTER))
        }
        Column(Modifier.padding(top = PiSpacing.inline), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEachIndexed { i, item -> Text("${i + 1}. ${item.str("label").orEmpty()}", style = PiType.caption, color = palette.text) }
        }
        if (editable && submit != null) {
            Row(Modifier.fillMaxWidth().padding(top = PiSpacing.inline), horizontalArrangement = Arrangement.End) {
                PiPrimaryButton(tr("就这样", "Done"), compact = true, enabled = env?.canSend == true, onClick = {
                    val all = JsonObject(ids.indices.associate { i -> val (x, y) = pos(i); ids[i] to JsonObject(mapOf("x" to JsonPrimitive(x), "y" to JsonPrimitive(y))) })
                    scope.fire(submit, tr("放好了 ${ids.size} 项", "Placed ${ids.size} items"), env, view, mapOf("positions" to all))
                })
            }
            A2uiSendCaption(env)
        }
    }
}

// ------------------------------------------------------------------------- Allocate

@Composable
private fun A2Allocate(scope: A2uiComponentScope, modifier: Modifier) {
    val buckets = scope.rememberArray("buckets")
    val total = scope.rememberNumber("total") ?: 100.0
    val unit = scope.rememberString("unit") ?: "%"
    val bound by remember(scope) { derivedStateOf { scope.value("values") as? JsonObject } }
    val submit = scope.rememberAction("submit")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val ids = buckets.mapIndexed { i, b -> b.str("id") ?: "b$i" }
    fun valueOf(i: Int): Double = ((bound?.get(ids[i]) ?: buckets[i]["value"]) as? JsonPrimitive)?.doubleOrNull ?: 0.0
    val values = ids.indices.map(::valueOf)
    val sum = values.sum()
    val balanced = kotlin.math.abs(sum - total) < 0.5
    GenBlockCard(glyph = Lucide.ChartPie, name = scope.text("title") ?: tr("分配", "Allocate"), meta = "${num(sum).content} / ${num(total).content} $unit", modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            buckets.forEachIndexed { i, b ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(b.str("label").orEmpty(), style = PiType.body, color = PiTheme.palette.text, modifier = Modifier.weight(1f))
                        Text("${num(values[i]).content} $unit", style = PiType.numeric, color = PiTheme.palette.text)
                    }
                    PiSlider(
                        value = values[i].toFloat(),
                        onValueChange = { v ->
                            val map = LinkedHashMap<String, JsonElement>()
                            ids.forEachIndexed { j, id -> map[id] = num(if (j == i) v.roundToInt().toDouble() else values[j]) }
                            scope.writeValue("values", JsonObject(map))
                        },
                        valueRange = 0f..total.toFloat(),
                        enabled = editable,
                        onValueChangeFinished = { PiTactile.tick(view) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    )
                }
            }
            if (!balanced) {
                Text(tr("还差 ${num(total - sum).content} $unit", "${num(total - sum).content} $unit left to place").let { if (sum > total) tr("超出 ${num(sum - total).content} $unit", "${num(sum - total).content} $unit over") else it },
                    style = PiType.caption, color = PiTheme.palette.warning)
            }
            if (editable && submit != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    PiPrimaryButton(tr("就这样分", "Use this split"), compact = true, enabled = balanced && env?.canSend == true, onClick = {
                        val split = JsonObject(ids.indices.associate { ids[it] to num(values[it]) })
                        scope.fire(submit, buckets.mapIndexed { i, b -> "${b.str("label")} ${num(values[i]).content}$unit" }.joinToString(" · "), env, view, mapOf("split" to split))
                    })
                }
                A2uiSendCaption(env)
            }
        }
    }
}

// ----------------------------------------------------------------------- Recurrence

private val DAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")

@Composable
private fun A2Recurrence(scope: A2uiComponentScope, modifier: Modifier) {
    val editable = LocalA2uiEnv.current?.interactive == true
    val view = LocalView.current
    var freq by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(scope.literal("freq")?.uppercase() ?: "WEEKLY") }
    var byDay by rememberSaveable(scope.surfaceId, scope.component.id) {
        mutableStateOf((scope.value("byDay") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.uppercase()?.take(2) }?.joinToString(",") ?: "")
    }
    var interval by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf((scope.value("interval") as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 1) }
    fun commit() {
        val parts = mutableListOf("FREQ=$freq")
        if (interval > 1) parts += "INTERVAL=$interval"
        if (freq == "WEEKLY" && byDay.isNotBlank()) parts += "BYDAY=$byDay"
        scope.writeValue("rrule", JsonPrimitive(parts.joinToString(";")))
    }
    val dayNames = listOf(tr("一", "Mo"), tr("二", "Tu"), tr("三", "We"), tr("四", "Th"), tr("五", "Fr"), tr("六", "Sa"), tr("日", "Su"))
    GenBlockCard(glyph = Lucide.Repeat, name = scope.text("label") ?: tr("重复", "Repeat"), meta = null, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                for ((f, l) in listOf("DAILY" to tr("每天", "Daily"), "WEEKLY" to tr("每周", "Weekly"), "MONTHLY" to tr("每月", "Monthly"))) {
                    PiChip(text = l, selected = freq == f, enabled = editable, onClick = { PiTactile.tick(view); freq = f; commit() })
                }
            }
            if (freq == "WEEKLY") Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val set = byDay.split(',').filter { it.isNotBlank() }.toSet()
                DAYS.forEachIndexed { i, d ->
                    val on = d in set
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(if (on) PiTheme.palette.accent else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .piClickable(enabled = editable, role = Role.Checkbox, onClickLabel = dayNames[i], haptic = PiHaptic.Tick) {
                                byDay = DAYS.filter { it in (if (on) set - d else set + d) }.joinToString(","); commit()
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text(dayNames[i], style = PiType.label, color = if (on) PiTheme.palette.contrastOn(PiTheme.palette.accent) else PiTheme.palette.text) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                Text(tr("每", "Every"), style = PiType.body, color = PiTheme.palette.muted)
                RoundButton(PiIcons.Remove, tr("减少", "Fewer"), editable && interval > 1) { interval -= 1; commit() }
                Text("$interval", style = PiType.numeric, color = PiTheme.palette.text)
                RoundButton(PiIcons.Add, tr("增加", "More"), editable && interval < 30) { interval += 1; commit() }
                Text(when (freq) { "DAILY" -> tr("天", "days"); "MONTHLY" -> tr("个月", "months"); else -> tr("周", "weeks") }, style = PiType.body, color = PiTheme.palette.muted)
            }
        }
    }
}

// ------------------------------------------------------------------------ DateRange

@Composable
private fun A2DateRange(scope: A2uiComponentScope, modifier: Modifier) {
    val start = scope.rememberString("start").orEmpty()
    val end = scope.rememberString("end").orEmpty()
    val maxNights = scope.rememberNumber("maxNights")?.toLong()
    val editable = LocalA2uiEnv.current?.interactive == true
    var picking by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(0) }
    val nights = run {
        val a = A2uiDates.parseDate(start); val b = A2uiDates.parseDate(end)
        if (a != null && b != null) java.time.temporal.ChronoUnit.DAYS.between(a, b) else null
    }
    Column(modifier.fillMaxWidth()) {
        Label(scope.text("label"))
        Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            A2uiPickerField(A2uiDates.display(start, true, false) ?: tr("开始", "Start"), start.isBlank(), Lucide.Calendar, editable, { picking = 1 }, Modifier.weight(1f))
            A2uiPickerField(A2uiDates.display(end, true, false) ?: tr("结束", "End"), end.isBlank(), Lucide.Calendar, editable, { picking = 2 }, Modifier.weight(1f))
        }
        when {
            nights != null && nights < 0 -> Text(tr("结束早于开始", "Ends before it starts"), style = PiType.caption, color = PiTheme.palette.error, modifier = Modifier.padding(top = PiSpacing.tiny))
            nights != null && maxNights != null && nights > maxNights -> Text(tr("最多 $maxNights 晚", "At most $maxNights nights"), style = PiType.caption, color = PiTheme.palette.warning, modifier = Modifier.padding(top = PiSpacing.tiny))
            nights != null -> Text(tr("$nights 晚", "$nights nights"), style = PiType.caption, color = PiTheme.palette.muted, modifier = Modifier.padding(top = PiSpacing.tiny))
        }
    }
    if (picking != 0) {
        A2uiDateTimeDialog(
            initial = if (picking == 1) start else end.ifBlank { start },
            enableDate = true,
            enableTime = false,
            onDismiss = { picking = 0 },
            onPicked = { value ->
                if (picking == 1) {
                    scope.writeValue("start", JsonPrimitive(value))
                    val e = A2uiDates.parseDate(end); val s = LocalDate.parse(value)
                    if (e == null || e.isBefore(s)) { picking = 2; return@A2uiDateTimeDialog }
                } else scope.writeValue("end", JsonPrimitive(value))
                picking = 0
            },
        )
    }
}

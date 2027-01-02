package app.pi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.a2ui.A2uiCheckMark
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

// A question about what will be sent, value by value (openspec draw-readable-approvals). The Mac makes every word of it from
// the request itself; here it is only drawn, and always as plain text.

/** [id]: what the request holds, where [value] is the service's name for it. */
@Serializable data class PiRequestRow(val label: String = "", val value: String = "", val group: String = "", val id: String = "")
/** One request. [state]: empty while it is asked, then left, doing, done, failed or unsure. */
@Serializable data class PiRequestItem(val call: String = "", val title: String = "", val item: String = "", val done: String = "", val rows: List<PiRequestRow> = emptyList(),
    val about: String = "", val warn: String = "", val exact: String = "", val state: String = "")
/** [tone]: add, change, send, delete or other. */
@Serializable data class PiRequest(val tone: String = "", val place: String = "", val service: String = "", val note: String = "", val yes: String = "", /** The button of a lasting yes, if there is one. */ val always: String = "", /** Name of the fold with the exact text, and what it holds. */ val fold: String = "", val holds: String = "", val items: List<PiRequestItem> = emptyList()) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }
        /** Null for anything that is not a whole card: then its words ask. */
        fun of(card: JsonElement?): PiRequest? = card?.let { runCatching { json.decodeFromJsonElement(serializer(), it) }.getOrNull() }?.takeIf { it.items.isNotEmpty() && it.yes.isNotBlank() && it.items.all { i -> i.call.isNotBlank() } }
    }
}

internal enum class PiRequestEnd { Done, No, Waits, Unsure }
/** The one line that is left of it: what was done, and how that came. */
internal fun PiRequest.ended(state: String, always: Boolean = false): Triple<PiRequestEnd, String, String> {
    fun names(of: List<PiRequestItem>) = of.take(3).map { it.item }.let { shown -> if (of.size > 3) shown.joinToString(", ") + tr("，另有 ${of.size - 3} 项", " and ${of.size - 3} more") else if (shown.size > 1) shown.dropLast(1).joinToString(", ") + tr("和", " and ") + shown.last() else shown.joinToString() }
    if (state == "denied") return Triple(PiRequestEnd.No, names(items), tr("已拒绝，未执行", "Refused, nothing was done"))
    if (state != "approved") return Triple(PiRequestEnd.No, names(items), tr("未回答，未执行", "Not answered, nothing was done"))
    val took = items.filter { it.state != "left" }; val left = items - took.toSet()
    val done = took.filter { it.state == "done" }; val failed = took.filter { it.state == "failed" }
    val without = (if (always) tr("，以后始终允许", ", always from now on") else "") + if (left.isEmpty()) "" else tr("，不含${names(left)}", ", without ${names(left)}")
    fun did(): String {
        val verb = done.first().let { if (it.item.isNotEmpty() && it.done.endsWith(it.item)) it.done.removeSuffix(it.item) else "" }
        return when { done.any { it.done.isBlank() } -> names(done); verb.isNotBlank() && done.all { it.done == verb + it.item } -> verb + names(done); else -> done.joinToString(", ") { it.done } }
    }
    return when {
        took.any { it.state == "doing" || it.state.isEmpty() } -> Triple(PiRequestEnd.Waits, names(took), tr("已批准，正在执行", "Approved, being done") + without)
        took.any { it.state == "unsure" } -> Triple(PiRequestEnd.Unsure, names(took), tr("已批准，结果未知", "Approved, but how it ended is not known") + without)
        done.isEmpty() -> Triple(PiRequestEnd.No, names(took), tr("已批准，但未成功", "Approved, but it did not work") + without)
        failed.isNotEmpty() -> Triple(PiRequestEnd.No, did(), tr("已批准，但${names(failed)}未成功", "Approved, but ${names(failed)} did not work") + without)
        else -> Triple(PiRequestEnd.Done, did(), tr("已批准", "Approved") + without)
    }
}

/** The whole line, as on the board: the app's styles cut what is above the first and below the last one, and the rows would stand closer. */
private fun TextStyle.whole(leading: Float) = copy(lineHeight = lineHeight * (leading / lineHeight.value), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
private const val BODY = 20f

/** [key]: whose ticks and folds these are. [surface]: the card around it, with its margins. [onAnswer]: yes or no, and the calls left out. */
@Composable
internal fun PiRequestCard(key: String, title: String, request: PiRequest, state: String, enabled: Boolean, surface: Modifier, notice: String? = null, tag: String = "agent", /** It was allowed for good. */ always: Boolean = false, /** Null: nobody here can take a lasting yes. */ onAlways: (() -> Unit)? = null, onAnswer: (Boolean, List<String>) -> Unit) {
    val palette = PiTheme.palette; val ink = MaterialTheme.colorScheme.onSurface
    val pending = state == "pending"; val several = request.items.size > 1
    var open by rememberSaveable(key) { mutableStateOf(false) }
    var out by rememberSaveable(key, "left") { mutableStateOf("") }
    val left = if (pending) out.split("\n").filter { it.isNotEmpty() } else request.items.filter { it.state == "left" }.map { it.call }
    Column {
        if (!pending) { EndLine(request.ended(state, always), open) { open = !open }; if (!open) return@Column }
        Column(surface, verticalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
            Column(Modifier.padding(horizontal = PiSpacing.inline), verticalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
                Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
                    val (icon, tint) = mark(request.tone)
                    Icon(icon, null, Modifier.padding(top = PiSpacing.tiny).size(20.dp), tint = tint)
                    Column(Modifier.width(IntrinsicSize.Max)) {
                        Text(title, Modifier.fillMaxWidth().semantics { heading() }.testTag("request-title"), style = PiType.sectionTitle.whole(22f), color = ink)
                        if (request.place.isNotBlank()) Text(request.place, Modifier.padding(top = PiSpacing.tiny).fillMaxWidth().testTag("request-place"), style = PiType.caption.whole(19.5f), color = palette.muted)
                    }
                }
                if (several) Column(Modifier.testTag("request-items")) {
                    request.items.forEachIndexed { i, item ->
                        if (i > 0) PiDivider()
                        val on = item.call !in left
                        Row(
                            Modifier.fillMaxWidth().toggleable(on, enabled = pending && enabled, role = Role.Checkbox) { take -> out = (if (take) left - item.call else left + item.call).joinToString("\n") }
                                .heightIn(min = PiSpacing.tapTarget).padding(vertical = PiSpacing.inner).testTag("request-item:$i"),
                            horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
                        ) {
                            A2uiCheckMark(on, 22.dp)
                            Column(Modifier.weight(1f).alpha(if (on) 1f else 0.5f), verticalArrangement = Arrangement.spacedBy(PiSpacing.tiny)) {
                                Text(item.item, style = PiType.rowTitle.whole(22f).copy(fontWeight = FontWeight.SemiBold), color = ink)
                                Parts(item, request.service, selectable = false)
                                if (item.warn.isNotBlank()) Hint(PiIcons.Info, item.warn, if (request.tone == "delete") palette.error else palette.warning, "request-warn:$i")
                            }
                        }
                    }
                } else Parts(request.items.first(), request.service)
                if (request.note.isNotBlank()) Hint(PiIcons.Warning, request.note, if (request.tone == "delete") palette.error else palette.warning, "request-note")
                if (!several && request.items.first().warn.isNotBlank()) Hint(PiIcons.Info, request.items.first().warn, if (request.tone == "delete") palette.error else palette.warning, "request-warn")
                if (pending) {
                    val count = request.items.size - left.size
                    Column(Modifier.padding(bottom = if (request.items.any { it.exact.isNotBlank() }) 0.dp else PiSpacing.small), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                        PiApprovalButtons(if (several && count > 0) "${request.yes} $count" else request.yes, tr("拒绝", "Refuse"), enabled && count > 0, { onAnswer(true, left) }, { onAnswer(false, emptyList()) }, request.always.takeIf { it.isNotBlank() && onAlways != null }, { onAlways?.invoke() },
                            tag = tag, tone = palette.error.takeIf { request.tone == "delete" }, tall = true, refusable = enabled)
                    }
                    notice?.let { Text(it, style = PiType.caption, color = palette.warning) }
                }
            }
            if (request.items.any { it.exact.isNotBlank() }) Column(Modifier.padding(top = if (pending) PiSpacing.small else 0.dp)) {
                PiDivider(Modifier.padding(bottom = PiSpacing.small))
                PartOf(PiApprovalPart(request.fold.ifBlank { tr("原始请求", "Exact request") }, if (request.fold.isNotBlank()) request.holds else if (several) tr("发送给 ${request.service} 的 ${request.items.size} 个请求", "${request.items.size} requests as they are sent to ${request.service}") else tr("按原样发送给 ${request.service}", "As it is sent to ${request.service}"),
                    request.items.joinToString("\n\n") { it.exact }, exact = true))
            }
        }
    }
}

@Composable
private fun mark(tone: String): Pair<ImageVector, Color> = when (tone) {
    "add" -> PiIcons.Add to PiTheme.palette.muted
    "change" -> PiIcons.Edit to PiTheme.palette.muted
    "send" -> PiIcons.SendAway to PiTheme.palette.warning
    "delete" -> PiIcons.Delete to PiTheme.palette.error
    else -> PiIcons.Act to PiTheme.palette.muted
}

@Composable
private fun Hint(icon: ImageVector, text: String, tint: Color, tag: String) = Row(Modifier.fillMaxWidth().testTag(tag), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
    Icon(icon, null, Modifier.padding(top = PiSpacing.tiny).size(16.dp), tint = tint)
    Text(text, style = PiType.caption.whole(18f), color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun EndLine(end: Triple<PiRequestEnd, String, String>, open: Boolean, onPress: () -> Unit) {
    val palette = PiTheme.palette
    val (icon, tint) = when (end.first) {
        PiRequestEnd.Done -> PiIcons.Check to palette.success
        PiRequestEnd.No -> PiIcons.Close to palette.error
        PiRequestEnd.Waits -> PiIcons.Schedule to palette.muted
        PiRequestEnd.Unsure -> PiIcons.Info to palette.warning
    }
    val said = if (open) tr("已展开", "Expanded") else tr("已收起", "Collapsed")
    Row(
        Modifier.fillMaxWidth().piClickable(role = Role.Button, haptic = PiHaptic.Tick, onClick = onPress).semantics { stateDescription = said }
            .heightIn(min = PiSpacing.tapTarget).padding(start = PiSpacing.small, end = PiSpacing.inline, top = PiSpacing.gutter, bottom = PiSpacing.gutter).testTag("agent-approval-state"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = tint)
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) { append(end.second) }
            append(" · " + end.third)
        }, Modifier.weight(1f), style = PiType.body.whole(BODY), color = palette.muted)
        Icon(if (open) PiIcons.ExpandLess else PiIcons.ExpandMore, null, Modifier.size(18.dp), tint = palette.muted)
    }
}

/** Its rows, and what the service says about it. */
@Composable
private fun Parts(item: PiRequestItem, service: String, /** Not where the whole row is pressed: a second tap would mark a word. */ selectable: Boolean = true) {
    if (item.rows.isNotEmpty()) { if (selectable) SelectionContainer { Rows(item.rows, service) } else Rows(item.rows, service) }
    if (item.about.isNotBlank()) Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(tr("$service 的说明", "$service says about it"), style = PiType.body.whole(BODY), color = PiTheme.palette.muted)
        Value(PiRequestRow(value = item.about), service)
    }
}

/** Longer than this, a value gets the whole width and is shortened, and says so. */
private const val LONG = 260
private const val CUT = 220
internal fun shortened(text: String): String? = if (text.length <= LONG) null else text.take(CUT).let { it.substring(0, it.lastIndexOfAny(charArrayOf(' ', '\n')).takeIf { at -> at > CUT / 2 } ?: if (it.last().isHighSurrogate()) CUT - 1 else CUT) }.trimEnd(' ', '\n', '-') + "…"

@Composable
private fun Value(row: PiRequestRow, service: String) {
    val short = shortened(row.value)
    var whole by rememberSaveable(row.label, row.value.hashCode()) { mutableStateOf(false) }
    Column {
        Text(if (whole || short == null) row.value else short, style = PiType.body.whole(BODY), color = MaterialTheme.colorScheme.onSurface)
        if (row.id.isNotBlank()) Text(tr("$service 对 ${row.id} 的称呼", "$service’s name for ${row.id}"), style = PiType.caption.whole(18.5f), color = PiTheme.palette.muted)
        if (short != null) PiTextAction(if (whole) tr("收起", "Show less") else tr("已缩短。显示全部 ${row.value.length} 个字符", "Shortened. Show all ${"%,d".format(java.util.Locale.US, row.value.length)} characters"), { whole = !whole }, Modifier.offset(x = -PiSpacing.inner).heightIn(min = PiSpacing.tapTarget).testTag("request-more"))
    }
}

private enum class Line { Head, Pair, Wide }
/** Labels in one column, as wide as the longest needs, but never more than 36 % of the width. No subcomposition: this stands in a list. */
@Composable
private fun Rows(rows: List<PiRequestRow>, service: String) {
    val lines = buildList { rows.forEachIndexed { i, row -> if (row.group.isNotEmpty() && row.group != rows.getOrNull(i - 1)?.group) add(Line.Head to row); add((if (shortened(row.value) == null) Line.Pair else Line.Wide) to row) } }
    Layout(content = {
        for ((kind, row) in lines) if (kind == Line.Head) Text(row.group, style = PiType.body.whole(BODY).copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
        else { Text(row.label, style = PiType.body.whole(BODY), color = PiTheme.palette.muted); Value(row, service) }
    }, modifier = Modifier.fillMaxWidth().testTag("request-rows")) { parts, limits ->
        val width = limits.maxWidth; val gap = 5.dp.roundToPx(); val between = 12.dp.roundToPx(); val full = Constraints(maxWidth = width); val narrow = Constraints(maxWidth = width * 36 / 100)
        var next = 0
        val placed = lines.map { (kind, _) -> if (kind == Line.Head) kind to listOf(parts[next++]) else kind to listOf(parts[next++], parts[next++]) }
        val labels = placed.map { (kind, of) -> of[0].measure(if (kind == Line.Pair) narrow else full) }
        val column = placed.indices.filter { placed[it].first == Line.Pair }.maxOfOrNull { labels[it].width } ?: 0
        val values = placed.map { (kind, of) -> of.getOrNull(1)?.measure(if (kind == Line.Pair) Constraints(maxWidth = (width - column - between).coerceAtLeast(0)) else full) }
        var y = 0
        val tops = placed.mapIndexed { i, (kind, _) ->
            if (i > 0) y += if (kind == Line.Head) gap * 2 else gap
            val top = y
            y += if (kind == Line.Wide) labels[i].height + gap + values[i]!!.height else maxOf(labels[i].height, values[i]?.height ?: 0)
            top
        }
        layout(width, y) {
            placed.forEachIndexed { i, (kind, _) ->
                labels[i].placeRelative(0, tops[i])
                values[i]?.placeRelative(if (kind == Line.Pair) column + between else 0, if (kind == Line.Pair) tops[i] else tops[i] + labels[i].height + gap)
            }
        }
    }
}

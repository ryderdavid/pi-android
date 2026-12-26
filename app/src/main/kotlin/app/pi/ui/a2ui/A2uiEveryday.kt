package app.pi.ui.a2ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.a2ui.A2uiActions
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSwitch
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.map.MapPlace
import app.pi.ui.map.PiMapMath
import app.pi.ui.map.PiMapPicture
import app.pi.ui.map.PiMapScreen
import app.pi.ui.map.PiPlaceRow
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Inbox
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Luggage
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.ReceiptText
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Tag
import com.composables.icons.lucide.X
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.rememberAction
import dev.ynagai.a2ui.compose.rememberNumber
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ynagai.a2ui.core.protocol.Action
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The agent's everyday cards (openspec agent-everyday-cards): places and days, and following something until it is
 * done. Each opens with the answer, shows what is not known as plainly as what is, and gives doing nothing a fair
 * button. No button here is consent: they ask for a draft or a check, and Rakazo asks before anything happens (D11).
 */
internal object A2uiEveryday {
    val renderers: Map<String, ComponentRenderer> = mapOf(
        "Places" to ComponentRenderer { s, m -> A2Places(s, m) },
        "DayOut" to ComponentRenderer { s, m -> A2DayOut(s, m) },
        "Trip" to ComponentRenderer { s, m -> A2Trip(s, m) },
        "Waiting" to ComponentRenderer { s, m -> A2Waiting(s, m) },
        "Watch" to ComponentRenderer { s, m -> A2Watch(s, m) },
        "Deadline" to ComponentRenderer { s, m -> A2Deadline(s, m) },
        "BuyCheck" to ComponentRenderer { s, m -> A2BuyCheck(s, m) },
        "Offers" to ComponentRenderer { s, m -> A2Offers(s, m) },
        "FamilyWeek" to ComponentRenderer { s, m -> A2FamilyWeek(s, m) },
        "Proof" to ComponentRenderer { s, m -> A2Proof(s, m) },
        "MailReview" to ComponentRenderer { s, m -> A2MailReview(s, m) },
    )
}

// ------------------------------------------------------------------------------ shared by the cards

@Composable
private fun Line(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = PiTheme.palette.text, maxLines: Int = 3) =
    Text(text, modifier, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
private fun Head(title: String?, detail: String?) {
    if (title == null && detail == null) return
    Column {
        title?.let { Line(it, PiType.sectionTitle) }
        detail?.let { Line(it, PiType.caption, color = PiTheme.palette.muted) }
    }
}

/** The card's own rhythm: 8 dp between its parts. */
@Composable
private fun Card(glyph: ImageVector, name: String, meta: String?, modifier: Modifier, note: String? = null, padding: PaddingValues? = null, content: @Composable () -> Unit) {
    val footer: (@Composable RowScope.() -> Unit)? = note?.let { { Line(it, PiType.caption, color = PiTheme.palette.muted) } }
    val body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = { Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) { content() } }
    if (padding == null) GenBlockCard(glyph, name, meta, modifier, footer = footer, content = body)
    else GenBlockCard(glyph, name, meta, modifier, footer = footer, contentPadding = padding, content = body)
}

private class Tap(val label: String, val enabled: Boolean = true, val tag: String? = null, val run: () -> Unit)

/** One or two buttons of equal width, and why they are off. [strong]: the first one is what the card is for. */
@Composable
private fun Buttons(first: Tap?, second: Tap? = null, strong: Boolean = true) {
    val env = LocalA2uiEnv.current
    if (first == null && second == null) return
    Column(Modifier.padding(top = PiSpacing.tiny)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            first?.let {
                val m = Modifier.weight(1f).then(if (it.tag == null) Modifier else Modifier.testTag(it.tag))
                if (strong) PiPrimaryButton(it.label, it.run, m, enabled = it.enabled) else PiSecondaryButton(it.label, it.run, m, enabled = it.enabled)
            }
            second?.let { PiSecondaryButton(it.label, it.run, Modifier.weight(1f).then(if (it.tag == null) Modifier else Modifier.testTag(it.tag)), enabled = it.enabled) }
        }
        A2uiSendCaption(env)
    }
}

/** Sends [action] with what the card collected. Null when the agent left the action out: the button is then not drawn. */
@Composable
private fun A2uiComponentScope.tap(action: Action?, label: String, summary: String = label, ready: Boolean = true, tag: String? = null, payload: () -> Map<String, JsonElement> = { emptyMap() }): Tap? {
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    if (action == null || env?.interactive != true) return null
    return Tap(label, ready && env.canSend, tag) { fire(action, summary, env, view, payload()) }
}

/** What the owner already answered on this surface, oldest first; it survives a restart with the conversation. */
@Composable
private fun A2uiComponentScope.answers(name: String): List<JsonObject> = receipts(name).map { it.context }
@Composable
private fun A2uiComponentScope.receipts(name: String): List<A2uiActions.Receipt> {
    val store = LocalA2uiEnv.current?.agent ?: return emptyList()
    val flow = remember(store, surfaceId, name) { store.view.map { v -> v.receipts.receipts.filter { it.surfaceId == surfaceId && it.name == name } }.distinctUntilChanged() }
    return flow.collectAsStateWithLifecycle(emptyList()).value
}

@Composable
private fun is24() = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
@Composable
private fun day(d: LocalDate) = EverydayLogic.format(d, tr("M月d日", "MMM d"))
private fun words(s: String) = JsonPrimitive(s)

// ------------------------------------------------------------------------------ Places

@Composable
private fun A2Places(scope: A2uiComponentScope, modifier: Modifier) {
    val items = scope.rememberArray("places")
    val places = remember(items) { EverydayLogic.places(items) }
    val plan = scope.rememberAction("plan")
    val title = scope.text("title") ?: tr("地点", "Places")
    var open by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(false) }
    var start by rememberSaveable(scope.surfaceId, scope.component.id) { mutableIntStateOf(0) }
    var chosen by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(emptyList<String>()) }
    fun show(number: Int) { start = number; open = true }
    if (places.isEmpty()) { A2uiSkeleton(120.dp, modifier); return }
    val mapped = places.any { it.pinned }
    GenBlockCard(Lucide.MapPin, title, tr("${places.size} 个地点", "${places.size} places"), modifier, contentPadding = PaddingValues(0.dp)) {
        if (mapped) PiMapPicture(places, { show(places.first { it.pinned }.number) })
        Column(Modifier.padding(start = PiSpacing.cardPadding, end = PiSpacing.cardPadding, bottom = PiSpacing.cardPadding)) {
            // The agent puts what he recommends first.
            places.take(LISTED).forEachIndexed { i, p ->
                if (i > 0) PiDivider()
                PiPlaceRow(p, { show(p.number) })
            }
            if (chosen.isNotEmpty()) Line(tr("已选：", "For the day: ") + places.filter { it.id in chosen }.joinToString(", ") { it.name }, PiType.caption, color = PiTheme.palette.muted)
            val more = places.size - LISTED
            val see = Tap(if (mapped) tr("打开地图", "Open the map") else if (more > 0) tr("还有 $more 个", "$more more") else tr("查看详情", "See details"), tag = "places-open") { show(places.first().number) }
            val label = if (chosen.isEmpty()) tr("安排一天", "Plan a day") else tr("安排这 ${chosen.size} 个", "Plan a day with ${chosen.size}")
            Buttons(see, scope.tap(plan, label, summary = "$label · $title", tag = "places-plan") { mapOf("ids" to JsonArray(chosen.map(::words))) }, strong = false)
        }
    }
    if (open) {
        val host = LocalGenUiHost.current
        PiMapScreen(
            title, places, { open = false }, start = start,
            onAsk = if (!host.canReply) null else { p, text -> host.reply(if (p == null) text else "${p.name}: $text") },
            chosen = chosen.toSet(),
            onChoose = if (plan == null) null else { p -> chosen = if (p.id in chosen) chosen - p.id else chosen + p.id },
        )
    }
}

private const val LISTED = 3

// ------------------------------------------------------------------------------ DayOut

@Composable
private fun A2DayOut(scope: A2uiComponentScope, modifier: Modifier) {
    val items = scope.rememberArray("stops")
    val stops = remember(items) { EverydayLogic.stops(items).take(6) }
    val closed = scope.text("closed")
    val swap = scope.rememberAction("swap"); val use = scope.rememberAction("use")
    val palette = PiTheme.palette
    val uri = LocalUriHandler.current
    val span = remember(stops) { EverydayLogic.span(stops) }
    val h24 = is24()
    Card(Lucide.Sun, scope.text("title") ?: tr("一日行程", "Day out"), tr("${stops.size} 站", "${stops.size} stops"), modifier) {
        for (s in stops) Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Line(s.name, PiType.rowTitle, maxLines = 2)
                    val time = s.from?.let { a -> EverydayLogic.clock(a, h24) + (s.to?.let { "–" + EverydayLogic.clock(it, h24) } ?: "") }
                    Line(listOfNotNull(time, s.note).joinToString(", "), PiType.caption, color = palette.muted)
                    if (s.clash) Line(s.close?.let { tr("${EverydayLogic.clock(it, h24)} 关门", "Closes at ${EverydayLogic.clock(it, h24)}") } ?: tr("那时还没开门", "Not open yet then"), PiType.caption, color = palette.warning)
                }
                scope.tap(swap, tr("换掉", "Swap"), summary = tr("换掉 ${s.name}", "Swap ${s.name}")) { mapOf("id" to words(s.id)) }?.let {
                    PiTextAction(it.label, it.run, Modifier.semantics { contentDescription = tr("换掉 ${s.name}", "Swap ${s.name}") }, enabled = it.enabled)
                }
            }
            HoursBar(s, span)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (t in listOf(span.first, (span.first + span.last) / 2 / 60 * 60, span.last)) Line(EverydayLogic.clock(t, h24), PiType.label.copy(fontWeight = FontWeight.Normal), color = palette.muted)
        }
        closed?.let { PiDivider(); Line(tr("今天关门：", "Closed: ") + it, PiType.caption, color = palette.muted) }
        val route = PiMapMath.routeUrl(stops.map { it.place })?.let { url -> Tap(tr("查看路线", "See the route"), tag = "day-route") { runCatching { uri.openUri(url) } } }
        val go = scope.tap(use, tr("就这么走", "Use this day"), tag = "day-use") { mapOf("ids" to JsonArray(stops.map { words(it.id) })) }
        if (go == null) Buttons(route, strong = false) else Buttons(go, route)
    }
}

/** Opening hours as a quiet bar, the visit as a bright one. */
@Composable
private fun HoursBar(s: EverydayLogic.Stop, span: IntRange) {
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val open = PiTheme.palette.accent.copy(alpha = 0.32f)
    val visit = if (s.clash) PiTheme.palette.warning else PiTheme.palette.accent
    Box(Modifier.fillMaxWidth().padding(top = PiSpacing.small).height(10.dp).clip(PiShapes.chip).background(track).drawBehind {
        fun bar(a: Int, b: Int, color: Color) {
            val per = size.width / (span.last - span.first)
            val x = (a.coerceIn(span) - span.first) * per
            drawRoundRect(color, Offset(x, 0f), Size(((b.coerceIn(span) - span.first) * per - x).coerceAtLeast(size.height), size.height), CornerRadius(size.height / 2))
        }
        if (s.open != null && s.close != null) bar(s.open, s.close, open)
        if (s.from != null) bar(s.from, s.to ?: (s.from + 30), visit)
    })
}

// ------------------------------------------------------------------------------ Trip

@Composable
private fun A2Trip(scope: A2uiComponentScope, modifier: Modifier) {
    val rows = scope.rememberArray("items").filter { it.str("title") != null && EverydayLogic.date(it.str("date")) != null }
    val loose = scope.rememberArray("open")
    val fix = scope.rememberAction("fix")
    val today = LocalDate.now()
    val days = remember(rows) {
        val at = rows.mapNotNull { EverydayLogic.date(it.str("date")) }
        if (at.isEmpty()) emptyList() else generateSequence(at.min()) { it.plusDays(1) }.takeWhile { it <= at.max() }.take(31).toList()
    }
    val places = remember(rows) { EverydayLogic.places(rows.map { JsonObject(it + mapOf("name" to words(it.str("place") ?: it.str("title")!!))) }).filter { it.pinned }.distinctBy { it.lat to it.lng }.mapIndexed { i, p -> p.copy(number = i + 1) } }
    var picked by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf<String?>(null) }
    var map by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(false) }
    val palette = PiTheme.palette
    val h24 = is24()
    if (days.isEmpty()) { A2uiSkeleton(160.dp, modifier); return }
    val current = days.firstOrNull { "$it" == picked } ?: days[EverydayLogic.openOn(days, today)]
    val meta = when {
        today in days -> tr("第 ${days.indexOf(today) + 1} 天，共 ${days.size} 天", "day ${days.indexOf(today) + 1} of ${days.size}")
        today < days.first() -> EverydayLogic.daysSince(today, days.first()).let { tr("还有 $it 天", if (it == 1) "tomorrow" else "in $it days") }
        else -> tr("已结束", "over")
    }
    Card(Lucide.Luggage, scope.text("title") ?: tr("旅行", "Trip"), meta, modifier) {
        if (days.size > 1) Row(
            if (days.size > 7) Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PiSpacing.small),
        ) {
            for (d in days) {
                val on = d == current
                Column(
                    (if (days.size > 7) Modifier.width(48.dp) else Modifier.weight(1f)).clip(PiShapes.cardInner).background(if (on) palette.selectedBg else Color.Transparent)
                        .selectable(selected = on, role = Role.Tab) { picked = "$d" }.heightIn(min = 48.dp).padding(vertical = PiSpacing.small)
                        .semantics { contentDescription = EverydayLogic.format(d, "EEEE d MMMM") },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Line(EverydayLogic.format(d, "EEE"), PiType.caption, color = palette.muted, maxLines = 1)
                    Line("${d.dayOfMonth}", PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = if (on) palette.accent else palette.text, maxLines = 1)
                }
            }
        }
        val here = rows.filter { EverydayLogic.date(it.str("date")) == current }.sortedBy { EverydayLogic.minutes(it.str("time")) ?: 0 }
        if (here.isEmpty()) Line(tr("这一天没有安排", "Nothing planned this day"), PiType.body, color = palette.muted)
        here.forEachIndexed { i, o ->
            if (i > 0) PiDivider()
            val firm = o.bool("firm") == true
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner), verticalAlignment = Alignment.CenterVertically) {
                Line(EverydayLogic.minutes(o.str("time"))?.let { EverydayLogic.clock(it, h24) } ?: o.str("time").orEmpty(), PiType.body.copy(fontWeight = FontWeight.SemiBold), Modifier.widthIn(min = 62.dp), color = if (firm) palette.warning else palette.text)
                Column(Modifier.weight(1f)) {
                    Line(o.str("title")!!, PiType.body.copy(fontWeight = FontWeight.Medium))
                    o.str("detail")?.let { Line(it, PiType.caption, color = palette.muted) }
                }
                o.str("code")?.let { CopyCode(it) }
            }
        }
        val see = if (places.isEmpty()) null else Tap(tr("查看地图", "See the map"), tag = "trip-map") { map = true }
        val todo = loose.filter { it.str("text") != null }
        todo.forEachIndexed { i, o ->
            val text = o.str("text")!!
            val label = o.str("action") ?: tr("处理一下", "Sort it out")
            PiDivider()
            Line(tr("未解决：", "Still open: ") + text, PiType.body)
            val go = scope.tap(fix, label, summary = "$label · $text", tag = "trip-fix") { mapOf("id" to words(o.str("id") ?: text)) }
            if (go != null) Buttons(go, see.takeIf { i == todo.lastIndex }) else if (i == todo.lastIndex) Buttons(see, strong = false)
        }
        if (todo.isEmpty()) Buttons(see, strong = false)
    }
    if (map) PiMapScreen(scope.text("title") ?: tr("旅行", "Trip"), places, { map = false })
}

/** A confirmation number that is copied by tapping it. */
@Composable
private fun CopyCode(code: String) {
    val context = LocalContext.current
    var done by remember(code) { mutableStateOf(false) }
    val label = tr("复制 $code", "Copy $code")
    Row(
        Modifier.clip(PiShapes.tag).piClickable(role = Role.Button, onClickLabel = label, haptic = PiHaptic.Click) {
            context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("", code)); done = true
        }.heightIn(min = 48.dp).padding(horizontal = PiSpacing.small).semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small),
    ) {
        Line(code, PiTheme.text.monoSmall, Modifier.widthIn(max = 96.dp), color = PiTheme.palette.muted, maxLines = 1)
        Icon(if (done) Lucide.Check else Lucide.Copy, null, Modifier.size(15.dp), tint = if (done) PiTheme.palette.success else PiTheme.palette.muted)
    }
}

// ------------------------------------------------------------------------------ Waiting

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A2Waiting(scope: A2uiComponentScope, modifier: Modifier) {
    val items = scope.rememberArray("items").filter { it.str("who") != null }.take(12)
    val act = scope.rememberAction("act")
    val acts = scope.answers("waiting.act").associate { (it.str("id") ?: "") to it.str("act") }
    val palette = PiTheme.palette
    val today = LocalDate.now()
    fun id(o: JsonObject) = o.str("id") ?: o.str("who")!!
    var open by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(items.firstOrNull()?.let(::id)) }
    val left = items.count { id(it) !in acts }
    Card(Lucide.Hourglass, scope.text("title") ?: tr("在等别人", "Waiting on"), tr("$left 件", "$left open"), modifier) {
        if (items.isEmpty()) Line(tr("现在没有人欠你回复。", "Nobody owes you an answer right now."), PiType.body, color = palette.muted)
        Column {
            items.forEachIndexed { i, o ->
                val key = id(o); val done = acts[key]; val held = o.bool("hold") == true
                val on = open == key && done == null
                if (i > 0) PiDivider()
                Row(
                    Modifier.fillMaxWidth().piClickable(enabled = done == null, role = Role.Button, haptic = PiHaptic.Tick) { open = if (on) null else key }.heightIn(min = 52.dp).testTag("waiting:$key"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
                ) {
                    Column(Modifier.weight(1f)) {
                        Line(o.str("who")!!, PiType.rowTitle, maxLines = 1)
                        o.str("what")?.let { Line(it, PiType.caption, color = palette.muted, maxLines = 2) }
                    }
                    val since = EverydayLogic.date(o.str("since"))
                    when {
                        done != null -> Line(when (done) { "nudge" -> tr("要一份草稿", "Draft asked for"); "wait" -> tr("再等一周", "Waiting a week"); else -> tr("放下了", "Dropped") }, PiType.caption, color = palette.success, maxLines = 1)
                        held -> Line(tr("先等着", "On hold"), PiType.caption, color = palette.muted, maxLines = 1)
                        since == null -> Line(tr("日期不明", "No date"), PiType.caption, color = palette.muted, maxLines = 1)
                        else -> EverydayLogic.daysSince(since, today).let { n ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                                Line("$n", PiType.sectionTitle, maxLines = 1); Line(tr("天", if (n == 1) "day" else "days"), PiType.caption, color = palette.muted, maxLines = 1)
                            }
                        }
                    }
                    if (done == null) Icon(if (on) Lucide.ChevronUp else Lucide.ChevronDown, null, Modifier.size(16.dp), tint = palette.muted)
                }
                if (on) Column(Modifier.padding(bottom = PiSpacing.inner), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    o.str("note")?.let { Line(it, PiType.caption, color = palette.muted, maxLines = 4) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                        // A nudge is useless while the other side asked to wait.
                        for ((what, label) in listOfNotNull("nudge" to tr("起草提醒", "Draft a nudge"), "wait" to tr("再等一周", "Wait a week"), "drop" to tr("放下", "Drop it")).filter { !(held && it.first == "nudge") })
                            scope.tap(act, label, summary = "$label · ${o.str("who")}", tag = "waiting-$what") { mapOf("id" to words(key), "act" to words(what)) }?.let {
                                PiSecondaryButton(it.label, it.run, Modifier.testTag(it.tag!!), enabled = it.enabled)
                            }
                    }
                    A2uiSendCaption(LocalA2uiEnv.current)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------ Watch

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A2Watch(scope: A2uiComponentScope, modifier: Modifier) {
    val triggers = scope.rememberArray("triggers").filter { it.str("label") != null }.take(6)
    val news = scope.text("news")
    val title = scope.text("title") ?: tr("盯着", "Watch")
    val palette = PiTheme.palette
    val link = openLink()
    val stop = scope.rememberAction("stop")
    if (news != null) {
        // It has something to say: that, how quiet it was before, and the way out.
        val checks = (scope.rememberNumber("checks") ?: 0.0).toInt()
        Card(Lucide.Eye, title, if (checks > 0) tr("第 $checks 次", "check $checks") else null, modifier) {
            if (checks in 2..24) {
                val quiet = palette.dim
                Box(Modifier.fillMaxWidth().height(14.dp).drawBehind {
                    val step = 14.dp.toPx()
                    repeat(checks) { i ->
                        val c = Offset(step / 2 + i * step, size.height / 2)
                        if (i == checks - 1) drawCircle(palette.accent, 6.dp.toPx(), c) else drawCircle(quiet, 3.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                    }
                })
            }
            Line(news, PiType.rowTitle, maxLines = 6)
            scope.text("detail")?.let { Line(it, PiType.caption, color = palette.muted, maxLines = 4) }
            val url = scope.text("url")?.takeIf { it.startsWith("https://") }
            val see = url?.let { Tap(tr("打开来源", "Open the source")) { link(it) } }
            val end = scope.tap(stop, tr("别盯了", "Stop watching"), summary = tr("别盯了：$title", "Stop watching: $title"), tag = "watch-stop")
            Buttons(see ?: end, if (see == null) null else end, strong = false)
        }
        return
    }
    val start = scope.rememberAction("start"); val decline = scope.rememberAction("decline")
    val before = scope.answers("watch.start").lastOrNull()
    var off by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(triggers.filter { it.bool("on") == false }.map { it.str("id") ?: it.str("label")!! }) }
    var every by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(before?.str("every") ?: scope.text("every") ?: "weekly") }
    var until by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(before?.str("until") ?: scope.text("until").orEmpty()) }
    var dates by remember { mutableStateOf(false) }
    val editable = LocalA2uiEnv.current?.interactive == true
    val view = LocalView.current
    Card(Lucide.Eye, scope.text("name") ?: tr("盯着", "Watch"), tr("还没开始", "not started").takeIf { editable }, modifier) {
        Head(title, scope.text("source"))
        Column {
            Line(tr("什么时候告诉你", "Tell me if"), PiType.body.copy(fontWeight = FontWeight.Medium))
            for (t in triggers) {
                val id = t.str("id") ?: t.str("label")!!
                Row(
                    Modifier.fillMaxWidth().toggleable(id !in off, enabled = editable, role = Role.Checkbox) { PiTactile.tick(view); off = if (it) off - id else off + id }.heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
                ) {
                    A2uiCheckMark(id !in off)
                    Line(t.str("label")!!, PiType.body, Modifier.weight(1f), color = if (id in off) palette.muted else palette.text)
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline), itemVerticalAlignment = Alignment.CenterVertically) {
            Line(tr("多久看一次", "Look"), PiType.body.copy(fontWeight = FontWeight.Medium), Modifier.padding(end = PiSpacing.small))
            for ((v, l) in listOf("daily" to tr("每天", "Daily"), "weekly" to tr("每周", "Weekly"), "monthly" to tr("每月", "Monthly"))) PiChip(l, { every = v }, selected = every == v, enabled = editable)
        }
        val end = EverydayLogic.date(until)
        Row(
            Modifier.fillMaxWidth().piClickable(enabled = editable, role = Role.Button, onClickLabel = tr("选择日期", "Pick a date"), haptic = PiHaptic.Tick) { dates = true }.heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
        ) {
            Line(tr("停止", "Stop"), PiType.body.copy(fontWeight = FontWeight.Medium))
            val by = end?.let { tr("${day(it)} 前", "by ${day(it)}") }
            Line(listOfNotNull(scope.text("ends"), by).joinToString(tr("，或", ", or ")).ifEmpty { tr("选一个日期", "Pick a date") }, PiType.body, Modifier.weight(1f))
            if (editable) Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = palette.muted)
        }
        val on = triggers.map { it.str("id") ?: it.str("label")!! }.filter { it !in off }
        val label = tr("开始盯着", "Start watching")
        Buttons(
            scope.tap(start, label, summary = "$label · $title", ready = on.isNotEmpty(), tag = "watch-start") { mapOf("triggers" to JsonArray(on.map(::words)), "every" to words(every), "until" to words(until)) },
            scope.tap(decline, tr("不用了", "No thanks"), summary = tr("不用盯：$title", "Don’t watch: $title"), tag = "watch-no"),
        )
    }
    if (dates) A2uiDateTimeDialog(until, enableDate = true, enableTime = false, onDismiss = { dates = false }) { until = it; dates = false }
}

/** A link from the agent opens only after the owner has seen where it leads (`A2uiLinkConfirm`). */
@Composable
private fun openLink(): (String) -> Unit {
    val store = LocalA2uiEnv.current?.agent
    return { url -> store?.pendingUrl = url }
}

// ------------------------------------------------------------------------------ Deadline

@Composable
private fun A2Deadline(scope: A2uiComponentScope, modifier: Modifier) {
    val dueText = scope.text("due")
    val due = EverydayLogic.dateTime(dueText)
    val title = scope.text("title") ?: tr("期限", "Deadline")
    val palette = PiTheme.palette
    val h24 = is24()
    val prepare = scope.rememberAction("prepare"); val lapse = scope.rememberAction("lapse"); val remind = scope.rememberAction("remind")
    val now = LocalDateTime.now()
    val left = due?.let { EverydayLogic.daysLeft(it, now) }
    val meta = due?.let { day(it.toLocalDate()) + if (EverydayLogic.hasTime(dueText)) ", " + EverydayLogic.clock(it.hour * 60 + it.minute, h24) else "" }
    Card(Lucide.Flag, tr("期限", "Deadline"), meta, modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
            Line(title, PiType.sectionTitle, Modifier.weight(1f))
            if (due != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                when (left) {
                    null -> Line(tr("已过期", "Passed"), PiType.rowTitle, color = palette.muted)
                    0 -> Line(tr("今天", "Today"), PiType.sectionTitle, color = palette.warning)
                    else -> {
                        Line("$left", PiType.display, color = if (left <= 2) palette.warning else palette.text, maxLines = 1)
                        Line(tr("天", if (left == 1) "day left" else "days left"), PiType.caption, color = palette.muted, maxLines = 1)
                    }
                }
            }
        }
        PiDivider()
        for ((label, text) in listOf(tr("会失去", "You’d lose") to scope.text("lose"), tr("仍保留", "You’d keep") to scope.text("keep"), tr("需要", "It takes") to scope.text("takes"), tr("我做不到", "I can’t") to scope.text("cannot"))) {
            if (text == null) continue
            Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
                Line(label, PiType.body, Modifier.width(76.dp), color = palette.muted, maxLines = 2)
                Line(text, PiType.body, Modifier.weight(1f), maxLines = 6)
            }
        }
        if (due != null && left == null) return@Card
        // Neither is louder than the other: letting it pass is a real answer.
        val label = scope.text("prepareLabel") ?: tr("帮我准备", "Prepare it")
        Buttons(
            scope.tap(prepare, label, summary = "$label · $title", tag = "deadline-prepare"),
            scope.tap(lapse, tr("让它过去", "Let it pass"), summary = tr("让它过去：$title", "Let it pass: $title"), tag = "deadline-lapse"),
            strong = false,
        )
        EverydayLogic.date(scope.text("remindOn"))?.takeIf { it.isAfter(now.toLocalDate()) }?.let { d ->
            val when_ = day(d)
            scope.tap(remind, tr("$when_ 提醒我一次", "Remind me once, on $when_"), tag = "deadline-remind") { mapOf("on" to words("$d")) }?.let {
                PiTextAction(it.label, it.run, Modifier.fillMaxWidth(), enabled = it.enabled)
            }
        }
    }
}

// ------------------------------------------------------------------------------ BuyCheck

@Composable
private fun A2BuyCheck(scope: A2uiComponentScope, modifier: Modifier) {
    val lines = scope.rememberArray("lines").filter { it.str("label") != null }
    val extras = scope.rememberArray("extras").filter { it.str("label") != null }
    val next = scope.rememberAction("next"); val skip = scope.rememberAction("skip")
    val unit = scope.text("unit") ?: "$"
    val title = scope.text("title") ?: tr("购买核对", "Buy check")
    val before = scope.answers("buy.next").lastOrNull()?.let { EverydayLogic.strings(it, "extras") }
    fun id(o: JsonObject) = o.str("id") ?: o.str("label")!!
    var on by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(before ?: extras.filter { it.bool("on") == true }.map(::id)) }
    val palette = PiTheme.palette
    val editable = LocalA2uiEnv.current?.interactive == true
    val amounts = (lines + extras.filter { id(it) in on }).map { EverydayLogic.double(it, "amount") }
    val total = EverydayLogic.total(amounts.filterNotNull())
    val was = scope.rememberNumber("was")
    Card(Lucide.ReceiptText, tr("购买核对", "Buy check"), scope.text("for"), modifier) {
        Head(title, scope.text("detail"))
        PiDivider()
        for (o in lines) Row { Line(o.str("label")!!, PiType.body, Modifier.weight(1f)); Line(EverydayLogic.double(o, "amount")?.let { EverydayLogic.money(it, unit) } ?: tr("未知", "unknown"), PiType.numeric, color = if (EverydayLogic.double(o, "amount") == null) palette.warning else palette.text) }
        for (o in extras) {
            val checked = id(o) in on
            Row(
                Modifier.fillMaxWidth().toggleable(checked, enabled = editable, role = Role.Switch) { on = if (it) on + id(o) else on - id(o) }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
            ) {
                Column(Modifier.weight(1f)) {
                    Line(o.str("label")!! + (EverydayLogic.double(o, "amount")?.let { ", " + EverydayLogic.money(it, unit) } ?: ""), PiType.body)
                    Line(o.str("note") ?: tr("可选", "Optional"), PiType.caption, color = palette.muted)
                }
                PiSwitch(checked, null, enabled = editable)
            }
        }
        PiDivider()
        Row { Line(tr("你要付", "You’d pay"), PiType.sectionTitle, Modifier.weight(1f)); Line((if (null in amounts) tr("至少 ", "at least ") else "") + EverydayLogic.money(total, unit), PiType.sectionTitle, Modifier.testTag("buy-total")) }
        if (was != null && was != total) Line(tr("之前是 ${EverydayLogic.money(was, unit)}", "It was ${EverydayLogic.money(was, unit)}"), PiType.caption, color = palette.warning)
        Facts(scope.text("checked"), scope.text("unchecked"))
        val label = scope.text("nextLabel") ?: tr("继续核对", "Check the rest")
        Buttons(
            scope.tap(next, label, summary = "$label · $title, ${EverydayLogic.money(total, unit)}", tag = "buy-next") { mapOf("extras" to JsonArray(on.map(::words)), "total" to num(total)) },
            scope.tap(skip, tr("不买", "Skip it"), summary = tr("不买：$title", "Skip it: $title"), tag = "buy-skip"),
        )
    }
}

/** What he checked, and what he did not. */
@Composable
private fun Facts(known: String?, unknown: String?) {
    val palette = PiTheme.palette
    for ((text, icon, tint) in listOf(Triple(known, Lucide.Check, palette.success), Triple(unknown?.let { tr("没有核对：", "Not checked: ") + it }, Lucide.CircleHelp, palette.warning))) {
        if (text == null) continue
        Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            Icon(icon, null, Modifier.padding(top = PiSpacing.tiny).size(16.dp), tint = tint)
            Line(text, PiType.body, maxLines = 4)
        }
    }
}

// ------------------------------------------------------------------------------ Offers

@Composable
private fun A2Offers(scope: A2uiComponentScope, modifier: Modifier) {
    val buyers = scope.rememberArray("buyers").filter { it.str("name") != null }.take(10)
    val reply = scope.rememberAction("reply"); val hold = scope.rememberAction("hold")
    val ask = scope.rememberNumber("ask"); val floor = scope.rememberNumber("floor")
    val unit = scope.text("unit") ?: "$"
    val palette = PiTheme.palette
    val view = LocalView.current
    val editable = LocalA2uiEnv.current?.interactive == true
    fun id(o: JsonObject) = o.str("id") ?: o.str("name")!!
    val before = scope.answers("offers.reply").lastOrNull()?.str("id")
    var picked by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(before ?: scope.text("value") ?: buyers.firstOrNull()?.let(::id)) }
    Card(Lucide.Tag, tr("报价", "Offers"), tr("${buyers.size} 个买家", if (buyers.size == 1) "1 buyer" else "${buyers.size} buyers"), modifier) {
        Head(scope.text("title"), scope.text("detail"))
        val amounts = buyers.mapNotNull { EverydayLogic.double(it, "amount") }
        val all = amounts + listOfNotNull(ask, floor)
        if (amounts.isNotEmpty() && all.distinct().size > 1) PriceLine(amounts, ask, floor, all.min(), all.max(), unit)
        Column(Modifier.selectableGroup()) {
            for (o in buyers) {
                val on = id(o) == picked
                Row(
                    Modifier.fillMaxWidth().clip(PiShapes.cardInner).background(if (on) palette.selectedBg else Color.Transparent)
                        .selectable(selected = on, enabled = editable, role = Role.RadioButton) { PiTactile.tick(view); picked = id(o) }.heightIn(min = 52.dp).padding(horizontal = PiSpacing.inner, vertical = PiSpacing.small),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
                ) {
                    A2uiRadioMark(on)
                    Column(Modifier.weight(1f)) {
                        Line(o.str("name")!!, PiType.rowTitle, maxLines = 1)
                        o.str("note")?.let { Line(it, PiType.caption, color = palette.muted, maxLines = 2) }
                    }
                    val amount = EverydayLogic.double(o, "amount")
                    Line(amount?.let { EverydayLogic.price(it, unit) } ?: tr("没说价", "no price"), PiType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1,
                        color = if (amount == null) palette.muted else if (floor != null && amount < floor) palette.warning else palette.text)
                }
            }
        }
        val who = buyers.firstOrNull { id(it) == picked }?.str("name")
        Buttons(
            scope.tap(reply, if (who == null) tr("选一个买家", "Pick a buyer") else tr("起草给 $who 的回复", "Draft for $who"), ready = who != null, tag = "offers-reply") { mapOf("id" to words(picked.orEmpty())) },
            scope.tap(hold, tr("先不回", "Not yet"), tag = "offers-hold"),
        )
    }
}

/** The offers between the owner's lowest price and what he asks. Offers of the same amount are stacked. */
@Composable
private fun PriceLine(amounts: List<Double>, ask: Double?, floor: Double?, low: Double, high: Double, unit: String) {
    val palette = PiTheme.palette
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(34.dp).drawBehind {
            val y = size.height - 9.dp.toPx(); val h = 4.dp.toPx()
            fun x(v: Double) = EverydayLogic.along(v, low, high) * size.width
            drawRoundRect(track, Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h))
            if (floor != null && ask != null) drawRoundRect(palette.accent.copy(alpha = 0.45f), Offset(x(floor), y - h / 2), Size(x(ask) - x(floor), h), CornerRadius(h))
            if (floor != null) drawRect(palette.text, Offset(x(floor) - 1.dp.toPx(), y - 8.dp.toPx()), Size(2.dp.toPx(), 16.dp.toPx()))
            for ((v, n) in amounts.groupingBy { it }.eachCount()) repeat(n.coerceAtMost(3)) { i ->
                val c = Offset(x(v), y - i * 10.dp.toPx())
                drawCircle(palette.cardBg, 8.dp.toPx(), c); drawCircle(palette.accent, 6.dp.toPx(), c)
            }
        })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Line(floor?.let { tr("你的底价 ${EverydayLogic.price(it, unit)}，不会透露", "Your lowest ${EverydayLogic.price(it, unit)}, private") }.orEmpty(), PiType.caption, color = palette.muted, maxLines = 1)
            Line(ask?.let { tr("标价 ${EverydayLogic.price(it, unit)}", "You ask ${EverydayLogic.price(it, unit)}") }.orEmpty(), PiType.caption, color = palette.muted, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------------------ FamilyWeek

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A2FamilyWeek(scope: A2uiComponentScope, modifier: Modifier) {
    val days = scope.rememberArray("days").filter { EverydayLogic.date(it.str("date")) != null }.take(14)
    val people = (scope.property("people") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
    val who = scope.text("who") ?: tr("孩子", "the kids")
    val use = scope.rememberAction("use")
    val before = scope.answers("week.use").lastOrNull()?.get("picks") as? JsonObject
    var saved by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf((before ?: JsonObject(emptyMap())).toString()) }
    val picks = remember(saved) { (Json.parseToJsonElement(saved) as JsonObject).mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() } }
    var open by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf<String?>(null) }
    val palette = PiTheme.palette
    val editable = LocalA2uiEnv.current?.interactive == true
    val need = days.filter { it.bool("need") == true }
    val gaps = need.filter { it.str("date") !in picks }
    val range = if (days.isEmpty()) tr("这周", "The week") else days.map { EverydayLogic.date(it.str("date"))!! }.let { if (it.size == 1) day(it[0]) else tr("${day(it.min())}至${day(it.max())}", "${day(it.min())} to ${day(it.max())}") }
    Card(Lucide.CalendarDays, scope.text("title") ?: range, if (gaps.isEmpty()) tr("都安排好了", "all covered") else tr("${gaps.size} 天空着", if (gaps.size == 1) "1 day open" else "${gaps.size} days open"), modifier,
        note = tr("你同意之前，日历不会变。", "Your calendar stays as it is until you say so.")) {
        Column {
            days.forEachIndexed { i, o ->
                val key = o.str("date")!!; val date = EverydayLogic.date(key)!!
                val needs = o.bool("need") == true; val offer = o.str("offer"); val pick = picks[key]
                if (i > 0) PiDivider()
                Row(
                    Modifier.fillMaxWidth().piClickable(enabled = needs && editable, role = Role.Button, haptic = PiHaptic.Tick) { open = if (open == key) null else key }.heightIn(min = 48.dp).testTag("day:$key"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
                ) {
                    Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Line("${date.dayOfMonth}", PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                        Line(EverydayLogic.format(date, "EEE"), PiType.label.copy(fontWeight = FontWeight.Normal), color = palette.muted, maxLines = 1)
                    }
                    Line(o.str("note") ?: tr("没有安排", "Nothing planned"), PiType.body, Modifier.weight(1f), color = if (o.str("note") == null) palette.muted else palette.text)
                    if (needs) {
                        val tone = when { pick != null -> palette.success; offer != null -> palette.accent; else -> palette.warning }
                        Text(pick ?: offer?.let { "$it?" } ?: tr("谁来？", "Who?"), Modifier.widthIn(max = 130.dp).clip(PiShapes.chip).background(tone.copy(alpha = 0.14f)).padding(horizontal = PiSpacing.inner, vertical = PiSpacing.small),
                            style = PiType.chipLabel, color = tone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (open == key && needs && editable) FlowRow(Modifier.padding(bottom = PiSpacing.inline), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    for (p in (listOfNotNull(offer) + EverydayLogic.strings(o, "options").ifEmpty { people }).distinct()) PiChip(p, {
                        saved = JsonObject((if (pick == p) picks - key else picks + (key to p)).mapValues { words(it.value) }).toString()
                        open = null
                    }, selected = pick == p)
                }
            }
        }
        val label = when {
            gaps.size == need.size -> tr("先选谁带$who", "Pick who has $who")
            gaps.isEmpty() -> tr("就这么定", "Use this plan")
            else -> tr("先这样，留 ${gaps.size} 天", "Use this, leave ${gaps.size} open")
        }
        Buttons(scope.tap(use, label, ready = picks.isNotEmpty(), tag = "week-use") {
            mapOf("picks" to JsonObject(picks.mapValues { words(it.value) }), "open" to JsonArray(gaps.map { words(it.str("date")!!) }))
        })
    }
}

// ------------------------------------------------------------------------------ Proof

@Composable
private fun A2Proof(scope: A2uiComponentScope, modifier: Modifier) {
    val steps = scope.rememberArray("steps").filter { it.str("label") != null }.take(8)
    val check = scope.rememberAction("check"); val enough = scope.rememberAction("enough")
    val palette = PiTheme.palette
    val link = openLink()
    val title = scope.text("title")
    val done = steps.count { it.str("state") == "done" }
    Card(Lucide.CircleCheck, tr("办妥的证据", "Proof of done"), tr("$done / ${steps.size}", "$done of ${steps.size}"), modifier) {
        Head(title, scope.text("detail"))
        Column {
            steps.forEachIndexed { i, o ->
                val state = o.str("state")
                val last = i == steps.lastIndex
                val line = if (state == "done") palette.success else palette.borderMuted
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
                    Box(Modifier.width(22.dp).fillMaxHeight().drawBehind { if (!last) drawLine(line, Offset(center.x, 26.dp.toPx()), Offset(center.x, size.height), 2.dp.toPx()) }, contentAlignment = Alignment.TopCenter) {
                        StepMark(state)
                    }
                    Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else PiSpacing.cardPadding)) {
                        Line(o.str("label")!!, PiType.rowTitle, maxLines = 2)
                        Line(o.str("note") ?: when (state) { "done" -> ""; "failed" -> tr("不是这样", "It isn’t so"); else -> tr("没有核对", "Not checked") }, PiType.caption, color = palette.muted)
                    }
                    o.str("url")?.takeIf { it.startsWith("https://") }?.let { url -> PiTextAction(tr("打开", "Open"), { link(url) }) }
                }
            }
        }
        val label = scope.text("checkLabel") ?: tr("继续核对", "Check the rest")
        Buttons(
            scope.tap(check, label, summary = listOfNotNull(label, title).joinToString(" · "), tag = "proof-check"),
            scope.tap(enough, tr("够了", "Good enough"), summary = listOfNotNull(tr("够了", "Good enough"), title).joinToString(" · "), tag = "proof-enough"),
        )
    }
}

@Composable
private fun StepMark(state: String?) {
    val palette = PiTheme.palette
    when (state) {
        "done", "failed" -> Box(Modifier.size(22.dp).clip(CircleShape).background(if (state == "done") palette.success else palette.error), contentAlignment = Alignment.Center) {
            Icon(if (state == "done") Lucide.Check else Lucide.X, if (state == "done") tr("已证实", "Confirmed") else tr("失败", "Failed"), Modifier.size(14.dp), tint = palette.cardBg)
        }
        else -> Box(Modifier.size(22.dp).semantics { contentDescription = tr("没有核对", "Not checked") }.drawBehind {
            drawCircle(palette.muted, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
        })
    }
}

// ------------------------------------------------------------------------------ MailReview

/** The name of what is being written: a step's own label, or this for his own words. */
private const val OWN_WORDS = "\u0000"

/**
 * Mail that needs him (openspec agent-mail-and-model): what it asks, who asks and by when, with the mail's own words as
 * proof. The next steps are the agent's, worked out from that mail. The app adds none: it has only a way to say
 * something else, and to ask when there are no steps.
 */
@Composable
private fun A2MailReview(scope: A2uiComponentScope, modifier: Modifier) {
    val mails = EverydayLogic.mails(scope.rememberArray("items"))
    val left = scope.rememberArray("left").filter { it.str("label") != null }.take(6)
    val leftSteps = EverydayLogic.steps(scope.rememberArray("options"))
    val total = scope.rememberNumber("total")?.toInt()
    val act = scope.rememberAction("act")
    val answers = scope.receipts("mail.act")
    val acts = answers.filter { it.context.str("id") != null }.associate { it.context.str("id")!! to chosen(it) }
    val leftDone = answers.lastOrNull { it.context.str("id") == null }?.let(::chosen)
    val palette = PiTheme.palette
    val undecided = mails.count { it.id !in acts }
    var picked by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf<String?>(null) }
    var writing by rememberSaveable(scope.surfaceId, scope.component.id, "writing") { mutableStateOf<String?>(null) }
    var text by rememberSaveable(scope.surfaceId, scope.component.id, "text") { mutableStateOf("") }
    var showLeft by rememberSaveable(scope.surfaceId, scope.component.id, "left") { mutableStateOf(false) }
    val open = EverydayLogic.openMail(mails, acts.keys, picked)
    // While he writes, only that mail is there: with the keyboard open there is no room for the others.
    val alone = open?.takeIf { writing != null }
    val link = openLink()
    val others = left.sumOf { EverydayLogic.double(it, "count")?.toInt() ?: 0 }.takeIf { it > 0 } ?: ((total ?: 0) - mails.size)
    val meta = when {
        mails.isEmpty() -> total?.let { tr("看了 $it 封", "$it read") }
        undecided == 0 -> tr("都决定了", "All decided")
        undecided < mails.size -> tr("还剩 $undecided 封", "$undecided left")
        else -> total?.let { tr("$it 封中的 ${mails.size} 封", "${mails.size} of $it") } ?: "${mails.size}"
    }
    val name = scope.text("title") ?: if (mails.isEmpty()) tr("没有需要你处理的", "Nothing needs you") else tr("需要你处理", "Needs you")
    val next = { picked = null; writing = null }
    Card(Lucide.Inbox, name, meta, modifier) {
        // No early way out anywhere below: which parts there are changes with every answer.
        val shown = if (alone == null) mails else mails.filter { it.id == alone }
        if (shown.isNotEmpty()) Column {
            for (mail in shown) key(mail.id) {
                val on = open == mail.id
                if (mail != shown.first()) PiDivider()
                MailRow(mail, acts[mail.id], on) { picked = if (on) "" else mail.id; writing = null }
                if (on) Column(Modifier.padding(bottom = PiSpacing.inner), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    val step = writing
                    if (step != null) {
                        MailWriting(scope, act, mail, step.takeIf { it != OWN_WORDS }, text, { text = it }, onBack = { writing = null }, onTold = next)
                    } else {
                        mail.quote?.let { MailQuote(it, mail.quoteBy, mail.url?.let { url -> { link(url) } }) }
                        MailSteps(scope, act, mail.options, mail, onWrite = { text = it.text.orEmpty(); writing = it.label }, onTold = next)
                        if (act != null && LocalA2uiEnv.current?.interactive == true) PiTextAction(tr("其他…", "Something else…"), { text = ""; writing = OWN_WORDS }, Modifier.testTag("mail-own"))
                    }
                    A2uiSendCaption(LocalA2uiEnv.current)
                }
            }
        }
        if (alone == null) MailLeft(scope, act, left, leftSteps, leftDone, others, opened = mails.isEmpty() || showLeft, first = mails.isEmpty(), onOpen = { showLeft = true })
    }
}

/** Tells him what was chosen for [mail], or without one for what he left out: a step's own label, the owner's words, or both. */
@Composable
private fun A2uiComponentScope.tell(act: Action?, label: String, tag: String, mail: EverydayLogic.Mail?, choice: String?, words: String? = null, ready: Boolean = true, onTold: () -> Unit = {}): Tap? =
    tap(act, label, summary = listOfNotNull(choice ?: words, mail?.ask).joinToString(" · ").take(150), ready = ready, tag = tag) {
        listOfNotNull(mail?.let { "id" to words(it.id) }, choice?.let { "choice" to words(it) }, words?.let { "text" to words(it) }).toMap()
    }?.let { t -> Tap(t.label, t.enabled, t.tag) { t.run(); onTold() } }

/** The agent's steps, in his words and order. When he wrote none for a mail, the only button asks him. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MailSteps(scope: A2uiComponentScope, act: Action?, steps: List<EverydayLogic.Step>, mail: EverydayLogic.Mail?, onWrite: (EverydayLogic.Step) -> Unit = {}, onTold: () -> Unit = {}) {
    val none = tr("我可以怎么做？", "What can I do?")
    val taps = steps.mapIndexed { n, step ->
        val told = scope.tell(act, step.label, "mail-step:$n", mail, step.label, step.text, onTold = onTold)
        when {
            step.url != null -> { val link = openLink(); Tap(step.label, tag = "mail-step:$n") { link(step.url) } }
            step.text != null && mail != null && told != null -> Tap(step.label, told.enabled, told.tag) { onWrite(step) }
            else -> told
        }
    }
    val ask = if (steps.isEmpty()) scope.tell(act, none, "mail-ask", mail, none, onTold = onTold) else null
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        if (ask != null) MailButton(ask, strong = true)
        taps.forEachIndexed { n, tap -> if (tap != null) MailButton(tap, strong = n == 0 && mail != null, opens = steps[n].url != null) }
    }
}

/** A message he can change before he hands it over, or with no [step] his own words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MailWriting(scope: A2uiComponentScope, act: Action?, mail: EverydayLogic.Mail, step: String?, text: String, onText: (String) -> Unit, onBack: () -> Unit, onTold: () -> Unit) {
    val tell = scope.tell(act, step ?: tr("告诉他", "Tell him"), "mail-tell", mail, step, text.trim(), ready = text.isNotBlank(), onTold = onTold)
    PiTextField(text, onText, Modifier.fillMaxWidth().testTag("mail-text"), singleLine = false, minHeight = 96.dp, placeholder = if (step == null) tr("他该怎么处理？", "What should he do with it?") else "")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        if (tell != null) MailButton(tell, strong = true)
        MailButton(Tap(tr("返回", "Back"), tag = "mail-back", run = onBack))
    }
}

/** What he left out, in groups, with the steps he offers for them. */
@Composable
private fun MailLeft(scope: A2uiComponentScope, act: Action?, left: List<JsonObject>, steps: List<EverydayLogic.Step>, done: String?, others: Int, opened: Boolean, first: Boolean, onOpen: () -> Unit) {
    val palette = PiTheme.palette
    if (opened) {
        Column {
            left.forEachIndexed { i, o ->
                if (i > 0 || !first) PiDivider()
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = PiSpacing.small), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    Column(Modifier.weight(1f)) { Line(o.str("label")!!, PiType.rowTitle, maxLines = 2); o.str("detail")?.let { Line(it, PiType.caption, color = palette.muted, maxLines = 2) } }
                    EverydayLogic.double(o, "count")?.let { Line("${it.toInt()}", PiType.caption, color = palette.muted, maxLines = 1) }
                }
            }
        }
        if (steps.isNotEmpty()) {
            PiDivider()
            if (done != null) MailChosen(done, Modifier.heightIn(min = 36.dp)) else MailSteps(scope, act, steps, null)
        }
    } else if (left.isNotEmpty()) {
        PiDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            Line(if (others > 0) tr("其余 $others 封可以等", if (others == 1) "1 other can wait" else "$others others can wait") else "", PiType.caption, Modifier.weight(1f), color = palette.muted, maxLines = 2)
            PiTextAction(tr("看看他略过了什么", "See what he left out"), onOpen, Modifier.testTag("mail-left"))
        }
    }
}

/** What was chosen, in the words the button had. A card from an older version keeps them in its receipt. */
private fun chosen(r: A2uiActions.Receipt): String = r.context.str("choice") ?: r.context.str("text") ?: r.summary.substringBefore(" · ")

@Composable
private fun MailChosen(words: String, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
    Icon(Lucide.Check, null, Modifier.size(14.dp), tint = PiTheme.palette.success)
    Line(words, PiType.caption, color = PiTheme.palette.success, maxLines = 2)
}

/** As wide as its words, whatever the agent wrote; what does not fit beside the others moves to the next line. */
@Composable
private fun MailButton(tap: Tap, strong: Boolean = false, opens: Boolean = false) {
    val m = if (tap.tag == null) Modifier else Modifier.testTag(tap.tag)
    val icon = if (opens) Lucide.ExternalLink else null
    if (strong) PiPrimaryButton(tap.label, tap.run, m, enabled = tap.enabled, leadingIcon = icon) else PiSecondaryButton(tap.label, tap.run, m, enabled = tap.enabled, leadingIcon = icon)
}

@Composable
private fun MailRow(mail: EverydayLogic.Mail, done: String?, on: Boolean, onTap: () -> Unit) {
    val palette = PiTheme.palette
    Row(
        Modifier.fillMaxWidth().piClickable(enabled = done == null, role = Role.Button, haptic = PiHaptic.Tick, onClick = onTap).heightIn(min = 52.dp).padding(vertical = PiSpacing.small).testTag("mail:${mail.id}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
    ) {
        Column(Modifier.weight(1f)) {
            Line(mail.ask, PiType.rowTitle, maxLines = 3)
            mail.from?.let { Line(it, PiType.caption, color = palette.muted, maxLines = 1) }
        }
        if (done != null) MailChosen(done, Modifier.widthIn(max = 150.dp)) else MailDue(mail, on)
    }
}

@Composable
private fun MailDue(mail: EverydayLogic.Mail, on: Boolean) {
    val palette = PiTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        val today = LocalDate.now(); val due = EverydayLogic.due(mail.due, today)
        val soon = due == EverydayLogic.Due.Today || due == EverydayLogic.Due.Passed
        Line(when (due) {
            EverydayLogic.Due.None -> tr("没有期限", "No date"); EverydayLogic.Due.Today -> tr("今天", "Today"); EverydayLogic.Due.Tomorrow -> tr("明天", "Tomorrow")
            EverydayLogic.Due.Passed -> tr("已过期", "Overdue"); EverydayLogic.Due.Week -> EverydayLogic.format(mail.due!!, "EEE"); EverydayLogic.Due.Later -> day(mail.due!!)
        }, PiType.caption.let { if (soon) it.copy(fontWeight = FontWeight.SemiBold) else it }, color = if (soon) palette.warning else palette.muted, maxLines = 1)
        Icon(if (on) Lucide.ChevronUp else Lucide.ChevronDown, null, Modifier.size(16.dp), tint = palette.muted)
    }
}

/** The mail's own words, so that he can check what the agent made of them. */
@Composable
private fun MailQuote(quote: String, by: String?, onOpen: (() -> Unit)?) {
    val palette = PiTheme.palette
    Column(Modifier.fillMaxWidth().clip(PiShapes.cardInner).background(palette.pageBg).padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.inline)) {
        Line("“$quote”", PiType.body, maxLines = 8)
        if (by != null || onOpen != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Line(by.orEmpty(), PiType.caption, Modifier.weight(1f), color = palette.muted, maxLines = 1)
            if (onOpen != null) PiTextAction(tr("打开邮件", "Open mail"), onOpen, Modifier.testTag("mail-url"))
        }
    }
}

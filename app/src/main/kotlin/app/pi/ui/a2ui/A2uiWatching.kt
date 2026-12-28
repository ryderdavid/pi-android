package app.pi.ui.a2ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.HookMessage
import app.pi.protocol.a2ui.A2uiOutbound
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiFigure
import app.pi.ui.components.PiPhotoTag
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiStepHistory
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Lucide
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.rememberAction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a routine of `pi-routines` watches (openspec draw-assistant-packages D8): the thing, the value now, its history
 * and the looks that are left. The card carries the state it was made with, and reads the present one from the Mac.
 */
internal object A2uiWatching {
    val renderers: Map<String, ComponentRenderer> = mapOf("Watching" to ComponentRenderer { s, m -> A2Watching(s, m) })

    data class Look(val at: Instant, val value: Double?)
    /** A check as the owner reads it. [started]: the value it began with. */
    data class Past(val at: Instant, val value: Double?, val summary: String?, val changed: Boolean, val failed: Boolean, val started: Boolean)
    data class View(
        val title: String, val about: String?, val picture: String?, val unit: String?, val lower: Boolean?, val detail: String?, val state: String,
        val next: Instant?, val until: Instant?, val left: Int, val last: String?, val looks: List<Look>,
        /** "now", or "soon" while Pi is at work with something else. */
        val checking: String? = null,
        /** Newest first. Null when the package does not tell, as before `offer-to-watch`; then it can't check on request either. */
        val past: List<Past>? = null,
        /** Null when the package cannot save from the card, and when it has ended. */
        val edit: RoutineEdit? = null,
    ) {
        val values: List<Double> = looks.mapNotNull { it.value }
        /** The newest value is the best so far, and there was a worse one. */
        val best: Boolean = lower != null && values.size > 1 && values.last() == (if (lower) values.min() else values.max()) && values.any { it != values.last() }
        /** The value before the newest one that differs from it. */
        val before: Double? = values.lastOrNull { it != values.last() }
    }

    fun view(v: JsonElement?): View? {
        val o = v as? JsonObject ?: return null
        return View(
            o.str("title") ?: return null, o.str("about"), o.str("picture"), o.str("unit"), when (o.str("better")) { "lower" -> true; "higher" -> false; else -> null }, o.str("detail"), o.str("state") ?: "active",
            A2uiHandOver.instant(o.str("next")), A2uiHandOver.instant(o.str("until")), (EverydayLogic.double(o, "left") ?: 0.0).toInt().coerceIn(0, 500), o.str("last"),
            (o["runs"] as? JsonArray).orEmpty().mapNotNull { r -> (r as? JsonObject)?.let { Look(A2uiHandOver.instant(it.str("at")) ?: return@mapNotNull null, EverydayLogic.double(it, "value")) } },
            o.str("checking"),
            (o["past"] as? JsonArray)?.mapNotNull { r ->
                (r as? JsonObject)?.let { Past(A2uiHandOver.instant(it.str("at")) ?: return@mapNotNull null, EverydayLogic.double(it, "value"), it.str("summary"), it.str("changed") == "true", it.str("failed") == "true", it.str("started") == "true") }
            },
            (o["edit"] as? JsonObject)?.let { e -> RoutineEdit(e.str("instruction") ?: return@let null, e.str("when") ?: return@let null, e.str("until").orEmpty(), e.str("endless") == "true") },
        )
    }

    /** "$213", "18 °C". A sign of money stands before the number. */
    fun amount(value: Double, unit: String?): String =
        if (unit.isNullOrBlank()) EverydayLogic.price(value, null).trim() else if (unit.length <= 3 && unit.any { Character.getType(it) == Character.CURRENCY_SYMBOL.toInt() }) EverydayLogic.price(value, unit) else "${plain(value)} $unit"
    private fun plain(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else "%.2f".format(v).trimEnd('0')
}

private val zone get() = ZoneId.systemDefault()
private fun dayName(at: Instant): String = EverydayLogic.format(at.atZone(zone).toLocalDate(), tr("M月d日", "MMM d"))
@Composable
private fun whenText(at: Instant): String {
    val day = at.atZone(zone).toLocalDate(); val today = LocalDate.now()
    val name = when (day) { today -> tr("今天", "today"); today.plusDays(1) -> tr("明天", "tomorrow"); else -> dayName(at) }
    return tr("$name ${clockAt(at.toEpochMilli())}", "$name, ${clockAt(at.toEpochMilli())}")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A2Watching(scope: A2uiComponentScope, modifier: Modifier) {
    val id = scope.text("routine").orEmpty()
    val env = LocalA2uiEnv.current
    val store = env?.agent
    var view by remember(scope.surfaceId) { mutableStateOf(A2uiWatching.view(scope.value("view"))) }
    val runs = store?.view?.collectAsState()?.value?.routineRuns ?: 0
    val coroutines = rememberCoroutineScope()
    var trouble by remember { mutableStateOf<String?>(null) }
    suspend fun call(name: String, vararg more: Pair<String, String>) {
        val out = store?.call(scope.surfaceId, UUID.randomUUID().toString(), name, JsonObject((mapOf("id" to id) + more).mapValues { JsonPrimitive(it.value) }))
        A2uiWatching.view((out as? A2uiSessionStore.CallOutcome.Value)?.value)?.let { view = it }
        (out as? A2uiSessionStore.CallOutcome.Failed)?.let { if (name != "routineLoad") throw IllegalStateException(if (it.unreachable) tr("连不上你的 Mac。", "No connection to your Mac.") else it.message) }
    }
    fun set(action: String) = coroutines.launch { trouble = runCatching { call("routineSet", "action" to action) }.exceptionOrNull()?.message }
    var saving by remember { mutableStateOf(false) }
    fun save(form: RoutineEdit) {
        // Set before anything is sent, so a second press finds it.
        if (saving) return
        saving = true
        coroutines.launch {
            trouble = runCatching { call("routineSave", "instruction" to form.instruction, "when" to form.whenText, "until" to form.until) }.exceptionOrNull()?.message
            saving = false
            if (trouble == null) store?.editors?.set(scope.surfaceId, false)
        }
    }
    val canEdit = view?.edit != null && env?.interactive == true
    LaunchedEffect(canEdit) { store?.editors?.let { if (!canEdit) it.remove(scope.surfaceId) else if (scope.surfaceId !in it) it[scope.surfaceId] = false } }
    LaunchedEffect(id, env?.connected, runs) { if (env?.connected == true) call("routineLoad") }
    // A check that fails reports nothing, so the card asks until it is over.
    LaunchedEffect(id, view?.checking, env?.connected) { while (view?.checking != null && env?.connected == true) { delay(CHECK_AGAIN_MS); call("routineLoad") } }
    var history by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(false) }
    val v = view ?: return
    val palette = PiTheme.palette
    val offer = scope.rememberAction("offer")
    val offerLabel = scope.text("offerLabel")
    val android = LocalView.current
    val editable = env?.interactive == true
    val active = v.state == "active"
    val tag = when (v.state) { "active" -> tr("替你盯着", "Watching for you"); "paused" -> tr("已暂停", "Paused"); else -> tr("不再盯了", "No longer watching") }
    PiCard(modifier.fillMaxWidth().testTag("watching"), containerColor = palette.cardBg) {
        if (v.picture != null) Box(Modifier.fillMaxWidth()) {
            A2uiRemoteImage(v.picture, v.about ?: v.title, A2uiOutbound.autoLoads(v.picture, env?.toolUrls.orEmpty()), compact = false, Modifier.fillMaxWidth().height(138.dp))
            PiPhotoTag(Lucide.Eye, tag, Modifier.align(Alignment.BottomStart).padding(10.dp))
        } else Row(Modifier.padding(start = 14.dp, top = 12.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            Icon(Lucide.Eye, null, Modifier.size(16.dp), tint = palette.accent)
            Text(tag, style = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold), color = palette.accent)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp)) {
            if (v.values.isEmpty()) {
                Text(v.about ?: v.title, style = PiType.sectionTitle, color = palette.text)
                Text(v.last ?: tr("还没有看过。", "Not checked yet."), Modifier.padding(top = 4.dp), style = PiType.body, color = if (v.last == null) palette.muted else palette.text)
            } else {
                Text(v.about ?: v.title, style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
                    PiFigure(A2uiWatching.amount(v.values.last(), v.unit))
                    if (v.best) Text(if (v.lower == true) tr("目前最低", "Lowest so far") else tr("目前最高", "Highest so far"), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = palette.success)
                }
                if (v.values.size > 1) {
                    val looks = v.looks.filter { it.value != null }
                    val at = looks.last().at.atZone(zone).toLocalDate()
                    PiStepHistory(
                        v.values, // What has happened needs more room than what is left.
                        if (active) v.left.coerceAtMost(maxOf(11, v.values.size * 3)) else 0, { A2uiWatching.amount(it, v.unit) }, dayName(looks.first().at),
                        if (at == LocalDate.now()) tr("今天", "today") else dayName(looks.last().at), v.until?.let(::dayName), if (v.best) palette.success else palette.accent,
                        looks.joinToString { "${dayName(it.at)} ${A2uiWatching.amount(it.value!!, v.unit)}" },
                    )
                }
                val before = v.before?.let { b -> A2uiWatching.amount(b, v.unit).let { if (v.values.last() < b) tr("之前是 $it", "Down from $it") else tr("之前是 $it", "Up from $it") } }
                listOfNotNull(before, v.detail).joinToString(tr("。", ". ")).takeIf { it.isNotEmpty() }?.let { Text(it, Modifier.padding(top = 2.dp), style = PiType.body, color = palette.text) }
            }
        }
        if (v.edit != null && store?.editors?.get(scope.surfaceId) == true) {
            RoutineEditor(v.edit, active, saving, trouble, env.connected, ::save, onPause = { set(if (active) "pause" else "resume") }, onCancel = { trouble = null; store.editors[scope.surfaceId] = false })
            return@PiCard
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 10.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (offer != null && !offerLabel.isNullOrBlank() && editable) {
                PiPrimaryButton(offerLabel, { scope.fire(offer, offerLabel, env, android) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("watching-offer"), enabled = env.canSend)
                A2uiSendCaption(env)
            }
            val change = scope.rememberAction("change")
            if (editable && v.state != "ended") {
                val wide = Modifier.weight(1f).heightIn(min = 48.dp)
                if (active && v.past != null || change != null || v.edit != null) Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    if (active && v.past != null) PiSecondaryButton(tr("现在查看", "Check now"), { set("run") }, wide.testTag("watching-now"), enabled = env.connected && v.checking == null)
                    // Older packages cannot save from the card: there it stays a word to the agent.
                    if (v.edit != null) PiSecondaryButton(tr("更改", "Change"), { trouble = null; store?.editors?.set(scope.surfaceId, true) }, wide.testTag("watching-change"), enabled = env.connected)
                    else if (change != null) PiSecondaryButton(tr("更改", "Change"), { scope.fire(change, tr("更改：${v.title}", "Change: ${v.title}"), env, android) }, wide.testTag("watching-change"), enabled = env.canSend)
                }
            }
            // On one line where there is room. The past stays when the watch has ended.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner, Alignment.CenterHorizontally)) {
                if (editable && v.state != "ended") {
                    PiTextAction(if (active) tr("暂停", "Pause") else tr("继续", "Resume"), { set(if (active) "pause" else "resume") }, Modifier.heightIn(min = 48.dp).testTag("watching-pause"), enabled = env.connected)
                    PiTextAction(tr("别盯了", "Stop watching"), { set("end") }, Modifier.heightIn(min = 48.dp).testTag("watching-stop"), enabled = env.connected)
                }
                if (!v.past.isNullOrEmpty()) PiTextAction(if (history) tr("收起记录", "Hide past checks") else tr("过去的查看", "Past checks"), { history = !history }, Modifier.heightIn(min = 48.dp).testTag("watching-past"))
            }
            if (history && !v.past.isNullOrEmpty()) PastChecks(v)
            trouble?.let { Text(it, Modifier.fillMaxWidth().padding(bottom = PiSpacing.small), style = PiType.caption, color = palette.warning, textAlign = TextAlign.Center) }
            if (v.checking != null) Row(Modifier.padding(bottom = PiSpacing.small).testTag("watching-checking").semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                PiSpinner(size = 14.dp)
                Text(if (v.checking == "now") tr("正在查看", "Checking now") else tr("Pi 有空就看", "Checks as soon as Pi is free"), style = PiType.caption, color = palette.text)
            }
            val seen = v.looks.size
            // Checked on request without a change leaves nothing in the chat, so the card says when.
            val latest = v.past?.firstOrNull { !it.started }?.let { tr("上次：${whenText(it.at)}。", "Last check ${whenText(it.at)}. ") }.orEmpty()
            val line = latest + when {
                !active || v.next == null -> tr("看过 $seen 次", if (seen == 1) "Checked once" else "Checked $seen times")
                v.left > 60 -> tr("看过 $seen 次。下次：${whenText(v.next)}。这个会话在 Mac 上开着时才会看。", "Checked ${if (seen == 1) "once" else "$seen times"}. Next check ${whenText(v.next)}, while this chat is open on your Mac.")
                else -> tr("看过 $seen 次，还有 ${v.left} 次。下次：${whenText(v.next)}。这个会话在 Mac 上开着时才会看。", "Checked ${if (seen == 1) "once" else "$seen times"}, ${v.left} to go. Next check ${whenText(v.next)}, while this chat is open on your Mac.")
            }
            Text(line, Modifier.fillMaxWidth(), style = PiType.caption, color = palette.muted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PastChecks(v: A2uiWatching.View) {
    val palette = PiTheme.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = PiSpacing.inline).testTag("watching-history"), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        for (p in v.past.orEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
            Column(Modifier.weight(1f)) {
                Text(whenText(p.at).replaceFirstChar { it.uppercase() }, style = PiType.caption, color = palette.muted)
                Text(
                    when {
                        p.failed -> if (p.summary == "stopped by the owner") tr("你停下了它", "You stopped it") else tr("没有结果", "No result")
                        p.started -> tr("从这里开始", "Where it began")
                        else -> p.summary.orEmpty()
                    },
                    style = if (p.changed) PiType.body.copy(fontWeight = FontWeight.SemiBold) else PiType.body, color = if (p.failed) palette.warning else palette.text,
                )
            }
            p.value?.let { Text(A2uiWatching.amount(it, v.unit), style = PiType.numeric, color = if (p.changed) palette.accent else palette.text) }
        }
    }
}

private const val CHECK_AGAIN_MS = 4000L

private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

/** Where a scheduled look starts in the chat: when, and for what. Its instruction is in the session tree. */
@Composable
internal fun A2uiRoutineMark(item: HookMessage, modifier: Modifier = Modifier) {
    val title = item.details.str("title") ?: tr("定时查看", "Scheduled check")
    Text(if (item.ts > 0) "${clockAt(item.ts)} · $title" else title, modifier.fillMaxWidth().padding(vertical = PiSpacing.small).testTag("routine-mark"), style = PiType.caption, color = PiTheme.palette.muted, textAlign = TextAlign.Center)
}

package app.pi.ui.a2ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSkeletonBlock
import app.pi.ui.components.PiSlider
import app.pi.ui.components.PiSwitch
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.rememberPiShimmerPhase
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.AlarmClock
import com.composables.icons.lucide.BadgeCheck
import com.composables.icons.lucide.Building
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.CircleX
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Inbox
import com.composables.icons.lucide.Lamp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Newspaper
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Vote
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.rememberAction
import dev.ynagai.a2ui.compose.rememberNumber
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Research (task 3.2) and assistant (task 3.3) composites. Everything they send is input
 * to the agent; nothing here executes. A device or reminder change still goes through the
 * tool call and, where it is on the confirm list, the native confirmation (D14).
 */
internal object A2uiAssistant {
    val renderers: Map<String, ComponentRenderer> = mapOf(
        "DecisionMatrix" to ComponentRenderer { s, m -> A2Matrix(s, m) },
        "Votes" to ComponentRenderer { s, m -> A2Votes(s, m) },
        "Timeline" to ComponentRenderer { s, m -> A2Timeline(s, m) },
        "Entity" to ComponentRenderer { s, m -> A2Entity(s, m) },
        "Verdict" to ComponentRenderer { s, m -> A2Verdict(s, m) },
        "Task" to ComponentRenderer { s, m -> A2Task(s, m) },
        "Triage" to ComponentRenderer { s, m -> A2Triage(s, m) },
        "Slots" to ComponentRenderer { s, m -> A2Slots(s, m) },
        "Reminder" to ComponentRenderer { s, m -> A2Reminder(s, m) },
        "Timer" to ComponentRenderer { s, m -> A2Timer(s, m) },
        "Light" to ComponentRenderer { s, m -> A2Light(s, m) },
        "Scenes" to ComponentRenderer { s, m -> A2Scenes(s, m) },
        "Briefing" to ComponentRenderer { s, m -> A2Briefing(s, m) },
    )
}

private fun JsonElement?.strings(): List<String> = (this as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

@Composable
private fun SubmitRow(env: A2uiSurfaceEnv?, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = PiSpacing.inline), horizontalAlignment = Alignment.End) {
        PiPrimaryButton(label = label, compact = true, enabled = enabled && env?.canSend == true, onClick = onClick)
        A2uiSendCaption(env)
    }
}

private fun localTime(iso: String?, withDate: Boolean = true): String? {
    iso ?: return null
    val instant = runCatching { Instant.parse(iso) }.getOrNull()
        ?: runCatching { java.time.LocalDateTime.parse(iso.take(16)).atZone(ZoneId.systemDefault()).toInstant() }.getOrNull()
        ?: return iso
    val z = instant.atZone(ZoneId.systemDefault())
    val f = if (withDate) DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT) else DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    return z.format(f)
}

// ------------------------------------------------------------------- DecisionMatrix

@Composable
private fun A2Matrix(scope: A2uiComponentScope, modifier: Modifier) {
    val options by remember(scope) { derivedStateOf { scope.value("options").strings() } }
    val criteria = scope.rememberArray("criteria")
    val scores by remember(scope) { derivedStateOf { scope.value("scores") as? JsonArray } }
    val commit = scope.rememberAction("commit")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val palette = PiTheme.palette
    val ids = criteria.mapIndexed { i, c -> c.str("id") ?: "c$i" }
    var weightsKey by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    val local = weightsKey.split(',').mapNotNull { it.toIntOrNull() }
    val weights = criteria.mapIndexed { i, c -> local.getOrNull(i) ?: ((c["weight"] as? JsonPrimitive)?.doubleOrNull?.roundToInt() ?: 3) }
    fun score(o: Int, c: Int): Double = (((scores?.getOrNull(o) as? JsonArray)?.getOrNull(c)) as? JsonPrimitive)?.doubleOrNull ?: 0.0
    // Re-ranked on the device as weights move: no round trip.
    val totals = options.indices.map { o -> criteria.indices.sumOf { c -> score(o, c) * weights[c] } }
    val best = totals.indices.maxByOrNull { totals[it] }
    GenBlockCard(glyph = Lucide.Scale, name = scope.text("title") ?: tr("决策矩阵", "Decision matrix"), meta = tr("权重 0–5", "weights 0–5"), modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            criteria.forEachIndexed { c, crit ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(crit.str("label").orEmpty(), style = PiType.body, color = palette.text, modifier = Modifier.weight(1f))
                    Text("×${weights[c]}", style = PiType.numeric, color = palette.accent, modifier = Modifier.width(32.dp))
                }
                PiSlider(
                    value = weights[c].toFloat(),
                    onValueChange = { v -> weightsKey = weights.toMutableList().also { it[c] = v.roundToInt() }.joinToString(",") },
                    valueRange = 0f..5f, steps = 4, enabled = editable,
                    onValueChangeFinished = { PiTactile.tick(view) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                )
            }
            Column(Modifier.padding(top = PiSpacing.small), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val top = totals.maxOrNull()?.takeIf { it > 0 } ?: 1.0
                options.indices.sortedByDescending { totals[it] }.forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                        Text(options[o], style = PiType.body.copy(fontWeight = if (o == best) FontWeight.SemiBold else FontWeight.Normal), color = palette.text, modifier = Modifier.width(120.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.weight(1f).height(8.dp).clip(PiShapes.tag).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Box(Modifier.fillMaxWidth((totals[o] / top).toFloat().coerceIn(0f, 1f)).height(8.dp).background(if (o == best) palette.accent else palette.dim))
                        }
                        Text(totals[o].roundToInt().toString(), style = PiType.numeric, color = palette.muted, modifier = Modifier.width(32.dp))
                    }
                }
            }
            if (editable && commit != null && best != null) {
                SubmitRow(env, tr("选 ${options[best]}", "Go with ${options[best]}")) {
                    scope.fire(commit, tr("选了 ${options[best]}", "Chose ${options[best]}"), env, view, mapOf(
                        "weights" to JsonObject(ids.indices.associate { ids[it] to JsonPrimitive(weights[it]) }),
                        "winner" to JsonPrimitive(options[best]),
                    ))
                }
            }
        }
    }
}

// --------------------------------------------------------------------------- Votes

@Composable
private fun A2Votes(scope: A2uiComponentScope, modifier: Modifier) {
    val options = scope.rememberArray("options")
    val budget = (scope.rememberNumber("budget") ?: 5.0).toInt().coerceIn(1, 20)
    val submit = scope.rememberAction("submit")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val palette = PiTheme.palette
    val ids = options.mapIndexed { i, o -> o.str("id") ?: "v$i" }
    var key by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    val votes = ids.mapIndexed { i, _ -> key.split(',').getOrNull(i)?.toIntOrNull() ?: 0 }
    val left = budget - votes.sum()
    fun set(i: Int, v: Int) { PiTactile.tick(view); key = votes.toMutableList().also { it[i] = v }.joinToString(",") }
    GenBlockCard(glyph = Lucide.Vote, name = scope.text("title") ?: tr("投票", "Dot vote"), meta = tr("剩 $left 票", "$left left"), modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, o ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(o.str("label").orEmpty(), style = PiType.body, color = palette.text, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(votes[i]) { Box(Modifier.size(10.dp).clip(CircleShape).background(palette.accent)) } }
                    PiTextAction(label = "−", onClick = { set(i, votes[i] - 1) }, enabled = editable && votes[i] > 0)
                    PiTextAction(label = "+", onClick = { set(i, votes[i] + 1) }, enabled = editable && left > 0)
                }
            }
            if (editable && submit != null) {
                SubmitRow(env, tr("提交投票", "Submit votes"), enabled = left < budget) {
                    scope.fire(submit, options.mapIndexedNotNull { i, o -> if (votes[i] > 0) "${o.str("label")} ×${votes[i]}" else null }.joinToString(" · "), env, view,
                        mapOf("votes" to JsonObject(ids.indices.associate { ids[it] to JsonPrimitive(votes[it]) })))
                }
            }
        }
    }
}

// ------------------------------------------------------------------------ Timeline

@Composable
private fun A2Timeline(scope: A2uiComponentScope, modifier: Modifier) {
    val events = scope.rememberArray("events")
    val open = scope.rememberAction("open")
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    val palette = PiTheme.palette
    GenBlockCard(glyph = Lucide.History, name = scope.text("title") ?: tr("时间线", "Timeline"), meta = tr("${events.size} 件", "${events.size} events"), modifier = modifier) {
        Column {
            events.forEachIndexed { i, e ->
                val id = e.str("id") ?: e.str("date") ?: "$i"
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (open != null && env?.interactive == true) Modifier.piClickable(role = Role.Button, haptic = PiHaptic.None) {
                            scope.fire(open, tr("问了：${e.str("title")}", "Asked about: ${e.str("title")}"), env, view, mapOf("eventId" to JsonPrimitive(id)))
                        } else Modifier)
                        .padding(vertical = PiSpacing.small),
                    horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.padding(top = 5.dp).size(9.dp).clip(CircleShape).background(palette.accent))
                        if (i < events.lastIndex) Box(Modifier.width(1.5.dp).height(40.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(e.str("date").orEmpty(), style = PiTheme.text.monoSmall, color = palette.muted)
                        Text(e.str("title").orEmpty(), style = PiType.body.copy(fontWeight = FontWeight.Medium), color = palette.text)
                        e.str("detail")?.let { Text(it, style = PiType.caption, color = palette.muted) }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------- Entity

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A2Entity(scope: A2uiComponentScope, modifier: Modifier) {
    val kind = scope.text("kind") ?: "person"
    val facts by remember(scope) { derivedStateOf { scope.value("facts") } }
    val open = scope.rememberAction("open")
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    val palette = PiTheme.palette
    val name = scope.text("name") ?: scope.text("title").orEmpty()
    GenBlockCard(
        glyph = if (kind == "person") Lucide.Users else Lucide.Building,
        name = name,
        meta = listOfNotNull(scope.text("role"), scope.text("org")).joinToString(" · ").ifBlank { null },
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (facts as? JsonArray)?.forEach { f ->
                val (label, value) = when (f) {
                    is JsonObject -> f.str("label").orEmpty() to f.str("value").orEmpty()
                    else -> "" to ((f as? JsonPrimitive)?.contentOrNull.orEmpty())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    if (label.isNotBlank()) Text(label, style = PiType.caption, color = palette.muted, modifier = Modifier.width(96.dp))
                    Text(value, style = PiType.body, color = palette.text, modifier = Modifier.weight(1f))
                }
            }
            scope.text("lastContact")?.let { Text(tr("上次联系：$it", "Last contact: $it"), style = PiType.caption, color = palette.muted) }
            if (open != null && env?.interactive == true) {
                FlowRow(Modifier.padding(top = PiSpacing.small)) {
                    PiChip(text = tr("详细看看", "Tell me more"), enabled = env.canSend, onClick = { scope.fire(open, tr("问了 $name", "Asked about $name"), env, view, mapOf("id" to JsonPrimitive(scope.text("id") ?: name))) })
                }
            }
        }
    }
}

// ------------------------------------------------------------------------- Verdict

@Composable
private fun A2Verdict(scope: A2uiComponentScope, modifier: Modifier) {
    val verdict = scope.text("verdict") ?: "unknown"
    val reasons by remember(scope) { derivedStateOf { scope.value("reasons").strings() } }
    val dig = scope.rememberAction("dig")
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    val palette = PiTheme.palette
    val (icon, tint, word) = when (verdict) {
        "supported" -> Triple(Lucide.CircleCheck, palette.success, tr("有依据", "Supported"))
        "unsupported" -> Triple(Lucide.CircleX, palette.error, tr("没有依据", "Unsupported"))
        "mixed" -> Triple(Lucide.CircleAlert, palette.warning, tr("说法不一", "Mixed"))
        else -> Triple(Lucide.CircleHelp, palette.muted, tr("无法判断", "Unclear"))
    }
    val claim = scope.text("claim").orEmpty()
    GenBlockCard(glyph = icon, name = word, meta = null, glyphTint = tint, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            Text("“$claim”", style = PiType.body.copy(fontWeight = FontWeight.Medium), color = palette.text)
            reasons.forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) { Text("•", color = palette.muted); Text(r, style = PiType.body, color = palette.text) } }
            if (dig != null && env?.interactive == true) {
                Row { PiChip(text = tr("再深挖", "Dig deeper"), enabled = env.canSend, onClick = { scope.fire(dig, tr("要求深挖", "Asked to dig deeper"), env, view, mapOf("claim" to JsonPrimitive(claim))) }) }
            }
        }
    }
}

// ---------------------------------------------------------------------------- Task

@Composable
private fun A2Task(scope: A2uiComponentScope, modifier: Modifier) {
    val state = scope.text("state") ?: "running"
    val progress = scope.rememberNumber("progress")
    val stage = scope.text("stage")
    val pause = scope.rememberAction("pause")
    val resume = scope.rememberAction("resume")
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    val palette = PiTheme.palette
    val live = state == "running" || state == "waiting"
    // Task stays interactive after a pause or resume: it is a live control, not a one-shot question.
    GenBlockCard(
        glyph = when (state) { "done" -> Lucide.CircleCheck; "failed" -> Lucide.CircleX; "paused" -> Lucide.Hourglass; else -> Lucide.Sparkles },
        name = scope.text("title") ?: tr("任务", "Task"),
        meta = when (state) {
            "paused" -> tr("已暂停", "paused"); "waiting" -> tr("等待中", "waiting"); "done" -> tr("完成", "done")
            "failed" -> tr("失败", "failed"); "cancelled" -> tr("已取消", "cancelled"); else -> scope.text("elapsed")
        },
        glyphTint = when (state) { "done" -> palette.success; "failed" -> palette.error; else -> palette.accent },
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            stage?.let { Text(it, style = PiType.body, color = palette.text) }
            if (progress != null) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(PiShapes.tag).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Box(Modifier.fillMaxWidth(progress.toFloat().coerceIn(0f, 1f)).height(6.dp).background(palette.accent))
                }
            } else if (live) {
                PiSkeletonBlock(Modifier.fillMaxWidth().height(6.dp), PiShapes.tag, rememberPiShimmerPhase())
            }
            if (env != null && (live || state == "paused")) {
                Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    if (state == "paused" && resume != null) PiChip(text = tr("继续", "Resume"), enabled = env.connected, onClick = { scope.fire(resume, tr("继续任务", "Resumed the task"), env, view) })
                    if (state != "paused" && pause != null) PiChip(text = tr("暂停", "Pause"), enabled = env.connected, onClick = { scope.fire(pause, tr("暂停任务", "Paused the task"), env, view) })
                    if (live) PiChip(text = tr("停止", "Stop"), enabled = env.connected, onClick = { PiTactile.reject(view); env.abort() })
                }
                A2uiSendCaption(env)
            }
        }
    }
}

// -------------------------------------------------------------------------- Triage

@Composable
private fun A2Triage(scope: A2uiComponentScope, modifier: Modifier) {
    val items = scope.rememberArray("items")
    val apply = scope.rememberAction("apply")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val palette = PiTheme.palette
    val ids = items.mapIndexed { i, o -> o.str("id") ?: "m$i" }
    var key by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    val chosen = key.split('\u0001').mapNotNull { it.split('=').takeIf { p -> p.size == 2 }?.let { p -> p[0] to p[1] } }.toMap()
    fun decision(i: Int) = chosen[ids[i]] ?: items[i].str("suggested") ?: "keep"
    val labels = listOf("archive" to tr("归档", "Archive"), "reply" to tr("回复", "Reply"), "snooze" to tr("稍后", "Snooze"), "keep" to tr("保留", "Keep"))
    GenBlockCard(glyph = Lucide.Inbox, name = scope.text("title") ?: tr("邮件分拣", "Triage"), meta = tr("${items.size} 封", "${items.size} messages"), modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            items.forEachIndexed { i, m ->
                Column(Modifier.fillMaxWidth().clip(PiShapes.cardInner).background(palette.pageBg).padding(PiSpacing.inner), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(m.str("from").orEmpty(), style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(m.str("subject").orEmpty(), style = PiType.body.copy(fontWeight = FontWeight.Medium), color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    m.str("gist")?.let { Text(it, style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        labels.forEach { (value, label) ->
                            PiChip(text = label, selected = decision(i) == value, enabled = editable, onClick = {
                                PiTactile.tick(view)
                                key = (chosen + (ids[i] to value)).entries.joinToString("\u0001") { "${it.key}=${it.value}" }
                            })
                        }
                    }
                }
            }
            if (editable && apply != null) {
                val counts = ids.indices.groupingBy { decision(it) }.eachCount()
                SubmitRow(env, tr("应用", "Apply")) {
                    val summary = labels.mapNotNull { (v, l) -> counts[v]?.let { "$l $it" } }.joinToString(" · ")
                    scope.fire(apply, summary, env, view, mapOf("decisions" to JsonObject(ids.indices.associate { ids[it] to JsonPrimitive(decision(it)) })))
                }
            }
        }
    }
}

// --------------------------------------------------------------------------- Slots

@Composable
private fun A2Slots(scope: A2uiComponentScope, modifier: Modifier) {
    val slots = scope.rememberArray("slots")
    val book = scope.rememberAction("book")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val palette = PiTheme.palette
    val bound = scope.text("value")
    var picked by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf<String?>(null) }
    val current = picked ?: bound
    // D11 slot revalidation: a picked slot is checked against the calendar again, with no model turn.
    var taken by remember { mutableStateOf<Set<String>>(emptySet()) }
    var checking by remember { mutableStateOf<String?>(null) }
    val agent = env?.agent
    LaunchedEffect(picked) {
        val id = picked ?: return@LaunchedEffect
        val slot = slots.firstOrNull { (it.str("id") ?: "") == id } ?: return@LaunchedEffect
        if (agent == null) return@LaunchedEffect
        checking = id
        val out = agent.call(scope.surfaceId, java.util.UUID.randomUUID().toString(), "revalidateSlot",
            JsonObject(listOfNotNull(slot.str("start")?.let { "start" to JsonPrimitive(it) }, slot.str("end")?.let { "end" to JsonPrimitive(it) }, "id" to JsonPrimitive(id)).toMap()))
        if (out is A2uiSessionStore.CallOutcome.Value && (out.value as? JsonObject)?.bool("free") == false) taken = taken + id
        checking = null
    }
    GenBlockCard(glyph = Lucide.CalendarClock, name = scope.text("title") ?: tr("选个时间", "Pick a time"), meta = tr("${slots.size} 个", "${slots.size} slots"), modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            slots.forEachIndexed { i, s ->
                val id = s.str("id") ?: "s$i"
                val label = s.str("label") ?: localTime(s.str("start")).orEmpty()
                val note = when {
                    id in taken -> tr("刚被占用", "No longer free")
                    checking == id -> tr("正在核对…", "Checking…")
                    else -> s.str("note")
                }
                A2uiOptionRow(label, note, current == id, multi = false, enabled = editable && id !in taken) {
                    PiTactile.tick(view); picked = id; scope.writeValue("value", JsonPrimitive(id))
                }
            }
            if (editable && book != null) {
                val label = slots.firstOrNull { (it.str("id") ?: "") == current }?.let { it.str("label") ?: localTime(it.str("start")) }
                SubmitRow(env, tr("就这个时间", "Book this time"), enabled = current != null && current !in taken && checking == null) {
                    scope.fire(book, tr("选了 $label", "Picked $label"), env, view, mapOf("slotId" to JsonPrimitive(current!!)))
                }
            }
        }
    }
}

// ------------------------------------------------------------------------ Reminder

@Composable
private fun A2Reminder(scope: A2uiComponentScope, modifier: Modifier) {
    val text = scope.text("text").orEmpty()
    val state = scope.text("state") ?: "proposed"
    val whenIso = scope.text("when")
    val set = scope.rememberAction("set")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true && state == "proposed"
    val view = LocalView.current
    var chosen by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(whenIso) }
    var picking by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(false) }
    val options by remember(scope) { derivedStateOf { scope.value("options").strings() } }
    GenBlockCard(
        glyph = Lucide.AlarmClock,
        name = text,
        meta = when (state) { "set" -> tr("已设定", "set"); "done" -> tr("完成", "done"); "snoozed" -> tr("已推迟", "snoozed"); else -> null },
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            A2uiPickerField(localTime(chosen) ?: tr("选择时间", "Choose a time"), chosen == null, Lucide.CalendarClock, editable, { picking = true })
            if (options.isNotEmpty() && editable) Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                options.take(4).forEach { o -> PiChip(text = localTime(o) ?: o, selected = chosen == o, onClick = { PiTactile.tick(view); chosen = o }) }
            }
            if (editable && set != null) {
                SubmitRow(env, tr("设提醒", "Set reminder"), enabled = chosen != null) {
                    scope.fire(set, tr("提醒：$text · ${localTime(chosen)}", "Remind: $text · ${localTime(chosen)}"), env, view, mapOf("text" to JsonPrimitive(text), "when" to JsonPrimitive(chosen!!)))
                }
            }
        }
    }
    if (picking) A2uiDateTimeDialog(chosen.orEmpty(), enableDate = true, enableTime = true, onDismiss = { picking = false }, onPicked = { chosen = it; picking = false })
}

// --------------------------------------------------------------------------- Timer

@Composable
private fun A2Timer(scope: A2uiComponentScope, modifier: Modifier) {
    val endsAt = scope.text("endsAt") ?: scope.text("time")
    val state = scope.text("state") ?: "running"
    val control = scope.rememberAction("control")
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    val end = endsAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(end, state) {
        while (end != null && state == "running" && now < end.toEpochMilli()) { delay(1000L - (System.currentTimeMillis() % 1000L)); now = System.currentTimeMillis() }
    }
    val left = end?.let { Duration.ofMillis((it.toEpochMilli() - now).coerceAtLeast(0)) }
    // A countdown up to a day; beyond that, when it ends (a 3-year countdown read "1596526:40").
    val shown = left?.let { timerCountdown(it.seconds) }
        ?: localTime(endsAt, withDate = (left?.seconds ?: 0L) >= 86_400L).orEmpty()
    val id = scope.text("id") ?: scope.component.id
    GenBlockCard(glyph = Lucide.Timer, name = scope.text("label") ?: tr("计时器", "Timer"), meta = if (state == "paused") tr("已暂停", "paused") else null, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            Text(shown, style = PiType.display, color = PiTheme.palette.text)
            if (control != null && env != null && state != "done") Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                fun send(cmd: String, label: String, seconds: Int? = null) = scope.fire(control, label, env, view, buildMap {
                    put("id", JsonPrimitive(id)); put("cmd", JsonPrimitive(cmd)); seconds?.let { put("seconds", JsonPrimitive(it)) }
                })
                if (state == "paused") PiChip(text = tr("继续", "Resume"), enabled = env.connected, onClick = { send("resume", tr("继续计时", "Resumed timer")) })
                else PiChip(text = tr("暂停", "Pause"), enabled = env.connected, onClick = { send("pause", tr("暂停计时", "Paused timer")) })
                PiChip(text = tr("+1 分钟", "+1 min"), enabled = env.connected, onClick = { send("add", tr("加 1 分钟", "Added 1 min"), 60) })
                PiChip(text = tr("取消", "Cancel"), enabled = env.connected, onClick = { send("cancel", tr("取消计时", "Cancelled timer")) })
            }
        }
    }
}

// --------------------------------------------------------------------------- Light

@Composable
private fun A2Light(scope: A2uiComponentScope, modifier: Modifier) {
    val entityId = scope.text("entityId").orEmpty()
    val on = (scope.value("on") as? JsonPrimitive)?.booleanOrNull ?: false
    val brightness = (scope.rememberNumber("brightness") ?: 100.0).toFloat()
    val reachable = (scope.value("reachable") as? JsonPrimitive)?.booleanOrNull != false
    val set = scope.rememberAction("set")
    val env = LocalA2uiEnv.current
    val enabled = env?.connected == true && reachable && set != null
    val view = LocalView.current
    var level by remember(brightness) { mutableStateOf(brightness) }
    val name = scope.text("name") ?: entityId
    fun send(payload: Map<String, JsonElement>, label: String) { if (set != null) scope.fire(set, label, env, view, mapOf("entityId" to JsonPrimitive(entityId)) + payload) }
    GenBlockCard(glyph = Lucide.Lamp, name = name, meta = if (!reachable) tr("离线", "unreachable") else if (on) "${level.roundToInt()}%" else tr("关", "off"), modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (on) tr("开", "On") else tr("关", "Off"), style = PiType.body, color = PiTheme.palette.text, modifier = Modifier.weight(1f))
                PiSwitch(checked = on, onCheckedChange = if (enabled) { v -> scope.writeValue("on", JsonPrimitive(v)); send(mapOf("on" to JsonPrimitive(v)), if (v) tr("开 $name", "Turned on $name") else tr("关 $name", "Turned off $name")) } else null)
            }
            PiSlider(
                value = level,
                onValueChange = { level = it },
                valueRange = 1f..100f,
                enabled = enabled && on,
                // Sent once on release, not per frame (the library's 4/s cap is a ceiling, not a target).
                onValueChangeFinished = { scope.writeValue("brightness", JsonPrimitive(level.roundToInt())); send(mapOf("brightness" to JsonPrimitive(level.roundToInt())), tr("$name 亮度 ${level.roundToInt()}%", "$name to ${level.roundToInt()}%")) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            )
            A2uiSendCaption(env)
        }
    }
}

// -------------------------------------------------------------------------- Scenes

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A2Scenes(scope: A2uiComponentScope, modifier: Modifier) {
    val scenes = scope.rememberArray("scenes")
    val run = scope.rememberAction("run")
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    val palette = PiTheme.palette
    GenBlockCard(glyph = Lucide.Sparkles, name = scope.text("title") ?: tr("场景", "Scenes"), meta = null, modifier = modifier) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PiSpacing.small), verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            scenes.forEachIndexed { i, s ->
                val active = s.bool("active") == true
                Column(
                    Modifier
                        .width(150.dp)
                        .clip(PiShapes.cardInner)
                        .background(if (active) palette.selectedBg else palette.pageBg)
                        .border(if (active) PiSpacing.hairline else PiSpacing.hairlineThin, if (active) palette.accent else MaterialTheme.colorScheme.outlineVariant, PiShapes.cardInner)
                        .piClickable(enabled = run != null && env?.canSend == true, role = Role.Button, haptic = PiHaptic.None) {
                            if (run != null) scope.fire(run, tr("运行场景：${s.str("name")}", "Ran scene: ${s.str("name")}"), env, view, mapOf("sceneId" to JsonPrimitive(s.str("id") ?: "$i")))
                        }
                        .padding(PiSpacing.inner),
                ) {
                    Text(s.str("name").orEmpty(), style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = palette.text)
                    s.str("summary")?.let { Text(it, style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
        A2uiSendCaption(env)
    }
}

// ------------------------------------------------------------------------ Briefing

@Composable
private fun A2Briefing(scope: A2uiComponentScope, modifier: Modifier) {
    val open = scope.rememberAction("open")
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    val palette = PiTheme.palette
    val facts by remember(scope) { derivedStateOf { scope.value("facts") as? JsonArray } }
    GenBlockCard(glyph = Lucide.Newspaper, name = scope.text("title") ?: tr("简报", "Briefing"), meta = scope.text("freshness"), modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            scope.text("body")?.let { Text(it, style = PiType.body, color = palette.text) }
            facts?.forEach { f ->
                val line = when (f) { is JsonObject -> listOfNotNull(f.str("label"), f.str("value")).joinToString(": "); else -> (f as? JsonPrimitive)?.contentOrNull.orEmpty() }
                Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) { Icon(Lucide.BadgeCheck, null, tint = palette.accent, modifier = Modifier.size(14.dp).padding(top = 3.dp)); Text(line, style = PiType.body, color = palette.text) }
            }
            if (open != null && env?.interactive == true) Row {
                PiChip(text = tr("展开说说", "Tell me more"), enabled = env.canSend, onClick = { scope.fire(open, tr("展开：${scope.text("title")}", "More on: ${scope.text("title")}"), env, view, mapOf("id" to JsonPrimitive(scope.text("id") ?: scope.component.id))) })
            }
        }
    }
}

/** The countdown text: m:ss under an hour, h:mm:ss under a day, null beyond (show the end time instead). */
internal fun timerCountdown(seconds: Long): String? = when {
    seconds >= 86_400L -> null
    seconds >= 3_600L -> "%d:%02d:%02d".format(seconds / 3600, seconds % 3600 / 60, seconds % 60)
    else -> "%d:%02d".format(seconds / 60, seconds % 60)
}

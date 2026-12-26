package app.pi.ui.a2ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiDayEvent
import app.pi.ui.components.PiDayStrip
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiInitial
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.screens.copyToClipboard
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * A text, email or invitation the owner sends from his own app (openspec draw-assistant-packages D5 to D7, D10). The
 * card has fields and never an address to open: [outgoing] builds that. Nothing is sent by opening, and only he can
 * say that it was.
 */
internal object A2uiHandOver {
    val renderers: Map<String, ComponentRenderer> = mapOf("HandOver" to ComponentRenderer { s, m -> A2HandOver(s, m) })

    data class Draft(
        val id: String, val print: String, val channel: String, val to: List<String>, val name: String?, val subject: String?, val body: String,
        val start: Instant?, val end: Instant?, val place: String?, val around: List<Triple<String, Instant, Instant>>,
    )

    /** What is handed to Android, without Android's own types so that it can be checked in a plain test. */
    data class Outgoing(val action: String, val data: String, val texts: Map<String, String> = emptyMap(), val lists: Map<String, List<String>> = emptyMap(), val times: Map<String, Long> = emptyMap())

    private val NUMBER = Regex("\\+?[0-9]{3,15}")
    private val EMAIL = Regex("[^\\s@<>,;:?&\"]+@[^\\s@<>,;:?&\"]+")

    fun outgoing(d: Draft, encode: (String) -> String): Outgoing? {
        val emails = d.to.filter { EMAIL.matches(it) }
        return when (d.channel) {
            "text" -> {
                val numbers = d.to.map { n -> n.filter { it.isDigit() || it == '+' } }.filter { NUMBER.matches(it) }
                if (numbers.isEmpty() || numbers.size != d.to.size) null
                else Outgoing(Intent.ACTION_SENDTO, "smsto:" + numbers.joinToString(";"), mapOf("sms_body" to d.body))
            }
            "email" -> if (emails.isEmpty() || emails.size != d.to.size) null else Outgoing(
                Intent.ACTION_SENDTO,
                "mailto:" + emails.joinToString(",") { encode(it) } + "?subject=" + encode(d.subject.orEmpty()) + "&body=" + encode(d.body),
                mapOf(Intent.EXTRA_SUBJECT to d.subject.orEmpty(), Intent.EXTRA_TEXT to d.body), mapOf(Intent.EXTRA_EMAIL to emails),
            )
            "invite" -> if (d.start == null || d.end == null || emails.size != d.to.size) null else Outgoing(
                Intent.ACTION_INSERT, "content://com.android.calendar/events",
                buildMap {
                    put("title", d.subject.orEmpty())
                    if (d.body.isNotBlank()) put("description", d.body)
                    d.place?.let { put("eventLocation", it) }
                    // The calendar app reads the guests as one line.
                    put(Intent.EXTRA_EMAIL, emails.joinToString(","))
                },
                times = mapOf("beginTime" to d.start.toEpochMilli(), "endTime" to d.end.toEpochMilli()),
            )
            else -> null
        }
    }

    fun intent(o: Outgoing) = Intent(o.action, Uri.parse(o.data)).apply {
        o.texts.forEach { (k, v) -> putExtra(k, v) }
        o.lists.forEach { (k, v) -> putExtra(k, v.toTypedArray()) }
        o.times.forEach { (k, v) -> putExtra(k, v) }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun instant(s: String?): Instant? = s?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }

    /** The day of the invitation in the phone's own time, with what is already there. */
    fun day(d: Draft, zone: ZoneId, detail: String?): List<PiDayEvent> {
        val start = LocalDateTime.ofInstant(d.start ?: return emptyList(), zone); val end = LocalDateTime.ofInstant(d.end ?: return emptyList(), zone)
        val date: LocalDate = start.toLocalDate()
        fun hours(t: LocalDateTime) = if (t.toLocalDate() > date) 24f else if (t.toLocalDate() < date) 0f else t.hour + t.minute / 60f
        val others = d.around.map { (title, a, b) -> Triple(title, LocalDateTime.ofInstant(a, zone), LocalDateTime.ofInstant(b, zone)) }
            .filter { (_, a, b) -> a.toLocalDate() <= date && b.toLocalDate() >= date && b.isAfter(date.atStartOfDay()) }
            .map { (title, a, b) -> PiDayEvent(title, null, hours(a), hours(b)) }
            // Something that lasts all day says nothing about the hours.
            .filter { it.to - it.from < 20f }
        return listOf(PiDayEvent(d.subject.orEmpty(), detail, hours(start), hours(end), strong = true)) + others
    }
}

/** What the owner did, as the Mac has it. */
private data class Mark(val state: String, val at: Long)

@Composable
private fun A2HandOver(scope: A2uiComponentScope, modifier: Modifier) {
    fun list(key: String) = (scope.value(key) as? JsonArray).orEmpty()
    val d = remember(scope.surfaceId) {
        A2uiHandOver.Draft(
            scope.text("draft").orEmpty(), scope.text("print").orEmpty(), scope.text("channel").orEmpty(), list("to").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }, scope.text("name"),
            scope.text("subject"), scope.text("body").orEmpty(), A2uiHandOver.instant(scope.text("start")), A2uiHandOver.instant(scope.text("end")), scope.text("place"),
            list("around").mapNotNull { o -> Triple(o.str("title") ?: return@mapNotNull null, A2uiHandOver.instant(o.str("start")) ?: return@mapNotNull null, A2uiHandOver.instant(o.str("end")) ?: return@mapNotNull null) },
        )
    }
    val context = LocalContext.current
    val env = LocalA2uiEnv.current
    val coroutines = rememberCoroutineScope()
    var state by rememberSaveable(scope.surfaceId) { mutableStateOf("waiting") }
    var at by rememberSaveable(scope.surfaceId) { mutableStateOf(0L) }
    var noApp by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf<String?>(null) }
    fun take(out: A2uiSessionStore.CallOutcome?): Boolean {
        val v = (out as? A2uiSessionStore.CallOutcome.Value)?.value ?: return false
        state = v.str("state") ?: state
        at = A2uiHandOver.instant(v.str("updated"))?.toEpochMilli() ?: at
        return true
    }
    suspend fun call(name: String, vararg more: Pair<String, String>) = env?.agent?.call(scope.surfaceId, UUID.randomUUID().toString(), name, JsonObject((mapOf("id" to d.id, "print" to d.print) + more).mapValues { JsonPrimitive(it.value) }))
    LaunchedEffect(d.id, env?.connected) { if (env?.connected == true) take(call("outboxLoad")) }
    fun mark(what: String) = coroutines.launch {
        val out = call("outboxMark", "mark" to what)
        trouble = if (take(out)) null else (out as? A2uiSessionStore.CallOutcome.Failed)?.let { if (it.unreachable) tr("没有连上你的 Mac，这一步没有记下。", "Your Mac did not answer, so this was not noted.") else it.message }
    }
    fun open() {
        val out = A2uiHandOver.outgoing(d) { Uri.encode(it) }
        if (out == null || !start(context, out)) { noApp = true; return }
        noApp = false
        mark("opened")
    }
    val palette = PiTheme.palette
    val editable = env?.interactive == true
    val over = state !in setOf("waiting", "approved", "handed-over", "failed")
    val invite = d.channel == "invite"
    val words = plain(d)
    PiCard(modifier.fillMaxWidth().testTag("hand-over"), containerColor = palette.cardBg) {
        Who(d, stateText(state, at, invite))
        when (d.channel) {
            "text" -> Box(Modifier.fillMaxWidth().padding(start = 44.dp, end = 12.dp), contentAlignment = Alignment.CenterEnd) {
                SelectionContainer { Text(d.body, Modifier.clip(PiShapes.card).background(palette.accent).padding(horizontal = 14.dp, vertical = 10.dp), style = PiType.rowTitle.copy(fontWeight = FontWeight.Normal), color = MaterialTheme.colorScheme.onPrimary) }
            }
            "invite" -> {
                val zone = ZoneId.systemDefault()
                val events = remember(d) { A2uiHandOver.day(d, zone, d.place) }
                val is24 = android.text.format.DateFormat.is24HourFormat(context)
                PiDayStrip(events, { hour(it, is24) }, Modifier.padding(horizontal = 14.dp))
                if (d.body.isNotBlank()) Words(d.body)
            }
            else -> Words(d.body)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 12.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (noApp) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Icon(PiIcons.Warning, null, Modifier.size(18.dp), tint = palette.warning)
                Text(tr("这部手机上没有能打开它的应用。可以复制内容。", "No app on this phone can open it. You can copy the details instead."), style = PiType.body, color = palette.text)
            }
            if (editable && !over) {
                val opened = state == "handed-over"
                if (opened) Text(
                    if (invite) tr("保存了吗？我从这里看不到。", "Did you save it? I can’t see that from here.") else tr("发送了吗？我从这里看不到。", "Did you send it? I can’t see that from here."),
                    Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 8.dp), style = PiType.body, color = palette.text,
                )
                val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                when {
                    noApp -> PiPrimaryButton(tr("复制内容", "Copy the details"), { copyToClipboard(context, words) }, wide.testTag("hand-copy"))
                    opened -> PiPrimaryButton(if (invite) tr("我保存了", "I saved it") else tr("我发送了", "I sent it"), { mark("sent") }, wide.testTag("hand-sent"), enabled = env.connected)
                    else -> PiPrimaryButton(openLabel(d.channel), ::open, wide.testTag("hand-open"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
                    if (opened || noApp) PiTextAction(if (noApp) tr("再试一次", "Try again") else tr("再打开一次", "Open again"), ::open, Modifier.heightIn(min = 48.dp).testTag("hand-again"))
                    PiTextAction(if (invite) tr("不加了", "Don’t add it") else tr("不发了", "Don’t send"), { mark("dropped") }, Modifier.heightIn(min = 48.dp).testTag("hand-drop"), enabled = env.connected)
                }
                if (invite && !opened) Text(tr("在日历里保存，才会邀请对方。保存前看一眼来宾里有没有这个人。", "Save it there to send the invitation. Check the guests before you do."), Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 8.dp), style = PiType.caption, color = palette.muted)
            } else if (over) Row(Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 8.dp).testTag("hand-over-done"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                val gone = state == "withdrawn"
                Icon(if (gone) PiIcons.Close else PiIcons.Check, null, Modifier.size(17.dp), tint = if (gone) palette.muted else palette.success)
                Text(
                    when {
                        gone && invite -> tr("你决定不加了", "You decided not to add it")
                        gone -> tr("你决定不发了", "You decided not to send it")
                        invite -> tr("你说已经保存了", "Saved, as you said")
                        else -> tr("你说已经发送了", "Sent, as you said")
                    },
                    style = PiType.caption, color = palette.muted,
                )
            }
            trouble?.let { Text(it, Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 8.dp), style = PiType.caption, color = palette.warning) }
        }
    }
}

@Composable
private fun Who(d: A2uiHandOver.Draft, state: String) {
    val palette = PiTheme.palette
    val name = d.name?.takeIf { it.isNotBlank() }
    val to = d.to.joinToString(", ")
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 14.dp, top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
        val start = d.start?.atZone(ZoneId.systemDefault())
        if (d.channel == "invite" && start != null) Column(
            Modifier.sizeIn(minWidth = 46.dp, minHeight = 46.dp).clip(PiShapes.cardInner).background(palette.pageBg).border(PiSpacing.hairlineThin, MaterialTheme.colorScheme.outlineVariant, PiShapes.cardInner).padding(horizontal = 6.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(EverydayLogic.format(start.toLocalDate(), "MMM").uppercase(), style = PiType.label, color = palette.accent, maxLines = 1)
            Text(start.dayOfMonth.toString(), style = PiType.sectionTitle, color = palette.text, maxLines = 1)
        } else PiInitial(name ?: to)
        Column(Modifier.weight(1f)) {
            Text(if (d.channel == "invite") d.subject.orEmpty() else name ?: to, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = when (d.channel) {
                "text" -> tr("短信，发到 $to", "Text to $to")
                "invite" -> start?.let { EverydayLogic.format(it.toLocalDate(), "EEEE") + tr("，", ", ") + span(d) }.orEmpty()
                else -> listOfNotNull(if (name != null) to else null, d.subject).joinToString("\n")
            }
            // Every address is shown in full: he approves by sending, so he has to see who gets it.
            Text(line, style = PiType.caption, color = palette.muted)
        }
        Text(state, Modifier.align(Alignment.Top), style = PiType.caption, color = palette.muted, maxLines = 1)
    }
    if (d.channel == "invite") Text(tr("来宾：${name?.let { "$it, " }.orEmpty()}$to", "Guests: ${name?.let { "$it, " }.orEmpty()}$to"), Modifier.padding(horizontal = 14.dp).padding(bottom = 8.dp), style = PiType.caption, color = palette.muted)
}

@Composable
private fun Words(text: String) = SelectionContainer {
    Text(text, Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = 4.dp).clip(PiShapes.cardInner).background(PiTheme.palette.pageBg).padding(horizontal = 14.dp, vertical = 11.dp), style = PiType.body, color = PiTheme.palette.text)
}

private fun start(context: Context, out: A2uiHandOver.Outgoing): Boolean = try {
    context.startActivity(A2uiHandOver.intent(out)); true
} catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }

/** The time as the phone shows it, with 12 or 24 hours. */
@Composable
internal fun clockAt(ms: Long): String {
    val at = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return EverydayLogic.clock(at.hour * 60 + at.minute, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
}

private fun millis(i: Instant?) = i?.toEpochMilli() ?: 0L
@Composable
private fun span(d: A2uiHandOver.Draft) = "${clockAt(millis(d.start))} – ${clockAt(millis(d.end))}"
private fun hour(h: Int, is24: Boolean): String = if (is24) "%02d:00".format(h) else "${(h + 11) % 12 + 1} ${if (h < 12) "AM" else "PM"}"

private fun openLabel(channel: String) = when (channel) {
    "text" -> tr("在短信中打开", "Open in Messages")
    "invite" -> tr("在日历中打开", "Open in Calendar")
    else -> tr("在邮件中打开", "Open in Mail")
}

@Composable
private fun stateText(state: String, at: Long, invite: Boolean): String = when (state) {
    "handed-over" -> tr("${clockAt(at)} 打开过", "Opened ${clockAt(at)}")
    "owner-sent" -> if (invite) tr("已保存", "Saved") else tr("已发送", "Sent")
    "sent", "reported" -> tr("已发送", "Sent")
    "withdrawn" -> tr("已取消", "Dropped")
    else -> if (invite) tr("未保存", "Not saved") else tr("未发送", "Not sent")
}

/** Everything on the card as text, for the clipboard. */
@Composable
private fun plain(d: A2uiHandOver.Draft): String = listOfNotNull(
    d.to.joinToString(", "), d.subject, if (d.start != null) EverydayLogic.format(d.start.atZone(ZoneId.systemDefault()).toLocalDate(), "yyyy-MM-dd") + " " + span(d) else null, d.place, d.body.takeIf { it.isNotBlank() },
).joinToString("\n")

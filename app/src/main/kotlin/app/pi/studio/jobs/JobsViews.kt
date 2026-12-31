package app.pi.studio.jobs

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.pi.protocol.HookMessage
import app.pi.ui.a2ui.clockAt
import app.pi.ui.components.PiCardGroup
import app.pi.ui.components.PiChatMark
import app.pi.ui.components.PiQuietPill
import app.pi.ui.theme.PiMotion
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.chat.StudioCanvasHeader
import app.pi.studio.chat.rememberSheetClose
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.StepLabelCenter
import app.pi.ui.components.stepLabel
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiShare
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement

// Work that runs apart from the chat, as pi-jobs has it (openspec jobs-card).

/** One job as its line says it. [step] of [of] is 0 without steps. [ok]: null while it runs. */
internal data class JobLine(val title: String, val time: String, val detail: String = "", val step: Int = 0, val of: Int = 0, val ok: Boolean? = null)

@Serializable internal data class JobStep(val n: Int = 0, val of: Int = 0, val text: String = "", val at: Long = 0)
@Serializable internal data class JobEnd(val code: Int = 0, val at: Long = 0, val words: String = "")
@Serializable internal data class JobInfo(val id: String = "", val title: String = "", val at: Long = 0, val until: Long = 0, val steps: List<JobStep> = emptyList(), val output: List<String> = emptyList(), val end: JobEnd? = null)
@Serializable internal data class JobsAnswer(val now: Long = 0, val jobs: List<JobInfo> = emptyList())

/** What the sheet of the jobs shows: the recent ones, or one of them. [line] is what is known without the Mac. */
internal sealed interface JobsPlace {
    data object Recent : JobsPlace
    data class One(val title: String, val id: String? = null, val line: JobLine? = null) : JobsPlace
}

/** Opens a job from the conversation. Null where that cannot be, such as in a preview. */
internal val LocalOpenJob = staticCompositionLocalOf<((JobsPlace) -> Unit)?> { null }

internal object JobsRules {
    /** The key of the package's panel. */
    const val KEY = "jobs"
    private val HEAD = Regex("""^▸ (.+) · ([^·]+)$""")
    private val OVER = Regex("""^([✓✗]) (.+) · (.+)$""")
    private val STEP = Regex("""^(\d{1,2})/(\d{1,2}) (.+)$""")
    private val json = Json { ignoreUnknownKeys = true }

    /** Null when these are not lines of jobs: then the plain panel shows them. */
    fun read(lines: List<String>): List<JobLine>? {
        val out = ArrayList<JobLine>()
        for (line in lines) {
            val head = HEAD.find(line); val over = OVER.find(line)
            when {
                head != null -> out += JobLine(head.groupValues[1], head.groupValues[2])
                over != null -> out += JobLine(over.groupValues[2], "", over.groupValues[3], ok = over.groupValues[1] == "✓")
                line.startsWith("   ") && out.isNotEmpty() && out.last().ok == null -> {
                    val step = STEP.find(line.trim())
                    out[out.lastIndex] = if (step == null) out.last().copy(detail = line.trim())
                        else out.last().copy(detail = step.groupValues[3], step = step.groupValues[1].toInt(), of = step.groupValues[2].toInt())
                }
                else -> return null
            }
        }
        return out.ifEmpty { null }
    }
    /** The one that has the line above the message box: the newest that runs, else the newest result. */
    fun now(lines: List<JobLine>): JobLine? = lines.lastOrNull { it.ok == null } ?: lines.lastOrNull()
    fun line(job: JobInfo, now: Long): JobLine {
        val end = job.end; val last = job.steps.lastOrNull()
        return when {
            end != null -> JobLine(job.title, "", "${end.words}, ${clock(end.at - job.at)}", ok = end.code == 0)
            last != null -> JobLine(job.title, clock(now - job.at), last.text, last.n, last.of)
            else -> JobLine(job.title, clock(now - job.at), job.output.lastOrNull().orEmpty())
        }
    }
    /** What runs, then the newest first. The package answers with a few; what else has a line is added, so that `+N` finds all it counted. */
    fun recent(answer: JobsAnswer?, lines: List<JobLine>): List<JobsPlace.One> {
        val known = answer?.jobs.orEmpty(); val titles = known.map { it.title }.toSet()
        return (known.reversed().map { JobsPlace.One(it.title, it.id, line(it, answer!!.now)) } + lines.reversed().filter { it.title !in titles }.map { JobsPlace.One(it.title, line = it) })
            .sortedBy { it.line?.ok != null }
    }

    /** The message that tells Pi of a job's end. */
    const val ENDED = "job.ended"
    private val TOOK = Regex("""", .* after (\d+:\d\d|\d+ h \d+ min)\. This comes from pi-jobs""")
    /** Null when it does not say which job: then it stays an extension's message. */
    fun ended(item: HookMessage): JobsPlace.One? {
        val about = item.details as? JsonObject ?: return null
        fun text(key: String) = (about[key] as? JsonPrimitive)?.contentOrNull?.ifBlank { null }
        val id = text("id"); val title = text("title"); val code = text("code")?.toIntOrNull()
        if (item.customType != ENDED || id == null || title == null || code == null) return null
        val took = TOOK.find(item.markdown.lineSequence().firstOrNull().orEmpty())?.groupValues?.get(1)
        val words = when { text("why") == "stopped" -> "was stopped"; code == 0 -> "is done"; else -> "failed" }
        return JobsPlace.One(title, id, JobLine(title, "", if (took != null) "$words, $took" else words, ok = code == 0))
    }
    fun outcome(line: JobLine): String = when {
        line.ok == true -> tr("已完成", "done")
        line.detail.startsWith("was stopped") -> tr("已停止", "stopped")
        else -> tr("失败", "failed")
    }

    fun answer(value: JsonElement?): JobsAnswer? = value?.let { runCatching { json.decodeFromJsonElement<JobsAnswer>(it) }.getOrNull() }
    fun clock(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return if (s < 3600) "%d:%02d".format(s / 60, s % 60) else tr("${s / 3600} 小时 ${s % 3600 / 60} 分", "${s / 3600} h ${s % 3600 / 60} min") }
    /** A limit is a round number of minutes. */
    fun span(ms: Long): String = if (ms % 60_000 == 0L && ms < 3_600_000) tr("${ms / 60_000} 分钟", "${ms / 60_000} min") else clock(ms)
    fun capital(text: String) = text.replaceFirstChar { it.uppercase() }
    fun says(line: JobLine): String {
        val time = line.detail.substringAfterLast(", ", "")
        return when {
            line.ok != null && time.isEmpty() -> outcome(line).let(::capital)
            line.ok == true -> tr("完成了，用时 $time", "Done, took $time")
            line.ok == false && line.detail.startsWith("was stopped") -> tr("$time 后停止", "Stopped after $time")
            line.ok == false -> tr("$time 后失败", "Failed after $time")
            line.of > 0 -> tr("第 ${line.step}/${line.of} 步：${line.detail}", "Step ${line.step} of ${line.of}, ${line.detail}")
            else -> line.detail.ifEmpty { tr("正在运行", "Running") }
        }
    }
}

/** The jobs of this chat above the message box, on one line (openspec one-job-line D1). */
@Composable
internal fun JobsCard(jobs: List<JobLine>, onOpen: (JobsPlace) -> Unit, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val job = JobsRules.now(jobs) ?: return
    val more = jobs.size - 1
    val ground by animateColorAsState(if (job.ok == false) lerp(palette.cardBg, palette.warning, 0.13f) else palette.cardBg, PiMotion.tweenStandard(), label = "job-line")
    PiCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = PiSpacing.composerPageMargin).padding(bottom = PiSpacing.gutter).testTag("jobs-card"),
        depth = PiDepth.Card, shape = PiShapes.card, containerColor = ground, borderWidth = PiSpacing.hairlineThin,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            JobRow(job, Modifier.weight(1f).testTag("job-line"), arrow = more == 0) { onOpen(JobsPlace.One(job.title, line = job)) }
            if (more > 0) PiQuietPill("+$more", Modifier.padding(end = PiSpacing.cardPadding).semantics { contentDescription = tr("最近的任务，还有 $more 个", "Recent jobs, $more more") }.testTag("more-jobs")) { onOpen(JobsPlace.Recent) }
        }
    }
}

/** A job on one line. Without [onOpen] whatever holds it is pressed. */
@Composable
private fun JobRow(job: JobLine, modifier: Modifier = Modifier, arrow: Boolean = true, onOpen: (() -> Unit)? = null) {
    val palette = PiTheme.palette
    Row(
        modifier.then(if (onOpen == null) Modifier else Modifier.piClickable(role = Role.Button, onClickLabel = tr("打开任务", "Open the job"), onClick = onOpen)).heightIn(min = 52.dp)
            .padding(start = PiSpacing.pageHorizontal, end = if (arrow) PiSpacing.cardPadding else PiSpacing.inner, top = PiSpacing.gutter, bottom = PiSpacing.gutter),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            when {
                job.ok == true -> PiIcon(PiIcons.Check, size = PiIconSize.Control, tint = palette.success)
                job.ok == false -> PiIcon(PiIcons.Warning, size = PiIconSize.Control, tint = palette.warning)
                // Only what is over counts.
                job.of > 0 -> PiShare((job.step - 1f) / job.of, ring = true, palette.accent, tr("${job.of} 步中完成了 ${job.step - 1} 步", "${job.step - 1} of ${job.of} steps done"), Modifier.size(26.dp))
                else -> PiSpinner(size = 24.dp, strokeWidth = 3.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(job.title, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = if (job.ok == false) palette.warning else palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(JobsRules.says(job), style = PiType.caption, color = if (job.ok == false) palette.warning else palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (job.time.isNotEmpty()) Text(job.time, style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"), color = palette.muted, maxLines = 1)
        if (arrow) PiIcon(PiIcons.ChevronRight, size = PiIconSize.Inline, tint = palette.muted)
    }
}

/** Where a job ended, in the conversation. What Pi was told of it is in the session tree (openspec one-job-line D3). */
@Composable
internal fun JobMark(item: HookMessage, job: JobsPlace.One, modifier: Modifier = Modifier) {
    val open = LocalOpenJob.current
    val words = "${job.title}, ${JobsRules.outcome(job.line!!)}"
    PiChatMark(if (item.ts > 0) "${clockAt(item.ts)} · $words" else words, modifier.testTag("job-mark"), onClickLabel = tr("打开任务", "Open the job"), onClick = open?.let { { it(job) } })
}

/** What is behind the line and `+N`. [call] asks the package, and answers null when it cannot. */
@Composable
internal fun JobsSheet(place: JobsPlace?, lines: List<JobLine>, call: suspend (name: String, id: String?) -> JobsAnswer?, onClose: () -> Unit) {
    if (place == null) return
    var page by remember(place) { mutableStateOf(place) }
    PiSheet(onDismiss = onClose, resetKey = page) {
        val close = rememberSheetClose(onClose)
        BackHandler(enabled = page != place) { page = place }
        when (val at = page) {
            JobsPlace.Recent -> {
                var answer by remember { mutableStateOf<JobsAnswer?>(null) }
                LaunchedEffect(Unit) { while (true) { (call("jobsLoad", null) ?: answer).let { answer = it }; delay(2_000) } }
                JobsPage(JobsRules.recent(answer, lines), close) { page = it }
            }
            is JobsPlace.One -> OneJob(at, lines, call, close, onBack = if (at == place) null else ({ page = place }))
        }
    }
}

@Composable
private fun ColumnScope.OneJob(at: JobsPlace.One, lines: List<JobLine>, call: suspend (name: String, id: String?) -> JobsAnswer?, close: () -> Unit, onBack: (() -> Unit)?) {
    var answer by remember(at) { mutableStateOf<JobsAnswer?>(null) }
    fun its() = answer?.jobs?.lastOrNull { if (at.id != null) it.id == at.id else it.title == at.title }
    val scope = rememberCoroutineScope()
    LaunchedEffect(at) {
        while (true) {
            (call("jobsLoad", at.id ?: its()?.id) ?: answer).let { answer = it }
            // Looked at: its line has said enough.
            val over = its()?.takeIf { it.end != null }
            if (over != null) { call("jobsSeen", over.id); break }
            delay(2_000)
        }
    }
    JobPage(at.title, its(), answer?.now ?: 0, at.line ?: lines.lastOrNull { it.title == at.title }, close, onBack) { id -> scope.launch { call("jobsStop", id)?.let { answer = it } } }
}

@Composable
internal fun ColumnScope.JobsPage(jobs: List<JobsPlace.One>, onClose: () -> Unit, onOpen: (JobsPlace.One) -> Unit) {
    StudioCanvasHeader(tr("最近的任务", "Recent jobs"), Modifier.padding(start = PiSpacing.unit, end = PiSpacing.small, top = PiSpacing.tiny), onClose = onClose, subtitle = tr("本对话中，最新的在前", "In this chat, newest first"))
    Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = PiSpacing.unit, end = PiSpacing.unit, top = PiSpacing.gutter, bottom = PiSpacing.unit)) {
        PiCardGroup(Modifier.testTag("jobs-recent")) {
            jobs.forEachIndexed { i, job -> item(key = job.id ?: i, onClick = { onOpen(job) }, contentPadding = PaddingValues(0.dp)) { JobRow(job.line!!, Modifier.fillMaxWidth().testTag("recent-$i")) } }
        }
    }
}

@Composable
internal fun ColumnScope.JobPage(title: String, job: JobInfo?, now: Long, line: JobLine?, onClose: () -> Unit, onBack: (() -> Unit)? = null, onStop: (String) -> Unit) {
    val palette = PiTheme.palette; val end = job?.end
    StudioCanvasHeader(title, Modifier.padding(start = if (onBack != null) PiSpacing.small else PiSpacing.unit, end = PiSpacing.small, top = PiSpacing.tiny), onBack = onBack, onClose = onClose, subtitle = when {
        job == null -> line?.let(JobsRules::says) ?: tr("正在读取", "Loading")
        end == null -> tr("已运行 ${JobsRules.clock(now - job.at)}，最多 ${JobsRules.span(job.until - job.at)}", "Running for ${JobsRules.clock(now - job.at)}, stops by itself after ${JobsRules.span(job.until - job.at)}")
        end.code == 0 -> tr("完成了，用时 ${JobsRules.clock(end.at - job.at)}", "Done, took ${JobsRules.clock(end.at - job.at)}")
        end.words == "was stopped" -> tr("${JobsRules.clock(end.at - job.at)} 后停止", "Stopped after ${JobsRules.clock(end.at - job.at)}")
        else -> tr("${JobsRules.clock(end.at - job.at)} 后失败", "Failed after ${JobsRules.clock(end.at - job.at)}")
    })
    if (job == null) return
    Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PiSpacing.unit, vertical = PiSpacing.inline), verticalArrangement = Arrangement.spacedBy(PiSpacing.pageHorizontal)) {
        val last = job.steps.lastOrNull()
        if (last != null) Column(Modifier.testTag("job-steps")) {
            job.steps.forEachIndexed { i, s -> Step(JobsRules.capital(s.text), JobsRules.clock((job.steps.getOrNull(i + 1)?.at ?: end?.at ?: now) - s.at), done = i < job.steps.lastIndex || end?.code == 0, failed = i == job.steps.lastIndex && end != null && end.code != 0) }
            val left = last.of - last.n
            if (left > 0 && end == null) Text(if (left == 1) tr("还有 1 步", "1 more step") else tr("还有 $left 步", "$left more steps"), Modifier.padding(start = 32.dp, top = PiSpacing.small), style = PiType.body, color = palette.muted)
        }
        if (job.output.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.gutter)) {
            var whole by remember(job.id) { mutableStateOf(false) }
            Text(tr("最新输出", "Newest output"), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = palette.text)
            SelectionContainer { Text((if (whole) job.output else job.output.takeLast(FEW)).joinToString("\n"), Modifier.fillMaxWidth().clip(PiShapes.cardInner).background(palette.pageBg).padding(PiSpacing.cardPadding).testTag("job-output"), style = PiType.monoSmall, color = palette.muted) }
            if (job.output.size > FEW) PiTextAction(if (whole) tr("收起", "Show less") else tr("显示更多", "Show more"), { whole = !whole }, Modifier.heightIn(min = PiSpacing.tapTarget).testTag("job-more"))
        }
    }
    if (end == null) Column(Modifier.fillMaxWidth().padding(start = PiSpacing.unit, end = PiSpacing.unit, top = PiSpacing.inline, bottom = PiSpacing.pageHorizontal), verticalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
        Text(tr("在聊天中写消息不会让它停下。结束后 Pi 会自己知道。", "Writing in the chat never stops it. Pi hears by itself when it ends."), style = PiType.caption, color = palette.muted)
        PiSecondaryButton(tr("停止任务", "Stop job"), { onStop(job.id) }, Modifier.fillMaxWidth().heightIn(min = PiSpacing.tapTarget).testTag("job-stop"), tone = palette.error)
    }
}
private const val FEW = 6

@Composable
internal fun Step(text: String, time: String, done: Boolean, failed: Boolean) {
    val palette = PiTheme.palette
    Row(Modifier.fillMaxWidth().padding(vertical = PiSpacing.gutter), horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
        val tone = if (failed) palette.warning else palette.success
        val marker = Modifier.alignBy { it.measuredHeight / 2 }.size(20.dp).testTag("job-step-marker")
        if (done || failed) Box(marker.clip(CircleShape).background(tone), contentAlignment = Alignment.Center) { PiIcon(if (failed) PiIcons.Close else PiIcons.Check, size = PiIconSize.Inline, tint = palette.contrastOn(tone)) }
        else Box(marker.border(PiSpacing.gutter, palette.accent, CircleShape))
        Text(text, Modifier.weight(1f).alignBy(StepLabelCenter).stepLabel(), style = PiType.body.copy(fontWeight = if (done) FontWeight.Normal else FontWeight.SemiBold), color = palette.text)
        Text(time, Modifier.alignBy { it.measuredHeight / 2 }, style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"), color = palette.muted)
    }
}

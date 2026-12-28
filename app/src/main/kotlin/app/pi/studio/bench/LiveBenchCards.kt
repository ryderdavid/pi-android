package app.pi.studio.bench

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.ui.screens.relativeTime
import app.pi.ui.screens.classifySessionArchive
import app.pi.ui.screens.PinnedSessionsStore
import app.pi.ui.screens.ArchivedSessionsStore
import app.pi.studio.library.sessionRecordKey
import app.pi.studio.chat.openSessionRow
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.StudioAttention
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import app.pi.studio.chat.StudioPendingDraft
import app.pi.ui.PiSessionViewModel
import app.pi.ui.a2ui.A2uiSurfaceRow
import app.pi.ui.blocks.formatDuration
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIdTag
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Every card on the bench, in order. Shared by the column beside the chat and the sheet (add-live-bench D10). */
@Composable
internal fun LiveBenchCards(session: PiSessionViewModel, onLeave: () -> Unit = {}) {
    val bench = session.liveBench
    val plan = bench.plan
    // The project list in place of the cards (openspec show-session-work D7).
    var allWork by rememberSaveable { mutableStateOf(false) }
    val change = bench.change
    if (allWork && plan != null && change != null) {
        BackHandler { allWork = false }
        PiTextAction(change.name, { allWork = false }, Modifier.heightIn(min = 48.dp), leadingIcon = PiIcons.ChevronLeft)
        NextCard(session, plan, onLeave)
        return
    }
    for (card in bench.cards) androidx.compose.runtime.key(card) {
        when (card) {
            is BenchCard.Change -> change?.let {
                ChangeCard(session, it, onLeave)
                if (plan != null) AllWorkRow(bench.project, plan) { allWork = true }
            }
            BenchCard.Next -> bench.plan?.let { NextCard(session, it, onLeave) }
            BenchCard.Running -> RunningCard(session)
            BenchCard.Files -> FilesCard(bench.facts.files)
            BenchCard.Pages -> PagesCard(bench.facts.pages)
            is BenchCard.Surface -> SurfaceCard(session, card.id)
        }
    }
}

private val Line = 48.dp

@Composable
private fun CardHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color = PiTheme.palette.accent, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PiIcon(icon, size = PiIconSize.Inline, tint = tint)
        Text(title, Modifier.weight(1f).semantics { heading() }, style = PiType.body.copy(fontWeight = FontWeight.SemiBold),
            color = PiTheme.palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

@Composable
private fun Count(text: String) = Text(text, style = PiType.caption, color = PiTheme.palette.muted, maxLines = 1)

@Composable
internal fun BenchPulse(modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val accent = PiTheme.palette.accent
    Box(modifier.size(size).border(1.5.dp, accent.copy(alpha = 0.35f), CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size * 0.44f).background(accent, CircleShape))
    }
}

@Composable
internal fun BenchBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 6.dp, color: Color = PiTheme.palette.accent) {
    val shape = RoundedCornerShape(50)
    Box(modifier.height(height).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(color, shape))
    }
}

/** One bar per section, as wide as its tasks: the shape of the change as well as its progress. */
@Composable
internal fun BenchSections(change: BenchPlan.Change, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val label = tr("${change.total} 个任务完成了 ${change.completed} 个", "${change.completed} of ${change.total} tasks done")
    Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (s in change.sections) if (s.tasks.isNotEmpty()) {
            BenchBar(s.done / s.tasks.size.toFloat(), Modifier.weight(s.tasks.size.toFloat()), height)
        }
    }
}

// --------------------------------------------------------------------------------- change

@Composable
private fun ChangeCard(session: PiSessionViewModel, change: BenchPlan.Change, onLeave: () -> Unit) {
    val palette = PiTheme.palette
    val bench = session.liveBench
    val plan = bench.plan ?: return
    ReadChats(bench, plan)
    val here = currentChat(session)
    // Only a Mac service that names claims also knows which chats have moved on.
    val other = if (bench.claims == null) null else BenchChats.alsoOn(bench.chats?.get(change.name), here, ::isArchived)
    val current = LiveBench.currentSection(change, bench.facts, plan)
    var opened by rememberSaveable(change.name) { mutableStateOf<Int?>(null) }
    var showDone by rememberSaveable(change.name) { mutableStateOf(false) }
    val finished = change.sections.filter { it.complete }
    PiCard(Modifier.fillMaxWidth(), containerColor = palette.cardBg) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(change.name, Modifier.weight(1f).semantics { heading() }, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Count(tr("${change.completed} / ${change.total}", "${change.completed} of ${change.total}"))
            }
            Spacer(Modifier.height(11.dp))
            BenchSections(change)
        }
        change.disagreement?.let { DisagreementNotice(change, it) }
        if (finished.isNotEmpty()) {
            SectionRow(
                icon = PiIcons.CheckCircle, tint = palette.success,
                title = if (finished.size == 1) finished[0].title.ifBlank { tr("已完成 1 节", "1 section done") } else tr("已完成 ${finished.size} 节", "${finished.size} sections done"),
                count = tr("${finished.sumOf { it.tasks.size }} 个任务", "${finished.sumOf { it.tasks.size }} tasks"),
                issues = emptyList(), plan = plan, current = false,
                onClick = if (finished.size > 1) ({ showDone = !showDone }) else null,
            )
            if (showDone && finished.size > 1) for (s in finished) {
                Text(s.title, Modifier.padding(start = 40.dp, end = 14.dp, bottom = 10.dp), style = PiType.body, color = palette.muted)
            }
        }
        change.sections.forEachIndexed { i, s ->
            if (s.complete) return@forEachIndexed
            val here = i == current
            val open = if (opened == null) here else opened == i
            SectionRow(
                icon = if (here) PiIcons.Schedule else CircleOutline, tint = if (here) palette.accent else palette.muted,
                title = s.title.ifBlank { tr("任务", "Tasks") },
                count = tr("${s.done} / ${s.tasks.size}", "${s.done} of ${s.tasks.size}"),
                issues = s.issues, plan = plan, current = here,
                onClick = { opened = if (open) -1 else i },
            )
            if (open) TaskList(s, here)
        }
        if (other != null) {
            val jump = SpecJump.Open(other, other.key in bench.runningChats)
            PiDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).heightIn(min = 52.dp).padding(start = 14.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.Center) {
                    Text(tr("另一个对话也在做这个", "Another chat is on this too"), style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    JumpNote(jump)
                }
                JumpTo(session, jump, "", "", onLeave)
            }
        }
    }
}

/** Null means a plain ring: an unfinished section has no glyph of its own. */
private val CircleOutline: androidx.compose.ui.graphics.vector.ImageVector? = null

@Composable
private fun SectionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector?, tint: Color, title: String, count: String,
    issues: List<String>, plan: BenchPlan, current: Boolean, onClick: (() -> Unit)?,
) {
    val palette = PiTheme.palette
    PiDivider()
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.piClickable(role = Role.Button, onClickLabel = tr("展开或收起", "Show or hide tasks"), onClick = onClick) else Modifier)
            .heightIn(min = Line).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (icon != null) PiIcon(icon, Modifier.size(17.dp), tint = tint)
        else Box(Modifier.size(17.dp).padding(1.dp).border(1.5.dp, tint, CircleShape))
        Text(title, Modifier.weight(1f), style = PiType.body.copy(fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal),
            color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        issues.firstOrNull()?.let { IssueTag(it, plan.issues[it]) }
        Count(count)
    }
}

@Composable
private fun IssueTag(id: String, issue: BenchPlan.Issue?) {
    val busy = issue?.status == "in_progress"
    val state = when {
        busy -> tr("进行中", "in progress")
        issue?.closed == true -> tr("已关闭", "closed")
        issue?.status == "blocked" -> tr("被阻塞", "blocked")
        else -> tr("未开始", "open")
    }
    PiIdTag(id, busy = busy, done = issue?.closed == true, description = "$id, $state")
}

@Composable
private fun TaskList(section: BenchPlan.Section, current: Boolean) {
    val palette = PiTheme.palette
    val next = section.tasks.indexOfFirst { !it.done }
    Column(Modifier.padding(start = 16.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        section.tasks.forEachIndexed { i, task ->
            val now = current && i == next
            Row(
                Modifier.semantics(mergeDescendants = true) { contentDescription = if (task.done) tr("已完成：${task.text}", "Done: ${task.text}") else task.text },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.padding(top = 2.5.dp).size(15.dp)
                        .border(1.5.dp, if (now) palette.accent else if (task.done) palette.success else palette.dim, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (task.done) PiIcon(PiIcons.Check, Modifier.size(11.dp), tint = palette.success)
                    else if (now) Box(Modifier.size(6.dp).background(palette.accent, CircleShape))
                }
                Text(task.text, style = PiType.body, color = if (task.done) palette.muted else palette.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun DisagreementNotice(change: BenchPlan.Change, kind: BenchPlan.Disagreement) {
    val palette = PiTheme.palette
    val host = LocalGenUiHost.current
    val left = change.total - change.completed
    val title: String
    val detail: String
    val ask: String
    when (kind) {
        BenchPlan.Disagreement.TasksOpen -> {
            title = tr("还有 $left 个任务，但没有未关闭的 issue", if (left == 1) "1 task left, but no open issues" else "$left tasks left, but no open issues")
            detail = tr("这个变更的 ${change.issues.size} 个 issue 都已关闭。", if (change.issues.size == 1) "The issue for this change is closed." else "All ${change.issues.size} issues for this change are closed.")
            ask = tr(
                "OpenSpec 变更 ${change.name} 还有 $left 个任务没勾选，但它的 issue 都已关闭。请逐个核实：历史能证明已完成的就勾选，确实没做的就重开或新建 issue，然后告诉我结果。",
                "The OpenSpec change ${change.name} has $left unticked tasks, but all its issues are closed. Check each one: tick what the history proves is done, reopen or file an issue for anything that is missing, and tell me what you found.",
            )
        }
        BenchPlan.Disagreement.IssuesOpen -> {
            title = tr("任务都完成了，但还有未关闭的 issue", if (change.openIssues == 1) "All tasks done, but 1 issue is open" else "All tasks done, but ${change.openIssues} issues are open")
            detail = tr("可能忘了关闭，也可能还有工作。", "They may only need closing, or there may be work left.")
            ask = tr(
                "OpenSpec 变更 ${change.name} 的任务都勾选了，但还有 ${change.openIssues} 个 issue 没关闭。请核实哪些可以关闭、哪些还有工作，然后告诉我结果。",
                "Every task of the OpenSpec change ${change.name} is ticked, but ${change.openIssues} of its issues are still open. Check which can be closed and which still need work, and tell me what you found.",
            )
        }
    }
    PiDivider()
    Column(Modifier.fillMaxWidth().background(palette.warning.copy(alpha = if (PiTheme.isDark) 0.12f else 0.10f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PiIcon(PiIcons.Warning, Modifier.padding(top = 2.dp), size = PiIconSize.Inline, tint = palette.warning)
            Column(Modifier.weight(1f)) {
                Text(title, style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = palette.text)
                Text(detail, style = PiType.caption, color = palette.muted)
            }
        }
        PiPrimaryButton(tr("让 Pi 核实", "Have Pi check"), onClick = { host.reply(ask) }, modifier = Modifier.fillMaxWidth(), enabled = host.canReply)
    }
}

// ----------------------------------------------------------------------------- what's next

/** [onLeave] closes the sheet the list may be in: every tap here continues in the chat. */
@Composable
private fun NextCard(session: PiSessionViewModel, plan: BenchPlan, onLeave: () -> Unit) {
    val palette = PiTheme.palette
    val bench = session.liveBench
    val nested = plan.claimed.groupBy { plan.openChangeOf(it.id) }
    // What is being worked on comes first.
    val open = plan.changes.filter { it.inProgress }.sortedBy { it.name !in nested }
    val finished = plan.changes.count { it.complete }
    var all by rememberSaveable { mutableStateOf(false) }
    fun draft(text: String) { StudioPendingDraft.text.value = text; onLeave() }
    ReadChats(bench, plan)
    val current = currentChat(session)
    if (open.isNotEmpty() || finished > 0) PiCard(Modifier.fillMaxWidth(), containerColor = palette.cardBg) {
        CardHeader(tr("进行中的变更", "Changes in progress"), PiIcons.Checklist) { Count(open.size.toString()) }
        for (c in open) {
            val prompt = tr("继续 OpenSpec 变更 ${c.name}。", "Continue the OpenSpec change ${c.name}.")
            val beads = nested[c.name].orEmpty()
            // With a claimed bead below it, the bead's chat is the one to open.
            val jump = if (beads.isNotEmpty()) SpecJump.Unknown
                else SpecJump.of(bench.chats?.let { it[c.name].orEmpty() }, current, bench.runningChats, ::isArchived)
            PiDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).piClickable(role = Role.Button, onClickLabel = tr("写进输入框", "Put in the message box")) { draft(prompt) }
                        .heightIn(min = if (beads.isEmpty()) 52.dp else 40.dp)
                        .padding(start = 14.dp, end = if (jump.hasButton) 6.dp else 14.dp, top = 10.dp, bottom = if (beads.isEmpty()) 10.dp else 2.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, Modifier.weight(1f), style = PiType.body.copy(fontWeight = FontWeight.Medium), color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Count(tr("${c.completed} / ${c.total}", "${c.completed} of ${c.total}"))
                    }
                    val note = when (c.disagreement) {
                        BenchPlan.Disagreement.TasksOpen -> tr("没有未关闭的 issue", "No open issues, tasks left")
                        else -> c.nextTask?.text
                    }
                    if (beads.isEmpty()) note?.let { Text(it, style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    JumpNote(jump)
                }
                JumpTo(session, jump, c.name, prompt, onLeave)
            }
            for (b in beads) ClaimedRow(session, b, current, nested = true, onLeave)
        }
        if (finished > 0) {
            val prompt = tr("检查已完成的 OpenSpec 变更，把可以归档的归档。", "Check the finished OpenSpec changes and archive the ones that are ready.")
            NextRow({ draft(prompt) }) {
                PiIcon(PiIcons.Archive, size = PiIconSize.Inline, tint = palette.muted)
                Text(tr("$finished 个已完成，未归档", "$finished finished, not archived"), Modifier.weight(1f), style = PiType.body, color = palette.text)
            }
        }
    }
    val loose = nested[null].orEmpty()
    if (loose.isNotEmpty()) PiCard(Modifier.fillMaxWidth(), containerColor = palette.cardBg) {
        CardHeader(tr("已认领，没有变更", "Claimed, no change"), PiIcons.Schedule) { Count(loose.size.toString()) }
        for (b in loose) ClaimedRow(session, b, current, nested = false, onLeave)
    }
    if (plan.ready.isNotEmpty()) PiCard(Modifier.fillMaxWidth(), containerColor = palette.cardBg) {
        CardHeader(tr("可以开始", "Ready to start"), PiIcons.Play) { Count(plan.readyTotal.toString()) }
        for (i in if (all) plan.ready else plan.ready.take(4)) {
            val prompt = tr("处理 ${i.id}：${i.title}", "Work on ${i.id}: ${i.title}")
            NextRow({ draft(prompt) }) {
                IssueTag(i.id, i)
                Text(i.title, Modifier.weight(1f), style = PiType.body, color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                i.priority?.let { Count("P$it") }
            }
        }
        if (plan.ready.size > 4) ShowAll(all, plan.ready.size) { all = !all }
    }
}

/** A bead someone claimed, and the chat that did. [nested]: under its change. */
@Composable
private fun ClaimedRow(session: PiSessionViewModel, issue: BenchPlan.Issue, current: String?, nested: Boolean, onLeave: () -> Unit) {
    val palette = PiTheme.palette
    val bench = session.liveBench
    val claims = bench.claims
    // An older Mac service, or not read yet: the bead without a word about its chat.
    val jump = if (claims == null) SpecJump.Unknown else SpecJump.of(listOfNotNull(claims[issue.id]), current, bench.runningChats, ::isArchived)
    val prompt = tr("继续处理 ${issue.id}：${issue.title}", "Continue ${issue.id}: ${issue.title}")
    if (!nested) PiDivider()
    Row(
        (if (nested) Modifier.padding(start = 14.dp, bottom = 4.dp) else Modifier).height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (nested) Box(Modifier.padding(vertical = 4.dp).width(1.5.dp).fillMaxHeight().background(palette.borderMuted))
        Column(
            Modifier.weight(1f)
                .piClickable(role = Role.Button, onClickLabel = tr("写进输入框", "Put in the message box")) { StudioPendingDraft.text.value = prompt; onLeave() }
                .heightIn(min = 52.dp).padding(start = if (nested) 11.dp else 14.dp, end = if (jump.hasButton) 6.dp else 14.dp, top = 6.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IssueTag(issue.id, issue)
                Text(issue.title, Modifier.weight(1f), style = PiType.body.copy(fontWeight = FontWeight.Medium), color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (jump == SpecJump.New(archived = false)) {
                val since = issue.claimedAt?.let(::relativeTime)
                Text(
                    if (since == null) tr("不知道是哪个对话", "Chat not known") else tr("$since 认领，不知道是哪个对话", "Claimed ${since.replaceFirstChar(Char::lowercase)}, chat not known"),
                    Modifier.padding(top = 2.dp), style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            } else JumpNote(jump)
        }
        JumpTo(session, jump, issue.id, prompt, onLeave)
    }
}

/** Opens the project list from a chat that is on a change (openspec show-session-work D7). */
@Composable
private fun AllWorkRow(project: String?, plan: BenchPlan, onClick: () -> Unit) {
    val palette = PiTheme.palette
    val open = plan.changes.count { it.inProgress }
    PiCard(Modifier.fillMaxWidth(), containerColor = palette.cardBg) {
        Row(
            Modifier.fillMaxWidth().piClickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PiIcon(PiIcons.FolderOpen, size = PiIconSize.Inline, tint = palette.accent)
            Column(Modifier.weight(1f)) {
                Text(if (project == null) tr("全部工作", "All work") else tr("$project 的全部工作", "All work in $project"),
                    style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tr("${plan.claimed.size} 个已认领，$open 个变更，${plan.readyTotal} 个可以开始", "${plan.claimed.size} claimed, $open ${if (open == 1) "change" else "changes"}, ${plan.readyTotal} ready"),
                    style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PiIcon(PiIcons.ChevronRight, size = PiIconSize.Inline, tint = palette.muted)
        }
    }
}

/** Reads which chats are on what, with the stores that say which of them are archived. */
@Composable
private fun ReadChats(bench: LiveBenchStore, plan: BenchPlan) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        ArchivedSessionsStore.ensureLoaded(context)
        PinnedSessionsStore.ensureLoaded(context)
    }
    LaunchedEffect(bench, plan) { bench.followChats() }
}

/** Record key of the chat on screen. */
@Composable
private fun currentChat(session: PiSessionViewModel): String? {
    val key by remember(session) { session.state.map { it.meta.sessionFile?.let(::sessionRecordKey) }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(session.state.value.meta.sessionFile?.let(::sessionRecordKey))
    return key
}

/** The button for [jump]: opens its chat, or starts one with [prompt] as a draft about [what]. */
@Composable
private fun JumpTo(session: PiSessionViewModel, jump: SpecJump, what: String, prompt: String, onLeave: () -> Unit) = when (jump) {
    is SpecJump.Open -> JumpButton(PiIcons.ChatOpen, tr("打开对话“${jump.chat.row().displayName}”", "Open the chat “${jump.chat.row().displayName}”"), filled = true) {
        val file = session.sessionLibrary.hostFileOf(jump.chat.file) ?: java.io.File(jump.chat.file)
        session.openSessionRow(jump.chat.row(file), jump.chat.workspaceId, isActive = false, onOpened = onLeave)
    }
    is SpecJump.New -> JumpButton(PiIcons.ChatNew, tr("为 $what 新建对话", "New chat for $what"), filled = false) {
        session.newSession()
        StudioPendingDraft.text.value = prompt
        onLeave()
    }
    SpecJump.Here, SpecJump.Unknown -> Unit
}

private val SpecJump.hasButton: Boolean get() = this is SpecJump.Open || this is SpecJump.New

/** The Sessions drawer's own rule, so a chat is archived here exactly when it is archived there. */
internal fun isArchived(chat: SpecChat): Boolean = classifySessionArchive(
    summary = chat.row(),
    isCurrent = false,
    isRunning = false,
    isPinned = chat.key in PinnedSessionsStore.keys,
    projectArchived = ArchivedSessionsStore.isProjectArchived(chat.cwd),
    archivedSessionKeys = ArchivedSessionsStore.archivedSessionKeys,
    autoArchiveDays = ArchivedSessionsStore.autoArchiveDays,
    keepNamed = ArchivedSessionsStore.autoArchiveKeepNamed,
    nowMs = System.currentTimeMillis(),
) != null

/** Where the button leads, said before it is tapped. */
@Composable
private fun JumpNote(jump: SpecJump) {
    val palette = PiTheme.palette
    val text = when (jump) {
        is SpecJump.Open -> jump.chat.row().displayName.let { name ->
            if (StudioAttention.shown.any { it.id == jump.chat.key && it.kind == AttentionKind.Question }) tr("在“$name”中等你", "Waiting for you in “$name”")
            else if (jump.running) tr("正在“$name”中进行", "Working now in “$name”") else tr("“$name”，${relativeTime(jump.chat.workedAt)}", "“$name”, ${relativeTime(jump.chat.workedAt)}")
        }
        is SpecJump.New -> if (jump.archived) tr("上次的对话已归档", "Last chat is archived") else tr("还没有对话", "No chat yet")
        SpecJump.Here -> tr("就是这个对话", "This chat")
        SpecJump.Unknown -> return
    }
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if ((jump as? SpecJump.Open)?.running == true) BenchPulse(size = 12.dp)
        Text(text, style = PiType.caption, color = if (jump is SpecJump.Open) palette.text else palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun JumpButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, filled: Boolean, onClick: () -> Unit) {
    val accent = PiTheme.palette.accent
    Box(
        Modifier.padding(end = 6.dp).size(48.dp).piClickable(role = Role.Button, onClickLabel = label, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp).then(if (filled) Modifier.background(accent, CircleShape) else Modifier.border(PiSpacing.hairline, accent, CircleShape)),
            contentAlignment = Alignment.Center,
        ) { PiIcon(icon, tint = if (filled) PiTheme.palette.contrastOn(accent) else accent, contentDescription = label) }
    }
}

@Composable
private fun NextRow(onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    PiDivider()
    Row(
        Modifier.fillMaxWidth().piClickable(role = Role.Button, onClickLabel = tr("写进输入框", "Put in the message box"), onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun ShowAll(all: Boolean, total: Int, onClick: () -> Unit) {
    PiDivider()
    Box(Modifier.fillMaxWidth().piClickable(role = Role.Button, onClick = onClick).heightIn(min = Line).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
        Text(if (all) tr("收起", "Show fewer") else tr("显示全部 $total 个", "Show all $total"), style = PiType.body.copy(fontWeight = FontWeight.Medium), color = PiTheme.palette.accent)
    }
}

// --------------------------------------------------------------------------------- running

/** How long [step] has been running, from the app's shared one-second clock. */
@Composable
internal fun runningFor(session: PiSessionViewModel, step: BenchStep?): String? {
    val now by remember(session) { session.state.map { it.nowMs }.distinctUntilChanged() }.collectAsStateWithLifecycle(session.state.value.nowMs)
    return if (step == null) null else now?.let { formatDuration((it - step.startedAt).coerceAtLeast(0)) }
}

internal fun BenchTests.summary(): String {
    val count = knownTotal?.let { tr("$done / $it 个测试", "$done of $it tests") } ?: tr("$done 个测试完成", if (done == 1) "1 test done" else "$done tests done")
    return if (failed > 0) tr("$count，$failed 个失败", "$count, $failed failed") else count
}

@Composable
private fun RunningCard(session: PiSessionViewModel) {
    val palette = PiTheme.palette
    val step = session.liveBench.facts.running
    val tests = session.liveBench.tests?.takeIf { step?.gradle == true && !it.finished }
    PiCard(Modifier.fillMaxWidth(), containerColor = palette.cardBg) {
        Row(Modifier.fillMaxWidth().heightIn(min = Line).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BenchPulse()
            if (step == null) Text(tr("正在处理", "Working"), Modifier.weight(1f), style = PiType.body, color = palette.text)
            else if (step.tool == "bash") Text(step.target.lineSequence().first(), Modifier.weight(1f), style = PiType.monoSmall, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else Text(listOf(step.tool, step.target.substringAfterLast('/')).filter { it.isNotBlank() }.joinToString(" "), Modifier.weight(1f), style = PiType.body, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            runningFor(session, step)?.let { Count(it) }
        }
        if (tests != null) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tests.summary(), style = PiType.body, color = if (tests.failed > 0) palette.error else palette.text)
            tests.knownTotal?.let { BenchBar(tests.done / it.toFloat(), Modifier.fillMaxWidth(), color = if (tests.failed > 0) palette.error else palette.accent) }
        }
    }
}

// ----------------------------------------------------------------------------- files, pages

@Composable
internal fun BenchDelta(added: Int, removed: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (added > 0) Text("+$added", style = PiType.monoSmall, color = PiTheme.palette.success, maxLines = 1)
        if (removed > 0) Text("−$removed", style = PiType.monoSmall, color = PiTheme.palette.error, maxLines = 1)
    }
}

internal fun fileCount(n: Int): String = tr("改了 $n 个文件", if (n == 1) "1 file changed" else "$n files changed")

@Composable
private fun FilesCard(files: List<BenchFile>) {
    val palette = PiTheme.palette
    var all by rememberSaveable { mutableStateOf(false) }
    PiCard(Modifier.fillMaxWidth(), containerColor = palette.cardBg) {
        CardHeader(fileCount(files.size), PiIcons.FileText) { BenchDelta(files.sumOf { it.added }, files.sumOf { it.removed }) }
        for (f in if (all) files else files.take(4)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 34.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(f.name, Modifier.weight(1f), style = PiType.monoSmall, color = palette.text, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                BenchDelta(f.added, f.removed)
            }
        }
        if (files.size > 4) ShowAll(all, files.size) { all = !all } else Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PagesCard(pages: List<BenchPage>) {
    val palette = PiTheme.palette
    val links = LocalUriHandler.current
    var all by rememberSaveable { mutableStateOf(false) }
    PiCard(Modifier.fillMaxWidth(), containerColor = palette.cardBg) {
        CardHeader(tr("读过的网页", "Pages read"), PiIcons.Language) { Count(pages.size.toString()) }
        for (p in if (all) pages else pages.takeLast(4)) {
            PiDivider()
            Row(
                Modifier.fillMaxWidth().piClickable(role = Role.Button, onClickLabel = tr("打开网页", "Open the page")) { runCatching { links.openUri(p.url) } }
                    .heightIn(min = Line).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(p.path.substringAfterLast('/').ifBlank { p.host }, Modifier.weight(1f), style = PiType.body, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Count(p.host)
            }
        }
        if (pages.size > 4) ShowAll(all, pages.size) { all = !all }
    }
}

// --------------------------------------------------------------------------------- surface

@Composable
private fun SurfaceCard(session: PiSessionViewModel, id: String) {
    val bench = session.liveBench
    Column(Modifier.fillMaxWidth()) {
        A2uiSurfaceRow(session.a2ui, id, closed = true)
        // Kept past the next question only when the owner says so.
        val on = id in bench.pinned
        PiTextAction(
            if (on) tr("已固定在这里", "Kept here") else tr("固定在这里", "Keep here"), { bench.pin(id, !on) },
            Modifier.align(Alignment.End).semantics { stateDescription = if (on) tr("开", "On") else tr("关", "Off") },
            tone = if (on) PiTheme.palette.accent else PiTheme.palette.muted, leadingIcon = if (on) PiIcons.PinOff else PiIcons.Pin,
        )
    }
}

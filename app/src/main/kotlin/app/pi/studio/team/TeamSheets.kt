package app.pi.studio.team

import app.pi.studio.agent.FigureSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.agent.PlaceHeader
import app.pi.studio.agent.Spoken
import app.pi.studio.agent.CrewThread
import app.pi.studio.agent.CrewThreadRow
import app.pi.studio.agent.Figure
import app.pi.studio.agent.ModelRow
import app.pi.studio.agent.agentTime
import app.pi.studio.feed.FeedRules
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiDialogAction
import app.pi.ui.components.PiDialogActions
import app.pi.ui.components.PiDialogBody
import app.pi.ui.components.PiDialogTitle
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSegmentedControl
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** One sheet of the team: what it is, a line about it, why something did not work, and what it is for. */
@Composable
private fun TeamSheet(title: String, line: String?, onDismiss: () -> Unit, full: Boolean = false, tag: String = "team-sheet", content: @Composable ColumnScope.() -> Unit) = PiSheet(onDismiss, fullHeight = full) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PiSpacing.unit).padding(bottom = PiSpacing.unit).testTag(tag), verticalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
        Text(title, Modifier.semantics { heading() }, style = PiType.sectionTitle, color = MaterialTheme.colorScheme.onSurface)
        if (line != null) Text(line, style = PiType.caption, color = PiTheme.palette.muted)
        TeamProblem()
        content()
    }
}
@Composable
private fun TeamProblem() = TeamStore.problem?.let { Text(it, Modifier.testTag("team-problem"), style = PiType.caption, color = PiTheme.palette.warning) } ?: Unit

@Composable
private fun Keep(ready: Boolean, busy: Boolean, onKeep: () -> Unit) = PiPrimaryButton(if (busy) tr("正在保存…", "Saving…") else tr("保存", "Save"), onKeep, Modifier.fillMaxWidth().testTag("team-save"), enabled = ready && !busy)

@Composable
internal fun WordsSheet(title: String, line: String, now: String, most: Int, onDismiss: () -> Unit, onSave: (String, (Boolean) -> Unit) -> Unit) = TeamSheet(title, line, onDismiss, full = true) {
    // Not renewed when the team is read again: these are the owner's words now.
    var words by rememberSaveable { mutableStateOf(now) }
    var busy by remember { mutableStateOf(false) }
    PiTextField(words, { words = it.take(most) }, Modifier.testTag("team-words"), singleLine = false, minHeight = 140.dp)
    Keep(words.isNotBlank() && words.trim() != now.trim(), busy) { busy = true; onSave(words) { saved -> busy = false; if (saved) onDismiss() } }
}

@Composable
internal fun NameSheet(m: TeamMember, onDismiss: () -> Unit) = TeamSheet(tr("名字和角色", "Name and role"), null, onDismiss) {
    var name by rememberSaveable { mutableStateOf(m.name) }
    var role by rememberSaveable { mutableStateOf(m.role) }
    var spoken by rememberSaveable { mutableStateOf(m.pronouns) }
    var busy by remember { mutableStateOf(false) }
    PiTextField(name, { name = it.take(40) }, Modifier.testTag("team-name"), label = tr("名字", "Name"))
    PiTextField(role, { role = it.take(80) }, Modifier.testTag("team-role"), label = tr("角色", "Role"))
    spoken?.let { now -> Pronouns(now) { spoken = it } }
    val words = name.trim() != m.name || role.trim() != m.role; val other = spoken != m.pronouns
    Keep(name.isNotBlank() && role.isNotBlank() && (words || other), busy) {
        busy = true
        val end = { saved: Boolean -> busy = false; if (saved) onDismiss() }
        val then = { saved: Boolean -> if (saved && words) TeamStore.reword(m, name = name, role = role, done = end) else end(saved) }
        spoken?.takeIf { other }?.let { TeamStore.pronouns(m.id, it, then) } ?: then(true)
    }
}

/** He, she or they (openspec mocks-are-specs D13). The label is that of a [PiTextField]. */
@Composable
private fun Pronouns(now: String, onPick: (String) -> Unit) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
    Text(tr("代词", "Pronouns"), style = PiType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
    PiSegmentedControl(Spoken.entries.map { it.wire to it.label }, now, onPick, Modifier.testTag("team-pronouns"))
}

@Composable
internal fun AtOnceSheet(now: Int, onDismiss: () -> Unit) = TeamSheet(tr("同时工作的人数", "At work at once"), tr("更多的工作会等到有人做完。", "Anything beyond that waits until somebody is done."), onDismiss) {
    PiSegmentedControl((1..8).map { it.toString() to it.toString() }, now.toString(), { TeamStore.atOnce(it.toInt()) }, Modifier.fillMaxWidth().testTag("team-at-once-choice"))
}

@Composable
internal fun ModelSheet(m: TeamMember, models: List<TeamModel>, onDismiss: () -> Unit) = TeamSheet(tr("用什么思考", "Thinks with"), tr("从下一件工作起生效。", "Counts from the next job."), onDismiss) {
    Column(Modifier.selectableGroup()) {
        ModelRow(PiIcons.Users, tr("和 ${captain()} 一样", "Like ${captain()}"), tr("他换模型时也跟着换", "Changes with his"), m.model == null, true, "same") { TeamStore.model(m.id, null); onDismiss() }
        for (c in models) ModelRow(PiIcons.Cloud, c.name, c.by, m.model == c.id, true, c.id) { TeamStore.model(m.id, c.id); onDismiss() }
    }
}

@Composable
internal fun NotesSheet(m: TeamMember, name: String, onDismiss: () -> Unit) = TeamSheet(
    tr("${name}记得什么", "What $name remembers"), if (m.notes.isEmpty()) null else tr("$name 在工作中自己记下的。", "Noted by $name at work."), onDismiss, full = m.notes.size > 6, tag = "team-notes-sheet",
) {
    if (m.notes.isEmpty()) Text(tr("还没有笔记。$name 会记下下次有用的事。", "Nothing yet. $name notes what will help the next time."), style = PiType.body, color = PiTheme.palette.muted)
    Column {
        m.notes.forEachIndexed { i, note ->
            if (i > 0) PiDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = PiSpacing.inline)) {
                    Text(note.fact, style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
                    FeedRules.millis(note.at).takeIf { it > 0 }?.let { Text(agentTime(it), style = PiType.caption, color = PiTheme.palette.muted) }
                }
                PiIconSquareButton(PiIcons.Close, tr("忘记：${note.fact}", "Forget: ${note.fact}"), { TeamStore.forget(m.id, note) }, tint = PiTheme.palette.muted, size = PiSpacing.scrollArrowTap)
            }
        }
    }
}

@Composable
internal fun ThreadsSheet(threads: List<CrewThread>, onDismiss: () -> Unit, onOpen: (String) -> Unit) = TeamSheet(tr("对话", "Conversations"), null, onDismiss, full = threads.size > 6) {
    if (threads.isEmpty()) Text(tr("还没有对话。", "None yet."), style = PiType.body, color = PiTheme.palette.muted)
    Column { for (t in threads.sortedByDescending { it.at }) CrewThreadRow(t) { onOpen(t.id) } }
}

@Composable
internal fun RemoveDialog(name: String, onDismiss: () -> Unit, onRemove: () -> Unit) = PiDialog(onDismissRequest = onDismiss, modifier = Modifier.testTag("team-remove")) {
    PiDialogTitle(tr("将 $name 移出团队？", "Take $name out of the team?"), glyph = "!", glyphTone = PiTheme.palette.error)
    PiDialogBody(tr("$name 不再接到工作。笔记和对话会留在你的 Mac 上。想暂停的话，关闭「接新工作」就够了。", "$name gets no more work. The notes and conversations stay on your Mac. For a pause, switching off Gets work is enough."))
    TeamStore.problem?.let { PiDialogBody(it) }
    PiDialogActions {
        PiDialogAction(label = tr("取消", "Cancel"), primary = false, onClick = onDismiss)
        PiDialogAction(label = tr("移出", "Take out"), primary = true, tone = PiTheme.palette.error, modifier = Modifier.testTag("team-remove-yes"), onClick = onRemove)
    }
}

/** What his model wrote, as what goes and what comes. */
@Composable
internal fun ChangeSheet(p: TeamProposal, m: TeamMember, name: String) = TeamSheet(tr("更改${name}的工作方式", "Change how $name works"), null, TeamStore::dropProposal, tag = "team-change") {
    var busy by remember { mutableStateOf(false) }
    Text(tr("「${p.words}」", "“${p.words}”"), style = PiType.body, color = PiTheme.palette.muted)
    Column(Modifier.fillMaxWidth().clip(PiShapes.cardInner).background(MaterialTheme.colorScheme.background).padding(PiSpacing.pageHorizontal), verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
        for (c in p.written.changes) {
            val where = when (c.where) { "role" -> tr("角色", "Role"); "when" -> tr("什么交给$name", "What goes to $name"); else -> tr("${name}怎么工作", "How $name works") }
            if (p.written.changes.size > 1 || c.where != "text") Text(where, style = PiType.caption.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
            Lines(tr("删除", "Removed"), c.removed, PiTheme.palette.toolDiffRemoved, struck = true)
            Lines(tr("新增", "Added"), c.added, PiTheme.palette.toolDiffAdded, struck = false)
        }
    }
    Text(tr("从下一件工作起生效，之后也可以撤销。", "Counts from the next job. You can undo it later."), style = PiType.caption, color = PiTheme.palette.muted)
    Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        PiPrimaryButton(if (busy) tr("正在保存…", "Saving…") else tr("就用这个", "Use this"), {
            // Made from the words that the owner saw. If they changed meanwhile the Mac refuses it.
            busy = true; val w = p.written
            TeamStore.reword(m.copy(base = p.base), w.name, w.role, w.`when`, w.text) { saved -> busy = false; if (saved) TeamStore.dropProposal() }
        }, Modifier.weight(1f).testTag("team-use"), enabled = !busy)
        PiSecondaryButton(tr("先不用", "Not now"), TeamStore::dropProposal, Modifier.weight(1f).testTag("team-not-now"))
    }
}
@Composable
private fun Lines(title: String, lines: List<String>, tone: Color, struck: Boolean) {
    if (lines.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
        Text(title, style = PiType.caption, color = PiTheme.palette.muted)
        for (l in lines) Text(l, style = if (struck) PiType.body.copy(textDecoration = TextDecoration.LineThrough) else PiType.body, color = tone)
    }
}

/** Somebody new: a character that nobody has, a name and what should come to it. His model writes the rest, and the owner reads it before it counts. */
@Composable
internal fun NewMember(onClose: () -> Unit, onAdded: (String) -> Unit) = Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("team-new")) {
    val looks = TeamStore.state?.looks.orEmpty(); val him = captain()
    val proposal = TeamStore.proposal?.takeIf { it.who == null }
    var look by rememberSaveable { mutableStateOf(proposal?.look ?: looks.firstOrNull()?.id) }
    fun called(id: String?) = id.orEmpty().replaceFirstChar(Char::uppercase)
    var name by rememberSaveable { mutableStateOf(proposal?.written?.name ?: called(look)) }
    var job by rememberSaveable { mutableStateOf(proposal?.words.orEmpty()) }
    // Only a Mac that says it for the others can keep it.
    var spoken by rememberSaveable { mutableStateOf(TeamStore.state?.members?.firstOrNull()?.pronouns?.let { Spoken.They.wire }) }
    var written by remember { mutableStateOf<TeamWritten?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(proposal) { written = proposal?.written }
    val focus = LocalFocusManager.current
    PlaceHeader(tr("新成员", "Someone new"), if (written == null) tr("其余由 $him 来写", "$him writes the rest") else tr("请先读一遍", "Read it before it counts"), {
        // From what was written back to what was asked for.
        if (written != null) TeamStore.dropProposal() else onClose()
    })
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).padding(horizontal = PiSpacing.pageHorizontal).padding(bottom = PiSpacing.unit), verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
        val w = written
        if (looks.isNotEmpty() && w == null) Row(Modifier.fillMaxWidth().selectableGroup()) {
            for (l in looks.take(4)) Column(
                Modifier.weight(1f).clip(PiShapes.card).background(if (l.id == look) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                    .piClickable(role = Role.RadioButton, haptic = PiHaptic.Click) { if (name.isBlank() || name == called(look)) name = called(l.id); look = l.id }
                    .semantics(mergeDescendants = true) { selected = l.id == look }.padding(vertical = PiSpacing.inner).testTag("team-look:" + l.id),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PiSpacing.gutter),
            ) {
                Figure(l.id, "finished", moves = false, tall = FigureSize.Choice)
                Text(called(l.id), style = PiType.label.copy(fontWeight = if (l.id == look) FontWeight.SemiBold else FontWeight.Medium), color = if (l.id == look) MaterialTheme.colorScheme.onSurface else PiTheme.palette.muted, maxLines = 1)
            }
        }
        if (w == null) {
            PiTextField(name, { name = it.take(40) }, Modifier.testTag("team-new-name"), label = tr("名字", "Name"), enabled = !TeamStore.writing)
            spoken?.let { now -> Pronouns(now) { spoken = it } }
            PiTextField(job, { job = it.take(2_000) }, Modifier.testTag("team-new-job"), label = tr("什么应该交给新成员？", "What should come here?"), placeholder = tr("比如旅行：路线、露营地、要带什么。", "Such as trips: routes, campsites, what to pack."), singleLine = false, minHeight = 96.dp, enabled = !TeamStore.writing)
            Text(tr("$him 会根据这些和他对你的了解来写。新成员可以查资料；发送、购买和登录仍由 $him 负责。", "$him writes how the new one works, from this and from what he knows about you. The new one may look things up. Sending, buying and signing in stay with $him."), style = PiType.caption, color = PiTheme.palette.muted)
            TeamProblem()
            PiPrimaryButton(if (TeamStore.writing) tr("$him 正在写…", "$him is writing…") else tr("写出来", "Write it"), { focus.clearFocus(); TeamStore.create(look, name, job) }, Modifier.fillMaxWidth().testTag("team-write"), enabled = name.isNotBlank() && job.isNotBlank() && !TeamStore.writing)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
                Figure(look, "finished", moves = false, tall = FigureSize.Team)
                Column { Text(w.name, style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface); Text(w.role, style = PiType.caption, color = PiTheme.palette.muted) }
            }
            PiTextField(w.`when`, { written = w.copy(`when` = it.take(1_000)) }, Modifier.testTag("team-new-when"), label = tr("什么交给新成员", "What goes here"), singleLine = false)
            PiTextField(w.text, { written = w.copy(text = it.take(20_000)) }, Modifier.testTag("team-new-text"), label = tr("怎么工作", "How it works"), singleLine = false)
            TeamProblem()
            PiPrimaryButton(if (busy) tr("正在添加…", "Adding…") else tr("加入团队", "Add to the team"), {
                busy = true; focus.clearFocus()
                TeamStore.add(look, w, spoken) { id -> busy = false; if (id != null) { TeamStore.dropProposal(); onAdded(id) } }
            }, Modifier.fillMaxWidth().testTag("team-add-yes"), enabled = !busy && w.`when`.isNotBlank() && w.text.isNotBlank())
        }
        Spacer(Modifier.height(1.dp))
    }
}

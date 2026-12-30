package app.pi.studio.team

import app.pi.studio.agent.FigureSize
import app.pi.ui.components.PiBehind
import app.pi.ui.components.PiFloatingPage
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.pi.i18n.tr
import app.pi.protocol.Notice
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.PlaceHeader
import app.pi.ui.navigation.FillsTheScreen
import androidx.compose.runtime.rememberUpdatedState
import app.pi.studio.agent.CrewScreen
import app.pi.studio.agent.CrewThread
import app.pi.studio.agent.CrewThreadRow
import app.pi.studio.agent.Figure
import app.pi.studio.agent.PageLayer
import app.pi.studio.agent.RoundButton
import app.pi.ui.components.PiCardGroup
import app.pi.ui.components.PiComposerField
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiNoticeBar
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiSwitchRow
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piComposerCrown
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.piWidthClass

private val NONE = PaddingValues(0.dp)

internal fun atWork(threads: List<CrewThread>) = threads.filter { it.state == "running" || it.state == "needs_owner" }
/** The name of the model the assistant thinks with now, which is also that of everybody without one of their own. */
private fun his(): String? = AgentStore.view?.model?.let { it.always?.name ?: it.here }?.ifBlank { null }
internal fun captain() = TeamRules.short(AgentStore.view?.name?.ifBlank { null } ?: AgentStore.summary?.name.orEmpty(), "", "")
private fun shortOf(m: TeamMember) = TeamRules.short(m.name, m.role, AgentStore.view?.name ?: AgentStore.summary?.name.orEmpty())

/** What is open over the team. */
private enum class Sheet { Name, When, Text, Model, Notes, Threads, AtOnce, Remove }

/**
 * The assistant's team (openspec assistant-team D8, board `design/boards/assistant-team` b): everybody stands in a row, and
 * what belongs to the chosen one is right below.
 */
@Composable
internal fun TeamScreen(covered: Boolean, onBack: () -> Unit) {
    val state = TeamStore.state; val crew = AgentStore.crew
    val now = atWork(crew.threads)
    LifecycleResumeEffect(AgentStore.whom) { TeamStore.load(); onPauseOrDispose { } }
    // What somebody noted at work is there when it is done.
    LaunchedEffect(now.map { it.id }) { TeamStore.load() }
    val wide = piWidthClass().isTwoPane
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var thread by rememberSaveable { mutableStateOf<String?>(null) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    // Unfolded there is a place for one of them, which would otherwise be empty.
    val chosen = state?.members?.let { all -> all.firstOrNull { it.id == picked } ?: all.firstOrNull()?.takeIf { wide } }
    val open: (String) -> Unit = { sheet = null; thread = it }
    BackHandler(enabled = picked != null && !covered) { picked = null }
    BackHandler(enabled = thread != null && !covered) { thread = null }
    BackHandler(enabled = adding && !covered) { adding = false }

    val oneColumn by rememberUpdatedState(!wide)
    FillsTheScreen { adding || (thread != null && oneColumn) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxSize().testTag("team")) {
            PiFloatingPage(behind = PiBehind.Words, top = {
                PlaceHeader(tr("团队", "Team"), state?.let { s ->
                    val busy = now.map { it.who }.toSet().size
                    if (busy == 0) tr("现在没有人在工作", "Nobody is at work") else tr("${s.members.size} 人中有 $busy 人在工作", "$busy of ${s.members.size} at work")
                }, onBack) { RoundButton(PiIcons.Add, tr("添加新成员", "Add someone new"), tag = "team-add") { TeamStore.forgetProblem(); adding = true } }
                if (state != null) LineUp(state.members, chosen?.id, now, wide) { id -> TeamStore.forgetProblem(); picked = id.takeIf { it != picked || wide } }
            }) { space ->
                val above = space.calculateTopPadding()
                if (state == null) TeamWaits() else Row(Modifier.fillMaxSize()) {
                    if (chosen != null) key(chosen.id) { Box(Modifier.weight(1f).fillMaxHeight()) { MemberPart(chosen, state, crew.threads.filter { it.who == chosen.id }, above) { sheet = it } } }
                    if (wide && thread != null) Box(Modifier.weight(1f).fillMaxHeight().padding(top = above).consumeWindowInsets(WindowInsets.statusBars)) { CrewScreen(thread!!, covered, onClose = { thread = null }) }
                    else if (wide || chosen == null) Page(Modifier.weight(1f), above) { Everybody(state, now, open) { sheet = Sheet.AtOnce } }
                }
            }
            if (!adding && sheet == null) TeamStore.problem?.let { said ->
                PiNoticeBar(Notice.Tone.Warning, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.ime).padding(horizontal = PiSpacing.pageHorizontal).padding(bottom = if (chosen != null) 78.dp else PiSpacing.cardPadding).testTag("team-problem"),
                    actionLabel = tr("好", "OK"), onAction = TeamStore::forgetProblem) { m -> Text(said, m, style = PiType.body, color = MaterialTheme.colorScheme.onSurface) }
            }
            if (!wide) {
                // What it showed stays while it leaves.
                var last by remember { mutableStateOf(thread) }
                SideEffect { if (thread != null) last = thread }
                PageLayer(thread != null) { (thread ?: last)?.let { CrewScreen(it, covered, onClose = { thread = null }) } }
            }
            PageLayer(adding) { NewMember(onClose = { adding = false }) { id -> adding = false; picked = id } }
        }
    }

    val close = { sheet = null; TeamStore.forgetProblem() }
    if (state != null) when (sheet) {
        null -> Unit
        Sheet.AtOnce -> AtOnceSheet(state.atOnce, close)
        Sheet.Name -> chosen?.let { NameSheet(it, close) }
        Sheet.When -> chosen?.let { m -> WordsSheet(tr("什么交给${shortOf(m)}", "What goes to ${shortOf(m)}"), tr("${captain()} 按这段话决定谁来做。", "${captain()} decides by this who gets a job."), m.`when`, 1_000, close) { words, done -> TeamStore.reword(m, whenTo = words, done = done) } }
        Sheet.Text -> chosen?.let { m -> WordsSheet(tr("${shortOf(m)}怎么工作", "How ${shortOf(m)} works"), tr("从下一件工作起生效。", "Counts from the next job."), m.text, 20_000, close) { words, done -> TeamStore.reword(m, text = words, done = done) } }
        Sheet.Model -> chosen?.let { m -> ModelSheet(m, state.models, close) }
        Sheet.Notes -> chosen?.let { m -> NotesSheet(m, shortOf(m), close) }
        Sheet.Threads -> chosen?.let { m -> ThreadsSheet(crew.threads.filter { it.who == m.id }, close, open) }
        Sheet.Remove -> chosen?.let { m -> RemoveDialog(m.name, close) { TeamStore.remove(m.id) { sheet = null; picked = null } } }
    }
    TeamStore.proposal?.let { p -> val m = state?.members?.firstOrNull { it.id == p.who }; if (m != null) ChangeSheet(p, m, shortOf(m)) }
}

@Composable
private fun TeamWaits() = Column(Modifier.fillMaxSize().padding(PiSpacing.unit), Arrangement.spacedBy(PiSpacing.cardPadding, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    // The notice at the bottom says what is wrong.
    if (TeamStore.problem == null) PiSpinner() else PiTextAction(tr("重试", "Try again"), { TeamStore.forgetProblem(); TeamStore.load() })
}

/** Everybody beside each other. With more than fit, a part of the next one shows that there is more. */
@Composable
private fun LineUp(members: List<TeamMember>, chosen: String?, now: List<CrewThread>, wide: Boolean, onPick: (String) -> Unit) {
    val room = LocalConfiguration.current.screenWidthDp.dp - 16.dp
    // Large text gets the width for the names, and the row scrolls sooner.
    val large = LocalDensity.current.fontScale.let { if (it > 1.15f) 70.dp * it else 0.dp }
    val cell = maxOf(large, if (wide) 88.dp else if (members.size > 5) room / 5.4f else (room / maxOf(members.size, 4)).coerceAtMost(88.dp))
    val scroll = rememberScrollState()
    val step = with(LocalDensity.current) { cell.roundToPx() }
    // Somebody new stands at the end, which may be off the screen.
    LaunchedEffect(chosen, members.size, scroll.maxValue) { val at = members.indexOfFirst { it.id == chosen }; if (at >= 0 && scroll.maxValue in 1 until Int.MAX_VALUE) { if (at * step < scroll.value) scroll.animateScrollTo(at * step) else if ((at + 1) * step > scroll.value + scroll.viewportSize) scroll.animateScrollTo(((at + 1) * step + step / 4 - scroll.viewportSize).coerceAtMost(scroll.maxValue)) } }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(start = PiSpacing.inline, end = PiSpacing.inline, top = PiSpacing.tiny, bottom = PiSpacing.inner).testTag("team-row")) {
        for (m in members) {
            val on = m.id == chosen
            val work = now.firstOrNull { it.who == m.id }
            val says = when { !m.on -> tr("不接新工作", "Gets no new work"); work == null -> ""; work.state == "needs_owner" -> tr("需要你", "Needs you"); else -> tr("正在工作", "At work") }
            Column(
                Modifier.width(cell).clip(PiShapes.card).background(if (on) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                    .piClickable(role = Role.Button, haptic = PiHaptic.Click) { onPick(m.id) }.semantics(mergeDescendants = true) { selected = on; stateDescription = says }
                    .padding(top = PiSpacing.inline, bottom = PiSpacing.inline).testTag("team-member:" + m.id),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(Modifier.alpha(when { on -> 1f; !m.on -> 0.35f; chosen != null -> 0.55f; else -> 1f })) { Figure(m.id, work?.state ?: "finished", moves = work?.state == "running", tall = FigureSize.Team) }
                Text(shortOf(m), Modifier.padding(horizontal = PiSpacing.tiny), style = PiType.label.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                    color = when { on || (chosen == null && m.on) -> MaterialTheme.colorScheme.onSurface; else -> PiTheme.palette.muted }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Page(modifier: Modifier = Modifier, above: androidx.compose.ui.unit.Dp, below: androidx.compose.ui.unit.Dp = PiSpacing.scrollBottom, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = PiSpacing.pageHorizontal).padding(top = above, bottom = below), content = content,
)

@Composable
internal fun Part(title: String) = Text(title, Modifier.padding(start = PiSpacing.tiny, top = PiSpacing.gutter, bottom = PiSpacing.inline).semantics { heading() }, style = PiType.caption.copy(fontWeight = FontWeight.SemiBold), color = PiTheme.palette.muted)

/** Nobody is chosen: who is at work, and how work is handed out. */
@Composable
private fun ColumnScope.Everybody(state: TeamState, now: List<CrewThread>, onOpen: (String) -> Unit, onAtOnce: () -> Unit) {
    val him = captain()
    Part(tr("正在工作", "At work now"))
    if (now.isEmpty()) Text(tr("现在没有人在工作。$him 会按需要分派。", "Nobody. $him hands out work as it comes up."), Modifier.padding(horizontal = PiSpacing.tiny), style = PiType.body, color = PiTheme.palette.muted)
    else PiCardGroup { for (t in now) item(key = t.id, contentPadding = PaddingValues(start = PiSpacing.inner, end = PiSpacing.pageHorizontal, top = PiSpacing.tiny, bottom = PiSpacing.tiny)) { CrewThreadRow(t, arrow = true) { onOpen(t.id) } } }
    Spacer(Modifier.height(14.dp))
    Part(tr("分派工作", "Handing out work"))
    PiCardGroup {
        item(contentPadding = NONE) {
            PiSwitchRow(tr("Jev 的建议", "Suggestions from Jev"), tr("一个小模型会读你发给 $him 的每条消息，并建议谁合适。它在 OpenRouter 上运行。", "A small model reads each message to $him and suggests who fits. It runs at OpenRouter."), state.suggest, TeamStore::suggest, Modifier.testTag("team-suggest"))
        }
        item(onClick = onAtOnce, contentPadding = NONE) { Setting(tr("同时工作的人数", "At work at once"), null, tr("最多 ${state.atOnce}", "Up to ${state.atOnce}"), "team-at-once") }
    }
}

/** A setting that opens something. */
@Composable
private fun Setting(title: String, line: String?, value: String, tag: String) = Row(
    Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = PiSpacing.pageHorizontal, vertical = PiSpacing.inline).testTag(tag), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface)
        if (line != null) Text(line, style = PiType.caption, color = PiTheme.palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text(value, style = PiType.body, color = PiTheme.palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    PiIcon(PiIcons.ChevronRight, size = PiIconSize.Inline, tint = PiTheme.palette.muted)
}

/** Words of his that can be changed here. */
@Composable
private fun Words(title: String, words: String, lines: Int) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = PiType.caption.copy(fontWeight = FontWeight.SemiBold), color = PiTheme.palette.muted)
        PiIcon(PiIcons.Edit, size = PiIconSize.Inline, tint = PiTheme.palette.muted)
    }
    Text(words, style = PiType.body, color = MaterialTheme.colorScheme.onSurface, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** The chosen one: what it does, what it may use, and a box to say what it should do differently. */
@Composable
private fun MemberPart(m: TeamMember, state: TeamState, threads: List<CrewThread>, above: androidx.compose.ui.unit.Dp, onSheet: (Sheet) -> Unit) {
  val name = shortOf(m); val him = captain()
  PiFloatingPage(top = { }, Modifier.windowInsetsPadding(WindowInsets.ime).testTag("team-chosen"), dock = { ChangeBox(m, name, him) }) { space ->
    Page(above = above, below = space.calculateBottomPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = PiSpacing.tiny)) {
                Text(m.name, Modifier.semantics { heading() }, style = PiType.screenTitle, color = MaterialTheme.colorScheme.onSurface)
                Text(m.role, style = PiType.caption, color = PiTheme.palette.muted)
            }
            Box {
                var menu by remember { mutableStateOf(false) }
                PiIconSquareButton(PiIcons.More, tr("更多", "More"), { menu = true }, Modifier.testTag("team-more"), size = PiSpacing.scrollArrowTap)
                PiMenu(menu, { menu = false }, listOf(
                    PiMenuItem(tr("名字和角色", "Name and role"), icon = PiIcons.Edit) { menu = false; onSheet(Sheet.Name) },
                    PiMenuItem(tr("移出团队", "Take out of the team"), icon = PiIcons.Remove, dividerBefore = true, destructive = true) { menu = false; onSheet(Sheet.Remove) },
                ), PiMenuPlacement.Below, alignEnd = true)
            }
        }
        Spacer(Modifier.height(10.dp))
        PiCardGroup {
            item(onClick = { onSheet(Sheet.When) }) { Words(tr("什么交给$name", "What goes to $name"), m.`when`, 4) }
            item(onClick = { onSheet(Sheet.Text) }) { Words(tr("${name}怎么工作", "How $name works"), TeamRules.opening(m.text), 5) }
        }
        if (m.undo) PiTextAction(tr("撤销上次更改", "Undo the last change"), { TeamStore.undo(m.id) }, Modifier.offset(x = (-8).dp).testTag("team-undo"))
        Spacer(Modifier.height(if (m.undo) 4.dp else 12.dp))
        PiCardGroup {
            item(onClick = { onSheet(Sheet.Model) }, contentPadding = NONE) { Setting(tr("用什么思考", "Thinks with"), if (m.model == null) his() else null, m.model?.let { id -> state.models.firstOrNull { it.id == id }?.name ?: id } ?: tr("和 $him 一样", "Like $him"), "team-model") }
            item(onClick = { onSheet(Sheet.Notes) }, contentPadding = NONE) { Setting(tr("${name}记得什么", "What $name remembers"), null, if (m.notes.size == 1) tr("1 条笔记", "1 note") else tr("${m.notes.size} 条笔记", "${m.notes.size} notes"), "team-notes") }
            item(onClick = { onSheet(Sheet.Threads) }, contentPadding = NONE) { Setting(tr("对话", "Conversations"), threads.maxByOrNull { it.at }?.let { tr("最近：${it.title}", "Last: ${it.title}") }, threads.size.toString(), "team-threads") }
            item(contentPadding = NONE) { PiSwitchRow(tr("接新工作", "Gets work"), if (m.on) null else tr("$him 不会分派新的工作。正在做的会做完。", "$him hands over nothing new. What is running is finished."), m.on, { TeamStore.on(m.id, it) }, Modifier.testTag("team-on")) }
        }
    }
  }
}

/** The message box, only that what is said here changes how somebody works. Nothing counts before the owner agrees. */
@Composable
private fun ChangeBox(m: TeamMember, name: String, him: String) {
    var words by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val busy = TeamStore.writing
    // It was written, so the words have done their work. After a problem they are still there.
    LaunchedEffect(TeamStore.proposal, busy) { if (asked && !busy) { if (TeamStore.proposal?.who == m.id) words = ""; asked = false } }
    val hint = if (busy) tr("$him 正在写…", "$him is writing…") else tr("${name}应该怎样改进？", "What should $name do differently?")
    PiComposerShell(focused = focused, busy = busy, modifier = Modifier.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap)) {
        Column(Modifier.piComposerCrown(focused = focused)) {
            PiComposerField(if (busy) "" else words, { words = it.take(4_000) }, hint, Modifier.testTag("team-say").semantics { contentDescription = hint }, onFocus = { focused = it }, enabled = !busy) {
                if (busy) Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { PiSpinner() }
                else PiComposerSendButton(ready = words.isNotBlank(), label = tr("让 $him 改写", "Have $him write it"), onSend = { asked = true; focus.clearFocus(); TeamStore.change(m.id, words) }, modifier = Modifier.testTag("team-say-send"))
            }
        }
    }
}

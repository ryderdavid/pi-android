package app.pi.ui.screens

import app.pi.ui.components.PiPlaceFilter
import app.pi.ui.components.PiPlaceChoice
import app.pi.ui.theme.PiSpacing
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import app.pi.i18n.tr
import app.pi.protocol.Notice
import app.pi.remote.StudioApi
import app.pi.studio.agent.StudioPlace
import app.pi.studio.agent.StudioPlaces

import app.pi.studio.bench.SpecChat
import app.pi.studio.builds.*
import app.pi.studio.changes.*
import app.pi.studio.chat.openFreshStudioSession
import app.pi.studio.chat.openSessionRow
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.*
import app.pi.ui.theme.PiTheme

import java.io.File
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.pi.ui.theme.PiMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun ChangesPane(state: ChangesState, api: StudioApi, session: PiSessionViewModel, space: PaddingValues, onOpenChat: () -> Unit) {
    fun failed() = session.pushNotice(tr("操作未完成，请刷新后重试。", "Couldn’t send that. Refresh and try again."), Notice.Tone.Warning)
    fun open(chat: SpecChat, checklist: String?) {
        val file = session.sessionLibrary.hostFileOf(chat.file) ?: File(chat.file)
        StudioPlaces.forget()
        if (checklist != null) StudioPlaces.arriving = StudioPlace(StudioPlaces.CHECKLIST, chat.row().displayName, chat.workspaceId, chat.file, surface = checklist)
        ChangeNavigation.saved = state.save()
        ChangeNavigation.from = chat.key
        session.openSessionRow(chat.row(file), chat.workspaceId, file.name == session.state.value.meta.sessionFile?.substringAfterLast('/'), onOpenChat)
    }
    fun draft(project: String, prompt: String) {
        session.openFreshStudioSession("repo:$project", draft = prompt)
        onOpenChat()
    }
    BackHandler(state.selected != null || state.search) { state.back() }
    if (state.legacy) {
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = space.calculateTopPadding(), bottom = space.calculateBottomPadding())) {
            item { Message(tr("更新 Mac 以查看变更历史。", "Update the Mac service for change history.")) }
            item {
                val idle = StudioBuilds.line.isEmpty() && StudioBuilds.ready.isEmpty()
                val collapsed = if (idle) !SessionGroupCollapse.idleBuildsExpanded else SessionGroupCollapse.buildsCollapsed
                BuildsCard(StudioBuilds.line, StudioBuilds.asking, collapsed, {
                    if (idle) SessionGroupCollapse.idleBuildsExpanded = collapsed else SessionGroupCollapse.buildsCollapsed = !collapsed
                }, { name, chat ->
                    val file = session.sessionLibrary.hostFileOf(chat.sessionFile) ?: File(chat.sessionFile)
                    session.openSessionRow(chat.row(name, file), chat.workspaceId, false, onOpenChat)
                }, { StudioBuilds.ask(it.id, ::failed) }, StudioBuilds.ready, StudioBuilds.ticked, StudioBuilds.sending,
                    StudioBuilds::tick, { StudioBuilds.send(it, ::failed) }, StudioBuilds.projects)
            }
        }
        return
    }
    val scope = rememberCoroutineScope()
    val actions = remember(api, state, scope) {
        BoardActions(
            detail = { id -> api.detail(id, 1) },
            request = { id ->
                if (state.pending[id] != true) {
                    state.pending[id] = true
                    state.notices.remove(id)
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { runCatching { api.requestChecklist(id) } }
                        if (result.isFailure) {
                            state.notices[id] = tr("无法请求清单，请重试", "Couldn’t ask for the checklist. Try again.")
                            state.pending.remove(id)
                        }
                        state.retry++
                        // The Mac says from now on that its chat was asked.
                        if (result.isSuccess) { kotlinx.coroutines.delay(4_000); state.pending.remove(id) }
                    }
                }
            },
            answer = { id, list, marks, summary ->
                val key = list.draft
                if (state.pending[key] != true) {
                    state.pending[key] = true
                    state.notices.remove(key)
                    scope.launch {
                        val failure = withContext(Dispatchers.IO) { runCatching { api.answerChange(id, list.answer(marks, summary)) } }.exceptionOrNull()
                        if (failure == null) {
                            state.expanded -= id
                            state.notices[key] = tr("已发送，等待会话处理", "Sent · waiting for the chat")
                        } else state.notices[key] = if ((failure as? app.pi.remote.StudioHttpException)?.status == 409)
                            tr("清单或部署已有变化，请刷新。", "The checklist or deployment has changed. Refresh and try again.")
                            else tr("未能发送，已保留回答", "Couldn’t send it. Your answers are kept.")
                        state.pending.remove(key)
                        state.retry++
                    }
                }
            },
        )
    }
    ChangeLine(state, space, Modifier, ::failed, actions)
    state.selected?.let { id ->
        PiSheet(onDismiss = { state.document = null; state.back() }, resetKey = id) {
            key(id, state.section) { ChangeDetailPane(api, id, state, PaddingValues(), Modifier.fillMaxWidth(), ::open, ::draft) }
        }
    }
}

internal class BoardActions(
    val detail: (String) -> ChangeDetail,
    val request: (String) -> Unit,
    val answer: (String, Checks, app.pi.ui.a2ui.SignOffMarks, String) -> Unit,
)

internal fun laneName(lane: String) = when (lane) {
    "delivered" -> tr("已部署", "Deployed")
    "pending" -> tr("已合并 / 测试通过", "Landed / tests pass")
    "closed" -> tr("已关闭", "Closed")
    else -> tr("进行中", "In progress")
}

@Composable
internal fun Message(label: String) = Text(label, Modifier.padding(PiSpacing.pageHorizontal), style = PiType.body, color = PiTheme.palette.muted)

/** What of the changes is shown. The project is chosen for Sessions as well. What needs the owner has a button of its own, so it does not count as narrowed. */
internal fun changesStatus(state: ChangesState): PiPlaceFilter {
    val filter = state.filter
    return PiPlaceFilter(
        "filter-status", listOf(Triple("open", tr("全部", "All"), PiIcons.Layers), Triple("needs", tr("需要你", "Needs you"), PiIcons.Touch), Triple("closed", laneName("closed"), PiIcons.CheckCircle)).map { (scope, title, icon) ->
            PiPlaceChoice(title, filter.scope == scope, "filter-$scope", count = state.needs.takeIf { scope == "needs" }, icon = icon) { state.choose(filter.copy(scope = scope)) }
        }, narrows = filter.scope == "closed", name = tr("状态", "Status"), icon = PiIcons.CheckCircle,
    )
}

/** How many changes need the owner, while any do (openspec coding-pill-bolder). Pressed, only these are shown; once more, all. */
@Composable
private fun NeedsYou(state: ChangesState) {
    val filter = state.filter; val needs = state.needs; val only = filter.scope == "needs"
    if (filter.scope == "closed" || needs == 0 && !only) return
    val does = if (only) tr("显示全部", "Show all") else tr("只显示这些", "Show only these")
    PiChip(
        if (needs == 0) tr("暂时没有需要你的事项", "Nothing needs you") else tr("$needs 项需要你", if (needs == 1) "1 needs you" else "$needs need you"),
        { state.choose(filter.copy(scope = if (only) "open" else "needs")) },
        Modifier.padding(start = PiSpacing.pageHorizontal, top = if (state.search) PiSpacing.inline else PiSpacing.tiny).testTag("changes-needs").semantics { selected = only; stateDescription = does },
        selected = only, leadingIcon = PiIcons.Touch, trailingIcon = if (only) PiIcons.Close else null, waits = true,
    )
}

/** Above the changes: their search, what needs the owner, and why they may be old. Not over one that is open. */
@Composable
internal fun ChangesNotes(state: ChangesState) {
    if (state.legacy) return
    val filter = state.filter
    if (state.search) PiTextField(filter.query, { state.choose(filter.copy(query = it.take(200))) }, Modifier.fillMaxWidth().padding(horizontal = PiSpacing.pageHorizontal), placeholder = tr("搜索变更、问题或构建", "Search changes, issues or builds"))
    NeedsYou(state)
    if (state.stale) PiTextAction(tr("数据可能过期，点按重试", "Couldn’t refresh. Tap to retry"), { state.retry++ }, Modifier.padding(horizontal = PiSpacing.gutter), tone = PiTheme.palette.warning)
}

@Composable
internal fun ChangeLine(state: ChangesState, space: PaddingValues, modifier: Modifier, failed: () -> Unit, actions: BoardActions) {
    val page = state.page
    val top = (space.calculateTopPadding() - PiSpacing.composerGradientFade + 8.dp).coerceAtLeast(0.dp)
    Column(modifier.fillMaxSize().testTag("changes-list").padding(top = top)) {
        if (page == null) {
            if (!state.stale) Message(tr("正在读取项目…", "Reading projects…"))
            return@Column
        }
        if (page.errors.isNotEmpty()) Message(tr("无法读取：", "Unavailable: ") + page.errors.joinToString())
        val stages = ChangeRules.stages(page)
        if (stages.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 36.dp).testTag("empty"), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (state.filter.scope == "needs" && state.filter.query.isBlank()) tr("暂时没有需要你的事项", "Nothing needs you")
                    else tr("没有匹配的变更", "No matching changes"), style = PiType.topBarTitle, color = PiTheme.palette.text)
                PiTextAction(tr("显示所有变更", "Show all changes"), { SessionGroupCollapse.project = null; state.choose(Filter()) }, Modifier.heightIn(min = PiSpacing.tapTarget).testTag("reset"))
            }
        } else key(state.filter) { BoardColumns(state, page, stages, space.calculateBottomPadding(), failed, actions) }
    }
}

@Composable
private fun BoardColumns(state: ChangesState, page: ChangePage, stages: List<String>, bottom: Dp, failed: () -> Unit, actions: BoardActions) {
    val groups = remember(page) { page.items.groupBy { it.lane } }
    val colors = slimGroupColors()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().testTag("board"), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 640.dp
        val hidden = if (wide) ChangeRules.folded(stages, state.folded) else emptySet()
        val visible = stages.size - hidden.size
        val gap = 12.dp
        val room = maxWidth - 28.dp
        val width = when {
            stages.size == 1 -> minOf(470.dp, room)
            wide -> maxOf(178.dp, (room - gap * (stages.size - 1) - 40.dp * hidden.size) / visible)
            maxWidth >= 570.dp -> (room - gap) / 2
            else -> room - 46.dp
        }
        val nav = !wide && stages.size > 1
        val pager = rememberPagerState(stages.indexOf(state.lane).coerceAtLeast(0)) { stages.size }
        LaunchedEffect(pager, stages, nav) {
            if (nav) snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { i ->
                state.lane = stages.getOrNull(i) ?: stages.first()
            }
        }
        val go: (Int) -> Unit = { index -> scope.launch { pager.animateScrollToPage(index) } }
        @Composable fun column(lane: String) {
                val index = stages.indexOf(lane)
                val rows = groups[lane].orEmpty()
                val folded = lane in hidden
                val count = page.counts[lane] ?: rows.size
                val w by animateDpAsState(if (folded) 40.dp else width, PiMotion.tweenStandard(), label = "stage-width")
                val size = BoardSize(width / maxOf(1f, density.fontScale))
                BoardLane(lane, laneName(lane), count, rows.any { it.needsReview }, size, folded, state.lists.getValue(lane),
                    Modifier.width(w).then(if (folded) Modifier.fillMaxHeight() else Modifier), colors.container, colors.border, bottom,
                    toggle = if (wide && (folded || visible > 1)) ({ state.toggle(lane, stages) }) else null,
                    previous = if (nav && index > 0) ({ go(index - 1) }) else null,
                    next = if (nav && index < stages.lastIndex) ({ go(index + 1) }) else null,
                ) {
                    items(rows, key = { it.id }) { c ->
                        BoardTicket(c, size, state, actions, failed)
                    }
                    if (count > rows.size && page.total > page.items.size) item {
                        PiTextAction(tr("加载更多", "Load more"), { state.pages++ }, Modifier.heightIn(min = PiSpacing.tapTarget))
                    }
                }
        }
        if (nav) {
            HorizontalPager(pager, Modifier.fillMaxSize(), pageSize = PageSize.Fixed(width), pageSpacing = gap,
                contentPadding = PaddingValues(horizontal = PiSpacing.pageHorizontal), verticalAlignment = Alignment.Top,
                key = { stages[it] }) { i -> column(stages[i]) }
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = PiSpacing.pageHorizontal),
                horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (lane in stages) key(lane) { column(lane) }
            }
        }
    }
}

@Composable
private fun BoardTicket(c: Change, size: BoardSize, state: ChangesState, actions: BoardActions, failed: () -> Unit) {
    val id = c.id
    val chats = c.chatCount
    val issues = c.issueCount
    BoardPaper(id) {
        BoardTitle(id, size, c.title, c.project, c.branch) { state.open(id) }
        Column(Modifier.fillMaxWidth().padding(horizontal = size.pad)) {
            Row(Modifier.fillMaxWidth().testTag("links-$id"), horizontalArrangement = Arrangement.spacedBy(size.gap)) {
                BoardRecord("sessions-$id", size, tr("$chats 个会话", if (chats == 1) "1 session" else "$chats sessions"),
                    tr("$chats 会话", if (chats == 1) "1 chat" else "$chats chats"), PiIcons.ChatOpen) { state.open(id, "sessions") }
                val beads = tr("$issues 个问题", if (issues == 1) "1 Bead" else "$issues Beads")
                BoardRecord("beads-$id", size, beads, beads, PiIcons.Checklist) { state.open(id, "beads") }
                BoardRecord("spec-$id", size, "OpenSpec", tr("规范", "Spec"), PiIcons.FileText) { state.open(id, "spec") }
            }
            when {
                c.fixing -> BoardAction("state-$id", tr("需要修复", "Fix requested"), icon = PiIcons.Error, warn = true)
                c.tests == "failed" -> BoardAction("state-$id", tr("测试失败", "Tests failed"), icon = PiIcons.Close, warn = true)
                c.lane == "work" && (c.tests == "running" || c.tests == "unknown" && c.stage == "main") ->
                    BoardAction("tests-$id", tr("检查测试结果", "Check tests")) { state.retry++; state.open(id, "delivery") }
                c.lane == "pending" -> PendingAction(c, state, failed)
                c.lane == "closed" -> BoardAction("proof-$id", c.destination(), icon = PiIcons.Check, muted = true) { state.open(id, "delivery") }
                c.lane == "delivered" -> DeliveryAction(c, state, actions, size.compact)
            }
        }
    }
}

@Composable
private fun PendingAction(c: Change, state: ChangesState, failed: () -> Unit) {
    val ready = StudioBuilds.ready.find { it.id == c.ready && it.commits == 0 && it.chat?.workspaceId != null }
    val build = StudioBuilds.line.find { it.id == c.build }
    if (ready != null) {
        val selected = ready.id in StudioBuilds.ticked
        val enabled = !state.unavailable(c) && ready.id !in StudioBuilds.sending
        val label = tr("可以构建", "Ready to build")
        Row(Modifier.fillMaxWidth().testTag("select-${c.id}").piClickable(enabled = enabled) { StudioBuilds.tick(ready.id) },
            verticalAlignment = Alignment.CenterVertically) {
            PiTick(selected, label, { StudioBuilds.tick(ready.id) }, Modifier.testTag(BuildTags.TICK), enabled)
            Text(label, style = PiType.chipLabel, color = PiTheme.palette.accent)
        }
        if (selected) {
            val ids = StudioBuilds.ready.filter { it.project == c.project && it.id in StudioBuilds.ticked &&
                state.page?.items?.any { row -> row.lane == "pending" && row.ready == it.id && !state.unavailable(row) } == true }.map { it.id }.distinct()
            Text(c.project + tr(" · 包括 main 上的所有内容", " · All of main included"), style = PiType.caption, color = PiTheme.palette.muted)
            PiPrimaryButton(if (ids.size == 1) tr("构建这一项", "Build this one") else tr("构建这 ${ids.size} 项", "Build these ${ids.size}"),
                { StudioBuilds.send(ids, failed) }, Modifier.fillMaxWidth().padding(vertical = PiSpacing.gutter).testTag(BuildTags.SEND),
                enabled = enabled && ids.isNotEmpty() && ids.none { it in StudioBuilds.sending }, glow = false)
        }
        return
    }
    val missing = c.required.filterNot { it in c.verified }
    val reason = when {
        build != null -> stateLabel(build.state)
        c.reason != null -> c.reason
        c.failed -> tr("发布失败", "Release failed")
        c.required.isEmpty() -> if (c.skip) tr("正在收尾", "Closing records") else tr("交付目标未知", "Destination unknown")
        missing.isEmpty() -> tr("正在核实交付", "Checking delivery")
        else -> (if (c.required.size > 1) tr("${c.verified.size}/${c.required.size} · ", "${c.verified.size} of ${c.required.size} · ") else "") +
            targetName(missing.first()) + tr(" 待确认", " pending")
    }
    BoardAction("pending-${c.id}", reason, icon = PiIcons.Schedule, warn = c.failed, muted = true) { state.open(c.id, "delivery") }
    if (build != null && build.lacks.isNotEmpty() && !build.merging) {
        val names = build.lacks.joinToString { it.name }
        Text(tr("缺少 $names", "Lacks $names"), style = PiType.caption, color = PiTheme.palette.warning)
        if (build.askable) PiTextAction(if (build.asked) tr("已通知", "Asked") else tr("请会话补上", "Ask this chat to add it"),
            { StudioBuilds.ask(build.id, failed) }, enabled = !state.unavailable(c) && !build.asked && build.id !in StudioBuilds.asking)
    }
}

internal fun Change.destination() = required.joinToString(" + ") { targetName(it) }.ifBlank {
    if (skip) tr("仅需合并", "Main only") else tr("目标未知", "Destination unknown")
}

@Composable
private fun DeliveryAction(c: Change, state: ChangesState, actions: BoardActions, stacked: Boolean) {
    val id = c.id
    val online = !state.unavailable(c)
    when {
        !online || !c.reviewable -> BoardAction("state-$id", tr("需重新核实交付", "Recheck delivery"), warn = true) { state.retry++ }
        c.checks > 0 && c.needsReview -> {
            val open = id in state.expanded
            BoardAction("signoff-$id", tr("验收", "Sign off"), c.destination(), expanded = open) { state.expand(id) }
            androidx.compose.animation.AnimatedVisibility(open, enter = PiMotion.expandFold(), exit = PiMotion.collapseFold()) {
                InlineChecks(c, state, actions, stacked)
            }
        }
        c.sending -> BoardAction("state-$id", tr("已发送 · 等待收尾", "Sent · waiting for closure"), icon = PiIcons.Schedule, muted = true)
        c.needsReview -> {
            if (c.asking || state.pending[id] == true) BoardAction("asked-$id", tr("已询问会话 · 清单会出现在这里", "Asked its chat · the checklist comes here"), icon = PiIcons.Schedule, muted = true)
            else BoardAction("request-$id", tr("获取清单", "Get checklist")) { actions.request(id) }
            val notice = state.notices[id] ?: if (c.askFailed && !c.asking && state.pending[id] != true) tr("无法联系会话，请重试", "Couldn’t reach its chat. Try again.") else null
            notice?.let { Text(it, Modifier.padding(bottom = PiSpacing.inner), style = PiType.caption, color = PiTheme.palette.muted) }
        }
        "check" in c.left -> BoardAction("state-$id", tr("等待验收清单", "Waiting for checklist"), muted = true)
        else -> BoardAction("state-$id", tr("已核实 · 正在收尾", "Verified · closing records"), icon = PiIcons.Check, muted = true)
    }
}

@Composable
private fun InlineChecks(c: Change, state: ChangesState, actions: BoardActions, stacked: Boolean) {
    var detail by remember(c.id) { mutableStateOf<ChangeDetail?>(null) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(c.id, state.page?.revision, state.retry) {
        val reply = withContext(Dispatchers.IO) { runCatching { actions.detail(c.id) } }
        error = reply.isFailure
        detail = reply.getOrNull()
    }
    val data = detail
    Column(Modifier.fillMaxWidth().testTag("review-${c.id}").padding(bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(PiSpacing.gutter)) {
        when {
            error -> PiTextAction(tr("无法读取清单，点按重试", "Checklist unavailable. Retry"), { state.retry++ })
            data == null -> Message(tr("正在读取清单…", "Reading checklist…"))
            !data.item.reviewable || data.item.requests.none { it.check != null } -> PiTextAction(tr("清单已变化，刷新", "Checklist changed. Refresh"), { state.retry++ })
            else -> for (list in Checks.of(data.item.requests)) key(list.draft) {
                val chat = data.chats.find { it.file == list.file && it.workspaceId != "unavailable" }
                SignOffHere(list, chat != null, !state.unavailable(data.item), state.pending[list.draft] == true,
                    state.notices[list.draft], { marks, summary -> actions.answer(c.id, list, marks, summary) }, null,
                    inline = true, stacked = stacked, destination = list.release ?: c.destination(), chatName = chat?.row()?.displayName)
            }
        }
    }
}

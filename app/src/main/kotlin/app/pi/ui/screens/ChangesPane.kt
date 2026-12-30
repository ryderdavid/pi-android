package app.pi.ui.screens

import app.pi.ui.theme.PiSpacing
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.PiLocale
import app.pi.i18n.tr
import app.pi.protocol.Notice
import app.pi.remote.StudioApi
import app.pi.studio.agent.StudioPlace
import app.pi.studio.agent.StudioPlaces
import app.pi.studio.bench.BenchBar
import app.pi.studio.bench.SpecChat
import app.pi.studio.builds.*
import app.pi.studio.changes.*
import app.pi.studio.chat.openFreshStudioSession
import app.pi.studio.chat.openSessionRow
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.*
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiTwoPane
import java.io.File
import java.text.DateFormat
import java.util.Date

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
    PiTwoPane(showDetail = state.selected != null, list = { modifier ->
        ChangeLine(state, space, modifier, ::failed, ::draft)
    }, detail = { modifier ->
        state.selected?.let { id -> key(id) { ChangeDetailPane(api, id, state, space, modifier, ::open, ::draft) } }
            ?: Box(Modifier.padding(space)) { Message(tr("选择变更查看详情", "Choose a change to see its progress")) }
    })
}

internal fun stageName(stage: String): String = when (stage) {
    "planned" -> tr("已规划", "Planned")
    "work" -> tr("进行中", "In work")
    "main" -> tr("已合并到 main", "On main")
    "queue" -> tr("构建队列", "Build queue")
    "built" -> tr("已构建", "Built")
    "installed" -> tr("已安装", "Installed")
    "closed" -> tr("已关闭", "Closed")
    "review" -> tr("待核实关闭", "Check before closing")
    "quiet" -> tr("两周无动态", "Quiet for two weeks")
    else -> tr("状态未知", "Status unknown")
}

/** The name of a stage: as large as a row, not as a section, because there are many. */
private val StageTitle @Composable get() = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold)

@Composable
internal fun Message(label: String) = Text(label, Modifier.padding(PiSpacing.pageHorizontal), style = PiType.body, color = PiTheme.palette.muted)

/** Above the changes: what is shown, and why it may be old. Not over one that is open. */
@Composable
internal fun ChangesFilters(state: ChangesState) {
    if (state.legacy) return
    val filter = state.filter
    var projects by remember { mutableStateOf(false) }
    PiFilterRow {
        for ((scope, title) in listOf("open" to tr("未关闭", "Open"), "needs" to tr("需要你", "Needs you"), "closed" to stageName("closed"))) {
            val n = state.page?.needs
            PiChip(if (scope == "needs" && n != null) "$title  $n" else title, { state.choose(filter.copy(scope = scope)) }, Modifier.testTag("changes-$scope"), selected = filter.scope == scope)
        }
        PiChip(filter.project.ifEmpty { tr("所有项目", "All projects") }, { projects = true }, Modifier.testTag("changes-project"), leadingIcon = PiIcons.FolderOpen, trailingIcon = PiIcons.ChevronDown)
    }
    if (projects) PiSheet(onDismiss = { projects = false }) {
        LazyColumn {
            items(listOf("") + state.page?.projects.orEmpty()) { name ->
                PiTextAction(name.ifEmpty { tr("所有项目", "All projects") }, { state.choose(filter.copy(project = name)); projects = false }, Modifier.fillMaxWidth().heightIn(min = PiSpacing.tapTarget))
            }
        }
    }
    if (state.search) PiTextField(filter.query, { state.choose(filter.copy(query = it.take(200))) }, Modifier.fillMaxWidth().padding(horizontal = PiSpacing.pageHorizontal), placeholder = tr("搜索变更、问题或构建", "Search changes, issues or builds"))
    if (state.stale) PiTextAction(tr("数据可能过期，点按重试", "Couldn’t refresh. Tap to retry"), { state.retry++ }, Modifier.padding(horizontal = PiSpacing.gutter), tone = PiTheme.palette.warning)
}

@Composable
internal fun ChangeLine(state: ChangesState, space: PaddingValues, modifier: Modifier, failed: () -> Unit, draft: (String, String) -> Unit) {
    val page = state.page
    val filter = state.filter
    Box(modifier.testTag("changes-list")) {
        if (page == null) { if (!state.stale) Box(Modifier.padding(space)) { Message(tr("正在读取项目…", "Reading projects…")) }; return@Box }
        val groups = page.items.groupBy { ChangeRules.group(it, filter) }
        val closed = filter.scope == "closed"
        LazyColumn(Modifier.fillMaxSize(), state = state.scroll, contentPadding = PaddingValues(start = PiSpacing.pageHorizontal, end = PiSpacing.pageHorizontal, top = space.calculateTopPadding(), bottom = space.calculateBottomPadding() + 20.dp)) {
            if (!closed && page.closedToday > 0) item {
                // The first stop of the same line. It ends here when nothing is open.
                Row(
                    Modifier.fillMaxWidth().testTag("changes-closed-today").let { if (groups.isEmpty()) it else it.piLineBelow(false, centered = true, start = true) }
                        .heightIn(min = PiSpacing.tapTarget).piClickable { state.choose(filter.copy(scope = "closed")) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
                ) {
                    PiLineStart()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                        Text(stageName("closed"), style = StageTitle, color = PiTheme.palette.muted)
                        Text(tr("今天 ${page.closedToday} 项", "${page.closedToday} today"), style = PiType.caption, color = PiTheme.palette.muted)
                    }
                }
            }
            if (page.errors.isNotEmpty()) item { Message(tr("无法读取：", "Unavailable: ") + page.errors.joinToString()) }
            if (page.total == 0) item {
                Message(if (filter.scope == "needs") tr("暂时没有需要你的事项", "Nothing needs you") else tr("没有匹配的变更", "No matching changes"))
                PiTextAction(tr("查看所有未关闭的变更", "Show all open changes"), { state.choose(Filter()) })
            }
            if (closed) {
                val date = DateFormat.getDateInstance(DateFormat.MEDIUM)
                page.items.groupBy { date.format(Date(it.archived ?: it.at)) }.forEach { (day, changes) ->
                    item { Message(day) }
                    items(changes, key = { it.id }) { c -> ChangeRow(c, state, PiCardGroupPosition.Single, failed) }
                }
            } else groups.entries.forEachIndexed { index, (name, rows) ->
                val folded = name == "quiet" || name == "review"
                val expanded = name in state.expanded
                val preview = if (name == "installed") 2 else 5
                val important = rows.indexOfLast { it.build != null || it.ready != null || it.needs > 0 } + 1
                val limit = if (expanded) rows.size else if (folded) 0 else maxOf(preview, important)
                val visible = rows.take(limit)
                val count = page.counts[name] ?: rows.size
                val more = rows.size > visible.size
                val active = rows.any { it.needs > 0 }
                val waiting = visible.filterNot(state::unavailable).mapNotNull { c -> StudioBuilds.ready.find { it.id == c.ready && it.commits == 0 && it.chat?.workspaceId != null } }
                val picked = waiting.filter { it.id in StudioBuilds.ticked }.groupBy { it.project }
                item(key = "stage-$name") {
                    Row(Modifier.fillMaxWidth().let { if (index < groups.size - 1) it.piLineBelow(false, centered = true) else it }.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
                        PiLineStop(if (active) PiStopState.ActiveCount else PiStopState.Waiting, count, Modifier.padding(top = 11.dp).testTag("stage-stop-$name"))
                        Column(Modifier.weight(1f)) {
                            Row(Modifier.fillMaxWidth().heightIn(min = PiSpacing.tapTarget).piClickable { state.expanded = if (expanded) state.expanded - name else state.expanded + name }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                                Text(stageName(name), Modifier.testTag("stage-name-$name"), style = StageTitle, color = PiTheme.palette.text)
                                val hint = when {
                                    name == "installed" && active -> tr("等你确认", "Waiting for you")
                                    name == "main" && waiting.isNotEmpty() -> tr("可以构建", "Ready to build")
                                    folded -> if (expanded) tr("收起", "Show less") else tr("展开", "Show more")
                                    else -> ""
                                }
                                if (hint.isNotEmpty()) Text(hint, style = PiType.caption, color = PiTheme.palette.muted)
                            }
                            Spacer(Modifier.height(5.dp))
                            visible.forEachIndexed { i, c -> key(c.id) { ChangeRow(c, state, PiCardGroupPosition.of(i, visible.size), failed) } }
                            if (more && !folded) PiTextAction(tr("再显示 ${rows.size - limit} 项", "Show ${rows.size - limit} more"), { state.expanded += name }, Modifier.heightIn(min = PiSpacing.tapTarget), leadingIcon = PiIcons.ChevronDown)
                            for ((project, parts) in picked) {
                                val ids = StudioBuilds.ready.map { it.id }.filter { id -> parts.any { it.id == id } }.distinct()
                                val n = ids.size
                                val ahead = StudioBuilds.line.count { it.project == project }
                                Text(tr("$project：包括 main 上的所有内容，前面有 $ahead 个构建", "$project · All of main included · $ahead ahead"), Modifier.padding(vertical = PiSpacing.inline), style = PiType.caption, color = PiTheme.palette.muted)
                                PiPrimaryButton(if (n == 1) tr("构建这一项", "Build this one") else tr("构建这 $n 项", "Build these $n"), { StudioBuilds.send(ids, failed) }, Modifier.testTag(BuildTags.SEND), enabled = !state.stale && ids.none { it in StudioBuilds.sending }, glow = false)
                            }
                            if (expanded && name == "review") rows.groupBy { it.project }.forEach { (project, list) ->
                                PiTextAction(tr("核对 $project", "Review $project"), {
                                    val names = list.joinToString { it.name }
                                    draft(project, tr("核实这些变更能否关闭，列出缺少的证据：$names", "Check which of these changes can be closed and list missing evidence: $names"))
                                }, enabled = list.none(state::unavailable))
                            }
                        }
                    }
                }
            }
            if (page.total > page.items.size) item { PiTextAction(tr("加载更多", "Load more"), { state.pages++ }, Modifier.heightIn(min = PiSpacing.tapTarget)) }
            if (filter.scope == "open" && filter.query.isBlank()) items(StudioBuilds.projects.filter { filter.project.isBlank() || it.project == filter.project }) { p ->
                Message(p.project + " · " + tr("上次构建 ${p.last}", "Last build ${p.last}") + " · " + relativeTime(p.at))
            }
        }
    }
}

@Composable
private fun ChangeRow(c: Change, state: ChangesState, position: PiCardGroupPosition, failed: () -> Unit) {
    val colors = slimGroupColors()
    val palette = PiTheme.palette
    val build = StudioBuilds.line.find { it.id == c.build }
    val ready = StudioBuilds.ready.find { it.id == c.ready && it.commits == 0 && it.chat?.workspaceId != null }
    val caption = when {
        c.fixing -> tr("需要修复", "Needs a fix")
        c.failed -> tr("构建失败", "Build failed")
        c.blocked -> tr("受阻", "Blocked")
        build != null -> listOfNotNull(tr("第 ${(c.order ?: 0) + 1} 个", "#${(c.order ?: 0) + 1}"), if (build.merging) tr("合并中", "Merging") else stateLabel(build.state), build.startedAt?.let { relativeTime(it) }).joinToString(" · ")
        c.stage == "closed" -> tr("已关闭", "Closed")
        c.ahead + c.files > 0 -> tr("未合并 · ${c.ahead} 个提交，${c.files} 个文件", "Not on main · ${c.ahead} commits, ${c.files} files")
        c.stage == "main" -> if (c.ready != null) tr("可以构建", "Ready to build") else tr("已合并", "Merged")
        c.version != null -> tr("构建 ${c.version}", "Build ${c.version}")
        c.stage == "installed" -> tr("已安装", "Installed")
        else -> null
    }
    Row(Modifier.fillMaxWidth().slimGroupSegment(position, if (state.selected == c.id) colors.activeContainer else colors.container, colors.border, colors.divider), verticalAlignment = Alignment.CenterVertically) {
        if (ready != null) PiTick(ready.id in StudioBuilds.ticked, c.title, { StudioBuilds.tick(ready.id) }, Modifier.testTag(BuildTags.TICK), enabled = !state.unavailable(c) && ready.id !in StudioBuilds.sending)
        Column(Modifier.weight(1f).testTag("change-${c.id}").piClickable { state.document = null; state.selected = c.id }.heightIn(min = 52.dp).padding(start = if (ready == null) 13.dp else 0.dp, end = PiSpacing.cardPadding, top = PiSpacing.inner, bottom = PiSpacing.inner)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                Text(c.title, Modifier.weight(1f), style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (c.at > 0) Text(slimAgeLabel(System.currentTimeMillis() - c.at, PiLocale.isZh), style = PiType.caption, color = palette.muted)
            }
            Text(listOfNotNull(c.project, caption).joinToString(" · "), style = PiType.caption, color = palette.muted)
            if (build != null && build.lacks.isEmpty() && (c.order ?: 0) > 0) Text(tr("已包含前面的构建", "Contains the build ahead"), style = PiType.caption, color = palette.muted)
            if (build != null && build.chat == null) Text(tr("在会话外启动", "Started outside a chat"), style = PiType.caption, color = palette.muted)
            if (c.stage == "work" && c.total > 0) Row(Modifier.padding(top = PiSpacing.gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                BenchBar(c.done.toFloat() / c.total, Modifier.weight(1f))
                Text(tr("${c.done}/${c.total} 项", "${c.done} of ${c.total} tasks"), style = PiType.caption, color = palette.text)
            }
            if ("unknown" in c.left) Text(tr("部分数据不可用", "Some records unavailable"), style = PiType.caption, color = palette.warning)
            c.request?.let { Text(it, style = PiType.caption, color = palette.accent, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            if (build != null && build.lacks.isNotEmpty() && !build.merging) {
                val names = build.lacks.joinToString { it.name }
                Text(tr("缺少 $names", "Lacks $names"), style = PiType.caption, color = palette.warning)
                if (build.askable) PiTextAction(if (build.asked) tr("已通知", "Asked") else tr("请会话补上", "Ask this chat to add it"), { StudioBuilds.ask(build.id, failed) }, Modifier.testTag(BuildTags.ASK), enabled = !state.unavailable(c) && !build.asked && build.id !in StudioBuilds.asking)
            }
        }
    }
}

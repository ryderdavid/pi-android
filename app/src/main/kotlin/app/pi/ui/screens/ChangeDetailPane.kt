package app.pi.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.remote.StudioApi
import app.pi.studio.bench.SpecChat
import app.pi.studio.bench.isArchived
import app.pi.studio.changes.*
import app.pi.remote.StudioHttpException
import androidx.compose.runtime.saveable.rememberSaveable
import app.pi.ui.a2ui.SignOffDrafts
import app.pi.ui.a2ui.SignOffItem
import app.pi.ui.a2ui.SignOffItems
import app.pi.ui.a2ui.SignOffMarks
import app.pi.ui.components.*
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonPrimitive
import java.text.DateFormat
import java.util.Date

@Composable
internal fun ChangeDetailPane(api: StudioApi, id: String, state: ChangesState, space: PaddingValues, modifier: Modifier,
    open: (SpecChat, String?) -> Unit, draft: (String, String) -> Unit) {
    var pages by remember { mutableIntStateOf(1) }
    var data by remember { mutableStateOf<ChangeDetail?>(null) }
    var error by remember { mutableStateOf(false) }
    var doc by state::document
    var issues by remember { mutableStateOf(false) }
    var documents by remember { mutableStateOf(false) }
    LaunchedEffect(id, pages, state.page?.revision, state.retry) {
        val response = withContext(Dispatchers.IO) { runCatching { api.detail(id, pages) } }
        error = response.isFailure
        response.getOrNull()?.let { data = it }
    }
    val detail = data
    val c = detail?.item
    if (detail == null || c == null) {
        Box(modifier.padding(space)) {
            if (error) PiTextAction(tr("无法读取变更，点按重试", "Change unavailable. Retry"), { state.retry++ })
            else Message(tr("正在读取变更…", "Reading change…"))
        }
        return
    }
    val enabled = !error && !state.unavailable(c)
    val context = LocalContext.current
    val palette = PiTheme.palette
    val document = doc
    if (document != null) {
        BackHandler { doc = null }
        var body by remember(document) { mutableStateOf<String?>(null) }
        LaunchedEffect(document) {
            body = withContext(Dispatchers.IO) { runCatching { api.changeDocument(id, document)["text"]?.jsonPrimitive?.content }.getOrNull() }
                ?: tr("文档不可用", "Document unavailable")
        }
        LazyColumn(modifier, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = space.calculateTopPadding(), bottom = space.calculateBottomPadding())) {
            item { PiTextAction(document, { doc = null }, leadingIcon = PiIcons.ChevronLeft) }
            item { PiMarkdownText(body ?: tr("加载中…", "Loading…")) }
        }
        return
    }
    LazyColumn(modifier.testTag("change-detail"), contentPadding = PaddingValues(start = 16.dp, top = space.calculateTopPadding(), end = 16.dp, bottom = space.calculateBottomPadding() + 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(c.title, style = PiType.screenTitle, color = palette.text)
            Text(c.project + " · " + (c.branch ?: c.commit?.take(8) ?: c.name), style = PiType.caption, color = palette.muted)
            if (!enabled) PiTextAction(tr("离线或数据不完整，点按重试", "Incomplete or offline. Retry"), { state.retry++ }, tone = palette.warning)
        }
        item {
            fun chat(file: String) = detail.chats.find { it.file == file && it.workspaceId != "unavailable" }
            ChangePath(c, release = {
                for (list in Checks.of(c.requests)) SignOffHere(api, id, list, chat(list.file), online = enabled, onOpen = open, onDone = { state.retry++ })
                if (c.sent.isNotEmpty()) Text(tr("已发送给会话，正在处理 ${c.sent.size} 项", if (c.sent.size == 1) "Your answer was sent. The chat is dealing with it." else "Your answers were sent. The chat is dealing with them."), Modifier.testTag("signoff-sent"), style = PiType.caption, color = palette.muted)
            }) {
                for (r in c.requests.filter { it.check == null }) {
                    val chat = chat(r.file)
                    Text(r.text, style = PiType.body, color = palette.text)
                    if (chat == null) Text(tr("会话不可用或尚未加载", "Chat unavailable or not loaded yet"), style = PiType.caption, color = palette.warning)
                    else PiTextAction(tr("在会话中回答", "Answer in chat"), { open(chat, null) }, enabled = enabled)
                }
            }
        }
        if (c.events.isNotEmpty()) item {
            var expanded by remember { mutableStateOf(false) }
            DetailLink(PiIcons.History, tr("发布记录", "Release history"), releaseLabel(c.events.last()), true) { expanded = !expanded }
            if (expanded) c.events.asReversed().forEach { event -> Message(releaseLabel(event) + " · " + event.commit.take(8)) }
        }
        item {
            DetailLink(PiIcons.FileText, tr("变更文档", "Change document"), if (c.docs.isEmpty()) tr("未关联文档", "No linked document") else tr("提案、设计与任务", "Proposal, design and tasks"), c.docs.isNotEmpty()) { documents = !documents }
            if (documents) c.docs.sorted().forEach { file -> PiTextAction(file, { doc = file }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) }
        }
        item {
            val issueSummary = when {
                "unknown" in c.left -> tr("数据不完整", "Incomplete records")
                c.issues.isEmpty() -> tr("无关联问题", "No linked issues")
                else -> tr("共 ${c.issues.size} 个，${c.open} 个未关闭", "${c.open} open of ${c.issues.size}")
            }
            DetailLink(PiIcons.Checklist, tr("Beads 问题", "Beads issues"), issueSummary, c.issues.isNotEmpty()) { issues = !issues }
        }
        if (issues) items(c.issues, key = { "issue-${it.id}" }) { issue ->
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PiIdTag(issue.id, busy = issue.status == "in_progress", done = issue.status == "closed")
                Column { Text(issue.title, style = PiType.body, color = palette.text); Text(issue.status, style = PiType.caption, color = palette.muted) }
            }
        }
        item { Text(tr("相关会话 · ${c.chatCount}", "Chats · ${c.chatCount}"), style = PiType.sectionTitle, color = palette.text) }
        items(detail.chats, key = { "chat-${it.key}" }) { chat ->
            val available = chat.workspaceId != "unavailable"
            val note = when {
                !available -> tr("文件夹不可用", "Folder unavailable")
                isArchived(chat) -> tr("已归档", "Archived")
                else -> tr("最近参与", "Worked on this")
            }
            DetailLink(PiIcons.ChatOpen, chat.row().displayName, "$note · ${relativeTime(chat.workedAt)}", available && enabled, Modifier.testTag("linked-${chat.key}")) { open(chat, null) }
        }
        if (detail.chats.size < c.chatCount) item { PiTextAction(tr("更早的会话", "Older chats"), { pages++ }) }
        item {
            DetailLink(PiIcons.ChatNew, tr("新建相关会话", "New chat about this change"), tr("先起草，不发送", "Start with an unsent draft"), enabled) {
                draft(c.project, tr("查看 ${c.project} 的变更 ${c.name}（${c.title}），核对文档和进度。", "Review the document and progress of ${c.name} (${c.title}) in ${c.project}."))
            }
        }
    }
}

/**
 * The checklist of a change, answered where it is (openspec answer-checks-in-changes): "Sign off" unfolds it, a problem opens
 * a text field, and one button sends it all to the chat that asked. A mark alone sends nothing.
 */
@Composable
internal fun SignOffHere(
    list: Checks, reachable: Boolean, online: Boolean, sending: Boolean, note: String?, onSend: (SignOffMarks, String) -> Unit, onOpen: (() -> Unit)?,
) {
    val context = LocalContext.current
    val palette = PiTheme.palette
    val ids = list.items.map { it.check!! }
    val all = remember(list.draft, SignOffDrafts.revision) { SignOffDrafts.read(context, list.draft) }
    val marks = all.within(ids)
    // What was begun is not hidden again.
    var unfolded by rememberSaveable(list.draft) { mutableStateOf(marks.works.isNotEmpty() || marks.problems.isNotEmpty()) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Unfolded, a single item says it itself.
        if (!unfolded || ids.size > 1) Text(
            if (ids.size == 1) list.items.first().text else tr("${ids.size} 项等你试用", "${ids.size} things to try"),
            style = PiType.body, color = palette.text,
        )
        if (!unfolded) PiPrimaryButton(tr("验收", "Sign off"), { unfolded = true }, Modifier.testTag("signoff-open"), compact = true)
        else {
            SignOffItems(list.items.map { SignOffItem(it.check!!, it.text, it.advice) }, marks, all, { SignOffDrafts.write(context, list.draft, it) }, editable = !sending)
            val works = marks.works.size
            val problems = marks.problems.size
            val action = SignOffMarks.button(works, problems, ids.size)
            PiPrimaryButton(
                if (sending) tr("正在发送…", "Sending…") else action ?: tr("至少回答一项", "Answer at least one"),
                { onSend(marks, SignOffMarks.summary(works, problems, ids.size)) },
                Modifier.fillMaxWidth().testTag("signoff-send"), enabled = action != null && reachable && online && !sending,
            )
            Text(
                note ?: when {
                    !reachable -> tr("会话不可用或尚未加载", "Chat unavailable or not loaded yet")
                    !online -> tr("无法连接电脑。", "Couldn't reach your computer.")
                    else -> tr("发送给负责的会话，由它收尾或修复。", "Goes to the chat that did the work. It closes or fixes it.")
                },
                style = PiType.caption, color = if (note != null || !reachable || !online) palette.warning else palette.muted,
            )
            if (onOpen != null) PiTextAction(tr("在会话中打开", "Open in chat"), onOpen)
        }
    }
}

@Composable
private fun SignOffHere(api: StudioApi, id: String, list: Checks, chat: SpecChat?, online: Boolean, onOpen: (SpecChat, String?) -> Unit, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var sending by remember(list.draft) { mutableStateOf(false) }
    var note by remember(list.draft, list.items) { mutableStateOf<String?>(null) }
    SignOffHere(list, chat != null, online, sending, note, onSend = { marks, summary ->
        sending = true; note = null
        scope.launch {
            val failure = withContext(Dispatchers.IO) { runCatching { api.answerChange(id, list.answer(marks, summary)) } }.exceptionOrNull()
            sending = false
            note = when {
                failure == null -> null
                (failure as? StudioHttpException)?.status == 409 -> tr("清单已有变化，请再看一下。", "The checklist has changed. Please look again.")
                (failure as? StudioHttpException)?.status == 404 -> tr("你的 Mac 需要更新，才能在这里回答。", "Your Mac needs an update before you can answer here.")
                else -> tr("未能发送，你的回答已保留。", "Couldn't send it. Your answers are kept.")
            }
            onDone()
        }
    }, onOpen = chat?.let { { onOpen(it, list.surface) } })
}

internal fun Checks.answer(marks: SignOffMarks, summary: String) = buildJsonObject {
    put("file", file)
    surface?.let { put("surface", it) }
    put("works", JsonArray(items.mapNotNull { it.check }.filter { it in marks.works }.map(::JsonPrimitive)))
    put("problems", JsonArray(items.mapNotNull { it.check }.filter { it in marks.problems }.map { buildJsonObject { put("id", it); put("note", marks.notes[it].orEmpty().trim()) } }))
    put("summary", summary)
}

private fun stamp(time: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time))
private fun targetName(target: String) = when (target) {
    "phone" -> tr("手机", "Phone")
    "daemon" -> tr("Mac 服务", "Mac service")
    "direct" -> tr("已启用", "Activation")
    "build" -> tr("构建", "Build")
    else -> target
}
private fun releaseLabel(e: Event) = listOfNotNull(targetName(e.target), e.label, if (e.failed) tr("失败", "Failed") else null, stamp(e.at)).joinToString(" · ")

@Composable
private fun DetailLink(icon: ImageVector, title: String, note: String, enabled: Boolean, modifier: Modifier = Modifier, action: () -> Unit) {
    val p = PiTheme.palette
    PiCardGroupRow(PiCardGroupPosition.Single, modifier = modifier, onClick = if (enabled) action else null, lightweight = true, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PiIcon(icon, tint = p.muted)
            Column(Modifier.weight(1f)) {
                Text(title, style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = p.text)
                Text(note, style = PiType.caption, color = p.muted)
            }
            if (enabled) PiIcon(PiIcons.ChevronRight, size = PiIconSize.Inline, tint = p.muted)
        }
    }
}

@Composable
internal fun ChangePath(c: Change, release: @Composable ColumnScope.() -> Unit = {}, actions: @Composable ColumnScope.() -> Unit) {
    val p = PiTheme.palette
    val noBuild = c.skip || (c.required.isNotEmpty() && c.required.all { it == "direct" || it == "daemon" })
    val stops = listOf("planned", "work", "main", "built", "installed", "closed").filterNot {
        (it == "built" && noBuild && !c.built && c.ready == null && c.build == null) || (it == "installed" && c.skip)
    }
    val current = stops.indexOf(c.stage)
    PiCardGroupRow(PiCardGroupPosition.Single, lightweight = true, contentPadding = PaddingValues(14.dp)) {
        stops.forEachIndexed { i, stage ->
            val reached = when (stage) {
                "main" -> c.landed != null || c.stage == "main"
                "built" -> c.built
                "installed" -> c.installed
                "closed" -> c.stage == "closed"
                "planned" -> c.planned != null || c.docs.isNotEmpty()
                else -> i < current
            }
            val node = when {
                i == current && stage != "closed" -> PiStopState.Now
                reached -> PiStopState.Complete
                else -> PiStopState.Waiting
            }
            val note = when (stage) {
                "planned" -> c.planned?.let(::stamp) ?: if (c.docs.isEmpty()) tr("未找到计划", "No plan on record") else null
                "work" -> if (c.total > 0) tr("完成 ${c.done}/${c.total} 项", "${c.done} of ${c.total} tasks done") else c.branch
                "main" -> c.landed?.let { stamp(it) + " · " + c.commit.orEmpty().take(8) } ?: c.branch
                "built" -> when {
                    c.queue != null -> tr("构建队列第 ${(c.order ?: 0) + 1} 位", "In line · #${(c.order ?: 0) + 1}")
                    c.failed -> tr("构建失败", "Build failed")
                    c.version != null -> listOfNotNull(tr("构建 ${c.version}", "Build ${c.version}"), c.events.findLast { it.target == "build" && !it.failed }?.let { stamp(it.at) }).joinToString(" · ")
                    c.ready != null -> tr("可以构建", "Ready to build")
                    else -> tr("未确认", "Not confirmed")
                }
                "installed" -> when {
                    c.required.isEmpty() -> tr("安装情况未知", "Installation unknown")
                    else -> c.required.joinToString("\n") { target ->
                        val event = c.events.lastOrNull { target in c.verified && !it.failed && it.target == target }
                        targetName(target) + " · " + (event?.let { it.label + " · " + stamp(it.at) } ?: tr("未确认", "Not confirmed"))
                    }
                }
                else -> c.left.joinToString("\n") { missing -> when (missing) {
                    "tasks" -> tr("仍有未完成的任务", "Tasks outstanding")
                    "issues" -> tr("${c.open} 个问题未关闭", "Open issues: ${c.open}")
                    "delivery" -> tr("尚未验证交付", "Delivery not verified")
                    "check" -> tr("尚未确认验收", "Sign-off not confirmed")
                    "archive" -> tr("文档未归档", "Plan not archived")
                    "push" -> tr("归档尚未在 main 上确认", "Archive not verified on main")
                    else -> tr("数据不完整", "Incomplete records")
                } }.ifBlank { c.archived?.let(::stamp).orEmpty() }
            }
            Row(Modifier.fillMaxWidth().let { if (i < stops.lastIndex) it.piLineBelow(false) else it }.padding(bottom = if (i == stops.lastIndex) 0.dp else 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PiLineStop(node, 0)
                Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(if (stage == "built") tr("已构建", "Built") else stageName(stage), style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = if (node == PiStopState.Waiting) p.muted else p.text)
                    if (!note.isNullOrBlank()) Text(note, style = PiType.caption, color = p.muted)
                    if (i == current) actions()
                    // Older Macs can include a checklist with an unverified request.
                    if (stage == "installed" && c.installed && c.stage != "closed" && c.ready == null && c.build == null &&
                        c.files == 0 && c.ahead == 0 && "tasks" !in c.left && "delivery" !in c.left) release()
                }
            }
        }
    }
}

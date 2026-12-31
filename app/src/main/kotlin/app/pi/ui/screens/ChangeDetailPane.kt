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
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.remote.StudioApi
import app.pi.studio.bench.SpecChat
import app.pi.studio.bench.isArchived
import app.pi.studio.changes.*
import androidx.compose.runtime.saveable.rememberSaveable
import app.pi.ui.a2ui.SignOffDrafts
import app.pi.ui.a2ui.SignOffItem
import app.pi.ui.a2ui.SignOffItems
import app.pi.ui.a2ui.SignOffMarks
import app.pi.ui.components.*
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.Dispatchers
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
    val section = state.section
    var issues by remember { mutableStateOf(section == "beads") }
    var documents by remember { mutableStateOf(section == "spec") }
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        val label = when (section) {
            "sessions" -> tr("相关会话", "Sessions")
            "spec" -> "OpenSpec"
            "beads" -> tr("Beads 问题", "Beads")
            "delivery" -> tr("部署", "Deployment")
            else -> c.title
        }
        Text(label, Modifier.weight(1f), style = PiType.sectionTitle, color = palette.text)
        Box(Modifier.size(48.dp).testTag("close-sheet").piClickable { state.back() }, contentAlignment = Alignment.Center) {
            PiIcon(PiIcons.Close, tint = palette.muted, contentDescription = tr("关闭", "Close"))
        }
    }
    LazyColumn(modifier.testTag("change-detail"), contentPadding = PaddingValues(start = 16.dp, top = space.calculateTopPadding(), end = 16.dp, bottom = space.calculateBottomPadding() + 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(if (section == null) c.project + " · " + (c.branch ?: c.commit?.take(8) ?: c.name) else c.title, style = PiType.caption, color = palette.muted)
            if (!enabled) PiTextAction(tr("离线或数据不完整，点按重试", "Incomplete or offline. Retry"), { state.retry++ }, tone = palette.warning)
        }
        if (section == "delivery") item { DeploymentEvidence(c) }
        if (section == null) item {
            fun chat(file: String) = detail.chats.find { it.file == file && it.workspaceId != "unavailable" }
            ChangePath(c, release = {
                if (c.needsReview) PiTextAction(tr("在看板验收", "Sign off on the board"), {
                    state.expanded += id
                    state.back()
                })
            }) {
                for (r in c.requests.filter { it.check == null }) {
                    val chat = chat(r.file)
                    Text(r.text, style = PiType.body, color = palette.text)
                    if (chat == null) Text(tr("会话不可用或尚未加载", "Chat unavailable or not loaded yet"), style = PiType.caption, color = palette.warning)
                    else PiTextAction(tr("在会话中回答", "Answer in chat"), { open(chat, null) }, enabled = enabled)
                }
            }
        }
        if (section == null && c.events.isNotEmpty()) item {
            var expanded by remember { mutableStateOf(false) }
            DetailLink(PiIcons.History, tr("发布记录", "Release history"), releaseLabel(c.events.last()), true) { expanded = !expanded }
            if (expanded) c.events.asReversed().forEach { event -> Message(releaseLabel(event) + " · " + event.commit.take(8)) }
        }
        if (section == null || section == "spec") item {
            DetailLink(PiIcons.FileText, tr("变更文档", "Change document"), if (c.docs.isEmpty()) tr("未关联文档", "No linked document") else tr("提案、设计与任务", "Proposal, design and tasks"), c.docs.isNotEmpty()) { documents = !documents }
            if (documents) c.docs.sorted().forEach { file -> PiTextAction(file, { doc = file }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) }
        }
        if (section == null || section == "beads") item {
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
        if (section == null || section == "sessions") {
            if (section == null || c.chatCount == 0) item {
                Text(tr("相关会话 · ${c.chatCount}", "Sessions · ${c.chatCount}"), style = PiType.sectionTitle, color = palette.text)
            }
            items(detail.chats, key = { "chat-${it.key}" }) { chat ->
                val available = chat.workspaceId != "unavailable"
                val note = when {
                    !available -> tr("文件夹不可用", "Folder unavailable")
                    isArchived(chat) -> tr("已归档", "Archived")
                    chat == detail.chats.firstOrNull() && chat.current -> tr("主要会话", "Main session")
                    else -> tr("相关会话", "Linked session")
                }
                RecordEntry(PiIcons.ChatOpen, chat.row().displayName, note, Modifier.testTag("linked-${chat.key}"),
                    click = if (available && enabled) ({ open(chat, null) }) else null)
            }
            if (detail.chats.size < c.chatCount) item { PiTextAction(tr("更早的会话", "Older chats"), { pages++ }) }
        }
        if (section == null) item {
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
    inline: Boolean = false, stacked: Boolean = false, destination: String = "", chatName: String? = null,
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
        if (inline) {
            val n = marks.works.size + marks.problems.size
            Text(destination + tr(" · 已回答 $n/${ids.size}", " · $n of ${ids.size} answered"),
                Modifier.padding(bottom = PiSpacing.tiny), style = BoardReview.caption, color = palette.muted)
        } else if (!unfolded || ids.size > 1) Text(
            if (ids.size == 1) list.items.first().text else tr("${ids.size} 项等你试用", "${ids.size} things to try"),
            style = PiType.body, color = palette.text,
        )
        if (!inline && !unfolded) PiPrimaryButton(tr("验收", "Sign off"), { unfolded = true }, Modifier.testTag("signoff-open"), compact = true)
        else {
            SignOffItems(list.items.map { SignOffItem(it.check!!, it.text, it.advice) }, marks, all, { SignOffDrafts.write(context, list.draft, it) }, editable = !sending,
                stacked = stacked || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f, inBoard = inline)
            val works = marks.works.size
            val problems = marks.problems.size
            val action = SignOffMarks.button(works, problems, ids.size)
            PiPrimaryButton(
                if (sending) tr("正在发送…", "Sending…") else action ?: tr("至少回答一项", "Answer at least one"),
                { onSend(marks, SignOffMarks.summary(works, problems, ids.size)) },
                Modifier.fillMaxWidth().then(if (inline) Modifier.padding(vertical = BoardReview.buttonGap)
                    .heightIn(min = PiSpacing.tapTarget) else Modifier).testTag("signoff-send"),
                enabled = action != null && reachable && online && !sending, glossy = inline,
            )
            Text(
                note ?: when {
                    !reachable -> tr("会话不可用或尚未加载", "Chat unavailable or not loaded yet")
                    !online -> tr("无法连接电脑。", "Couldn't reach your computer.")
                    inline && chatName != null -> tr("发送给“$chatName”。未回答项保持开放。", "Goes to “$chatName”. Unmarked items stay open.")
                    else -> tr("发送给负责的会话，由它收尾或修复。", "Goes to the chat that did the work. It closes or fixes it.")
                },
                style = if (inline) BoardReview.caption else PiType.caption, color = if (note != null || !reachable || !online) palette.warning else palette.muted,
            )
            if (onOpen != null) PiTextAction(tr("在会话中打开", "Open in chat"), onOpen)
        }
    }
}

internal fun Checks.answer(marks: SignOffMarks, summary: String) = buildJsonObject {
    put("board", true)
    put("file", file)
    surface?.let { put("surface", it) }
    put("works", JsonArray(items.mapNotNull { it.check }.filter { it in marks.works }.map(::JsonPrimitive)))
    put("problems", JsonArray(items.mapNotNull { it.check }.filter { it in marks.problems }.map { buildJsonObject { put("id", it); put("note", marks.notes[it].orEmpty().trim()) } }))
    put("summary", summary)
}

private fun stamp(time: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time))
internal fun targetName(target: String) = when (target) {
    "phone" -> tr("手机", "Phone")
    "daemon" -> tr("Mac 服务", "Mac service")
    "direct" -> tr("已启用", "Activation")
    "build" -> tr("构建", "Build")
    "tests" -> tr("测试", "Tests")
    "none" -> tr("无需发布", "No release required")
    else -> target.removePrefix("destination:")
}
private fun releaseLabel(e: Event) = listOfNotNull(targetName(e.target), e.label, when {
    e.observation == "rolled-back" -> tr("已回滚", "Rolled back")
    e.observation == "verified" -> tr("已核实", "Verified")
    e.failed -> tr("失败", "Failed")
    e.observation != null -> tr("未核实", "Unverified")
    else -> null
}, stamp(e.at)).joinToString(" · ")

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
private fun RecordEntry(icon: ImageVector, title: String, note: String, modifier: Modifier = Modifier,
    complete: Boolean = false, click: (() -> Unit)? = null) {
    val p = PiTheme.palette
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp)
        .then(if (click == null) Modifier else Modifier.piClickable(onClick = click)).padding(vertical = app.pi.ui.theme.PiSpacing.inner),
        horizontalArrangement = Arrangement.spacedBy(app.pi.ui.theme.PiSpacing.cardPadding), verticalAlignment = Alignment.CenterVertically) {
        PiIcon(icon, tint = if (complete) p.accent else p.muted, size = PiIconSize.Inline)
        Column(Modifier.weight(1f)) {
            Text(title, style = PiType.body.copy(fontWeight = FontWeight.Medium), color = p.text)
            Text(note, style = PiType.caption, color = p.muted)
        }
        if (click != null) PiIcon(PiIcons.ChevronRight, tint = p.muted, size = PiIconSize.Inline)
    }
}

@Composable
private fun DeploymentEvidence(c: Change) {
    val p = PiTheme.palette
    val verified = c.verified.size
    val heading = when {
        c.lane == "work" -> laneName("work")
        c.installed -> tr("已验证部署", "Deployment verified")
        c.required.isEmpty() -> c.destination()
        verified > 0 -> tr("已验证 $verified/${c.required.size} 个目标", "$verified of ${c.required.size} destinations verified")
        else -> tr("部署尚未核实", "Deployment unverified")
    }
    Text(heading, style = PiType.rowTitle, color = p.text)
    if (c.lane != "work") c.required.forEachIndexed { i, t ->
        val ok = t in c.verified
        val event = c.events.lastOrNull { it.target == t }
        val title = listOfNotNull(targetName(t), event?.expected).joinToString(" · ")
        val note = when {
            event == null -> tr("未确认", "Not confirmed")
            event.observation == "rolled-back" -> tr("已回滚", "Rolled back") + " · " + event.label
            else -> event.label
        }
        RecordEntry(if (ok) PiIcons.Check else PiIcons.Schedule, title, note, Modifier.testTag("target-${c.id}$i"), complete = ok)
    }
    val follow = when {
        c.fixing -> tr("已要求修复，修复后需要重新测试和部署。", "Fix requested. The update must pass tests and be deployed again.")
        c.tests == "failed" -> tr("测试失败，等待修复。", "Tests failed. Waiting for a fix.")
        c.tests == "running" -> tr("已合并，测试仍在运行。", "Landed. Tests are still running.")
        c.lane == "work" -> tr("此变更尚未确认通过测试。", "No passing test result for the landed change.")
        c.lane == "closed" && c.noCheck -> tr("无需验收。自动检查通过，变更已关闭。", "No sign-off required. The automated checks passed and the change was closed.")
        c.lane == "closed" -> tr("已验收。", "Signed off.")
        c.needsReview -> tr("在看板上验收。", "Ready for your sign-off on the card.")
        else -> c.follow ?: c.reason
    }
    if (!follow.isNullOrBlank()) Text(follow, Modifier.padding(vertical = app.pi.ui.theme.PiSpacing.cardPadding), style = PiType.body, color = p.muted)
}

@Composable
internal fun ChangePath(c: Change, release: @Composable ColumnScope.() -> Unit = {}, actions: @Composable ColumnScope.() -> Unit) {
    val p = PiTheme.palette
    val current = ChangeRules.lanes.indexOf(c.lane).coerceAtLeast(0)
    PiCardGroupRow(PiCardGroupPosition.Single, lightweight = true, contentPadding = PaddingValues(14.dp)) {
        ChangeRules.lanes.forEachIndexed { i, lane ->
            val node = when {
                i == current && lane != "closed" -> PiStopState.Now
                i <= current -> PiStopState.Complete
                else -> PiStopState.Waiting
            }
            val note = when (lane) {
                "work" -> if (c.total > 0) tr("完成 ${c.done}/${c.total} 项", "${c.done} of ${c.total} tasks done") else c.branch
                "pending" -> listOfNotNull(c.landed?.let(::stamp), c.commit?.take(8), when (c.tests) {
                    "failed" -> tr("测试失败", "Tests failed")
                    "passed" -> tr("测试通过", "Tests passed")
                    else -> tr("测试未确认", "Tests unverified")
                }).joinToString(" · ")
                "delivered" -> c.required.joinToString("\n") { target ->
                    val event = c.events.lastOrNull { it.target == target }
                    val evidence = when {
                        target in c.verified -> event?.let(::releaseLabel) ?: targetName(target) + tr(" · 已核实", " · Verified")
                        event?.observation == "rolled-back" -> releaseLabel(event)
                        else -> targetName(target) + tr(" · 未确认", " · Not confirmed")
                    }
                    evidence
                }.ifBlank { c.destination() }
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
            Row(Modifier.fillMaxWidth().let { if (lane != "closed") it.piLineBelow(false) else it }
                .padding(bottom = if (lane == "closed") 0.dp else 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PiLineStop(node, 0)
                Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(laneName(lane), style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = if (node == PiStopState.Waiting) p.muted else p.text)
                    if (!note.isNullOrBlank()) Text(note, style = PiType.caption, color = p.muted)
                    if (i == current) actions()
                    if (lane == "delivered" && c.reviewable) release()
                }
            }
        }
    }
}

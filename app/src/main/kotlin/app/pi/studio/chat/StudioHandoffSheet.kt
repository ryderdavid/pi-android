package app.pi.studio.chat

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import app.pi.i18n.tr
import app.pi.remote.Workspace
import app.pi.studio.StudioProfile
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiCardGroupMetrics
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIconTile
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSearchField
import app.pi.ui.components.PiSectionHeader
import app.pi.ui.components.PiSegmentedControl
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSheetChromeMetrics
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.genui.GenBlock
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.launch

private enum class HandoffStage { Form, Preview }

/** The first message offered (never sent) in the new Code session. */
internal fun codeStarter(change: String): String =
    "Implement the brief in openspec/changes/$change. Start by reading the proposal and tasks."

private fun handoffError(failure: StudioControlFailure, creating: Boolean): String = when (failure) {
    StudioControlFailure.Busy -> tr("请等当前回答结束后再试。", "Wait for the current answer to finish, then try again.")
    StudioControlFailure.Conflict -> if (creating) {
        tr("预览之后对话或仓库有变化。请重新预览。", "The conversation or the repository changed after the preview. Preview again.")
    } else {
        tr("这个仓库里已有同名的变更或文件夹，或者对话还在回答。换一个变更名称，或稍后再试。",
            "A change or folder with that name already exists, or Chat is still answering. Pick another change name, or wait.")
    }
    StudioControlFailure.Empty -> tr("请先在这段对话里发一条消息。", "Send at least one message in this chat first.")
    StudioControlFailure.Forbidden -> tr("Pi 不能使用电脑上的这个文件夹。", "Pi can’t use that folder on your computer.")
    StudioControlFailure.Missing -> tr("电脑上已找不到这段对话。请重新打开对话再试。", "Your computer no longer has this chat open. Reopen Chat and try again.")
    StudioControlFailure.TooMany -> tr("等待中的预览太多。请十分钟后再试。", "Too many previews are waiting. Try again in ten minutes.")
    StudioControlFailure.Invalid -> tr("请检查仓库和变更名称。", "Check the repository and the change name.")
    StudioControlFailure.Offline -> tr("连不上你的电脑。请检查连接后重试。", "Couldn’t reach your computer. Check the connection and try again.")
}

private fun failureOf(e: Throwable): StudioControlFailure =
    (e as? StudioControlException)?.failure ?: StudioControlFailure.Offline

/**
 * "Start in Code" consent flow (boards `C-Handoff`, `O-Handoff`, contract item 8).
 *
 * Choose a repository and a change name, Preview (asks the Mac what it would create and
 * writes nothing), then Create and open (the only step that writes), which switches the
 * session to the new worktree and offers a starter message in the composer.
 */
@Composable
internal fun StudioHandoffSheet(session: PiSessionViewModel, brief: GenBlock.Brief, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = remember(session) { session.getApplication<android.app.Application>() }

    var profile by remember { mutableStateOf<StudioProfile?>(null) }
    var repos by remember { mutableStateOf<List<Workspace>?>(null) }
    var reposFailed by remember { mutableStateOf(false) }
    var newRepo by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    var change by remember(brief) { mutableStateOf(StudioControlJson.suggestChange(brief.change ?: brief.title)) }
    var stage by remember { mutableStateOf(HandoffStage.Form) }
    var preview by remember { mutableStateOf<HandoffPreview?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(reload) {
        reposFailed = false
        val saved = profile ?: loadStudioProfile(app)
        profile = saved
        if (saved == null) { reposFailed = true; return@LaunchedEffect }
        val loaded = runCatching { StudioControl(saved.api()).repositories() }.getOrNull()
        if (loaded == null) { reposFailed = true; return@LaunchedEffect }
        repos = loaded
        // Preselect the brief's repository once, unless the user already chose.
        if (selected == null && newName.isEmpty()) {
            val wanted = brief.repo?.trim().orEmpty()
            val match = loaded.firstOrNull { it.name.equals(wanted, ignoreCase = true) }
            when {
                match != null -> { newRepo = false; selected = match.name }
                wanted.isNotEmpty() && StudioControlJson.validRepo(wanted) -> { newRepo = true; newName = wanted }
            }
        }
    }

    val repoName = if (newRepo) newName.trim() else selected.orEmpty()
    val repoOk = StudioControlJson.validRepo(repoName) &&
        (!newRepo || repos?.none { it.name.equals(repoName, ignoreCase = true) } != false)
    val changeOk = StudioControlJson.validChange(change)

    fun requestPreview() {
        val saved = profile ?: return
        error = null
        if (session.isTurnRunning()) { error = handoffError(StudioControlFailure.Busy, false); return }
        val source = session.studioTransport()?.takeIf { it.workspace == CHAT_WORKSPACE }?.sessionId
        if (source == null || !StudioControlJson.validChatSession(source)) {
            error = tr("只能从电脑上的对话开始。", "Start in Code works from a Chat on your computer.")
            return
        }
        busy = true
        scope.launch {
            try {
                preview = StudioControl(saved.api()).preview(source, repoName, change, newRepo)
                stage = HandoffStage.Preview
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                error = handoffError(failureOf(e), creating = false)
            } finally {
                busy = false
            }
        }
    }

    fun create() {
        val saved = profile ?: return
        val plan = preview ?: return
        error = null
        if (System.currentTimeMillis() >= plan.expiresAtMs) {
            stage = HandoffStage.Form
            preview = null
            error = tr("这个预览已过期。请重新预览。", "This preview expired. Preview again.")
            return
        }
        if (session.isTurnRunning()) { error = handoffError(StudioControlFailure.Busy, true); return }
        busy = true
        val changeName = change
        // The view model's scope: switching engines may tear this sheet down mid-way.
        session.viewModelScope.launch {
            val result = try {
                StudioControl(saved.api()).prepare(plan.nonce)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                busy = false
                preview = null
                stage = HandoffStage.Form
                error = handoffError(failureOf(e), creating = true)
                return@launch
            }
            val switched = session.switchStudioAwait(StudioProfile(saved.endpoint, saved.token, result.workspaceId))
            busy = false
            if (!switched) {
                error = tr("已在电脑上创建 ${result.branch}，但没能切换过去。请从文件夹选择器打开它。",
                    "Created ${result.branch} on your computer, but couldn’t switch to it. Open it from the folder picker.")
                return@launch
            }
            onDismiss()
            if (session.awaitAttached(result.workspaceId, notSessionId = null) != null) {
                StudioPendingDraft.text.value = codeStarter(changeName)
            }
        }
    }

    PiSheet(onDismiss = { if (!busy) onDismiss() }, fullHeight = true, resetKey = stage) {
        val close = rememberSheetClose(onDismiss)
        val palette = PiTheme.palette
        Row(
            Modifier.fillMaxWidth().padding(start = PiSheetChromeMetrics.headHorizontal, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (stage == HandoffStage.Preview) {
                PiIconSquareButton(PiIcons.ArrowBack, tr("返回修改", "Back to edit"),
                    { stage = HandoffStage.Form; error = null }, enabled = !busy, size = 48.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (stage == HandoffStage.Form) tr("在代码中开始", "Start in Code") else tr("检查将要创建的内容", "Check what will be created"),
                    modifier = Modifier.semantics { heading() },
                    style = PiType.sectionTitle,
                    color = palette.text,
                )
                Text(
                    tr("点“创建并打开”之前，什么都不会写入。", "Nothing is written until you tap Create and open."),
                    style = PiType.caption,
                    color = palette.muted,
                )
            }
            PiIconSquareButton(PiIcons.Close, tr("关闭", "Close"), { if (!busy) close() }, enabled = !busy, size = 48.dp)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PiSheetChromeMetrics.headHorizontal)
                .padding(top = PiSpacing.cardPadding, bottom = PiSpacing.cardPadding)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
        ) {
            BriefSummary(brief)
            val plan = preview
            if (stage == HandoffStage.Preview && plan != null) {
                PreviewDetails(plan, repoName, newRepo, context)
            } else {
                RepositoryPicker(
                    repos = repos,
                    failed = reposFailed,
                    paired = profile != null || !reposFailed,
                    newRepo = newRepo,
                    onNewRepo = { newRepo = it; error = null },
                    selected = selected,
                    onSelect = { selected = it; error = null },
                    newName = newName,
                    onNewName = { newName = it.trim(); error = null },
                    newNameOk = newName.isEmpty() || repoOk,
                    filter = filter,
                    onFilter = { filter = it },
                    enabled = !busy,
                    onRetry = { reload++ },
                )
                PiTextField(
                    value = change,
                    onValueChange = { change = it.trim().lowercase(); error = null },
                    label = tr("变更名称", "Change name"),
                    placeholder = "add-offline-search",
                    supporting = if (change.isEmpty() || changeOk) {
                        tr("用作分支 feat/<名称> 和 OpenSpec 变更。小写字母、数字和短横线。",
                            "Used for the branch feat/<name> and the OpenSpec change. Lowercase letters, numbers and dashes.")
                    } else {
                        tr("以小写字母开头，2 到 48 个字符，只用小写字母、数字和短横线。",
                            "Start with a lowercase letter; 2 to 48 characters of lowercase letters, numbers and dashes.")
                    },
                    isError = change.isNotEmpty() && !changeOk,
                    enabled = !busy,
                    textStyle = PiType.mono,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                )
            }
            error?.let {
                Text(
                    it,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = PiType.body,
                    color = palette.error,
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PiSheetChromeMetrics.footerHorizontal)
                .padding(top = PiSheetChromeMetrics.footerTop, bottom = PiSheetChromeMetrics.footerBottom),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap),
        ) {
            Text(
                if (stage == HandoffStage.Preview) tr("会在电脑上创建文件", "Creates files on your computer") else tr("预览不会写入任何东西", "Preview writes nothing"),
                modifier = Modifier.weight(1f),
                style = PiType.caption,
                color = palette.muted,
            )
            if (busy) PiSpinner()
            if (stage == HandoffStage.Form) {
                PiPrimaryButton(
                    tr("预览", "Preview"),
                    { requestPreview() },
                    modifier = Modifier.heightIn(min = 48.dp),
                    enabled = !busy && profile != null && repoOk && changeOk,
                    leadingIcon = PiIcons.Visibility,
                )
            } else {
                PiPrimaryButton(
                    tr("创建并打开", "Create and open"),
                    { create() },
                    modifier = Modifier.heightIn(min = 48.dp),
                    enabled = !busy && preview != null,
                    leadingIcon = PiIcons.Code,
                )
            }
        }
    }
}

@Composable
private fun BriefSummary(brief: GenBlock.Brief) {
    val palette = PiTheme.palette
    PiCard(
        Modifier.fillMaxWidth(),
        containerColor = PiSheetChromeMetrics.sheetCardBg,
        borderColor = palette.borderAccent,
        contentPadding = PaddingValues(PiSpacing.cardPadding + 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PiIcon(PiIcons.Checklist, size = PiIconSize.Inline, tint = palette.accent)
            Text(tr("构建简报", "Build brief"), style = PiType.label, color = palette.muted)
        }
        Text(
            brief.title?.takeIf { it.isNotBlank() } ?: tr("未命名简报", "Untitled brief"),
            modifier = Modifier.padding(top = 4.dp),
            style = PiType.rowTitle,
            color = palette.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        brief.summary?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = PiType.caption, color = palette.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        val counts = buildList {
            if (brief.decisions.isNotEmpty()) add(tr("${brief.decisions.size} 项决定", "${brief.decisions.size} decided"))
            if (brief.tasks.isNotEmpty()) add(tr("${brief.tasks.size} 项任务", "${brief.tasks.size} tasks"))
        }
        if (counts.isNotEmpty()) {
            Text(counts.joinToString(" · "), modifier = Modifier.padding(top = 4.dp), style = PiType.label, color = palette.dim)
        }
    }
}

@Composable
private fun RepositoryPicker(
    repos: List<Workspace>?,
    failed: Boolean,
    paired: Boolean,
    newRepo: Boolean,
    onNewRepo: (Boolean) -> Unit,
    selected: String?,
    onSelect: (String) -> Unit,
    newName: String,
    onNewName: (String) -> Unit,
    newNameOk: Boolean,
    filter: String,
    onFilter: (String) -> Unit,
    enabled: Boolean,
    onRetry: () -> Unit,
) {
    val palette = PiTheme.palette
    PiSectionHeader(tr("仓库", "Repository"))
    PiSegmentedControl(
        options = listOf("existing" to tr("现有仓库", "Existing"), "new" to tr("新建仓库", "New repository")),
        selected = if (newRepo) "new" else "existing",
        onSelect = { onNewRepo(it == "new") },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
    )
    if (newRepo) {
        PiTextField(
            value = newName,
            onValueChange = onNewName,
            label = tr("仓库名称", "Repository name"),
            placeholder = "reader",
            supporting = if (newNameOk) {
                tr("会在电脑的代码文件夹里新建这个仓库。", "A new repository with this name is created in your computer’s code folder.")
            } else {
                tr("这个名称已被占用或不可用。用字母、数字、点、下划线和短横线。",
                    "This name is taken or not allowed. Use letters, numbers, dots, underscores and dashes.")
            },
            isError = !newNameOk,
            enabled = enabled,
            textStyle = PiType.mono,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        )
        return
    }
    when {
        repos == null && !failed -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PiSpinner()
            Text(tr("正在读取电脑上的仓库…", "Reading repositories on your computer…"), style = PiType.caption, color = palette.muted)
        }
        repos == null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (paired) tr("读不到电脑上的仓库。", "Couldn’t read the repositories on your computer.")
                else tr("还没有连接电脑。", "No computer is connected."),
                style = PiType.body,
                color = palette.error,
            )
            if (paired) PiTextAction(tr("重试", "Retry"), onRetry, leadingIcon = PiIcons.Refresh)
        }
        else -> {
            if (repos.size > 6) {
                PiSearchField(filter, onFilter, tr("查找仓库", "Find a repository"), Modifier.fillMaxWidth())
            }
            val matches = repos.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) }
            if (matches.isEmpty()) {
                Text(tr("没有匹配的仓库", "No matching repositories"), style = PiType.caption, color = palette.muted)
            }
            Column(verticalArrangement = Arrangement.spacedBy(PiCardGroupMetrics.itemGap)) {
                matches.forEachIndexed { index, repo ->
                    val chosen = repo.name == selected
                    PiCardGroupRow(
                        position = PiCardGroupPosition.of(index, matches.size),
                        onClick = { onSelect(repo.name) },
                        enabled = enabled,
                        containerColor = if (chosen) palette.selectedBg else PiSheetChromeMetrics.sheetCardBg,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 40.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PiIconTile(PiIcons.Folder, size = 30.dp, iconSize = 16.dp,
                                tone = if (chosen) palette.accent else null,
                                containerColor = PiSheetChromeMetrics.sheetControlBg)
                            Column(Modifier.weight(1f)) {
                                Text(repo.name, style = PiType.rowTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(repo.path, style = PiType.monoSmall, color = palette.muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                            }
                            if (chosen) {
                                PiIcon(PiIcons.Check, size = PiIconSize.Inline, tint = palette.accent,
                                    contentDescription = tr("已选择", "Selected"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewDetails(plan: HandoffPreview, repo: String, newRepo: Boolean, context: android.content.Context) {
    val palette = PiTheme.palette
    val until = remember(plan.expiresAtMs) {
        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(plan.expiresAtMs))
    }
    PiSectionHeader(tr("会去哪里", "Where it goes"))
    val rows = buildList<Triple<ImageVector, String, String>> {
        add(Triple(PiIcons.Folder, repo, if (newRepo) tr("新仓库", "new repo") else tr("现有仓库", "existing repo")))
        add(Triple(PiIcons.Tree, plan.branch, tr("新分支", "new branch")))
        add(Triple(PiIcons.FolderOpen, plan.destination, tr("新工作树", "new worktree")))
        add(Triple(PiIcons.History,
            plan.head?.take(10) ?: tr("空仓库的第一个提交", "first commit of the new repo"),
            tr("基于", "base")))
        add(Triple(PiIcons.Checklist,
            if (plan.board == "local") tr("项目的 Beads 看板：1 个史诗、2 个任务", "Project Beads board: 1 epic, 2 tasks")
            else tr("个人 Beads 看板：1 个史诗、2 个任务", "Personal Beads board: 1 epic, 2 tasks"),
            tr("将创建", "will create")))
    }
    PreviewGroup(rows)
    PiSectionHeader(tr("文件", "Files"), count = plan.files.size.toString())
    PreviewGroup(plan.files.map { Triple(PiIcons.FileText, it, tr("将创建", "will create")) })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PiIcon(PiIcons.Schedule, size = PiIconSize.Inline, tint = palette.muted)
        Text(tr("此预览在 $until 前有效。", "This preview is valid until $until."), style = PiType.caption, color = palette.muted)
    }
    if (plan.brief.isNotBlank()) {
        var open by remember(plan.nonce) { mutableStateOf(false) }
        PiTextAction(
            if (open) tr("收起提案原文", "Hide the proposal text") else tr("查看写入提案的原文", "Show the text that goes into the proposal"),
            { open = !open },
            leadingIcon = if (open) PiIcons.ExpandLess else PiIcons.ExpandMore,
        )
        if (open) {
            Text(
                tr("请检查其中是否有隐私信息。", "Check it for anything private before you create."),
                style = PiType.caption,
                color = palette.muted,
            )
            PiCard(Modifier.fillMaxWidth(), containerColor = PiSheetChromeMetrics.sheetCardBg,
                contentPadding = PaddingValues(PiSpacing.cardPadding)) {
                SelectionContainer { Text(plan.brief, style = PiType.monoSmall, color = palette.text) }
            }
        }
    }
}

@Composable
private fun PreviewGroup(rows: List<Triple<ImageVector, String, String>>) {
    val palette = PiTheme.palette
    Column(verticalArrangement = Arrangement.spacedBy(PiCardGroupMetrics.itemGap)) {
        rows.forEachIndexed { index, (icon, value, tag) ->
            PiCardGroupRow(
                position = PiCardGroupPosition.of(index, rows.size),
                containerColor = PiSheetChromeMetrics.sheetCardBg,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PiIcon(icon, size = PiIconSize.Inline, tint = palette.muted)
                    Text(value, Modifier.weight(1f), style = PiType.monoSmall, color = palette.text,
                        maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    HandoffTag(tag)
                }
            }
        }
    }
}

@Composable
private fun HandoffTag(text: String) {
    Box(
        Modifier
            .background(PiSheetChromeMetrics.sheetControlBg, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(text, style = PiType.label, color = PiTheme.palette.muted, maxLines = 1)
    }
}

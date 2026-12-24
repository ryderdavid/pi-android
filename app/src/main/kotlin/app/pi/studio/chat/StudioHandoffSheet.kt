package app.pi.studio.chat

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import app.pi.i18n.tr
import app.pi.remote.Workspace
import app.pi.studio.FolderPinButton
import app.pi.studio.PinnedFolderHeader
import app.pi.studio.PinnedFoldersStore
import app.pi.studio.StudioProfile
import app.pi.studio.resolvePinnedFolders
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiCardGroupMetrics
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconTile
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSearchField
import app.pi.ui.components.PiSectionHeader
import app.pi.ui.components.PiSegmentedControl
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSheetChromeMetrics
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiSwitchRow
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.genui.GenBlock
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** [NotReady]: created on the Mac, but OpenSpec does not accept the plan yet. */
internal enum class HandoffStage { Form, Preview, NotReady }

/**
 * Everything the handoff form has typed or fetched. It lives beside [StudioCanvasState]
 * (one per brief), not inside the sheet, so folding or unfolding mid-form moves the same
 * choices between the sheet and the canvas pane instead of starting over.
 */
@Stable
internal class StudioHandoffState(val brief: GenBlock.Brief) {
    var profile by mutableStateOf<StudioProfile?>(null)
    var repos by mutableStateOf<List<Workspace>?>(null)
    var reposFailed by mutableStateOf(false)
    var newRepo by mutableStateOf(false)
    var selected by mutableStateOf<String?>(null)
    var newName by mutableStateOf("")
    var filter by mutableStateOf("")
    var change by mutableStateOf(StudioControlJson.suggestChange(brief.change ?: brief.title))
    /** The Mac can set up a selected brief. Null until it answered. */
    var supported by mutableStateOf<Boolean?>(null)
    var stage by mutableStateOf(HandoffStage.Form)
    var preview by mutableStateOf<HandoffPreview?>(null)
    /** The owner agreed to the corrections of [preview]. A new preview asks again. */
    var accepted by mutableStateOf(false)
    /** Write the first message as a `/goal`. */
    var goal by mutableStateOf(false)
    var result by mutableStateOf<HandoffResult?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    /** Set when the Mac answered that the change already exists (412): offer to continue it. */
    var existing by mutableStateOf<ContinueRequest?>(null)
    var reload by mutableIntStateOf(0)
    /** The [reload] generation already fetched; a layout switch must not refetch. */
    var loaded by mutableIntStateOf(-1)
}

private fun handoffError(failure: StudioControlFailure, creating: Boolean, change: String = ""): String =
    handoffMessage(failure, change, creating, continuing = false)

private fun failureOf(e: Throwable): StudioControlFailure =
    (e as? StudioControlException)?.failure ?: StudioControlFailure.Offline

/**
 * "Set up this change" consent flow (boards `C-Handoff`, `O-Handoff`, contract item 8).
 *
 * Choose a repository and a change name, Preview (asks the computer what it would create
 * and writes nothing), then Create and open (the only step that writes), which switches the
 * session to the new worktree and offers a starter message in the composer. A brief with gaps
 * stops at the preview, and one OpenSpec rejects stops after creating; neither is called ready.
 *
 * Cover screen: a full-height sheet around [StudioHandoffFlow]. Unfolded, the canvas pane
 * draws the same flow (see `StudioCanvasPane`).
 */
@Composable
internal fun StudioHandoffSheet(session: PiSessionViewModel, state: StudioHandoffState, onDismiss: () -> Unit) {
    PiSheet(onDismiss = { if (!state.busy) onDismiss() }, fullHeight = true, resetKey = state.stage) {
        val close = rememberSheetClose(onDismiss)
        StudioHandoffFlow(
            session = session,
            state = state,
            onDismiss = onDismiss,
            close = close,
            headerPadding = PaddingValues(start = PiSheetChromeMetrics.headHorizontal, end = 4.dp),
            bodyHorizontal = PiSheetChromeMetrics.headHorizontal,
            footerPadding = PaddingValues(
                start = PiSheetChromeMetrics.footerHorizontal,
                end = PiSheetChromeMetrics.footerHorizontal,
                top = PiSheetChromeMetrics.footerTop,
                bottom = PiSheetChromeMetrics.footerBottom,
            ),
            fillBody = false,
        )
    }
}

/**
 * Header, form or preview, and footer of the handoff. [close] is how the header's X leaves
 * (the sheet's slide-down, or the pane's own close); [onDismiss] is the plain state reset.
 * [fillBody] pushes the footer to the bottom of a fixed-height surface such as the pane.
 */
@Composable
internal fun ColumnScope.StudioHandoffFlow(
    session: PiSessionViewModel,
    state: StudioHandoffState,
    onDismiss: () -> Unit,
    close: () -> Unit,
    headerPadding: PaddingValues,
    bodyHorizontal: Dp,
    footerPadding: PaddingValues,
    fillBody: Boolean,
) {
    val app = remember(session) { session.getApplication<android.app.Application>() }
    val brief = state.brief

    LaunchedEffect(state, state.reload) {
        // Moving between sheet and pane recomposes this flow; only a new Retry refetches.
        if (state.loaded == state.reload) return@LaunchedEffect
        val generation = state.reload
        state.reposFailed = false
        val saved = state.profile ?: loadStudioProfile(app)
        state.profile = saved
        if (saved == null) { state.reposFailed = true; state.loaded = generation; return@LaunchedEffect }
        val control = StudioControl(saved.api())
        val capable = runCatching { control.capabilities().brief }.getOrNull()
        val loaded = capable?.let { runCatching { control.repositories() }.getOrNull() }
        // A fold mid-fetch cancels this effect (runCatching swallows that); leave it for the next one.
        currentCoroutineContext().ensureActive()
        state.loaded = generation
        if (loaded == null) { state.reposFailed = true; return@LaunchedEffect }
        state.supported = capable
        state.repos = loaded
        // Preselect the brief's repository once, unless the user already chose.
        if (state.selected == null && state.newName.isEmpty()) {
            val wanted = brief.repo?.trim().orEmpty()
            val match = resolveRepository(wanted, loaded)
            when {
                match != null -> { state.newRepo = false; state.selected = match.name }
                wanted.isNotEmpty() && StudioControlJson.validRepo(wanted) -> { state.newRepo = true; state.newName = wanted }
            }
        }
    }

    val repoName = if (state.newRepo) state.newName.trim() else state.selected.orEmpty()
    val repoOk = StudioControlJson.validRepo(repoName) &&
        (!state.newRepo || state.repos?.none { it.name.equals(repoName, ignoreCase = true) } != false)
    val changeOk = StudioControlJson.validChange(state.change)
    val busy = state.busy

    fun requestPreview() {
        val saved = state.profile ?: return
        state.error = null
        if (session.isTurnRunning()) { state.error = handoffError(StudioControlFailure.Busy, false); return }
        val source = session.studioTransport()?.sessionId
        if (source == null || !StudioControlJson.validSourceSession(source)) {
            state.error = tr("只能从电脑上的会话开始。", "Setting up a change works from a session on your computer.")
            return
        }
        state.busy = true
        val newRepo = state.newRepo
        val change = state.change
        // The view model's scope: a fold or unfold mid-request moves this flow between
        // sheet and pane, which must not cancel the preview.
        session.viewModelScope.launch {
            try {
                state.accepted = false
                state.preview = StudioControl(saved.api()).preview(source, brief.fingerprint, repoName, change, newRepo)
                state.stage = HandoffStage.Preview
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val failure = failureOf(e)
                state.error = handoffError(failure, creating = false, change = change)
                state.existing = if (failure == StudioControlFailure.Exists && !newRepo) ContinueRequest("repo:$repoName", change) else null
            } finally {
                state.busy = false
            }
        }
    }

    // Switches to the prepared worktree and leaves [draft] in its composer, unsent.
    suspend fun open(saved: StudioProfile, result: HandoffResult, draft: String) {
        val switched = session.switchStudioAwait(StudioProfile(saved.endpoint, saved.token, result.workspaceId))
        state.busy = false
        if (!switched) {
            state.error = tr("已在电脑上创建 ${result.branch}，但没能切换过去。请从文件夹选择器打开它。",
                "Created ${result.branch} on your computer, but couldn’t switch to it. Open it from the folder picker.")
            return
        }
        onDismiss()
        if (session.awaitAttached(result.workspaceId, notSessionId = null) != null) StudioPendingDraft.text.value = draft
    }

    fun create() {
        val saved = state.profile ?: return
        val plan = state.preview ?: return
        val nonce = plan.nonce ?: return
        state.error = null
        if (System.currentTimeMillis() >= plan.expiresAtMs) {
            state.stage = HandoffStage.Form
            state.preview = null
            state.error = tr("这个预览已过期。请重新预览。", "This preview expired. Preview again.")
            return
        }
        if (session.isTurnRunning()) { state.error = handoffError(StudioControlFailure.Busy, true); return }
        val corrections = plan.corrections.filter { it.accept }
        if (corrections.isNotEmpty() && !state.accepted) return
        state.busy = true
        val changeName = state.change
        // The view model's scope: switching engines may tear this sheet down mid-way.
        session.viewModelScope.launch {
            val result = try {
                StudioControl(saved.api()).prepare(nonce, corrections)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                state.busy = false
                state.preview = null
                state.stage = HandoffStage.Form
                state.error = handoffError(failureOf(e), creating = true)
                return@launch
            }
            if (result.problems != null) {
                // Not ready: the owner reads why before anything opens.
                state.result = result
                state.stage = HandoffStage.NotReady
                state.busy = false
                return@launch
            }
            val starter = codeStarter(changeName)
            open(saved, result, if (state.goal) asGoal(changeName, starter) else starter)
        }
    }

    fun openToRepair() {
        val saved = state.profile ?: return
        val result = state.result ?: return
        state.error = null
        state.busy = true
        val draft = codeRepairStarter(state.change, result.problems.orEmpty())
        session.viewModelScope.launch { open(saved, result, draft) }
    }

    fun askForRewrite(diagnostics: List<HandoffDiagnostic>) {
        StudioPendingDraft.text.value = briefRewriteDraft(brief.title, brief.change, diagnostics)
        onDismiss()
    }

    val palette = PiTheme.palette
    val stage = state.stage
    val blocked = stage == HandoffStage.Preview && state.preview?.nonce == null
    val needsAcceptance = stage == HandoffStage.Preview && !state.accepted && state.preview?.corrections.orEmpty().any { it.accept }
    StudioCanvasHeader(
        title = when {
            stage == HandoffStage.Form -> tr("设置这个变更", "Set up this change")
            stage == HandoffStage.NotReady -> tr("已创建，但还不能开始", "Created, but not ready")
            blocked -> tr("这份计划还不完整", "This plan isn’t complete")
            else -> tr("检查将要创建的内容", "Check what will be created")
        },
        subtitle = when {
            stage == HandoffStage.NotReady -> tr("文件已保留，还没有开始任何工作。", "The files are kept. No work has started.")
            blocked -> tr("什么都没有创建。", "Nothing was created.")
            else -> tr("点“创建并打开”之前，什么都不会写入。", "Nothing is written until you tap Create and open.")
        },
        onBack = if (stage == HandoffStage.Preview) ({ state.stage = HandoffStage.Form; state.error = null }) else null,
        backLabel = tr("返回修改", "Back to edit"),
        onClose = { if (!state.busy) close() },
        enabled = !busy,
        modifier = Modifier.padding(headerPadding),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f, fill = fillBody)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = bodyHorizontal)
            .padding(top = PiSpacing.cardPadding, bottom = PiSpacing.cardPadding)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
    ) {
        BriefSummary(brief)
        val plan = state.preview
        val result = state.result
        if (stage == HandoffStage.NotReady && result != null) {
            HandoffProblems(
                tr("OpenSpec 报告的问题", "What OpenSpec reported"),
                result.problems.orEmpty(),
                tr("打开后会在输入框里放一条修正计划的消息，由你决定是否发送。审核任务仍会阻止实现。",
                    "Opening it puts a message about correcting the plan in the composer, for you to send. The review task still blocks implementation."),
            )
        } else if (stage == HandoffStage.Preview && plan != null) {
            // Above the files, which can be a long list.
            if (plan.nonce != null) GoalChoice(state.goal, { state.goal = it }, enabled = !busy)
            HandoffReview(plan, repoName, state.newRepo, state.accepted, { state.accepted = it }, enabled = !busy)
        } else {
            if (state.supported == false) {
                Text(
                    tr("这台电脑上的 Pi 服务还不能核对简报。请先更新它，再设置这个变更。",
                        "The Pi service on this computer can’t check briefs yet. Update it, then set up this change."),
                    style = PiType.body,
                    color = palette.error,
                )
            }
            RepositoryPicker(
                repos = state.repos,
                failed = state.reposFailed,
                paired = state.profile != null || !state.reposFailed,
                newRepo = state.newRepo,
                onNewRepo = { state.newRepo = it; state.error = null },
                selected = state.selected,
                onSelect = { state.selected = it; state.error = null },
                newName = state.newName,
                onNewName = { state.newName = it.trim(); state.error = null },
                newNameOk = state.newName.isEmpty() || repoOk,
                filter = state.filter,
                onFilter = { state.filter = it },
                enabled = !busy,
                onRetry = { state.reload++ },
            )
            val named = brief.repo
            if (!state.newRepo && named != null && state.repos?.let { resolveRepository(named, it) == null } == true) {
                Text(
                    tr("简报写的是“$named”，它不是这台电脑上的项目。请选择这个计划属于哪里。",
                        "The brief names “$named”, which is not a project on this computer. Choose where this plan belongs."),
                    style = PiType.caption,
                    color = palette.warning,
                )
            }
            PiTextField(
                value = state.change,
                onValueChange = { state.change = it.trim().lowercase(); state.error = null },
                label = tr("变更名称", "Change name"),
                placeholder = "add-offline-search",
                supporting = if (changeOk && brief.change != null && brief.change != state.change) {
                    renamedChange(brief.change)
                } else if (state.change.isEmpty() || changeOk) {
                    tr("用作分支 feat/<名称> 和 OpenSpec 变更。小写字母、数字和短横线。",
                        "Used for the branch feat/<name> and the OpenSpec change. Lowercase letters, numbers and dashes.")
                } else {
                    tr("以小写字母开头，2 到 48 个字符，只用小写字母、数字和单个短横线，不能以短横线结尾。",
                        "Start with a lowercase letter; 2 to 48 characters of lowercase letters, numbers and single dashes, not ending in a dash.")
                },
                isError = state.change.isNotEmpty() && !changeOk,
                enabled = !busy,
                textStyle = PiType.mono,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
            )
        }
        state.error?.let {
            Text(
                it,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = PiType.body,
                color = palette.error,
            )
        }
        state.existing?.let { request ->
            PiTextAction(tr("继续这个变更", "Continue it instead"), {
                StudioContinueRequests.open(request)
                onDismiss()
            }, leadingIcon = PiIcons.Code)
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(footerPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap),
    ) {
        Text(
            when {
                blocked || stage == HandoffStage.NotReady -> tr("消息不会自动发送", "The message is not sent for you")
                needsAcceptance -> tr("请先打开“使用这些名称”", "Turn on “Use these names” first")
                stage == HandoffStage.Preview -> tr("会在电脑上创建文件", "Creates files on your computer")
                else -> tr("预览不会写入任何东西", "Preview writes nothing")
            },
            modifier = Modifier.weight(1f),
            style = PiType.caption,
            color = palette.muted,
        )
        if (busy) PiSpinner()
        val diagnostics = state.preview?.diagnostics.orEmpty()
        when {
            stage == HandoffStage.Form -> PiPrimaryButton(
                tr("预览", "Preview"),
                { requestPreview() },
                modifier = Modifier.heightIn(min = 48.dp),
                enabled = !busy && state.supported == true && repoOk && changeOk,
                leadingIcon = PiIcons.Visibility,
            )
            stage == HandoffStage.NotReady -> PiPrimaryButton(
                tr("打开并修正", "Open to correct it"),
                { openToRepair() },
                modifier = Modifier.heightIn(min = 48.dp),
                enabled = !busy,
                leadingIcon = PiIcons.Code,
            )
            blocked -> if (canAskForRewrite(diagnostics)) PiPrimaryButton(
                tr("请 Pi 补全", "Ask Pi to complete it"),
                { askForRewrite(diagnostics) },
                modifier = Modifier.heightIn(min = 48.dp),
                leadingIcon = PiIcons.Edit,
            )
            else -> PiPrimaryButton(
                tr("创建并打开", "Create and open"),
                { create() },
                modifier = Modifier.heightIn(min = 48.dp),
                enabled = !busy && !needsAcceptance,
                leadingIcon = PiIcons.Code,
            )
        }
    }
}

/** Why the change name is not the brief's own. */
private fun renamedChange(original: String): String =
    if (original.length > StudioControlJson.CHANGE_MAX) {
        tr("简报里的名称“$original”有 ${original.length} 个字符，最多 ${StudioControlJson.CHANGE_MAX} 个。预览后请确认新名称。",
            "The brief’s name “$original” has ${original.length} characters; at most ${StudioControlJson.CHANGE_MAX} are allowed. You accept the new name after the preview.")
    } else {
        tr("简报里的名称是“$original”。预览后请确认新名称。", "The brief calls it “$original”. You accept the new name after the preview.")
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
            val context = LocalContext.current
            LaunchedEffect(context) { PinnedFoldersStore.ensureLoaded(context) }
            val pinnedKeys = PinnedFoldersStore.keys
            val pinnedSet = remember(pinnedKeys) { pinnedKeys.toSet() }
            if (repos.size > 6) {
                PiSearchField(filter, onFilter, tr("查找仓库", "Find a repository"), Modifier.fillMaxWidth())
            }
            val matches = repos.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) }
            val pinnedMatches = remember(pinnedKeys, matches, filter) {
                if (filter.isNotBlank()) emptyList()
                else resolvePinnedFolders(pinnedKeys, matches) { it.id }
            }
            if (matches.isEmpty()) {
                Text(tr("没有匹配的仓库", "No matching repositories"), style = PiType.caption, color = palette.muted)
            }
            if (pinnedMatches.isNotEmpty()) {
                PinnedFolderHeader(pinnedMatches.size)
                Column(verticalArrangement = Arrangement.spacedBy(PiCardGroupMetrics.itemGap)) {
                    pinnedMatches.forEachIndexed { index, repo ->
                        val chosen = repo.name == selected
                        PiCardGroupRow(
                            position = PiCardGroupPosition.of(index, pinnedMatches.size),
                            onClick = { onSelect(repo.name) },
                            enabled = enabled,
                            containerColor = if (chosen) palette.selectedBg else PiSheetChromeMetrics.sheetCardBg,
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 40.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                                FolderPinButton(
                                    pinned = true,
                                    enabled = enabled,
                                    onToggle = { PinnedFoldersStore.toggle(context, repo.id) },
                                )
                            }
                        }
                    }
                }
                PiSectionHeader(tr("所有仓库", "All repositories"))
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                            FolderPinButton(
                                pinned = repo.id in pinnedSet,
                                enabled = enabled,
                                onToggle = { PinnedFoldersStore.toggle(context, repo.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** What the Mac says about the brief: what is missing, or where it goes and every file as it will be written. */
@Composable
internal fun HandoffReview(
    plan: HandoffPreview,
    repo: String,
    newRepo: Boolean,
    accepted: Boolean,
    onAccepted: (Boolean) -> Unit,
    enabled: Boolean,
) {
    val palette = PiTheme.palette
    if (plan.nonce == null) {
        HandoffProblems(
            tr("还需要补充", "Still needed"),
            plan.diagnostics.map(::handoffDiagnosticText),
            if (canAskForRewrite(plan.diagnostics)) tr("可以让 Pi 重写这份简报。消息会先放进输入框，由你发送。",
                "Pi can write the brief again. The message goes into the composer first, for you to send.") else null,
        )
        return
    }
    val context = LocalContext.current
    val until = remember(plan.expiresAtMs) {
        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(plan.expiresAtMs))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PiIcon(PiIcons.CheckCircle, size = PiIconSize.Inline, tint = palette.success)
        Text(tr("计划完整。创建后会用 OpenSpec 验证。", "The plan is complete. OpenSpec checks it once it is created."),
            style = PiType.body, color = palette.text)
    }
    if (plan.corrections.isNotEmpty()) {
        PiSectionHeader(tr("与简报不同", "Different from the brief"))
        PiCard(Modifier.fillMaxWidth(), containerColor = PiSheetChromeMetrics.sheetCardBg, contentPadding = PaddingValues(0.dp)) {
            Column {
                plan.corrections.forEach { HandoffCorrectionRow(it) }
                if (plan.corrections.any { it.accept }) {
                    PiSwitchRow(
                        title = tr("使用这些名称", "Use these names"),
                        supporting = tr("计划的内容不变。", "The plan itself stays the same."),
                        checked = accepted,
                        onCheckedChange = onAccepted,
                        enabled = enabled,
                    )
                }
            }
        }
    }
    PiSectionHeader(tr("文件", "Files"), count = plan.artifacts.size.toString())
    Text(
        tr("点开可以阅读将写入的内容。请检查其中是否有隐私信息。", "Tap a file to read what will be written. Check it for anything private."),
        style = PiType.caption,
        color = palette.muted,
    )
    var reading by remember(plan.nonce) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(PiCardGroupMetrics.itemGap)) {
        plan.artifacts.forEachIndexed { index, file ->
            val open = reading == file.path
            PiCardGroupRow(
                position = PiCardGroupPosition.of(index, plan.artifacts.size),
                onClick = { reading = if (open) null else file.path },
                containerColor = PiSheetChromeMetrics.sheetCardBg,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PiIcon(PiIcons.FileText, size = PiIconSize.Inline, tint = palette.muted)
                        // The folder is the same for every file; the name is what tells them apart.
                        Text(file.path.substringAfter("openspec/changes/").substringAfter('/'), Modifier.weight(1f),
                            style = PiType.monoSmall, color = palette.text, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                        PiIcon(if (open) PiIcons.ExpandLess else PiIcons.ExpandMore, size = PiIconSize.Inline, tint = palette.muted,
                            contentDescription = if (open) tr("收起", "Hide") else tr("阅读", "Read"))
                    }
                    if (open) SelectionContainer { Text(file.body.trim(), style = PiType.monoSmall, color = palette.text) }
                }
            }
        }
    }
    PiSectionHeader(tr("会去哪里", "Where it goes"))
    val rows = buildList<Triple<ImageVector, String, String>> {
        add(Triple(PiIcons.Folder, repo, if (newRepo) tr("新仓库", "new repo") else tr("现有仓库", "existing repo")))
        add(Triple(PiIcons.Tree, plan.branch, tr("新分支", "new branch")))
        add(Triple(PiIcons.FolderOpen, plan.destination, tr("新工作树", "new worktree")))
        add(Triple(PiIcons.History,
            plan.head?.take(10) ?: tr("空仓库的第一个提交", "first commit of the new repo"),
            tr("基于", "base")))
        add(Triple(PiIcons.Checklist, tr("Beads：1 个史诗、2 个任务", "Beads: 1 epic, 2 tasks"), when {
            plan.createsBoard -> tr("新的项目看板", "new project board")
            plan.board == "local" -> tr("项目看板", "project board")
            else -> tr("个人看板", "personal board")
        }))
    }
    PreviewGroup(rows)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PiIcon(PiIcons.Schedule, size = PiIconSize.Inline, tint = palette.muted)
        Text(tr("此预览在 $until 前有效。", "This preview is valid until $until."), style = PiType.caption, color = palette.muted)
    }
}

/** Whether the first message, which the owner still sends, is written as a `/goal`. */
@Composable
internal fun GoalChoice(goal: Boolean, onGoal: (Boolean) -> Unit, enabled: Boolean) {
    PiSectionHeader(tr("第一条消息", "First message"))
    PiCard(Modifier.fillMaxWidth(), containerColor = PiSheetChromeMetrics.sheetCardBg, contentPadding = PaddingValues(0.dp)) {
        PiSwitchRow(
            title = tr("设为目标，做完为止", "Keep going until it’s done"),
            supporting = tr("用 /goal 写这条消息。发送之前可以修改。", "Writes the message as a /goal. You can edit it before sending."),
            checked = goal,
            onCheckedChange = onGoal,
            enabled = enabled,
        )
    }
}

/** The brief's own identifier above the one that will be used. */
@Composable
private fun HandoffCorrectionRow(correction: HandoffCorrection) {
    val palette = PiTheme.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(handoffFieldLabel(correction.field), style = PiType.label, color = palette.muted)
        Text(
            correction.from?.let { tr("简报：$it", "Brief: $it") } ?: tr("简报没有写明", "Not named in the brief"),
            style = PiType.monoSmall,
            color = palette.muted,
        )
        Text(tr("使用：${correction.to}", "Used: ${correction.to}"), style = PiType.monoSmall, color = palette.text)
    }
}

/** A list of things that stand in the way, each on its own line. */
@Composable
private fun HandoffProblems(title: String, problems: List<String>, note: String?) {
    val palette = PiTheme.palette
    PiSectionHeader(title, count = problems.size.toString())
    PiCard(Modifier.fillMaxWidth(), containerColor = PiSheetChromeMetrics.sheetCardBg, contentPadding = PaddingValues(PiSpacing.cardPadding)) {
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            problems.forEach {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PiIcon(PiIcons.Error, size = PiIconSize.Inline, tint = palette.error)
                    Text(it, Modifier.weight(1f), style = PiType.body, color = palette.text)
                }
            }
        }
    }
    note?.let { Text(it, style = PiType.caption, color = palette.muted) }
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

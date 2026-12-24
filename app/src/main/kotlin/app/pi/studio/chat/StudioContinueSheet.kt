package app.pi.studio.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.remote.Workspace
import app.pi.studio.StudioProfile
import app.pi.studio.StudioSettings
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.PiCardGroupMetrics
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSectionHeader
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSheetChromeMetrics
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A request to open the Continue sheet, optionally for one project and change (for example after "already exists"). */
internal data class ContinueRequest(val workspaceId: String? = null, val change: String? = null)

/** Opened from the ⋯ sheet in Chat or Code, or from Start in Code when the change already exists. */
internal object StudioContinueRequests {
    val request = MutableStateFlow<ContinueRequest?>(null)
    fun open(request: ContinueRequest = ContinueRequest()) { this.request.value = request }
}

/** The real ports: the Mac's control API and this app's session switch. */
private class AppContinuePorts(
    private val session: PiSessionViewModel,
    private val profile: StudioProfile,
) : ContinuePorts {
    private val control = StudioControl(profile.api())
    override suspend fun capabilities() = control.capabilities()
    override suspend fun projects(): List<Workspace> = control.repositories()
    override suspend fun changes(workspaceId: String) = control.changes(workspaceId)
    override suspend fun preview(source: String, workspaceId: String, change: String) = control.continuePreview(source, workspaceId, change)
    override suspend fun confirm(nonce: String) = control.continueConfirm(nonce)
    override fun now() = System.currentTimeMillis()

    /**
     * Opens the reserved session in the destination, then a fresh Pi session in it, and leaves
     * the note in the composer. Switching closes terminals on the current project. Never sends.
     */
    override suspend fun open(result: ContinueResult, draft: String): Boolean {
        val destination = StudioProfile(profile.endpoint, profile.token, result.workspaceId)
        val app = session.getApplication<android.app.Application>()
        withContext(Dispatchers.IO) { runCatching { StudioSettings(app).rememberSession(destination, result.sessionId) } }
        if (!session.switchStudioAwait(destination)) return false
        val attached = session.awaitAttached(result.workspaceId, notSessionId = null) ?: return false
        session.newSession(quiet = true)
        session.awaitAttached(result.workspaceId, notSessionId = attached) ?: return false
        StudioPendingDraft.text.value = draft
        return true
    }
}

@Composable
internal fun StudioContinueSheet(session: PiSessionViewModel, request: ContinueRequest, onDismiss: () -> Unit) {
    val app = remember(session) { session.getApplication<android.app.Application>() }
    var state by remember(request) { mutableStateOf<StudioContinueState?>(null) }
    var unpaired by remember(request) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(request) {
        val profile = loadStudioProfile(app)
        if (profile == null) { unpaired = true; return@LaunchedEffect }
        val source = session.studioTransport()?.sessionId
        StudioContinueState(source, AppContinuePorts(session, profile), request.workspaceId, request.change).also {
            state = it
            it.load()
        }
    }
    val s = state
    PiSheet(onDismiss = { if (s?.busy != true) onDismiss() }, fullHeight = true, resetKey = s?.stage) {
        val close = rememberSheetClose(onDismiss)
        val palette = PiTheme.palette
        val stage = s?.stage ?: ContinueStage.Loading
        StudioCanvasHeader(
            title = when (stage) {
                ContinueStage.Preview -> tr("检查将要打开的内容", "Check what will open")
                ContinueStage.Opened -> tr("已打开", "Opened")
                else -> tr("在新会话里继续变更", "Continue a change in a new session")
            },
            subtitle = tr("不会在电脑上创建或修改任何东西。", "Nothing is created or changed on your computer."),
            onBack = if (stage == ContinueStage.Changes || stage == ContinueStage.Preview) ({ s?.back() }) else null,
            onClose = { if (s?.busy != true) close() },
            enabled = s?.busy != true,
            modifier = Modifier.padding(start = PiSheetChromeMetrics.headHorizontal, end = 4.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PiSheetChromeMetrics.headHorizontal, vertical = PiSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
        ) {
            when {
                unpaired -> Text(tr("还没有连接电脑。", "No computer is connected."), style = PiType.body, color = palette.error)
                s == null || stage == ContinueStage.Loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PiSpinner()
                    Text(tr("正在读取电脑上的项目…", "Reading projects on your computer…"), style = PiType.caption, color = palette.muted)
                }
                stage == ContinueStage.Unsupported -> Unsupported(s)
                stage == ContinueStage.Projects -> Choices(
                    title = tr("项目", "Project"),
                    items = s.projects.map { it.name to it.path },
                    empty = tr("电脑上没有项目。", "No projects on your computer."),
                    enabled = !s.busy,
                ) { index -> scope.launch { s.chooseProject(s.projects[index]) } }
                stage == ContinueStage.Changes -> Choices(
                    title = tr("${s.project?.name.orEmpty()} 中的变更", "Changes in ${s.project?.name.orEmpty()}"),
                    items = s.changes.map { it.name to tr("${it.completedTasks}/${it.totalTasks} 项任务完成", "${it.completedTasks} of ${it.totalTasks} tasks done") },
                    empty = tr("这个项目没有未完成的变更。", "This project has no change with open tasks."),
                    enabled = !s.busy,
                ) { index -> scope.launch { s.chooseChange(s.changes[index].name) } }
                stage == ContinueStage.Preview -> s.preview?.let { PreviewBody(s, it) }
                stage == ContinueStage.Opening -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PiSpinner()
                    Text(tr("正在打开新会话…", "Opening the new session…"), style = PiType.caption, color = palette.muted)
                }
                stage == ContinueStage.Opened -> Text(
                    tr("新会话已打开，说明在输入框里，尚未发送。", "The new session is open. The note is in the composer, not sent."),
                    style = PiType.body, color = palette.text,
                )
                stage == ContinueStage.NotOpened -> Unit
            }
            s?.error?.let {
                Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = PiType.body, color = palette.error)
            }
        }
        if (stage == ContinueStage.Preview && s != null) {
            Row(
                Modifier.fillMaxWidth().padding(
                    start = PiSheetChromeMetrics.footerHorizontal, end = PiSheetChromeMetrics.footerHorizontal,
                    top = PiSheetChromeMetrics.footerTop, bottom = PiSheetChromeMetrics.footerBottom,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap),
            ) {
                Text(tr("不会发送任何消息", "Nothing is sent"), modifier = Modifier.weight(1f), style = PiType.caption, color = palette.muted)
                if (s.busy) PiSpinner()
                PiPrimaryButton(
                    tr("打开新会话", "Open new session"),
                    { scope.launch { s.confirm(); if (s.stage == ContinueStage.Opened) onDismiss() } },
                    modifier = Modifier.heightIn(min = 48.dp),
                    enabled = !s.busy,
                    leadingIcon = PiIcons.Code,
                )
            }
        }
    }
}

@Composable
private fun Unsupported(s: StudioContinueState) {
    val palette = PiTheme.palette
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Text(
        tr("这台电脑上的 Pi 服务还不能继续已有的变更。可以复制下面的说明，在那个项目的会话里使用。",
            "The Pi service on this computer can’t continue an existing change yet. Copy this note and use it in a session in that project."),
        style = PiType.body, color = palette.text,
    )
    Text(s.manualNote(), style = PiType.monoSmall, color = palette.muted)
    PiTextAction(tr("复制说明", "Copy note"), { clipboard.setText(androidx.compose.ui.text.AnnotatedString(s.manualNote())) }, leadingIcon = PiIcons.Copy)
}

@Composable
private fun Choices(title: String, items: List<Pair<String, String>>, empty: String, enabled: Boolean, onPick: (Int) -> Unit) {
    val palette = PiTheme.palette
    PiSectionHeader(title)
    if (items.isEmpty()) Text(empty, style = PiType.caption, color = palette.muted)
    Column(verticalArrangement = Arrangement.spacedBy(PiCardGroupMetrics.itemGap)) {
        items.forEachIndexed { index, (name, detail) ->
            PiCardGroupRow(
                position = PiCardGroupPosition.of(index, items.size),
                onClick = { onPick(index) },
                enabled = enabled,
                containerColor = PiSheetChromeMetrics.sheetCardBg,
            ) {
                Text(name, style = PiType.rowTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            }
        }
    }
}

@Composable
private fun PreviewBody(s: StudioContinueState, p: ContinuePreview) {
    val palette = PiTheme.palette
    PiSectionHeader(p.change)
    p.objective?.let { Text(it, style = PiType.body, color = palette.text) }
    val facts = buildList {
        add(tr("项目", "Project") + ": " + p.path)
        add(tr("分支", "Branch") + ": " + (p.branch ?: tr("游离 HEAD", "detached HEAD")) + (p.upstream?.let { " → $it" } ?: ""))
        p.head?.let { add(tr("版本", "Revision") + ": " + it.take(12)) }
        add(tr("进度", "Progress") + ": " + tr("${p.completedTasks}/${p.totalTasks} 项任务完成", "${p.completedTasks} of ${p.totalTasks} tasks done"))
    }
    facts.forEach { Text(it, style = PiType.monoSmall, color = palette.muted) }
    if (p.warnings.isNotEmpty()) {
        PiSectionHeader(tr("注意", "Warnings"))
        p.warnings.forEach { Text("• $it", style = PiType.caption, color = palette.warning) }
    }
    Text(
        tr("会在电脑上创建：无。打开新会话会关闭当前项目的终端；当前会话保留在会话列表里。",
            "Creates on your computer: nothing. Opening switches to that project and closes terminals on the current one; this session stays in your session list."),
        style = PiType.caption, color = palette.muted,
    )
    PiTextField(
        value = s.note,
        onValueChange = { s.note = it },
        label = tr("给新会话的备注（可选）", "Note for the new session (optional)"),
        placeholder = tr("例如：先做布局", "For example: start with the layout"),
        enabled = !s.busy,
    )
    GoalChoice(s.goal, { s.goal = it }, enabled = !s.busy)
}

/** Lets screens outside this package ask whether the Continue action applies. */
internal object StudioContinueEntry {
    fun PiSessionViewModel.paired(): Boolean = studioTransport() != null
}

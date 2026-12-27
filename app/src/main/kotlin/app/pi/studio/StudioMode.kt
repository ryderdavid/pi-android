package app.pi.studio

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pi.PiApplication
import app.pi.i18n.tr
import app.pi.remote.Link
import app.pi.remote.RemoteTailscaleTransport
import app.pi.studio.chat.StudioPendingDraft
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiDialogAction
import app.pi.ui.components.PiDialogActions
import app.pi.ui.components.PiDialogBody
import app.pi.ui.components.PiDialogTitle
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.viewModelScope
import app.pi.studio.chat.awaitAttached
import app.pi.studio.chat.switchStudioAwait
import app.pi.ui.screens.WelcomePiece
import app.pi.ui.screens.welcomePiece
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun activeStudio(): RemoteTailscaleTransport? {
    val session by PiApplication.instance.container.engineHost.session.collectAsStateWithLifecycle()
    return session?.process as? RemoteTailscaleTransport
}

/** True when the session is attached to the Mac's Scratch workspace. */
@Composable
internal fun studioScratch(): Boolean = activeStudio()?.workspace == SCRATCH_WORKSPACE

/** A workspace as the owner reads it: "Scratch", or the project's folder. */
internal fun projectLabel(workspace: String): String =
    if (workspace == SCRATCH_WORKSPACE) tr("Scratch 草稿区", "Scratch")
    else if (workspace == app.pi.studio.agent.ASSISTANT_WORKSPACE) tr("助手", "Assistant")
    else workspace.removePrefix("repo:").removePrefix("worktree:").replace(":", " / ")

/** The header line for a conversation in [workspace] on the computer. */
internal fun computerSubtitle(workspace: String): String = projectLabel(workspace) + " · " + tr("电脑", "Computer")

@Composable
internal fun targetSubtitle(local: String?): String? {
    val transport = activeStudio() ?: return local
    val state by transport.status.collectAsStateWithLifecycle()
    val offline = state != Link.LIVE
    var prompt by remember(transport) { mutableStateOf(false) }
    LaunchedEffect(offline) {
        if (offline) { delay(3500); prompt = true } else prompt = false
    }
    if (prompt && offline) {
        PiDialog(onDismissRequest = { prompt = false }) {
            PiDialogTitle(tr("正在重新连接电脑","Reconnecting to your computer"))
            PiDialogBody(tr("正在恢复远程会话。也可选择本机运行，新命令不会自动转发。",
                "Pi is restoring your remote session. Commands stay on the target you chose."))
            StudioTarget()
            PiDialogActions { PiDialogAction(tr("等待","Keep waiting"), { prompt = false }, false) }
        }
    }
    return computerSubtitle(transport.workspace) + if (offline) tr(" · 重新连接"," · reconnecting") else ""
}

/**
 * Under the empty-chat greeting, once a Mac Studio is paired (openspec unify-chat-into-idea-mode): the
 * folder this conversation runs in, which opens the folder picker, and below it either starter chips
 * (Idea mode on) or the folders used recently. There is no Chat | Code switch: every session is the same.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudioWelcomeFolder() {
    val context = LocalContext.current
    val settings = remember(context) { StudioSettings(context) }
    if (!settings.paired) return
    val activity = remember(context) {
        generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<ComponentActivity>().first()
    }
    val vm: PiSessionViewModel = viewModel(viewModelStoreOwner = activity)
    val state by vm.state.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val enabled = !busy && state.fresh == null && state.boot == Boot.Ready && !state.streaming
    val link = activeStudio()
    val current = state.fresh?.workspaceId ?: link?.workspace
    // The assistant's chat has no folder to choose.
    if (current == app.pi.studio.agent.ASSISTANT_WORKSPACE) return
    val idea = state.ext.ideaMode == true

    fun open(workspace: String) {
        if (workspace == current || !enabled || vm.isTurnRunning()) return
        busy = true
        // The view model's scope, not this composable's: the greeting leaves the screen as soon as
        // an old conversation loads, and that must not cancel the step that replaces it.
        vm.viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { settings.load() }.getOrNull() }
            if (saved == null) { busy = false; return@launch }
            // The chooser sits on an empty chat, so it means "start here": the daemon would otherwise
            // reattach that folder's last live session and drop the user into an old conversation.
            val t0 = android.os.SystemClock.elapsedRealtime()
            val ok = vm.switchStudioAwait(StudioProfile(saved.endpoint, saved.token, workspace))
            android.util.Log.i("PiStudio", "folder switched ok=" + ok + " +" + (android.os.SystemClock.elapsedRealtime() - t0) + "ms")
            if (ok) {
                // Stay busy until the new engine is attached, so a second tap cannot start another
                // switch on top of this one. Then let the session's extensions finish starting:
                // replacing a session under them makes them report a stale context.
                val attached = vm.awaitAttached(workspace, null, timeoutMs = 30_000L)
                if (attached != null) {
                    // A connection that was kept open has nothing left to start.
                    if (!vm.host.lastBootReusedConnection) delay(600)
                    val now = vm.state.value
                    val used = now.meta.messageCount > 0 || now.transcript.any {
                        it !is app.pi.protocol.ModelChange && it !is app.pi.protocol.DateSeparator
                    }
                    // Only an old conversation needs replacing; an empty session already is "start here".
                    if (used && !vm.isTurnRunning()) vm.newSession(quiet = true)
                }
            }
            busy = false
        }
    }

    val palette = PiTheme.palette
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val status = link?.status?.collectAsStateWithLifecycle()?.value
    val live = link?.takeIf {
        isCodeWorkspace(it.workspace) && status == Link.LIVE && lifecycle == Lifecycle.State.RESUMED && state.boot == Boot.Ready
    }
    var branch by remember(live) { mutableStateOf<String?>(null) }
    LaunchedEffect(live) {
        if (live != null) branch = withContext(Dispatchers.IO) {
            runCatching { live.api.branch(live.workspace) }.getOrNull()
        }
    }
    PiCardGroupRow(PiCardGroupPosition.of(0, 1), Modifier.welcomePiece(WelcomePiece.Folder).widthIn(max = 320.dp).fillMaxWidth(),
        enabled = enabled, onClick = { picking = true }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PiIcon(if (current == SCRATCH_WORKSPACE) PiIcons.Lightbulb else PiIcons.Folder, tint = palette.accent)
            Column(Modifier.weight(1f)) {
                Text(current?.let { projectLabel(it) } ?: tr("选择文件夹", "Choose a folder"),
                    style = PiType.rowTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = when {
                    current == null -> tr("电脑上的文件夹", "A folder on your computer")
                    current == SCRATCH_WORKSPACE -> tr("不属于项目的想法与笔记", "Ideas and notes, no project")
                    live == null || branch == null -> tr("项目文件夹", "Project folder")
                    branch.isNullOrEmpty() -> tr("HEAD 已分离", "Detached HEAD")
                    else -> tr("分支：", "Branch: ") + branch
                }
                Text(detail, style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PiIcon(PiIcons.ChevronDown, size = PiIconSize.Inline, tint = palette.muted)
        }
    }
    // Both rows are always laid out in one box, so the greeting does not jump when the bulb is
    // toggled: Idea mode shows conversation starters, otherwise pinned and recent folders.
    LaunchedEffect(context) { PinnedFoldersStore.ensureLoaded(context) }
    val pinnedKeys = PinnedFoldersStore.keys
    val pinnedSet = remember(pinnedKeys) { pinnedKeys.toSet() }
    val recents = remember(current, state.boot, pinnedKeys) {
        welcomeQuickFolders(current, pinnedKeys, settings.recentCodeWorkspaces, limit = 4)
    }
    val hasPinnedQuick = remember(recents, pinnedSet) { recents.any { it in pinnedSet } }
    val hasOtherQuick = remember(recents, pinnedSet) { recents.any { it !in pinnedSet } }
    val startersAlpha by androidx.compose.animation.core.animateFloatAsState(if (idea) 1f else 0f, label = "starters")
    Box(Modifier.welcomePiece(WelcomePiece.Quick).heightIn(min = 72.dp), contentAlignment = Alignment.TopCenter) {
        FlowRow(
            modifier = Modifier
                .graphicsLayer { alpha = startersAlpha }
                .then(if (idea) Modifier else Modifier.clearAndSetSemantics { }),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PiChip(tr("比较方案", "Compare options"), {
                if (!idea) return@PiChip
                StudioPendingDraft.text.value = tr("把这几个方案并排比较，并推荐一个：", "Compare these options side by side and recommend one: ")
            }, leadingIcon = PiIcons.Compare, enabled = idea)
            PiChip(tr("画个流程", "Sketch a flow"), {
                if (!idea) return@PiChip
                StudioPendingDraft.text.value = tr("把这个流程一步步画出来：", "Sketch the flow, step by step, for ")
            }, leadingIcon = PiIcons.Network, enabled = idea)
            PiChip(tr("规划构建", "Plan a build"), {
                if (!idea) return@PiChip
                StudioPendingDraft.text.value = tr("帮我规划怎么实现：", "Help me plan how to build ")
            }, leadingIcon = PiIcons.Checklist, enabled = idea)
        }
        if (!idea && recents.isNotEmpty()) Column(
            modifier = Modifier.graphicsLayer { alpha = 1f - startersAlpha },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val quickHeading = when {
                hasPinnedQuick && hasOtherQuick -> tr("已置顶与最近", "Pinned & recent")
                hasPinnedQuick -> tr("已置顶的文件夹", "Pinned folders")
                else -> tr("最近使用的文件夹", "Recent folders")
            }
            Text(quickHeading, style = PiType.caption, color = palette.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recents.forEach { workspace ->
                    val icon = when {
                        workspace in pinnedSet -> PiIcons.Pin
                        workspace == SCRATCH_WORKSPACE -> PiIcons.Lightbulb
                        else -> PiIcons.Folder
                    }
                    PiChip(projectLabel(workspace), { open(workspace) },
                        leadingIcon = icon, enabled = enabled)
                }
            }
        }
    }
    if (picking) StudioTargetDialog(onDismiss = { picking = false }, chooseFolder = true)
}

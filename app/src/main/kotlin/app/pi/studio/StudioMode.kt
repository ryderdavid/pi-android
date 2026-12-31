package app.pi.studio

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pi.PiApplication
import app.pi.i18n.tr
import app.pi.remote.Link
import app.pi.remote.RemoteTailscaleTransport
import app.pi.studio.chat.chooseDraftProject
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiDialogAction
import app.pi.ui.components.PiDialogActions
import app.pi.ui.components.PiDialogBody
import app.pi.ui.components.PiDialogTitle
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.requestDraftFocus
import app.pi.ui.screens.WelcomePiece
import app.pi.ui.screens.welcomePiece
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The engine of the page this is on: Coding's, unless the page says otherwise (openspec add-research-tab D3). */
internal val LocalEngineHost = androidx.compose.runtime.staticCompositionLocalOf { PiApplication.instance.container.engineHost }

@Composable
internal fun activeStudio(): RemoteTailscaleTransport? {
    val session by LocalEngineHost.current.session.collectAsStateWithLifecycle()
    return session?.process as? RemoteTailscaleTransport
}

/** True when the session is attached to the Mac's Scratch workspace. */
@Composable
internal fun studioScratch(): Boolean = activeStudio()?.workspace == SCRATCH_WORKSPACE

/** A workspace as the owner reads it: "Scratch", or the project's folder. */
internal fun projectLabel(workspace: String): String =
    if (workspace == SCRATCH_WORKSPACE) if (app.pi.studio.research.ResearchStore.offered) tr("研究", "Research") else tr("Scratch 草稿区", "Scratch")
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
            // Research is always on the computer: there is no other place to choose.
            if (app.pi.ui.screens.LocalChatChrome.current != null) PiDialogBody(tr("连接恢复后会自动继续。", "This goes on by itself as soon as your computer can be reached."))
            else {
                PiDialogBody(tr("正在恢复远程会话。也可选择本机运行，新命令不会自动转发。",
                    "Pi is restoring your remote session. Commands stay on the target you chose."))
                StudioTarget()
            }
            PiDialogActions { PiDialogAction(tr("等待","Keep waiting"), { prompt = false }, false) }
        }
    }
    return computerSubtitle(transport.workspace) + if (offline) tr(" · 重新连接"," · reconnecting") else ""
}

/** The destination of the empty draft, independent of the pairing/target settings. */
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
    var picking by remember { mutableStateOf(false) }
    val link = activeStudio()
    val current = state.fresh?.workspaceId ?: link?.workspace
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val status = link?.status?.collectAsStateWithLifecycle()?.value
    val live = link?.takeIf {
        it.workspace == current && isCodeWorkspace(it.workspace) && status == Link.LIVE &&
            lifecycle == Lifecycle.State.RESUMED && state.boot == Boot.Ready
    }
    var branch by remember(live) { mutableStateOf<String?>(null) }
    LaunchedEffect(live) {
        if (live != null) branch = withContext(Dispatchers.IO) {
            runCatching { live.api.branch(live.workspace) }.getOrNull()
        }
    }

    fun finish(target: String?) {
        picking = false
        if (target != null && target != current) vm.chooseDraftProject(target)
        else vm.requestDraftFocus()
    }
    DraftProjectRow(current, branch,
        onPick = { picking = true },
        // Where Research is there, a coding chat always has a project (openspec add-research-tab).
        onClear = if (app.pi.studio.research.ResearchStore.offered) null else ({ finish(SCRATCH_WORKSPACE) }),
        modifier = Modifier.welcomePiece(WelcomePiece.Folder),
    )
    if (picking) {
        LaunchedEffect(context) { PinnedFoldersStore.ensureLoaded(context) }
        val known = knownDraftProjects(current, PinnedFoldersStore.keys,
            listOfNotNull(settings.defaultCodeWorkspace) + settings.recentCodeWorkspaces)
        DraftProjectSheet(current, known, load = {
            withContext(Dispatchers.IO) { checkNotNull(settings.load()).api().workspaces() }.filterNot { app.pi.studio.research.ResearchStore.owns(it.id) }
        }, onSelect = { finish(it) }, onDismiss = { finish(null) })
    }
}

@Composable
internal fun DraftProjectRow(
    current: String?,
    branch: String?,
    onPick: () -> Unit,
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = PiTheme.palette
    val selected = current != null && isCodeWorkspace(current)
    PiCardGroupRow(PiCardGroupPosition.Single, modifier.widthIn(max = 320.dp).fillMaxWidth(),
        contentPadding = PaddingValues(0.dp), onClick = onPick) {
        Row(Modifier.padding(start = 14.dp, end = if (selected) 4.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PiIcon(if (current == SCRATCH_WORKSPACE) PiIcons.Lightbulb else PiIcons.Folder, tint = palette.accent)
            Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                val title = when (current) {
                    null -> tr("选择文件夹", "Choose a folder")
                    SCRATCH_WORKSPACE -> tr("无项目", "No project")
                    else -> projectLabel(current)
                }
                Text(title, style = PiType.rowTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = when {
                    current == null -> tr("电脑上的文件夹", "A folder on your computer")
                    current == SCRATCH_WORKSPACE -> tr("想法与笔记", "Ideas and notes")
                    branch == null -> tr("项目文件夹", "Project folder")
                    branch.isEmpty() -> tr("HEAD 已分离", "Detached HEAD")
                    else -> tr("分支：", "Branch: ") + branch
                }
                Text(detail, style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PiIcon(PiIcons.ChevronDown, size = PiIconSize.Inline, tint = palette.muted)
            if (selected && onClear != null) PiIconSquareButton(PiIcons.Close, tr("清除项目", "Clear project"), onClear,
                size = 48.dp, tint = palette.muted)
        }
    }
}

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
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
import app.pi.ui.components.PiSegmentedControl
import app.pi.ui.components.PiType
import app.pi.ui.switchStudio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.viewModelScope
import app.pi.studio.chat.awaitAttached
import app.pi.studio.chat.switchStudioAwait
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

/** Chat when the session is attached to the Mac's Chat workspace; before attach, the saved choice. */
@Composable
internal fun studioChatMode(): Boolean {
    val context = LocalContext.current
    val settings = remember(context) { StudioSettings(context) }
    val link = activeStudio()
    return if (link != null) link.workspace == CHAT_WORKSPACE else settings.chat
}

internal fun projectLabel(workspace: String): String =
    workspace.removePrefix("repo:").removePrefix("worktree:").replace(":", " / ")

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
    val place = if (transport.workspace == CHAT_WORKSPACE) tr("聊天", "Chat") else projectLabel(transport.workspace)
    return "$place · " + tr("电脑", "Computer") + if (offline) tr(" · 重新连接"," · reconnecting") else ""
}

/** Chat | Code under the empty-chat greeting, only once a Mac Studio is paired. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudioWelcomeMode() {
    val context = LocalContext.current
    val settings = remember(context) { StudioSettings(context) }
    if (!settings.paired) return
    val activity = remember(context) {
        generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<ComponentActivity>().first()
    }
    val vm: PiSessionViewModel = viewModel(viewModelStoreOwner = activity)
    val state by vm.state.collectAsStateWithLifecycle()
    val chat = studioChatMode()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val enabled = !busy && state.boot == Boot.Ready && !state.streaming

    fun select(toChat: Boolean, project: String? = null) {
        if ((project == null && toChat == chat) || !enabled || vm.isTurnRunning()) return
        busy = true
        // The view model's scope, not this composable's: the greeting leaves the screen as soon as
        // an old conversation loads, and that must not cancel the step that replaces it.
        vm.viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { settings.load() }.getOrNull() }
            val workspace = project ?: if (toChat) CHAT_WORKSPACE else settings.codeStartWorkspace
            if (saved == null || workspace == null) {
                busy = false
                picking = saved != null
                return@launch
            }
            // The switch sits on an empty chat, so it means "start here": the daemon would otherwise
            // reattach the other mode's last live session and drop the user into an old conversation.
            val t0 = android.os.SystemClock.elapsedRealtime()
            android.util.Log.i("PiStudio", "mode tap -> " + (if (toChat) "chat" else "code"))
            val ok = vm.switchStudioAwait(StudioProfile(saved.endpoint, saved.token, workspace))
            android.util.Log.i("PiStudio", "mode switched ok=" + ok + " +" + (android.os.SystemClock.elapsedRealtime() - t0) + "ms")
            if (ok) {
                // Stay busy until the new engine is attached, so a second tap cannot start another
                // switch on top of this one. Then let the session's extensions finish starting:
                // replacing a session under them makes them report a stale context.
                val attached = vm.awaitAttached(workspace, null, timeoutMs = 30_000L)
                android.util.Log.i("PiStudio", "mode attached=" + (attached != null) + " +" + (android.os.SystemClock.elapsedRealtime() - t0) + "ms")
                if (attached != null) {
                    // A connection that was kept open has nothing left to start.
                    if (!vm.host.lastBootReusedConnection) delay(600)
                    val now = vm.state.value
                    val used = now.meta.messageCount > 0 || now.transcript.any {
                        it !is app.pi.protocol.ModelChange && it !is app.pi.protocol.DateSeparator
                    }
                    android.util.Log.i("PiStudio", "mode used=" + used + " count=" + now.meta.messageCount)
                    // Only an old conversation needs replacing; an empty session already is "start here".
                    if (used && !vm.isTurnRunning()) vm.newSession(quiet = true)
                }
            }
            busy = false
        }
    }

    val palette = PiTheme.palette
    Spacer(Modifier.height(18.dp))
    PiSegmentedControl(
        options = listOf("chat" to tr("聊天", "Chat"), "code" to tr("代码", "Code")),
        selected = if (chat) "chat" else "code",
        onSelect = { select(it == "chat") },
        modifier = Modifier.widthIn(max = 240.dp).fillMaxWidth(),
        enabled = enabled,
    )
    Spacer(Modifier.height(8.dp))
    val link = activeStudio()?.takeIf { isCodeWorkspace(it.workspace) }
    val current = link?.workspace ?: settings.codeStartWorkspace
    val recents = remember(chat, current, state.boot) { settings.recentCodeWorkspaces.filter { it != current }.take(3) }
    Box(Modifier.heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
        if (chat) Text(
            text = tr("聊天用于查资料、记笔记和构思。", "Chat is for research, notes and ideas."),
            style = PiType.caption,
            color = palette.muted,
            textAlign = TextAlign.Center,
        ) else {
            val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
            val status = link?.status?.collectAsStateWithLifecycle()?.value
            val live = link?.takeIf { status == Link.LIVE && lifecycle == Lifecycle.State.RESUMED && state.boot == Boot.Ready }
            var branch by remember(live) { mutableStateOf<String?>(null) }
            LaunchedEffect(live) {
                if (live != null) branch = withContext(Dispatchers.IO) {
                    runCatching { live.api.branch(live.workspace) }.getOrNull()
                }
            }
            PiCardGroupRow(PiCardGroupPosition.of(0, 1), Modifier.widthIn(max = 320.dp).fillMaxWidth(),
                enabled = enabled, onClick = { picking = true }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PiIcon(PiIcons.Folder, tint = palette.accent)
                    Column(Modifier.weight(1f)) {
                        Text(current?.let { projectLabel(it) } ?: tr("选择工作区", "Choose workspace"),
                            style = PiType.rowTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val detail = when {
                            link == null -> tr("起始工作区", "Starting workspace")
                            branch == null -> tr("当前工作区", "Current workspace")
                            branch.isNullOrEmpty() -> tr("HEAD 已分离", "Detached HEAD")
                            else -> tr("分支：", "Branch: ") + branch
                        }
                        Text(detail, style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PiIcon(PiIcons.ChevronDown, size = PiIconSize.Inline, tint = palette.muted)
                }
            }
        }
    }
    // Both rows are always laid out in one box, so its height is the same in both modes: Chat shows
    // conversation starters, Code shows the projects used most recently.
    val startersAlpha by androidx.compose.animation.core.animateFloatAsState(if (chat) 1f else 0f, label = "starters")
    Spacer(Modifier.height(10.dp))
    Box(contentAlignment = Alignment.TopCenter) {
        FlowRow(
            modifier = Modifier
                .graphicsLayer { alpha = startersAlpha }
                .then(if (chat) Modifier else Modifier.clearAndSetSemantics { }),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PiChip(tr("比较方案", "Compare options"), {
                if (!chat) return@PiChip
                StudioPendingDraft.text.value = tr("把这几个方案并排比较，并推荐一个：", "Compare these options side by side and recommend one: ")
            }, leadingIcon = PiIcons.Compare, enabled = chat)
            PiChip(tr("画个流程", "Sketch a flow"), {
                if (!chat) return@PiChip
                StudioPendingDraft.text.value = tr("把这个流程一步步画出来：", "Sketch the flow, step by step, for ")
            }, leadingIcon = PiIcons.Network, enabled = chat)
            PiChip(tr("规划构建", "Plan a build"), {
                if (!chat) return@PiChip
                StudioPendingDraft.text.value = tr("帮我规划怎么实现：", "Help me plan how to build ")
            }, leadingIcon = PiIcons.Checklist, enabled = chat)
        }
        if (!chat && recents.isNotEmpty()) Column(
            modifier = Modifier.graphicsLayer { alpha = 1f - startersAlpha },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(tr("最近使用的工作区", "Recent workspaces"), style = PiType.caption, color = palette.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recents.forEach { workspace ->
                    PiChip(projectLabel(workspace), { select(false, workspace) }, leadingIcon = PiIcons.Folder, enabled = enabled)
                }
            }
        }
    }
    if (picking) StudioTargetDialog(onDismiss = { picking = false }, chooseFolder = true)
}

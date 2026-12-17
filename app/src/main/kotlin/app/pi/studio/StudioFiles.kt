package app.pi.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import app.pi.ui.components.*
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.screens.FloatingTopCapsule
import app.pi.ui.screens.FloatingCapsuleIcon
import app.pi.knowledge.StudioModeControl
import app.pi.knowledge.projectLabel
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.PiApplication
import app.pi.i18n.tr
import app.pi.protocol.transport.WorkspaceEntry
import app.pi.remote.*
import app.pi.ui.theme.piWidthClass
import app.pi.ui.PiSessionViewModel
import app.pi.ui.screens.SessionChangesSheet
import app.pi.ui.screens.ProjectFile
import app.pi.ui.screens.WorkspaceFiles
import app.pi.ui.screens.WorkspaceOpen
import app.pi.ui.screens.CodeBody
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.*

@Composable
private fun activeStudio(): RemoteTailscaleTransport? {
    val session by PiApplication.instance.container.engineHost.session.collectAsStateWithLifecycle()
    return session?.process as? RemoteTailscaleTransport
}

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
            PiDialogTitle(tr("正在重新连接 Mac Studio","Reconnecting to Mac Studio"))
            PiDialogBody(tr("正在恢复远程会话。也可选择本机运行，新命令不会自动转发。",
                "Pi is restoring your remote session. Commands stay on the target you chose."))
            StudioTarget()
            PiDialogActions { PiDialogAction(tr("等待","Keep waiting"), { prompt = false }, false) }
        }
    }
    return "Mac Studio · " + projectLabel(transport.workspace) +
        if (offline) tr(" · 重新连接"," · reconnecting") else ""
}

@Composable
internal fun StudioFiles(padding: PaddingValues, model: PiSessionViewModel, onBack: () -> Unit) {
    val transport = activeStudio()
    if (transport == null) {
        Column(Modifier.padding(padding).padding(PiSpacing.pageHorizontal),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
            PiTextAction(tr("返回","Back"), onBack, leadingIcon = PiIcons.ArrowBack)
            Text(tr("Mac Studio 未连接","Mac Studio is disconnected"), style = PiType.rowTitle)
            StudioTarget()
        }
        return
    }
    key(transport) { WorkspaceBrowser(transport, model, padding, onBack) }
}

@Composable
private fun WorkspaceBrowser(link: RemoteTailscaleTransport, model: PiSessionViewModel, padding: PaddingValues, onBack: () -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    val provider = remember(link, revision) { link.api.workspace(link.workspace) }
    val wide = piWidthClass().isTwoPane
    var folder by rememberSaveable { mutableStateOf("") }
    var file by rememberSaveable { mutableStateOf<String?>(null) }
    var diff by rememberSaveable { mutableStateOf(false) }
    val viewing = file != null || diff
    val failed = tr("无法读取。请检查连接和路径。","Couldn’t read this path. Check the connection and try again.")
    val noDiff = tr("分支或更改不可用。","Couldn’t read changes. Check the connection and Git workspace.")
    val binary = tr("二进制文件","Binary file")
    val clipped = tr("仅显示前 256 KiB","Showing the first 256 KiB")
    fun up() {
        when {
            viewing -> { file = null; diff = false }
            folder.isNotEmpty() -> folder = folder.substringBeforeLast('/', "")
            else -> onBack()
        }
    }
    var showChanges by rememberSaveable { mutableStateOf(false) }
    BackHandler { up() }
    if (showChanges) {
        val current by model.state.collectAsStateWithLifecycle()
        val host = model.host.session.value
        val cwd = host?.commands?.stateStore?.state?.value?.cwd.orEmpty()
        val transcript = current.transcript
        val changed = remember(transcript, cwd) {
            WorkspaceFiles.changedFiles(transcript, guestWorkspace = cwd)
        }
        val open: (ProjectFile) -> Unit = { entry ->
            showChanges = false
            diff = false
            file = entry.path.removePrefix(cwd.trimEnd('/') + "/")
        }
        SessionChangesSheet(
            pendingWrite = WorkspaceFiles.pendingWrite(transcript),
            changed = changed,
            transcript = transcript,
            guestWorkspace = cwd,
            onClose = { showChanges = false },
            onOpenFile = open,
            onMenuFile = open,
        )
    }
    val palette = PiTheme.palette
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = PiSpacing.composerPageMargin),
        verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
        Row(Modifier.fillMaxWidth().padding(top = PiSpacing.blockGap), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
            Box(Modifier.weight(1f)) {
                FloatingTopCapsule(false) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FloatingCapsuleIcon(::up, tr("返回","Back"), PiIcons.ArrowBack)
                        Text(projectLabel(link.workspace), Modifier.padding(end = PiSpacing.cardPadding),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = PiType.rowTitle, color = palette.text)
                    }
                }
            }
            StudioModeControl(reader = false)
            FloatingTopCapsule(false) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 42.dp)) {
                    val pending = LocalPreparedProject.current
                    app.pi.knowledge.ProjectInspector(link, pending.value == link.workspace) { pending.value = null }
                    StudioTarget(compact = true)
                    PiIconSquareButton(PiIcons.Refresh, tr("刷新","Refresh"), { revision++ })
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
            PiChip(tr("文件","Files"), { diff = false; file = null; folder = "" }, selected = !diff, leadingIcon = PiIcons.Folder)
            PiChip(tr("本会话改动","Session changes"), { showChanges = true })
            PiChip(tr("Git 差异","Git diff"), { file = null; diff = true }, selected = diff)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
            if (wide || !viewing) key(folder, revision) {
                var rows by remember { mutableStateOf<List<WorkspaceEntry>?>(null) }
                var error by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    try { rows = provider.listFiles(folder).sortedWith(
                        compareByDescending<WorkspaceEntry> { it.directory }.thenBy { it.path.lowercase() }) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = true }
                }
                val entries = rows.orEmpty()
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PiSpacing.composerChipGap)) {
                    item {
                        if (folder.isNotEmpty()) PiTextAction("/$folder", {
                            folder = folder.substringBeforeLast('/', ""); file = null; diff = false
                        }, leadingIcon = PiIcons.ArrowBack)
                        when {
                            error -> Text(failed, color = palette.error, style = PiType.body)
                            rows == null -> PiSpinner()
                            entries.isEmpty() -> Text(tr("空文件夹","Empty directory"), style = PiType.body, color = palette.muted)
                        }
                    }
                    itemsIndexed(entries, key = { _, entry -> entry.path }) { index, entry ->
                        PiCardGroupRow(PiCardGroupPosition.of(index, entries.size), Modifier.fillMaxWidth(), onClick = {
                            diff = false
                            if (entry.directory) { folder = entry.path; file = null } else file = entry.path
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
                                PiIcon(if (entry.directory) PiIcons.Folder else PiIcons.FileText,
                                    tint = if (entry.directory || entry.path == file) palette.accent else palette.muted)
                                Text(entry.path.substringAfterLast('/'), Modifier.weight(1f),
                                    color = if (entry.path == file) palette.accent else palette.text,
                                    style = PiType.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (entry.directory) PiIcon(PiIcons.ChevronRight, size = PiIconSize.Inline, tint = palette.muted)
                            }
                        }
                    }
                }
            }
            if (viewing) key(file, diff, revision) {
                var preview by remember { mutableStateOf<String?>(null) }
                var notice by remember { mutableStateOf<String?>(null) }
                val clean = tr("没有更改","No changes")
                LaunchedEffect(Unit) {
                    preview = try {
                        if (diff) {
                            val response = provider.changes()
                            val files = response.getValue("files").jsonArray
                            buildString {
                                appendLine(response.getValue("branch").jsonPrimitive.content)
                                if (files.isEmpty()) appendLine(clean)
                                files.forEach { row ->
                                    appendLine(row.jsonObject.getValue("status").jsonPrimitive.content +
                                        "  " + row.jsonObject.getValue("file").jsonPrimitive.content)
                                }
                                appendLine()
                                append(response.getValue("diff").jsonPrimitive.content)
                            }
                        } else {
                            val bytes = provider.readFile(checkNotNull(file), 0L, 262144)
                            if (bytes.contains(0)) {
                                notice = binary
                                null
                            } else {
                                if (bytes.size == 262144) notice = clipped
                                bytes.toString(Charsets.UTF_8)
                            }
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { notice = if (diff) noDiff else failed; null }
                }
                Column(Modifier.weight(if (wide) 1.7f else 1f)) {
                    Text(file ?: tr("更改","Changes"), Modifier.padding(vertical = PiSpacing.blockGap),
                        style = PiType.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    notice?.let { Text(it, style = PiType.caption, color = palette.muted) }
                    val source = preview
                    if (source == null) {
                        if (notice == null) PiSpinner()
                    } else if (diff) StudioDiff(source)
                    else {
                        val context = LocalContext.current
                        val opened = remember(source) {
                            val lines = source.lines().flatMap { it.chunked(2048).ifEmpty { listOf("") } }
                            WorkspaceOpen.Text(lines, totalLines = null, truncated = notice != null)
                        }
                        CodeBody(opened, checkNotNull(file), initialLine = null, loadingMore = false,
                            onLoadMoreLines = {}, onMessage = {
                                android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
                            })
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioDiff(source: String) {
    val palette = PiTheme.palette
    val lines = remember(source) { source.lines().flatMap { it.chunked(2048).ifEmpty { listOf("") } } }
    SelectionContainer {
        LazyColumn {
            items(lines) { line ->
                Text(line, Modifier.horizontalScroll(rememberScrollState()), style = PiType.code, softWrap = false,
                    color = when {
                        line.startsWith("+") -> palette.accent
                        line.startsWith("-") -> palette.error
                        else -> palette.text
                    })
            }
        }
    }
}

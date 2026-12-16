package app.pi.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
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
        AlertDialog(onDismissRequest = { prompt = false },
            title = { Text(tr("正在重新连接 Mac Studio","Reconnecting to Mac Studio")) },
            text = { Text(tr("正在恢复远程会话。也可选择本机运行，新命令不会自动转发。",
                "Pi is restoring your remote session. You can switch to this device. Commands stay on the target you chose.")) },
            confirmButton = { StudioTarget() },
            dismissButton = { TextButton(onClick = { prompt = false }) { Text(tr("等待","Keep waiting")) } })
    }
    return "Mac Studio · " + transport.workspace.removePrefix("repo:") +
        if (offline) tr(" · 重新连接"," · reconnecting") else ""
}

@Composable
internal fun StudioFiles(padding: PaddingValues, model: PiSessionViewModel, onBack: () -> Unit) {
    val transport = activeStudio()
    if (transport == null) {
        Column(Modifier.padding(padding).padding(16.dp)) {
            TextButton(onClick = onBack) { Text(tr("返回","Back")) }
            Text(tr("Mac Studio 未连接","Mac Studio is disconnected"))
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
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton(onClick = ::up) { Text(tr("返回","Back")) }
            Text("Mac Studio · " + link.workspace.removePrefix("repo:"), Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { revision++ }) { Text(tr("刷新","Refresh")) }
        }
        StudioTarget()
        val pending=LocalPreparedProject.current
        app.pi.knowledge.ProjectInspector(link,pending.value==link.workspace){pending.value=null}
        Row {
            TextButton(onClick = { diff = false; file = null; folder = "" }) { Text(tr("文件","Files")) }
            TextButton(onClick = { showChanges = true }) { Text(tr("本会话改动","Session changes")) }
            TextButton(onClick = { file = null; diff = true }) { Text(tr("Git 差异","Git diff")) }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (wide || !viewing) key(folder, revision) {
                var rows by remember { mutableStateOf<List<WorkspaceEntry>?>(null) }
                var error by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    try { rows = provider.listFiles(folder).sortedWith(
                        compareByDescending<WorkspaceEntry> { it.directory }.thenBy { it.path.lowercase() }) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = true }
                }
                LazyColumn(Modifier.weight(1f)) {
                    item {
                        Text("/" + folder, Modifier.padding(10.dp), style = MaterialTheme.typography.labelLarge)
                        if (folder.isNotEmpty()) TextButton(onClick = {
                            folder = folder.substringBeforeLast('/', ""); file = null; diff = false
                        }) { Text(tr("上一级","Parent folder")) }
                        when {
                            error -> Text(failed)
                            rows == null -> LinearProgressIndicator()
                            rows?.isEmpty() == true -> Text(tr("空文件夹","Empty directory"))
                        }
                    }
                    items(rows.orEmpty(), key = { it.path }) { entry ->
                        val color = if (entry.path == file) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        Surface(shape = MaterialTheme.shapes.medium, color = color,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), onClick = {
                                diff = false
                                if (entry.directory) { folder = entry.path; file = null } else file = entry.path
                            }) {
                            Text(entry.path.substringAfterLast('/') + if (entry.directory) "/" else "",
                                Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge,
                                color = if (entry.directory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            if (viewing) key(file, diff, revision) {
                var preview by remember { mutableStateOf<String?>(null) }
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
                            if (bytes.contains(0)) binary else bytes.toString(Charsets.UTF_8) +
                                if (bytes.size == 262144) "\n\n" + clipped else ""
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { if (diff) noDiff else failed }
                }
                Column(Modifier.weight(if (wide) 1.7f else 1f)) {
                    Text(file ?: tr("更改","Changes"), style = MaterialTheme.typography.labelLarge)
                    if (preview == null) LinearProgressIndicator()
                    val lines = remember(preview) { preview.orEmpty().lines().flatMap { it.chunked(2048).ifEmpty { listOf("") } } }

                    SelectionContainer {
                        LazyColumn {
                            items(lines) { line ->
                                Text(line, Modifier.horizontalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall, softWrap = false,
                                    color = when {
                                        diff && line.startsWith("+") -> MaterialTheme.colorScheme.primary
                                        diff && line.startsWith("-") -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurface
                                    })
                            }
                        }
                    }
                }
            }
        }
    }
}

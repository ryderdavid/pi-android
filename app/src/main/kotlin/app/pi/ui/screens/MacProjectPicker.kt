package app.pi.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import app.pi.i18n.tr
import app.pi.remote.StudioApi
import app.pi.remote.StudioHttpException
import app.pi.remote.Workspace
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.StateTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Mac paths are labels here. Only the paired Mac reads directories or creates a child. */
@Composable
internal fun MacProjectPicker(
    read: (root: String?, path: String, newName: String?) -> StudioApi.FolderLevel,
    select: (root: String, path: String) -> StudioApi.FolderSelection,
    onDismiss: () -> Unit,
    onPick: (Workspace, List<Workspace>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var level by remember { mutableStateOf<StudioApi.FolderLevel?>(null) }
    var naming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val data = level
    val location = data?.let { if (it.path.isEmpty()) it.root else it.root.trimEnd('/') + "/" + it.path }
    val atRoot = data?.path.isNullOrEmpty()
    val children = remember(data) { data?.folders?.map { FolderChild(it.name, it.subfolders) }.orEmpty() }

    // Keep the last good level on screen until the Mac confirms a move. There is never a
    // pending selection behind a newer navigation. Cancelling the sheet cancels the result.
    fun request(create: Boolean = false, operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = when ((e as? StudioHttpException)?.status) {
                    403 -> tr("无法访问此文件夹。请检查 Mac 上的权限。", "Can’t access this folder. Check permissions on the Mac.")
                    404 -> if (data == null) tr("请更新 Mac 上的 Pi Studio。", "Update Pi Studio on the Mac to browse folders.")
                        else tr("找不到此文件夹。请刷新后再试。", "This folder is no longer available. Refresh and try again.")
                    409 -> if (create) tr("名称已存在或位置已更改。请刷新后再试。", "Name taken or location changed. Refresh and try again.")
                        else tr("Mac 上的代码目录已更改。请重新打开选择器。", "The Code folder changed on the Mac. Reopen the picker.")
                    else -> tr("无法连接 Mac 或读取文件夹。", "Couldn’t reach the Mac or read this folder.")
                }
            } finally {
                busy = false
            }
        }
    }
    fun open(path: String, name: String? = null) = request(create = name != null) {
        level = withContext(Dispatchers.IO) { read(data?.root, path, name) }
    }
    LaunchedEffect(Unit) { open("") }

    WsSheet(
        title = tr("Mac 文件夹", "Mac Folder"),
        subtitle = location,
        subtitleMono = true,
        onClose = onDismiss,
        trailing = {
            UseFolderButton(!busy && !atRoot && data?.writable == true) {
                if (data != null) request {
                    val picked = withContext(Dispatchers.IO) { select(data.root, data.path) }
                    onPick(picked.folder, picked.entries)
                }
            }
        },
        navigation = {
            if (data != null && location != null) {
                BackHandler(enabled = !atRoot && !naming) { open(data.path.substringBeforeLast('/', "")) }
                FolderLocationBar(
                    rootLabel = data.root.trimEnd('/').substringAfterLast('/'),
                    volumeRoot = data.root,
                    here = location,
                    onEnter = { open(it.removePrefix(data.root).trimStart('/')) },
                    onNewFolder = if (data.writable) ({ if (!busy) naming = true }) else null,
                )
            }
        },
        scrollKey = location,
        maxBodyHeight = EXTERNAL_SHEET_BODY_MAX - PiSpacing.tapTarget,
        footer = tr("设为项目仅选择对话的起始位置，不复制或移动文件。", "Use Folder sets where this chat starts. No files are copied or moved."),
    ) {
        when {
            busy -> WsNotice(tr("正在访问 Mac…", "Checking the Mac…"))
            error != null -> {
                WsNotice(error.orEmpty(), tone = StateTone.Warning, glyph = "!")
                WsRow(title = tr("刷新", "Refresh"), onClick = { open(data?.path.orEmpty()) })
            }
            data != null && !data.writable -> WsNotice(tr("此文件夹为只读。", "This folder is read-only."), tone = StateTone.Warning, glyph = "!")
            atRoot -> WsNotice(tr("打开项目文件夹或在此处新建一个。", "Open a project folder or create one here."))
        }
        if (data != null && (children.isNotEmpty() || (!atRoot && data.writable))) {
            FolderChildren(children, countsFolders = true) { name ->
                open(if (atRoot) name else data.path + "/" + name)
            }
        }
    }
    if (naming && data != null && location != null) {
        NewFolderDialog(
            parentPath = location,
            onDismiss = { naming = false },
            onCreate = { name -> naming = false; open(data.path, name) },
            nameProblem = { name ->
                when {
                    name.isEmpty() || name.startsWith('.') || name.any { it in "/\\:" || it.isISOControl() } || name.toByteArray().size > 255 ->
                        tr("请输入单个有效的文件夹名称。", "Enter a single valid folder name.")
                    children.any { it.name == name } -> tr("已有同名文件夹。", "There’s already a folder with this name.")
                    else -> null
                }
            },
        )
    }
}

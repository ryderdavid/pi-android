package app.pi.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.remote.StudioApi
import app.pi.remote.StudioHttpException
import app.pi.remote.Workspace
import app.pi.ui.components.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MacProjectPicker(
    list: () -> StudioApi.ProjectFolders,
    create: (String, String) -> Workspace,
    onDismiss: () -> Unit,
    onPick: (Workspace, List<Workspace>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<StudioApi.ProjectFolders?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(reload) {
        snapshot = null
        error = null
        try {
            snapshot = withContext(Dispatchers.IO) { list() }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {
            error = tr("无法读取 Mac 上的文件夹。", "Couldn’t load folders from the Mac.")
        }
    }
    val data = snapshot
    val root = data?.root
    val folders = remember(data) { data?.entries.orEmpty().filter { it.id.startsWith("repo:") }.sortedBy { it.name.lowercase() } }
    PiDialog(onDismissRequest = { if (!busy) onDismiss() }) {
        PiDialogTitle(if (naming) tr("新建文件夹", "New folder") else tr("选择 Mac 上的文件夹", "Choose a Mac folder"))
        if (root != null) PiDialogBody(root, mono = true)
        if (data == null) {
            PiDialogBody(error ?: tr("正在读取文件夹…", "Loading folders…"))
            PiDialogActions {
                PiDialogAction(tr("取消", "Cancel"), onDismiss, false)
                if (error != null) PiDialogAction(tr("重试", "Retry"), { reload++ }, true)
            }
        } else if (naming && root != null) {
            Spacer(Modifier.height(12.dp))
            val clean = name.trim()
            val invalid = clean.startsWith('.') || clean.length > 250 || clean.toByteArray().size > 255 ||
                clean.any { it in "/\\:" || it.isISOControl() }
            PiTextField(name, { name = it; error = null }, Modifier.fillMaxWidth().testTag("mac-folder-name"),
                placeholder = tr("文件夹名称", "Folder name"), enabled = !busy, isError = invalid || error != null,
                supporting = if (invalid) tr("请输入单个有效的文件夹名称。", "Enter a single valid folder name.") else error)
            PiDialogActions {
                PiDialogAction(tr("返回", "Back"), { naming = false; reload++ }, false, enabled = !busy)
                PiDialogAction(tr("创建并使用", "Create and use"), {
                    busy = true
                    scope.launch {
                        val added = try {
                            withContext(Dispatchers.IO) { create(root, clean) }
                        } catch (e: CancellationException) { throw e } catch (e: Exception) {
                            error = if ((e as? StudioHttpException)?.status == 409)
                                tr("名称已存在或目录已更改。请返回刷新。", "Name taken or location changed. Go back to refresh.")
                            else tr("无法创建文件夹。请返回查看 Mac 上的文件夹。", "Couldn’t confirm creation. Go back to check the Mac.")
                            return@launch
                        } finally { busy = false }
                        onPick(added, data.entries + added)
                    }
                }, true, Modifier.testTag("mac-folder-create"), enabled = !busy && clean.isNotEmpty() && !invalid)
            }
        } else {
            if (root == null) PiDialogBody(tr("更新 Mac 服务后可创建文件夹。", "Update the Mac service to create folders."))
            if (folders.isEmpty()) PiDialogBody(tr("还没有项目文件夹。", "No project folders yet."))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 360.dp)) {
                items(folders, key = { it.id }) { folder ->
                    Box(Modifier.fillMaxWidth().clickable { onPick(folder, data.entries) }.heightIn(min = 48.dp),
                        contentAlignment = Alignment.CenterStart) { PiDialogBody(folder.name) }
                }
            }
            PiDialogActions {
                PiDialogAction(tr("取消", "Cancel"), onDismiss, false)
                if (root != null) PiDialogAction(tr("新建文件夹", "New folder"), { naming = true }, true, Modifier.testTag("mac-folder-new"))
            }
        }
    }
}

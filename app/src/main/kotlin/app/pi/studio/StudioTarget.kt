package app.pi.studio

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import app.pi.ui.components.*
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pi.i18n.tr
import app.pi.remote.Workspace
import app.pi.remote.StudioHttpException
import kotlinx.serialization.json.*
import app.pi.ui.PiSessionViewModel
import app.pi.ui.switchStudio
import app.pi.studio.chat.inStudioScratch
import kotlinx.coroutines.*

@Composable
fun StudioTarget(compact: Boolean = false) {
    val context=LocalContext.current
    val settings=remember(context) { StudioSettings(context) }
    var visible by remember { mutableStateOf(false) }
    val label = if (settings.remote) tr("运行目标 · 本地电脑", "Target · Local computer")
        else tr("连接本地电脑", "Connect to local computer")
    if (compact) PiIconSquareButton(PiIcons.Server, label, { visible = true })
    else Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
        PiSecondaryButton(label, { visible = true }, Modifier.widthIn(max = PiMeasure.caption).fillMaxWidth(),
            leadingIcon = PiIcons.Server)
    }
    if (visible) StudioTargetDialog(onDismiss = { visible = false })
}

/** Pairing and target settings. New chats choose their destination in DraftProjectSheet. */
@Composable
internal fun StudioTargetDialog(onDismiss: () -> Unit) {
    val context=LocalContext.current
    val activity=remember(context) {
        generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<ComponentActivity>().first()
    }
    val vm:PiSessionViewModel=viewModel(viewModelStoreOwner=activity)
    val settings=remember(context) { StudioSettings(context) }
    val active = settings.remote
    val scope=rememberCoroutineScope()
    var origin by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var stored by remember { mutableStateOf<StudioProfile?>(null) }
    var options by remember { mutableStateOf<List<Workspace>?>(null) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    // Read at call time: the auto-connect below runs before the next recomposition, when a
    // value computed during composition would still be the empty pre-load token.
    fun token() = secret.ifBlank { stored?.takeIf { it.endpoint==origin }?.token.orEmpty() }
    fun switch(profile:StudioProfile?) {
        if (vm.isTurnRunning()) { error=true; return }
        busy=true
        vm.switchStudio(profile) { ok ->
            busy=false
            if(ok) onDismiss() else error=true
        }
    }
    fun connect(scratch: Boolean) {
        if (scratch && vm.isTurnRunning()) { error = true; return }
        busy = true
        error = false
        val profile = StudioProfile(origin, token(), SCRATCH_WORKSPACE)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val api = profile.api()
                    api.health()
                    // Scratch first, then the projects; an older daemon still calls Scratch "Knowledge".
                    if (scratch) null else api.workspaces().map { if (it.id == SCRATCH_WORKSPACE) it.copy(name = projectLabel(it.id)) else it }
                        .sortedBy { if (it.id == SCRATCH_WORKSPACE) 0 else 1 }
                }
            }
            busy = false
            error = result.isFailure
            // Class name only: the message can carry the endpoint.
            result.exceptionOrNull()?.let { android.util.Log.w("PiStudio", "connect failed: " + it.javaClass.simpleName) }
            if (result.isSuccess) {
                if (scratch) switch(profile) else options = result.getOrNull()
            }
        }
    }
    var savedCode by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    var confirmCode by remember { mutableStateOf(false) }
    var codeError by remember { mutableStateOf<String?>(null) }
    fun saveCodeFolder() {
        val profile = stored ?: return
        val expected = savedCode ?: return
        val next = code.trim()
        confirmCode = false
        busy = true
        codeError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    profile.api().control("code", buildJsonObject {
                        put("folder", next)
                        put("expected", expected)
                        put("confirmed", true)
                    }).getValue("folder").jsonPrimitive.content
                }
            }
            busy = false
            result.onSuccess {
                code = it
                savedCode = it
                if (active && it != expected) switch(StudioProfile(profile.endpoint, profile.token, SCRATCH_WORKSPACE))
            }.onFailure {
                codeError = when ((it as? StudioHttpException)?.status) {
                    400 -> tr("请选择主目录或已挂载磁盘内的现有子文件夹，并确保其中包含已设置的 Scratch 文件夹。",
                        "Choose an existing subfolder of your home or a mounted drive, not the root. It must contain your configured Scratch folder, if any.")
                    409 -> tr("请等待任务结束、关闭终端并重新打开设置。", "Wait for work to finish, close terminals and reopen settings.")
                    else -> tr("无法确认代码文件夹。请重新打开设置检查。", "Couldn’t confirm the code folder. Reopen settings to check.")
                }
            }
        }
    }
    // Scratch's folder on the computer, relative to its code folder. Empty uses the daemon's default.
    var chatFolder by remember { mutableStateOf("") }
    var savedChatFolder by remember { mutableStateOf<String?>(null) }
    fun saveChatFolder() {
        val profile = stored ?: return
        if (vm.isTurnRunning()) { error = true; return }
        busy = true
        error = false
        val folder = chatFolder.trim().trim('/')
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    profile.api().control("chat", kotlinx.serialization.json.buildJsonObject {
                        put("folder", kotlinx.serialization.json.JsonPrimitive(folder))
                    })
                }
            }
            busy = false
            result.exceptionOrNull()?.let { android.util.Log.w("PiStudio", "chat folder refused: " + it.javaClass.simpleName) }
            if (result.isFailure) { error = true; return@launch }
            savedChatFolder = folder
            chatFolder = folder
            // The computer ended the old Scratch session; attach to the new one right away.
            if (active && vm.inStudioScratch()) switch(StudioProfile(profile.endpoint, profile.token, SCRATCH_WORKSPACE))
        }
    }
    LaunchedEffect(Unit) {
        PinnedFoldersStore.ensureLoaded(context)
        stored=withContext(Dispatchers.IO) { runCatching { settings.load() }.getOrNull() }
        origin=stored?.endpoint.orEmpty()
        stored?.let { profile ->
            withContext(Dispatchers.IO) {
                runCatching { profile.api().control("chat").getValue("folder").let { (it as kotlinx.serialization.json.JsonPrimitive).content } }
            }.getOrNull()?.let { savedChatFolder = it; chatFolder = it }
            withContext(Dispatchers.IO) {
                runCatching { profile.api().control("code").getValue("folder").jsonPrimitive.content }
            }.getOrNull()?.let { savedCode = it; code = it }
        }
        busy=false
    }

    val canConnect = !busy && token().isNotBlank() && origin.isNotBlank()
    var filter by remember { mutableStateOf("") }
    val pinnedKeys = PinnedFoldersStore.keys
    val pinnedSet = remember(pinnedKeys) { pinnedKeys.toSet() }
    // Choosing the project Code opens in, not switching to it.
    var pickingDefault by remember { mutableStateOf(false) }
    var defaultCode by remember { mutableStateOf(settings.defaultCodeWorkspace) }
    val palette = PiTheme.palette
    PiDialog(onDismissRequest = { if (!busy) onDismiss() }) {
        val folders = options
        PiDialogTitle(if (folders == null) tr("本地电脑", "Local computer") else tr("选择文件夹", "Choose a folder"))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
            if (folders == null) {
                PiDialogBody(tr("通过 Tailscale 连接。Scratch 无需选择项目文件夹。",
                    "Connect over Tailscale. Scratch needs no project folder."))
                PiTextField(origin, { origin = it.trim(); error = false }, Modifier.fillMaxWidth(),
                    label = tr("Studio 网址", "Studio URL"), enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                PiTextField(secret, { secret = it.trim(); error = false }, Modifier.fillMaxWidth(),
                    label = tr("配对密钥", "Pairing token"), enabled = !busy,
                    placeholder = if (stored?.endpoint == origin) tr("已保存密钥", "Saved token") else "",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation())
                // Where Research is there, it has its own tab, and Coding opens a project from its list.
                if (!(active && (vm.inStudioScratch() || app.pi.studio.research.ResearchStore.offered))) PiPrimaryButton(tr("连接并打开 Scratch", "Connect and open Scratch"), { connect(true) },
                    Modifier.fillMaxWidth(), enabled = canConnect, leadingIcon = PiIcons.Lightbulb)
                PiSecondaryButton(tr("选择文件夹", "Choose a folder"), { connect(false) },
                    Modifier.fillMaxWidth(), enabled = canConnect, leadingIcon = PiIcons.Folder)
                if (stored != null) PiSecondaryButton(
                    tr("首选项目：", "Suggested project: ") + (defaultCode?.let { projectLabel(it) } ?: tr("上次使用的项目", "last project used")),
                    { pickingDefault = true; connect(false) }, Modifier.fillMaxWidth(), enabled = canConnect)
                if (savedCode != null && stored?.endpoint == origin && secret.isBlank()) {
                    PiTextField(code, { code = it; codeError = null; confirmCode = false }, Modifier.fillMaxWidth(),
                        label = tr("代码文件夹", "Code folder"), enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    codeError?.let { PiDialogBody(it) }
                    if (confirmCode) {
                        PiDialogBody(tr("允许手机访问 ${code.trim()} 中的项目？将关闭空闲会话并重新连接 Scratch。不会移动文件。",
                            "Allow this phone to access projects in ${code.trim()}? Idle sessions will close and Studio will reconnect to Scratch. No files will move."))
                        PiPrimaryButton(tr("确认更改", "Confirm change"), { saveCodeFolder() }, Modifier.fillMaxWidth(), enabled = !busy)
                        PiSecondaryButton(tr("取消", "Cancel"), { confirmCode = false }, Modifier.fillMaxWidth(), enabled = !busy)
                    } else if (code.trim() != savedCode) {
                        PiSecondaryButton(tr("更改代码文件夹", "Change code folder"), { confirmCode = true },
                            Modifier.fillMaxWidth(), enabled = !busy && code.isNotBlank())
                    }
                }
                if (savedChatFolder != null) {
                    PiTextField(chatFolder, { chatFolder = it; error = false }, Modifier.fillMaxWidth(),
                        label = tr("Scratch 文件夹", "Scratch folder"), enabled = !busy,
                        placeholder = tr("留空：使用默认文件夹", "Empty: the default folder"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    PiDialogBody(tr("位于电脑代码文件夹内。Scratch 会话在这里运行；其中的 .pi/settings.json 决定 Scratch 使用的模型。",
                        "Inside the code folder on your computer. Scratch conversations run here, and its .pi/settings.json sets the model Scratch starts with."))
                    if (chatFolder.trim().trim('/') != savedChatFolder) PiSecondaryButton(tr("保存 Scratch 文件夹", "Save Scratch folder"),
                        { saveChatFolder() }, Modifier.fillMaxWidth(), enabled = !busy)
                }
            } else {
                PiDialogBody(if (pickingDefault) tr("选择文件夹时首先推荐这个项目。","This project is suggested first when you choose a folder.")
                    else tr("Pi 将在所选的电脑文件夹中运行。","Pi will start in this folder on your computer."))
                if (pickingDefault) PiCardGroupRow(PiCardGroupPosition.of(0, 1), Modifier.fillMaxWidth(), enabled = !busy,
                    onClick = { settings.defaultCodeWorkspace = null; defaultCode = null; pickingDefault = false; options = null }) {
                    Text(tr("上次使用的项目", "Last project used"), style = PiType.rowTitle,
                        color = if (defaultCode == null) palette.accent else palette.text)
                }
                PiSearchField(filter, { filter = it }, tr("查找文件夹", "Find a folder"), Modifier.fillMaxWidth())
                val matches = folders.filter { it.name.contains(filter, ignoreCase = true) && !(pickingDefault && it.id == SCRATCH_WORKSPACE) }
                val pinnedMatches = remember(pinnedKeys, matches, filter) {
                    if (filter.isNotBlank()) emptyList()
                    else resolvePinnedFolders(pinnedKeys, matches) { it.id }
                }
                if (matches.isEmpty()) PiDialogBody(tr("没有匹配的文件夹","No matching folders"))
                val pickWorkspace: (Workspace) -> Unit = { workspace ->
                    if (pickingDefault) {
                        settings.defaultCodeWorkspace = workspace.id; defaultCode = workspace.id
                        pickingDefault = false; options = null
                    } else switch(StudioProfile(origin, token(), workspace.id))
                }
                val selectedId = if (pickingDefault) defaultCode else stored?.workspace
                if (pinnedMatches.isNotEmpty()) {
                    PinnedFolderHeader(pinnedMatches.size)
                    Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.composerChipGap)) {
                        pinnedMatches.forEachIndexed { index, workspace ->
                            val isSelected = selectedId == workspace.id
                            PiCardGroupRow(
                                PiCardGroupPosition.of(index, pinnedMatches.size),
                                Modifier.fillMaxWidth(),
                                enabled = !busy,
                                onClick = { pickWorkspace(workspace) },
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    PiIcon(
                                        if (workspace.id == SCRATCH_WORKSPACE) PiIcons.Lightbulb else PiIcons.Folder,
                                        size = PiIconSize.Inline,
                                        tint = if (isSelected) palette.accent else palette.muted,
                                        contentDescription = null,
                                    )
                                    Text(
                                        workspace.name,
                                        modifier = Modifier.weight(1f),
                                        style = PiType.rowTitle,
                                        color = if (isSelected) palette.accent else palette.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    FolderPinButton(
                                        pinned = true,
                                        enabled = !busy,
                                        onToggle = { PinnedFoldersStore.toggle(context, workspace.id) },
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        tr("所有文件夹", "All folders"),
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                        style = PiTheme.text.meta.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.muted,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.composerChipGap)) {
                    matches.forEachIndexed { index, workspace ->
                        val isSelected = selectedId == workspace.id
                        val isPinned = workspace.id in pinnedSet
                        PiCardGroupRow(
                            PiCardGroupPosition.of(index, matches.size),
                            Modifier.fillMaxWidth(),
                            enabled = !busy,
                            onClick = { pickWorkspace(workspace) },
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                PiIcon(
                                    if (workspace.id == SCRATCH_WORKSPACE) PiIcons.Lightbulb else PiIcons.Folder,
                                    size = PiIconSize.Inline,
                                    tint = if (isSelected) palette.accent else palette.muted,
                                    contentDescription = null,
                                )
                                Text(
                                    workspace.name,
                                    modifier = Modifier.weight(1f),
                                    style = PiType.rowTitle,
                                    color = if (isSelected) palette.accent else palette.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FolderPinButton(
                                    pinned = isPinned,
                                    enabled = !busy,
                                    onToggle = { PinnedFoldersStore.toggle(context, workspace.id) },
                                )
                            }
                        }
                    }
                }
            }
            if (busy) PiSpinner()
            if (error) Text(tr("请检查连接、密钥和正在进行的任务。",
                "Check your connection, token and active turn."), color = palette.error, style = PiType.caption)
        }
        PiDialogActions {
            if (active) PiDialogAction(tr("切换到本机","Use local device"), { switch(null) }, false, enabled = !busy)
            if (folders != null) PiDialogAction(tr("返回","Back"), { options = null; pickingDefault = false }, true, enabled = !busy)
            else PiDialogAction(tr("取消","Cancel"), onDismiss, false, enabled = !busy)
        }
    }
}

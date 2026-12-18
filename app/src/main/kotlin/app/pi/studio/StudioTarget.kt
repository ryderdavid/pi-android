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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pi.i18n.tr
import app.pi.remote.Workspace
import app.pi.ui.PiSessionViewModel
import app.pi.ui.switchStudio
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

/** Pairing and folder choice. [chooseFolder] opens straight on the folder list with the saved pairing. */
@Composable
internal fun StudioTargetDialog(onDismiss: () -> Unit, chooseFolder: Boolean = false) {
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
    fun connect(chat: Boolean) {
        if (chat && vm.isTurnRunning()) { error = true; return }
        busy = true
        error = false
        val profile = StudioProfile(origin, token(), CHAT_WORKSPACE)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val api = profile.api()
                    api.health()
                    if (chat) null else api.workspaces().filter { it.id != CHAT_WORKSPACE }
                }
            }
            busy = false
            error = result.isFailure
            // Class name only: the message can carry the endpoint.
            result.exceptionOrNull()?.let { android.util.Log.w("PiStudio", "connect failed: " + it.javaClass.simpleName) }
            if (result.isSuccess) {
                if (chat) switch(profile) else options = result.getOrNull()
            }
        }
    }
    // Chat's folder on the computer, relative to its code folder. Empty keeps Chat read-only.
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
            // The computer ended the old Chat session; attach to the new one right away.
            if (active && settings.chat) switch(StudioProfile(profile.endpoint, profile.token, CHAT_WORKSPACE))
        }
    }
    LaunchedEffect(Unit) {
        stored=withContext(Dispatchers.IO) { runCatching { settings.load() }.getOrNull() }
        origin=stored?.endpoint.orEmpty()
        stored?.let { profile ->
            withContext(Dispatchers.IO) {
                runCatching { profile.api().control("chat").getValue("folder").let { (it as kotlinx.serialization.json.JsonPrimitive).content } }
            }.getOrNull()?.let { savedChatFolder = it; chatFolder = it }
        }
        busy=false
        if (chooseFolder && stored != null) connect(false)
    }

    val canConnect = !busy && token().isNotBlank() && origin.isNotBlank()
    var filter by remember { mutableStateOf("") }
    // Choosing the project Code opens in, not switching to it.
    var pickingDefault by remember { mutableStateOf(false) }
    var defaultCode by remember { mutableStateOf(settings.defaultCodeWorkspace) }
    val palette = PiTheme.palette
    PiDialog(onDismissRequest = { if (!busy) onDismiss() }) {
        val folders = options
        PiDialogTitle(if (folders == null) tr("本地电脑", "Local computer") else tr("选择项目文件夹", "Choose a project folder"))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
            if (folders == null) {
                PiDialogBody(tr("通过 Tailscale 连接。聊天无需选择文件夹。",
                    "Connect over Tailscale. Chat needs no project folder."))
                PiTextField(origin, { origin = it.trim(); error = false }, Modifier.fillMaxWidth(),
                    label = tr("Studio 网址", "Studio URL"), enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                PiTextField(secret, { secret = it.trim(); error = false }, Modifier.fillMaxWidth(),
                    label = tr("配对密钥", "Pairing token"), enabled = !busy,
                    placeholder = if (stored?.endpoint == origin) tr("已保存密钥", "Saved token") else "",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation())
                if (!settings.chat) PiPrimaryButton(tr("连接并开始聊天", "Connect and start chatting"), { connect(true) },
                    Modifier.fillMaxWidth(), enabled = canConnect, leadingIcon = PiIcons.Lightbulb)
                PiSecondaryButton(tr("选择项目文件夹", "Choose project folder"), { connect(false) },
                    Modifier.fillMaxWidth(), enabled = canConnect, leadingIcon = PiIcons.Folder)
                if (stored != null) PiSecondaryButton(
                    tr("代码默认文件夹：", "Code opens in: ") + (defaultCode?.let { projectLabel(it) } ?: tr("上次使用的项目", "last project used")),
                    { pickingDefault = true; connect(false) }, Modifier.fillMaxWidth(), enabled = canConnect)
                if (savedChatFolder != null) {
                    PiTextField(chatFolder, { chatFolder = it; error = false }, Modifier.fillMaxWidth(),
                        label = tr("聊天文件夹", "Chat folder"), enabled = !busy,
                        placeholder = tr("留空：聊天只读", "Empty: Chat is read-only"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    PiDialogBody(tr("位于电脑代码文件夹内。设置后，聊天可以使用工具、写笔记和保存文件。",
                        "Inside the code folder on your computer. With a folder set, Chat can use tools, write notes and save files there."))
                    if (chatFolder.trim().trim('/') != savedChatFolder) PiSecondaryButton(tr("保存聊天文件夹", "Save Chat folder"),
                        { saveChatFolder() }, Modifier.fillMaxWidth(), enabled = !busy)
                }
            } else {
                PiDialogBody(if (pickingDefault) tr("切换到代码模式时在此文件夹中打开。","Code will open in this folder when you switch to it.")
                    else tr("Pi 将在所选的电脑文件夹中运行。","Pi will start in this folder on your computer."))
                if (pickingDefault) PiCardGroupRow(PiCardGroupPosition.of(0, 1), Modifier.fillMaxWidth(), enabled = !busy,
                    onClick = { settings.defaultCodeWorkspace = null; defaultCode = null; pickingDefault = false; options = null }) {
                    Text(tr("上次使用的项目", "Last project used"), style = PiType.rowTitle,
                        color = if (defaultCode == null) palette.accent else palette.text)
                }
                PiSearchField(filter, { filter = it }, tr("查找文件夹", "Find a folder"), Modifier.fillMaxWidth())
                val matches = folders.filter { it.name.contains(filter, ignoreCase = true) }
                if (matches.isEmpty()) PiDialogBody(tr("没有匹配的文件夹","No matching folders"))
                Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.composerChipGap)) {
                    matches.forEachIndexed { index, workspace ->
                        PiCardGroupRow(PiCardGroupPosition.of(index, matches.size), Modifier.fillMaxWidth(),
                            enabled = !busy, onClick = {
                                if (pickingDefault) {
                                    settings.defaultCodeWorkspace = workspace.id; defaultCode = workspace.id
                                    pickingDefault = false; options = null
                                } else switch(StudioProfile(origin, token(), workspace.id))
                            }) {
                            Text(workspace.name, style = PiType.rowTitle,
                                color = if ((if (pickingDefault) defaultCode else stored?.workspace) == workspace.id) palette.accent else palette.text)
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
            if (folders != null && !chooseFolder) PiDialogAction(tr("返回","Back"), { options = null; pickingDefault = false }, true, enabled = !busy)
            else PiDialogAction(tr("取消","Cancel"), onDismiss, false, enabled = !busy)
        }
    }
}

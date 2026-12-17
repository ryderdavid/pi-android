package app.pi.knowledge

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import app.pi.i18n.tr
import app.pi.ui.components.*
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.serialization.json.*
import kotlinx.coroutines.*

@Composable
internal fun Promotion(model:KnowledgeModel,onProject:(String,(Boolean)->Unit)->Unit) {
    val scope=rememberCoroutineScope()
    var visible by remember { mutableStateOf(false) }
    var repo by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var create by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<JsonObject?>(null) }
    var prepared by remember { mutableStateOf<JsonObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun request() {
        busy=true
        error=null
        val plan=preview
        scope.launch {
            try{
                val result=withContext(Dispatchers.IO) {
                    if(plan==null)model.preview(repo,name,create)
                    else model.prepare(plan.str("nonce"))
                }
                if(plan==null)preview=result else prepared=result
            }catch(e:Exception){
                if(e is CancellationException)throw e
                error=if(plan==null)tr("无法预览。请检查项目名称和对话内容。","Couldn’t preview. Check the project name and the conversation.")
                    else tr("无法确认准备结果。重试前请检查目标目录和 Beads。","Preparation could not be confirmed. Check the destination and Beads before retrying.")
                preview=null
            }finally{busy=false}
        }
    }

    PiTextAction(if (prepared == null) tr("转为项目","Promote to Project") else tr("打开项目","Open project"),
        { visible = true }, leadingIcon = PiIcons.CreateNewFolder)
    if (!visible) return
    val plan = preview
    val done = prepared
    val title = when {
        done != null -> tr("项目准备完成","Project prepared")
        plan != null -> tr("检查移交内容","Review handoff")
        else -> tr("转为项目","Promote to Project")
    }
    fun close() {
        if (!busy) { visible = false; preview = null; error = null }
    }
    PiDialog(onDismissRequest = ::close) {
        PiDialogTitle(title, Modifier.padding(bottom = PiSpacing.blockGap))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
            when {
                done != null -> {
                    HandoffText(done.str("cwd"), mono = true)
                    HandoffText("Beads · " + done.str("epic"))
                    HandoffText(tr("打开项目会启动 Pi 会话并关闭之前的终端。点击发送才会提交指令。",
                        "Opening this project starts a Mac session and closes the previous project’s terminals. Nothing runs until you send a request."))
                }
                plan != null -> {
                    HandoffText(plan.str("destination"), mono = true)
                    val base = plan.str("head").take(10)
                    HandoffText(plan.str("branch") + " · " + base.ifBlank { tr("新仓库","New repository") }, mono = true)
                    HandoffText(if (plan.str("board") == "local") tr("项目任务板","Project Beads board")
                        else tr("个人任务板","Personal Beads board"))
                    HandoffText(tr("将创建分支、OpenSpec 文档和任务。请检查以下内容中是否有隐私信息。",
                        "Prepare creates a branch, OpenSpec files and Beads issues. Check the text below for private details."))
                    PiCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(PiSpacing.cardPadding)) {
                        SelectionContainer { Text(plan.str("brief"), style = PiType.body, color = PiTheme.palette.text) }
                    }
                }
                else -> {
                    PiSegmentedControl(listOf("existing" to tr("现有项目","Existing"), "new" to tr("新建项目","New project")),
                        if (create) "new" else "existing", { create = it == "new" }, enabled = !busy)
                    PiTextField(repo, { repo = it.trim() }, label = tr("项目目录","Project folder"), placeholder = "pi-android", enabled = !busy)
                    PiTextField(name, { name = it.trim() }, label = tr("变更名称","Change name"), placeholder = "add-search", enabled = !busy)
                    HandoffText(tr("预览时不会创建文件。","You can review the text and destination before creating files."))
                }
            }
            if (busy) PiSpinner()
            error?.let { Text(it, color = PiTheme.palette.error, style = PiType.body) }
        }
        PiDialogActions {
            PiDialogAction(tr("关闭","Close"), ::close, primary = false, enabled = !busy)
            PiDialogAction(when {
                done != null -> tr("在项目中打开","Open in Projects")
                plan == null -> tr("预览","Preview")
                else -> tr("准备项目","Prepare project")
            }, {
                if (done == null) request()
                else {
                    busy = true
                    onProject(done.str("workspaceId")) { ok ->
                        busy = false
                        if (ok) { visible = false; prepared = null; preview = null }
                        else error = tr("请检查项目是否空闲。","Check that the current project is idle.")
                    }
                }
            }, primary = true, enabled = !busy && repo.isNotBlank() && name.isNotBlank())
        }
    }
}

@Composable
private fun HandoffText(text: String, mono: Boolean = false) {
    Text(text, color = PiTheme.palette.text, style = if (mono) PiType.code else PiType.body)
}

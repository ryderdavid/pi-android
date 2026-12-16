package app.pi.knowledge

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

@Composable
internal fun Promotion(model:KnowledgeModel,onProject:(String,(Boolean)->Unit)->Unit) {
    val tr=LocalStudioStrings.current
    val scope=rememberCoroutineScope()
    var visible by remember { mutableStateOf(false) }
    var repo by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var create by remember { mutableStateOf(false) }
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
    TextButton(onClick={visible=true}){ Text(if(prepared==null)tr("转为项目","Promote to Project") else tr("打开已准备的项目","Open prepared project")) }
    if(!visible)return
    val done=prepared
    val plan=preview
    AlertDialog(onDismissRequest={if(!busy)visible=false},
        title={Text(if(done!=null)tr("项目准备完成","Project prepared") else if(plan!=null)tr("检查移交内容","Review handoff") else tr("转为项目","Promote to Project"))},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                when {
                    done!=null -> {
                        Text(done.str("cwd"))
                        Text("Beads · "+done.str("epic"))
                        Text(tr("打开项目会在 Mac 上启动 Pi 会话。只有点击发送才会提交指令。请先完成当前项目的任务。","Opening this project starts its Pi session on the Mac. No instructions will be sent until you choose Send. Finish any running project work first."))
                    }
                    plan!=null -> {
                        Text(plan.str("destination"))
                        val base=plan.str("head").take(10)
                        Text(if(base.isEmpty())tr("新建仓库","New repository") else tr("起始提交 · ","Base commit · ")+base)
                        Text(if(plan.str("board")=="local")tr("使用项目的 Beads 面板","Project Beads board")
                            else tr("使用个人 Beads 面板","Personal Beads board"))
                        Text(tr("创建分支 ","Create branch ")+plan.str("branch")+tr("、OpenSpec 文档和 Beads 任务。不会启动编码任务。",", OpenSpec documents and Beads issues. No coding task will start."))
                        Text(tr("以下文字将写入项目。请检查是否含有隐私信息。","The following text will be written to the project. Review it for private information."))
                        Text(plan.str("brief"),style=MaterialTheme.typography.bodySmall)
                    }
                    else -> {
                        Row{
                            FilterChip(!create,{create=false},label={Text(tr("现有项目","Existing"))})
                            Spacer(Modifier.width(8.dp))
                            FilterChip(create,{create=true},label={Text(tr("新建项目","New project"))})
                        }
                        OutlinedTextField(repo,{repo=it.trim()},singleLine=true,enabled=!busy,label={Text(tr("~/Code 下的项目目录","Project folder under ~/Code"))})
                        OutlinedTextField(name,{name=it.trim()},singleLine=true,enabled=!busy,label={Text(tr("变更名称","Change name"))},placeholder={Text("add-search")})
                        Text(tr("创建文件前，请预览文字和目标目录。","Preview the exact text and destination before creating any files."))
                    }
                }
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let{ Text(it,color=MaterialTheme.colorScheme.error) }
            }
        },
        dismissButton={TextButton(enabled=!busy,onClick={visible=false;preview=null;error=null}){Text(tr("关闭","Close"))}},
        confirmButton={Button(enabled=!busy && repo.isNotEmpty() && name.isNotEmpty(),onClick={
            if(done==null)request()
            else {
                busy=true
                onProject(done.str("workspaceId")){ok->
                    busy=false
                    if(ok){visible=false;prepared=null;preview=null}
                    else error=tr("无法切换。请检查当前项目是否空闲。","Couldn’t switch. Check that the current project is idle.")
                }
            }
        }){Text(if(done!=null)tr("在项目中打开","Open in Projects") else if(plan==null)tr("预览","Preview") else tr("准备项目","Prepare project"))}}
    )
}

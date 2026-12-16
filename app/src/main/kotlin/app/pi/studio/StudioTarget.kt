package app.pi.studio

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pi.i18n.tr
import app.pi.remote.Workspace
import app.pi.ui.PiSessionViewModel
import app.pi.ui.switchStudio
import kotlinx.coroutines.*

@Composable
fun StudioTarget() {
    val context=LocalContext.current
    val activity=remember(context) {
        generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<ComponentActivity>().first()
    }
    val vm:PiSessionViewModel=viewModel(viewModelStoreOwner=activity)
    val settings=remember(context) { StudioSettings(context) }
    var visible by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf(settings.remote) }
    val scope=rememberCoroutineScope()
    OutlinedButton(onClick={visible=true},modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp)) {
        Text(if(active) tr("运行目标 · Mac Studio","Target · Mac Studio")
            else tr("连接 Mac Studio","Connect to Mac Studio"))
    }
    if(!visible) return
    var origin by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var stored by remember { mutableStateOf<StudioProfile?>(null) }
    var options by remember { mutableStateOf(emptyList<Workspace>()) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        stored=withContext(Dispatchers.IO) { runCatching { settings.load() }.getOrNull() }
        origin=stored?.endpoint.orEmpty()
        busy=false
    }
    val token=secret.ifBlank { stored?.takeIf { it.endpoint==origin }?.token.orEmpty() }
    fun switch(profile:StudioProfile?) {
        if (vm.isTurnRunning()) { error=true; return }
        busy=true
        vm.switchStudio(profile) { ok ->
            busy=false
            if(ok) { active=profile!=null; visible=false } else error=true
        }
    }
    AlertDialog(
        onDismissRequest={if(!busy) visible=false},
        title={ Text(tr("运行目标","Execution target")) },
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(tr("仅通过 Tailscale 连接。选择工作区后，工具将在 Mac 上运行。",
                    "Knowledge opens your notes and briefings. For coding, choose a folder where Pi will start on the Mac."))
                OutlinedTextField(origin,{origin=it.trim();options=emptyList();error=false},
                    enabled=!busy, singleLine=true, label={Text(tr("Studio 网址","Studio URL"))},
                    placeholder={Text("https://studio.example.ts.net:8455")})
                OutlinedTextField(secret,{secret=it.trim();options=emptyList();error=false},
                    enabled=!busy, singleLine=true,visualTransformation=PasswordVisualTransformation(),
                    label={ Text(if(stored!=null && stored?.endpoint==origin) tr("已保存密钥","Saved token")
                        else tr("配对密钥","Pairing token")) })
                if(!active) {
                    Button(enabled=!busy && token.isNotBlank() && origin.isNotBlank(),onClick={
                        busy=true
                        scope.launch {
                            val result=withContext(Dispatchers.IO) {
                                runCatching {
                                    val profile=StudioProfile(origin,token,"knowledge")
                                    profile.api().health()
                                    settings.selectRemote(profile,knowledge=true)
                                }
                            }
                            error=result.isFailure
                            busy=false
                            if(!error)visible=false
                        }
                    }) { Text(tr("连接并打开知识","Connect to Knowledge")) }
                }
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(error) Text(tr("无法切换。请检查连接、密钥和进行中的任务。",
                    "Couldn’t switch. Check your connection, token and active turn."),color=MaterialTheme.colorScheme.error)
                for (workspace in options) {
                    OutlinedButton(enabled=!busy,onClick={switch(StudioProfile(origin,token,workspace.id))},
                        modifier=Modifier.fillMaxWidth()) { Text(workspace.name) }
                }
            }
        },
        confirmButton={
            TextButton(enabled=!busy && token.isNotBlank() && origin.isNotBlank(), onClick={
                busy=true
                error=false
                scope.launch {
                    val result=withContext(Dispatchers.IO) {
                        runCatching {
                            val api=app.pi.remote.StudioApi(origin,token)
                            api.health()
                            api.workspaces()
                        }
                    }
                    options=result.getOrDefault(emptyList()).filter{it.id!="knowledge"}
                    error=result.isFailure
                    busy=false
                }
            }) { Text(tr("选择项目文件夹","Choose project folder")) }
        },
        dismissButton={
            TextButton(enabled=!busy,onClick={if(active) switch(null) else visible=false}) {
                Text(if(active) tr("切换到本机","Use local device") else tr("取消","Cancel"))
            }
        }
    )
}

package app.pi.studio

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pi.knowledge.KnowledgeModel
import app.pi.knowledge.KnowledgeScreen
import app.pi.knowledge.ModeSwitch
import app.pi.ui.PiRoot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.switchStudio
import kotlinx.coroutines.launch
import app.pi.ui.render.PiMarkdownText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalPreparedProject = staticCompositionLocalOf { mutableStateOf<String?>(null) }

@Composable
internal fun StudioRoot() {
    val context=LocalContext.current.applicationContext
    val prefs=remember { context.getSharedPreferences("studio.v1",Context.MODE_PRIVATE) }
    val settings=remember { StudioSettings(context) }
    val reader:KnowledgeModel=viewModel()
    val project:PiSessionViewModel=viewModel()
    val scope=rememberCoroutineScope()
    var enabled by remember { mutableStateOf(prefs.getBoolean("shell",settings.remote)) }
    var knowledge by remember { mutableStateOf(prefs.getBoolean("knowledge",false)) }
    var revision by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    val holder=rememberSaveableStateHolder()
    DisposableEffect(prefs){
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { p,k->
            enabled=p.getBoolean("shell",settings.remote)
            knowledge=p.getBoolean("knowledge",false)
            if(k=="profile")revision++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    LaunchedEffect(enabled,knowledge,revision) {
        if(!enabled){reader.disconnect();return@LaunchedEffect}
        if(!knowledge)return@LaunchedEffect
        error=false
        val p=withContext(Dispatchers.IO){runCatching{settings.load()}.getOrNull()}
        if(p==null){error=true;return@LaunchedEffect}
        val profile=StudioProfile(p.endpoint,p.token,"knowledge")
        reader.connect(p.endpoint,profile.api(),settings.sessionId(profile)){ settings.rememberSession(profile,it) }
    }
    val pending=remember { mutableStateOf<String?>(null) }
    CompositionLocalProvider(LocalPreparedProject provides pending,app.pi.knowledge.LocalStudioStrings provides { zh, en -> app.pi.i18n.tr(zh,en) }){
    Surface(Modifier.fillMaxSize()){
        Column(horizontalAlignment=Alignment.CenterHorizontally,
            modifier=if(enabled)Modifier.statusBarsPadding() else Modifier){
            if(enabled)ModeSwitch(knowledge){prefs.edit().putBoolean("knowledge",it).apply()}
            Box(Modifier.weight(1f).fillMaxWidth()){
                val showReader=enabled && knowledge
                holder.SaveableStateProvider(if(showReader)"knowledge" else "projects"){
                    if(!showReader)PiRoot()
                    else if(error)StudioTarget()
                    else KnowledgeScreen(reader,{reader.disconnect();revision++},{StudioTarget()},{workspace,done->
                        scope.launch {
                            val saved=withContext(Dispatchers.IO){runCatching{settings.load()}.getOrNull()}
                            if(saved==null)done(false)
                            else project.switchStudio(StudioProfile(saved.endpoint,saved.token,workspace)){ ok ->
                                if(ok)pending.value=workspace
                                done(ok)
                            }
                        }
                    }){
                        PiMarkdownText(markdown=it)
                    }
                }
            }
        }
    }
}
}

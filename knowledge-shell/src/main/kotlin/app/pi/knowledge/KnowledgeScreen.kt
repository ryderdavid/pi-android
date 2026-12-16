package app.pi.knowledge

import app.pi.remote.StudioSourceProblem
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.*
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable private data object ThreadKey:NavKey
@Serializable private data object SourcesKey:NavKey

val LocalStudioStrings=staticCompositionLocalOf<(String,String)->String>{{_,en->en}}

@Composable
fun ModeSwitch(knowledge:Boolean,onChange:(Boolean)->Unit){
    val tr=LocalStudioStrings.current
    val scheme=MaterialTheme.colorScheme
    Surface(shape=CircleShape,color=scheme.surfaceContainer,modifier=Modifier.padding(vertical=4.dp)){
        Row(Modifier.padding(3.dp)){
            for(mode in listOf(true,false)){
                val selected=knowledge==mode
                Surface(onClick={onChange(mode)},shape=CircleShape,
                    color=if(selected)scheme.primaryContainer else scheme.surfaceContainer,
                    contentColor=if(selected)scheme.onPrimaryContainer else scheme.onSurfaceVariant){
                    Text(if(mode)tr("知识","Knowledge") else tr("项目","Projects"),Modifier.padding(horizontal=17.dp,vertical=9.dp),
                        style=MaterialTheme.typography.labelLarge,fontWeight=if(selected)FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
fun KnowledgeScreen(model:KnowledgeModel,reconnect:()->Unit,target:@Composable ()->Unit,
    onProject:(String,(Boolean)->Unit)->Unit,render:@Composable (String)->Unit){
    val tr=LocalStudioStrings.current
    val stack=rememberNavBackStack(ThreadKey)
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.ready) {
        while(state.ready){ model.refresh();delay(60000) }
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding().padding(horizontal=16.dp)){
        if(state.loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text(it,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(vertical=6.dp)) }
        if(!state.ready && state.error!=null){
            Button(onClick=reconnect){Text(tr("重新连接","Reconnect"))}
            target()
        }
        NavDisplay(backStack=stack,onBack={if(stack.size>1)stack.removeLastOrNull()},
            entryProvider=entryProvider {
                entry<ThreadKey> {
                    Thread(model,state,{stack.add(SourcesKey)},onProject,render)
                }
                entry<SourcesKey> {
                    Sources(model,state){stack.removeLastOrNull()}
                }
            })
    }
}

@Composable
private fun Thread(model:KnowledgeModel,s:KnowledgeState,sources:()->Unit,onProject:(String,(Boolean)->Unit)->Unit,render:@Composable (String)->Unit) {
    val tr=LocalStudioStrings.current
    val list=rememberLazyListState()
    var expanded by rememberSaveable{mutableStateOf(true)}
    var highOnly by rememberSaveable{mutableStateOf(false)}
    val cards=s.cards.filter{it.str("status")=="unread" && (!highOnly || it.str("priority")=="high")}
    LaunchedEffect(s.messages.size){if(s.messages.isNotEmpty())list.scrollToItem(s.messages.lastIndex)}
    Column(Modifier.fillMaxSize()){
        Row(verticalAlignment=Alignment.CenterVertically, modifier=Modifier.fillMaxWidth()){
            TextButton(onClick={expanded=!expanded},modifier=Modifier.weight(1f)){
                Text(tr("简报 · ","Briefings · ")+s.cards.count{it.str("status")=="unread"}+if(expanded)" ▴" else " ▾")
            }
            TextButton(onClick=sources,enabled=s.ready){Text(tr("来源","Sources"))}
            TextButton(onClick={model.newThread()},enabled=s.ready&&!s.running&&!s.loading&&s.draft.isBlank()){Text(tr("新对话","New chat"))}
        }
        if(expanded){
            if(s.feedError)Text(tr("无法加载简报","Briefings unavailable"),style=MaterialTheme.typography.bodySmall)
            if(s.unavailable.isNotEmpty())Text(tr("简报来源不可用 · ","Briefing sources unavailable · ")+s.unavailable.joinToString(),style=MaterialTheme.typography.bodySmall)
            if(s.cards.isNotEmpty()){
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    FilterChip(selected=!highOnly,onClick={highOnly=false},label={Text(tr("全部未读","All unread"))})
                    FilterChip(selected=highOnly,onClick={highOnly=true},label={Text(tr("高优先级","High priority"))})
                    TextButton(onClick=model::refresh){Text(tr("刷新","Refresh"))}
                }
                LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    items(cards,key={it.str("id")}) { card ->
                        Card(Modifier.widthIn(max=320.dp)){
                            Column(Modifier.padding(12.dp)){
                                Text(card.str("title"),fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text(card.str("summary"),style=MaterialTheme.typography.bodySmall,maxLines=3,overflow=TextOverflow.Ellipsis)
                                Row{
                                    TextButton(onClick={model.newThread(card)},enabled=s.ready&&!s.running&&!s.loading&&s.draft.isBlank()){Text(tr("在新对话中打开","Open in new chat"))}
                                    TextButton(onClick={model.dismiss(card)},enabled=s.ready&&!s.loading){Text(tr("忽略","Dismiss"))}
                                }
                            }
                        }
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,verticalArrangement=Arrangement.spacedBy(14.dp),
            contentPadding=PaddingValues(vertical=16.dp)){
            if(s.messages.isEmpty()&&s.partial.isBlank()){
                item {
                    Text(if(s.ready)tr("你想探索什么？","What would you like to explore?") else tr("正在连接 Mac Studio…","Connecting to Mac Studio…"),style=MaterialTheme.typography.titleLarge)
                    Text(tr("搜索笔记或打开简报。发送前，来源资料只保存在草稿中。","Search your notes or open a briefing. Source material stays in the draft until you send it."),
                        style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(s.messages){ line ->
                if(line.role=="user")Surface(color=MaterialTheme.colorScheme.surfaceContainerHigh,shape=MaterialTheme.shapes.large){
                    SelectionContainer{ Text(line.text,Modifier.padding(14.dp)) }
                } else render(line.text)
            }
            if(s.partial.isNotEmpty())item{Text(s.partial)}
            if(s.running)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
        }
        OutlinedTextField(s.draft,model::draft,Modifier.fillMaxWidth(),maxLines=5,
            placeholder={Text(tr("向知识助手提问","Ask Knowledge"))},shape=MaterialTheme.shapes.large)
        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth()){
            var menu by remember{mutableStateOf(false)}
            Box{
                TextButton(onClick={menu=true},enabled=s.ready&&s.levels.isNotEmpty()&&!s.running){
                    Text(s.level.ifBlank{tr("思考","Thinking")})
                }
                DropdownMenu(menu,{menu=false}){
                    s.levels.forEach{level->DropdownMenuItem(text={Text(level)},onClick={menu=false;model.level(level)})}
                }
            }
            if(s.ready && !s.running && s.messages.isNotEmpty())Promotion(model,onProject)
            Spacer(Modifier.weight(1f))
            if(s.running)TextButton(onClick=model::stop){Text(tr("停止","Stop"))}
            Button(onClick=model::send,enabled=s.ready&&!s.loading&&s.draft.isNotBlank()){
                Text(if(s.running)tr("引导","Steer") else tr("发送","Send"))
            }
        }
    }
}

@Composable
private fun Sources(model:KnowledgeModel,s:KnowledgeState,back:()->Unit){
    val tr=LocalStudioStrings.current
    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item{
            TextButton(onClick=back){Text(tr("‹ 返回对话","‹ Back to chat"))}
            Text(tr("搜索来源","Search sources"),style=MaterialTheme.typography.titleLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf("notes" to "Obsidian","mail" to "Fastmail","calendar" to tr("未来七天","Next 7 days"),"exa" to tr("网页 · Exa","Web · Exa"),"web" to tr("本地搜索","Local search")).forEach{(key,title)->
                    FilterChip(s.source==key,{model.source(key)},label={Text(title)},enabled=!s.loading)
                }
            }
            if(s.source=="exa")Text(tr("仅将输入的搜索词发送到 Exa。","Only the search terms you enter go to Exa."),style=MaterialTheme.typography.bodySmall)
            if(s.source!="calendar")OutlinedTextField(s.query,model::query,Modifier.fillMaxWidth(),enabled=!s.loading,label={Text(tr("搜索","Search"))},singleLine=true)
            Button(onClick=model::search,enabled=s.ready&&!s.loading&&(s.query.isNotBlank()||s.source=="calendar")){
                Text(if(s.source=="calendar")tr("读取日历","Read calendar") else if(s.source=="exa")tr("使用 Exa 搜索","Search with Exa") else tr("搜索","Search"))
            }
        }
        if(s.emptySearch)item{ Text(tr("未找到匹配项。","No matches.")) }
        s.searchProblem?.let { problem ->
            item {
                val message=when(problem){
                    StudioSourceProblem.MAIL_AUTH -> tr("Fastmail 拒绝了 Mac 上的邮件登录。请检查 Fastmail MCP。",
                        "Fastmail rejected the Mac’s mail sign-in. Check Fastmail MCP on the Mac.")
                    StudioSourceProblem.CALENDAR_SETUP -> tr("Mac 上的 Fastmail MCP 尚未配置 CalDAV。",
                        "Calendar needs CalDAV setup in Fastmail MCP on the Mac.")
                    StudioSourceProblem.CALENDAR_AUTH -> tr("Fastmail 拒绝了 Mac 上的日历登录。请检查 CalDAV 设置。",
                        "Fastmail rejected the Mac’s calendar sign-in. Check CalDAV on the Mac.")
                    StudioSourceProblem.UNAVAILABLE -> tr("目前无法访问此来源。","This source is unavailable.")
                }
                Text(message,color=MaterialTheme.colorScheme.error)
            }
        }
        items(s.results){ row ->
            Card(Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(row.str("title"),style=MaterialTheme.typography.titleMedium)
                    val excerpt=row.str("text")
                    var expanded by remember(row){mutableStateOf(false)}
                    SelectionContainer { Text(if(expanded || excerpt.length<=360)excerpt else excerpt.take(360)+"…") }
                    if(excerpt.length>360)TextButton(onClick={expanded=!expanded}){
                        Text(if(expanded)tr("收起","Show less") else tr("查看完整摘要","Show full excerpt"))
                    }
                    SelectionContainer { Text(row.str("citation"),style=MaterialTheme.typography.labelSmall) }
                    TextButton(onClick={
                        model.draft((s.draft+"\n\nSource: "+row.str("citation")+"\n"+row.str("title")+"\n"+row.str("text")).trim())
                        back()
                    }){Text(tr("添加到草稿","Add to draft"))}
                }
            }
        }
    }
}

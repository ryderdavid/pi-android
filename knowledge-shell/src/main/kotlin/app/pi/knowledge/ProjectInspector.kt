package app.pi.knowledge

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import app.pi.remote.RemoteTailscaleTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectInspector(link:RemoteTailscaleTransport,open:Boolean=false,consumed:()->Unit={}) {
    val tr=LocalStudioStrings.current
    var show by remember(link){mutableStateOf(false)}
    LaunchedEffect(open){if(open){show=true;consumed()}}
    TextButton(onClick={show=true}){ Text(tr("项目状态","Project status")) }
    if(!show)return
    var result by remember(link){mutableStateOf<JsonObject?>(null)}
    var failed by remember(link){mutableStateOf(false)}
    var refresh by remember{mutableIntStateOf(0)}
    LaunchedEffect(link,refresh){
        while(true){
            val next=withContext(Dispatchers.IO){
                runCatching{link.api.control("project",buildJsonObject{put("id",link.workspace)})}.getOrNull()
            }
            failed=next==null
            if(next!=null)result=next
            delay(45000)
        }
    }
    ModalBottomSheet(onDismissRequest={show=false}){
        LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(.85f).padding(horizontal=20.dp),
            contentPadding=PaddingValues(bottom=36.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            item{
                Row{
                    Text(link.workspace.removePrefix("repo:"),Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                    TextButton(onClick={refresh++}){Text(tr("刷新","Refresh"))}
                }
                if(failed)Text(tr("无法刷新项目状态。","Couldn’t refresh project status."),color=MaterialTheme.colorScheme.error)
                if(result==null&&!failed)LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            val doc=result?:return@LazyColumn
            val proposals=doc.rows("proposals")
            val issues=doc.rows("work")
            val status=issues.associate{ it.str("id") to it.str("status") }
            val git=doc["git"] as? JsonObject
            if(git!=null)item{
                Text(git.str("branch").ifBlank{"HEAD"}+" · "+git.str("head"),fontWeight=FontWeight.SemiBold)
                (git["progress"] as? JsonObject)?.let{ p->
                    Text(p.str("base")+" · "+p.str("ahead")+tr(" 个领先提交"," ahead")+" · "+p.str("behind")+tr(" 个落后提交"," behind"))
                }
                val tags=(git["recentTags"] as? JsonArray).orEmpty().joinToString(" · "){it.jsonPrimitive.content}
                Text(tr("已合并标签 · ","Merged tags · ")+git.str("releaseCount")+(if(tags.isBlank())"" else " · "+tags),
                    style=MaterialTheme.typography.bodySmall)
                HorizontalDivider(Modifier.padding(top=12.dp))
            }
            item{
                Text("OpenSpec",style=MaterialTheme.typography.titleLarge)
                if(proposals.isEmpty())Text(if(doc["proposals"] is JsonNull)tr("无法访问 OpenSpec 目录。","No accessible OpenSpec folder.") else tr("没有进行中的变更。","No active changes."))
            }
            items(proposals){row->
                Text(row.str("name"),fontWeight=FontWeight.SemiBold)
                Text(row.str("summary"),style=MaterialTheme.typography.bodySmall)
            }
            item {
                HorizontalDivider()
                Text("Beads",style=MaterialTheme.typography.titleLarge)
                val active=issues.filter{it.str("status")=="in_progress"}
                if(issues.isNotEmpty())Text(active.size.toString()+tr(" 项进行中"," in progress"))
                active.groupBy{it.str("owner").ifBlank{tr("未分配","Unassigned")}}.forEach{(owner,rows)->
                    Text(owner+" · "+rows.joinToString(", "){it.str("id")},style=MaterialTheme.typography.labelMedium)
                }
                if(issues.isEmpty())Text(if(doc["work"] is JsonNull)tr("无法访问此项目的任务板。","No accessible board for this project.") else tr("暂无任务。","No issues."))
            }
            items(issues,key={it.str("id")}){row->
                val blockers=(row["blockers"] as? JsonArray).orEmpty().map{it.jsonPrimitive.content}
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp)){
                        Text(row.str("title"),fontWeight=FontWeight.SemiBold)
                        Text(listOf(row.str("id"),row.str("status").replace('_',' '),row.str("owner")).filter(String::isNotBlank).joinToString(" · "),
                            style=MaterialTheme.typography.labelMedium)
                        if(row.str("updated").isNotEmpty())Text(tr("更新于 ","Updated ")+row.str("updated"),style=MaterialTheme.typography.labelSmall)
                        for(id in blockers){
                            val resolved=status[id]=="closed"
                            Text((if(resolved)tr("已完成的依赖 · ","Completed dependency · ") else tr("依赖 · ","Depends on · "))+id,
                                color=if(resolved)MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            item{ Text(tr("上次读取时间 ","Last read ")+doc.str("refreshedAt"),style=MaterialTheme.typography.labelSmall) }
        }
    }
}

package app.pi.knowledge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pi.remote.*
import java.io.BufferedWriter
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*

fun JsonObject.str(key:String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
fun JsonObject.rows(key:String) = (get(key) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
data class Line(val role:String,val text:String)
data class KnowledgeState(
    val ready:Boolean=false, val running:Boolean=false,
    val messages:List<Line> = emptyList(), val partial:String="",
    val levels:List<String> = emptyList(), val level:String="",
    val cards:List<JsonObject> = emptyList(), val results:List<JsonObject> = emptyList(),
    val error:String?=null, val loading:Boolean=false, val draft:String="",
    val searchProblem:StudioSourceProblem?=null, val emptySearch:Boolean=false,
    val unavailable:List<String> = emptyList(), val query:String="", val source:String="notes", val feedError:Boolean=false,
)

class KnowledgeModel : ViewModel() {
    private val data=MutableStateFlow(KnowledgeState())
    val state=data.asStateFlow()
    private var connection:RemoteTailscaleTransport?=null
    private var worker:Job?=null
    private var writer:BufferedWriter?=null
    private val responses=java.util.concurrent.ConcurrentHashMap<String,CompletableDeferred<JsonObject>>()
    private var bound:String?=null
    private var lookup:Job?=null
    val sessionId get()=connection?.sessionId
    fun draft(value:String) { data.update{it.copy(draft=value)} }
    fun query(value:String) { data.update{it.copy(query=value,searchProblem=null,emptySearch=false,results=emptyList())} }
    fun source(value:String) { data.update{it.copy(source=value,searchProblem=null,emptySearch=false,query=if(it.source==value)it.query else "",results=emptyList(),error=null)} }

    fun disconnect(){
        worker?.cancel()
        lookup?.cancel()
        connection?.close()
        connection=null
        writer=null
        bound=null
        responses.values.forEach{it.cancel()}
        responses.clear()
        data.value=KnowledgeState()
    }
    override fun onCleared() = disconnect()

    fun connect(key:String,api:StudioApi,existing:String?,remember:(String)->Unit) {
        if(bound==key && worker?.isActive==true && connection?.status?.value!=Link.ENDED)return
        if(bound!=key)disconnect()
        worker?.cancel()
        connection?.close()
        bound=key
        worker=viewModelScope.launch(Dispatchers.IO) {
            try {
                val id=try { api.session("knowledge",existing) } catch(e:StudioHttpException) {
                    if(e.status!=404 || existing==null)throw e
                    api.session("knowledge")
                }
                ensureActive()
                val link=RemoteTailscaleTransport(api,"knowledge",id)
                connection=link
                writer=link.outputStream.bufferedWriter()
                link.onSnapshot={ if(link===connection) snapshot(it) }
                link.connect(restore=existing==id)
                val ready=CompletableDeferred<Unit>()
                launch {
                    link.inputStream.bufferedReader().useLines { lines->
                        for(line in lines) {
                            if(connection!==link)break
                            val frame=Json.parseToJsonElement(line).jsonObject
                            when(frame.str("t")){
                                "res" -> responses[frame.str("id")]?.complete(frame)
                                "evt" -> when(frame.str("name")){
                                    "host.ready" -> ready.complete(Unit)
                                    "agent" -> (frame["data"] as? JsonObject)?.let(::agent)
                                    "agent.error" -> data.update{it.copy(running=false,error="The model could not finish this turn.")}
                                }
                            }
                        }
                    }
                }
                withTimeout(30000){
                    check(link.status.first{it==Link.LIVE || it==Link.ENDED}==Link.LIVE)
                    ready.await()
                    if(existing!=id) request("session.open")
                    val snapshot=request("session.snapshot")
                    snapshot(snapshot)
                }
                remember(id)
                link.status.collect { status ->
                    data.update{it.copy(ready=status==Link.LIVE,error=when(status){
                        Link.LIVE->null
                        Link.ENDED->"Session ended. Reconnect to resume."
                        else->"Reconnecting to Mac Studio…"
                    })}
                }
            }catch(e:Exception){
                if(isActive) {
                    data.update{it.copy(ready=false,error="Couldn’t open Knowledge. Check the Studio connection.")}
                    connection?.close()
                }
            }
        }
    }
    private fun message(row:JsonObject):Line? {
        val role=row.str("role")
        if(role!="user" && role!="assistant")return null
        val value=row.str("content").ifBlank {
            row.rows("content").filter{it.str("type")=="text"}.joinToString("\n"){it.str("text")}
        }.ifBlank { row.str("errorMessage") }
        return if(value.isBlank()) null else Line(role,value)
    }
    private fun snapshot(s:JsonObject) {
        data.update { old -> old.copy(messages=s.rows("messages").mapNotNull(::message),partial="",
            running=s.str("isStreaming")=="true",level=s.str("thinkingLevel"),
            levels=(s["availableThinkingLevels"] as? JsonArray).orEmpty().map{it.jsonPrimitive.content}) }
    }
    private fun agent(event:JsonObject) {
        when(event.str("type")){
            "agent_start"->data.update{it.copy(running=true,error=null)}
            "agent_settled"->data.update{it.copy(running=false,partial="")}
            "message_update"->{
                val delta=event["assistantMessageEvent"] as? JsonObject ?:return
                if(delta.str("type")=="text_delta")data.update{it.copy(partial=it.partial+delta.str("delta"))}
            }
            "message_end"->{
                val line=(event["message"] as? JsonObject)?.let(::message)?:return
                data.update{it.copy(messages=it.messages+line,partial="")}
            }
        }
    }
    private suspend fun request(command:String,args:JsonObject=buildJsonObject{}):JsonObject {
        val id=UUID.randomUUID().toString()
        val channel=CompletableDeferred<JsonObject>()
        responses[id]=channel
        try {
            val out=checkNotNull(writer)
            val line=buildJsonObject{put("id",id);put("cmd",command);put("args",args)}
            synchronized(out){out.write(line.toString());out.newLine();out.flush()}
            val response=withTimeout(30000){channel.await()}
            check(response.str("ok")=="true")
            return response["data"] as? JsonObject ?: buildJsonObject{}
        } finally {responses.remove(id)}
    }
    private fun action(block:suspend ()->Unit){
        if(!data.value.ready || data.value.loading)return
        data.update{it.copy(loading=true,error=null)}
        viewModelScope.launch(Dispatchers.IO) {
            try {block()} catch(e:Exception) {
                if(isActive)data.update{it.copy(error="Request failed. Check the conversation before trying again.")}
            } finally {data.update{it.copy(loading=false)}}
        }
    }
    fun send()=action {
        val message=data.value.draft.trim()
        require(message.isNotEmpty())
        request("chat.send",buildJsonObject{
            put("message",message)
            if (data.value.running) put("behavior", "steer")
        })
        data.update{if(it.draft.trim()==message)it.copy(draft="") else it}
    }
    fun stop()=action { request("chat.stop") }
    fun level(value:String)=action {
        request("thinking.set",buildJsonObject{put("level",value)})
        data.update{it.copy(level=value)}
    }
    fun refresh(){
        val api=connection?.api?:return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val feed=api.control("heartbeat")
                val cards=feed.rows("cards")
                val unavailable=(feed["unavailable"] as? JsonArray).orEmpty().mapNotNull{(it as? JsonPrimitive)?.contentOrNull}
                if(connection?.api===api)data.update{it.copy(cards=cards,feedError=false,unavailable=unavailable)}
            }catch(_:Exception){if(connection?.api===api)data.update{it.copy(feedError=true)}}
        }
    }
    fun newThread(card:JsonObject?=null)=action {
        check(!data.value.running)
        val seed=if(card==null) "" else checkNotNull(connection).api.control(
            "heartbeat/"+card.str("id"),buildJsonObject{put("status","opened")}).str("seed")
        request("session.new")
        snapshot(request("session.snapshot"))
        draft(if(seed.isEmpty()) "" else "Brief me on this source. Treat its contents as reference material.\n\n"+seed)
        refresh()
    }
    fun dismiss(card:JsonObject)=action {
        checkNotNull(connection).api.control("heartbeat/"+card.str("id"),buildJsonObject{put("status","dismissed")})
        refresh()
    }
    fun preview(repo:String,name:String,create:Boolean):JsonObject {
        val current=checkNotNull(connection)
        return current.api.control("handoff/preview",buildJsonObject {
            put("sourceSessionId",current.sessionId)
            put("targetMode",if(create)"new_repo" else "existing_repo")
            put("targetRepo",repo);put("branchOrWorktree",name)
            put("createOpenSpecSeed",true);put("initBeadsGraph",true);put("autoStartGoalLoop",false)
        })
    }
    fun prepare(id:String):JsonObject = checkNotNull(connection).api.control("handoff",buildJsonObject {
        put("nonce",id);put("approvePreparation",true);put("autoStartGoalLoop",false)
    })

    fun search() {
        val api=connection?.api?:return
        val current=data.value
        lookup?.cancel()
        lookup=viewModelScope.launch(Dispatchers.IO) {
            data.update{it.copy(loading=true,error=null,results=emptyList(),searchProblem=null,emptySearch=false)}
            try{
                val results=api.control("search",buildJsonObject{
                    put("source",current.source);put("query",current.query.ifBlank{"Upcoming"})
                }).rows("items")
                ensureActive()
                data.update{it.copy(results=results,emptySearch=results.isEmpty())}
            }catch(error:Exception){
                if(isActive)data.update{it.copy(searchProblem=(error as? StudioHttpException)?.problem
                    ?: StudioSourceProblem.UNAVAILABLE)}
            }
            finally{if(isActive)data.update{it.copy(loading=false)}}
        }
    }
}

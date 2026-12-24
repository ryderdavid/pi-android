package app.pi.remote

import app.pi.protocol.transport.PiTransport
import app.pi.protocol.transport.TargetMode
import java.io.*
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.*
import okhttp3.*
import okio.Pipe
import okio.buffer

enum class Link { CONNECTING, REPLAYING, LIVE, OFFLINE, ENDED }

/** One reader forwards lines to the existing JSONL framer. A reconnect never resubmits a command. */
class RemoteTailscaleTransport(
    val api: StudioApi, val workspace: String, val sessionId: String
) : PiTransport {
    override val mode = TargetMode.REMOTE_STUDIO
    private val executor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "studio-reconnect").apply { isDaemon = true }
    }
    private val stopped = AtomicBoolean()
    private val done = CountDownLatch(1)
    private val link = MutableStateFlow(Link.CONNECTING)
    val status = link.asStateFlow()
    @Volatile private var socket: WebSocket? = null
    @Volatile private var cursor = 0L
    /** The host process [cursor] counts in. Null with a daemon that does not say. */
    @Volatile private var hostId: String? = null
    private var failures = 0
    private var exitCode = 0
    private val channel = Pipe(256L*1024)
    private val pipe = channel.sink.buffer().outputStream()
    override val inputStream = channel.source.buffer().inputStream()
    override val errorStream = ByteArrayInputStream(ByteArray(0))
    override val isAlive get() = !stopped.get()
    /** The host's state, and whether it was read for a resync: the host may then be another process. */
    @Volatile var onSnapshot: (state: JsonObject, resynced: Boolean) -> Unit = { _, _ -> }
    @Volatile var onTerminal: (String, String, Boolean) -> Unit = { _, _, _ -> }
    override val outputStream = object : ByteArrayOutputStream() {
        override fun flush() {
            if (size()==0) return
            val lines = toString("UTF-8")
            reset()
            require(lines.endsWith('\n'))
            for (line in lines.split('\n')) if (line.isNotBlank()) {
                send(buildJsonObject { put("kind","pi_frame"); put("payload",line) })
            }
        }
    }
    fun terminal(kind: String, tab: UUID, input: String="", cols: Int=80, rows: Int=24) {
        require(kind in setOf("pty_open","pty_resize","pty_close","pty_input"))
        send(buildJsonObject {
            put("kind",kind); put("tab",tab.toString())
            when (kind) {
                "pty_input" -> put("payload",input)
                "pty_resize" -> { put("cols",cols); put("rows",rows) }
                else -> Unit
            }
        })
    }
    private fun send(frame: JsonObject) {
        if (link.value !in setOf(Link.LIVE, Link.REPLAYING) || socket?.send(frame.toString()) != true)
            throw IOException("Studio disconnected")
    }
    private fun line(value: String) {
        pipe.write((value+"\n").toByteArray(Charsets.UTF_8))
        pipe.flush()
    }
    private val started = AtomicBoolean()
    @Volatile var resumed = false
        private set
    fun connect(restore: Boolean = false) {
        check(started.compareAndSet(false,true))
        if (restore) {
            // A new Android process must learn the existing host's capabilities.
            // Skip old responses and never issue a second session.open.
            val snapshot = api.history(sessionId, messages = false)
            val ready = snapshot.text("ready")
            val state = snapshot.getValue("state").jsonObject
            check(state.containsKey("sessionId"))
            resumed = true
            cursor = snapshot.text("headSeq").toLong()
            hostId = snapshot["host"]?.jsonPrimitive?.contentOrNull
            onSnapshot(state, false)
            executor.execute {
                try { line(ready); open() } catch (_: IOException) { finish(1) }
            }
        } else executor.execute { open() }
    }
    /** Reads the host's current state again. For a connection that was kept open while nothing listened. */
    fun refresh() {
        check(link.value == Link.LIVE)
        onSnapshot(api.history(sessionId, messages = false).getValue("state").jsonObject, false)
    }
    @Synchronized private fun open() {
        if (!isAlive) return
        link.value=Link.CONNECTING
        socket=api.http.newWebSocket(api.socket(sessionId,cursor,hostId),object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket,response: Response) {
                synchronized(this@RemoteTailscaleTransport) {
                    if (socket===webSocket) link.value=Link.REPLAYING
                }
            }
            override fun onMessage(webSocket: WebSocket,text: String) {
                if (socket!==webSocket) return
                try {
                    val data=Json.parseToJsonElement(text).jsonObject
                    when (val kind=data.text("kind")) {
                        "resync_required" -> retry(webSocket, true)
                        "caught_up" -> {
                            check(data.text("headSeq").toLong()==cursor)
                            data["host"]?.jsonPrimitive?.contentOrNull?.let { hostId=it }
                            failures=0
                            link.value=Link.LIVE
                        }
                        "pong" -> Unit
                        else -> {
                            check(data.text("sessionId")==sessionId)
                            val seq=data.text("seq").toLong()
                            if (seq<=cursor) return
                            if (seq!=cursor+1) return retry(webSocket,false)
                            when(kind) {
                                "pi_frame" -> line(data.text("payload"))
                                "pty_output","pty_exit" -> onTerminal(data.text("tab"),data.text("payload"),kind=="pty_exit")
                                else -> throw IOException("Unknown envelope")
                            }
                            cursor=seq
                        }
                    }
                } catch (_: Exception) { finish(1) }
            }
            override fun onClosing(webSocket: WebSocket,code: Int,reason: String) {
                webSocket.close(code, null)
                if (webSocket!==socket) return
                if (code in setOf(4001,4004,1008)) finish(1) else retry(webSocket,code==4009)
            }
            override fun onFailure(webSocket: WebSocket,t: Throwable,response: Response?) {
                if (socket!==webSocket) return
                if (response?.code in setOf(401,403,404)) finish(1) else retry(webSocket,false)
            }
        })
    }
    @Synchronized private fun retry(old: WebSocket, resync: Boolean) {
        if (!isAlive || socket!==old) return
        socket=null
        old.cancel()
        link.value=Link.OFFLINE
        schedule(resync)
    }
    @Synchronized private fun schedule(resync: Boolean) {
        if (!isAlive) return
        val backoff=250L shl minOf(failures++,6)
        executor.schedule({
            try {
                if (resync) {
                    val snapshot=api.history(sessionId)
                    // First in the stream: the events after it may come from a new process, counting from 1.
                    snapshot["ready"]?.jsonPrimitive?.contentOrNull?.let(::line)
                    onSnapshot(snapshot.getValue("state").jsonObject, true)
                    cursor=snapshot.text("headSeq").toLong()
                    hostId=snapshot["host"]?.jsonPrimitive?.contentOrNull
                }
                open()
            } catch(e: StudioHttpException) {
                if(e.status in setOf(401,403,404)) finish(1) else schedule(resync)
            } catch(_: IOException) { schedule(resync) }
            catch(_:Exception) { finish(1) }
        },backoff,TimeUnit.MILLISECONDS)
    }
    @Synchronized private fun finish(code:Int) {
        if(!stopped.compareAndSet(false,true)) return
        exitCode=code
        link.value=Link.ENDED
        socket?.cancel()
        socket=null
        executor.shutdownNow()
        channel.cancel()
        done.countDown()
    }
    override fun waitFor(): Int { done.await(); return exitCode }
    override fun waitFor(timeout:Long,unit:TimeUnit)=done.await(timeout,unit)
    override fun close() = finish(0)
}

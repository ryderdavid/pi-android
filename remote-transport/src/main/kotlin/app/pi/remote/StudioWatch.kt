package app.pi.remote

import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * One socket on which the Mac sends whole states, for as long as it is wanted. It reconnects by itself
 * until [close]. [onLink] says whether the Mac is being heard. Callbacks come on a background thread.
 */
class StudioWatch internal constructor(
    http: OkHttpClient, private val request: Request, name: String, pingSeconds: Long,
    private val onLink: (Boolean) -> Unit, private val onFrame: (JsonObject) -> Unit,
) {
    companion object {
        /**
         * Which chats need the owner (openspec chat-attention D6): the whole list after every change. Its
         * ping is slow, because it is idle nearly all the time and outlives the chat's connection.
         */
        fun attention(api: StudioApi, onLink: (Boolean) -> Unit, onList: (JsonObject) -> Unit) =
            StudioWatch(api.http, api.attentionSocket(), "studio-attention", 60, onLink, onList)

        /** The owner's agent, while its chat is on screen (openspec add-agent-chat). */
        fun agent(api: StudioApi, onLink: (Boolean) -> Unit, onFrame: (JsonObject) -> Unit) =
            StudioWatch(api.http, api.agentSocket(), "studio-agent", 15, onLink, onFrame)

        /** Cards to draw, for the app on the Mac that does nothing else (openspec draw-cards-without-the-phone). */
        fun drawer(api: StudioApi, onLink: (Boolean) -> Unit, onFrame: (JsonObject) -> Unit) =
            StudioWatch(api.http, api.drawerSocket(), "studio-drawer", 15, onLink, onFrame)

        /** A side conversation, while it is on screen (openspec assistant-crew). */
        fun crew(api: StudioApi, id: String, onLink: (Boolean) -> Unit, onFrame: (JsonObject) -> Unit) =
            StudioWatch(api.http, api.crewSocket(id), "studio-crew", 15, onLink, onFrame)
    }

    private val executor = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, name).apply { isDaemon = true } }
    private val http: OkHttpClient = http.newBuilder().pingInterval(pingSeconds, TimeUnit.SECONDS).build()
    private var socket: WebSocket? = null
    private var retry: ScheduledFuture<*>? = null
    private var failures = 0
    private var closed = false

    init { connect() }

    @Synchronized private fun connect() {
        if (closed) return
        retry = null
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (synchronized(this@StudioWatch) { !closed && socket === webSocket }) onLink(true)
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                val frame = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                synchronized(this@StudioWatch) {
                    if (closed || socket !== webSocket) return
                    failures = 0
                }
                onFrame(frame)
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                lost(webSocket, null)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = lost(webSocket, response?.code)
        })
    }

    @Synchronized private fun lost(from: WebSocket, status: Int?) {
        if (closed || socket !== from) return
        socket = null
        // 404: a daemon from before this list. It may be replaced, so ask again now and then.
        val seconds = if (status == 404) 600L else 2L shl minOf(failures++, 6)
        retry = executor.schedule(::connect, seconds, TimeUnit.SECONDS)
        onLink(false)
    }

    /** Tries again now instead of waiting: the app came to the front, or the chat's connection is back. */
    @Synchronized fun nudge() {
        if (closed || retry?.cancel(false) != true) return
        failures = 0
        connect()
    }

    @Synchronized fun close() {
        closed = true
        socket?.cancel()
        executor.shutdownNow()
    }
}

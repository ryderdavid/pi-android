package app.pi.remote

import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Follows which chats need the owner (openspec chat-attention D6): one socket on which the Mac sends
 * the whole list after every change. It reconnects by itself until [close].
 */
class AttentionWatch(private val api: StudioApi, private val onList: (JsonObject) -> Unit) {
    private val executor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "studio-attention").apply { isDaemon = true }
    }
    // Its own, slower ping: this connection is idle nearly all the time and outlives the chat's.
    private val http: OkHttpClient = api.http.newBuilder().pingInterval(60, TimeUnit.SECONDS).build()
    private var socket: WebSocket? = null
    private var retry: ScheduledFuture<*>? = null
    private var failures = 0
    private var closed = false

    init { connect() }

    @Synchronized private fun connect() {
        if (closed) return
        retry = null
        socket = http.newWebSocket(api.attentionSocket(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val list = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                synchronized(this@AttentionWatch) {
                    if (closed || socket !== webSocket) return
                    failures = 0
                }
                onList(list)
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

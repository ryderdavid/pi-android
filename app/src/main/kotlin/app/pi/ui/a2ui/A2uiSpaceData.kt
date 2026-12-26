package app.pi.ui.a2ui

import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The owner's changes to spaces (openspec draw-assistant-packages D3): in order, each with a name so that one that
 * arrives twice counts once. A change is only called saved after the Mac said so. Main thread only.
 */
@Stable
internal class A2uiSpaceSaves(private val scope: CoroutineScope, private val connected: StateFlow<Boolean>, private val retryMs: Long = 3000, private val settleMs: Long = 300, private val call: suspend (JsonObject) -> A2uiSessionStore.CallOutcome) {
    /** What is known about one space. */
    @Stable
    class Saving {
        var waiting by mutableIntStateOf(0)
            internal set
        /** The Mac is not answering; the changes wait. */
        var held by mutableStateOf(false)
            internal set
        var savedAt by mutableStateOf<Long?>(null)
            internal set
        /** Why the Mac did not take the last change. The page then shows something that is not stored. */
        var refused by mutableStateOf<String?>(null)
            internal set
        internal val queue = ArrayDeque<JsonObject>()
        internal var job: Job? = null
    }

    private val all = HashMap<String, Saving>()
    fun of(space: String): Saving = all.getOrPut(space) { Saving() }

    /** [ops] as the page gave them. The Mac checks what is in them; here only their size matters. */
    fun save(space: String, ops: JsonElement) {
        val list = (ops as? JsonArray) ?: JsonArray(listOf(ops))
        val s = of(space)
        for (part in parts(list)) {
            if (part.toString().toByteArray().size > MAX_PART) { s.refused = "too large"; continue }
            s.queue.addLast(JsonObject(mapOf("id" to JsonPrimitive(space), "from" to JsonPrimitive(UUID.randomUUID().toString()), "ops" to part)))
        }
        s.waiting = s.queue.size
        if (s.job?.isActive != true) s.job = scope.launch { send(s) }
    }

    /** Returns when nothing waits any more, or after [timeoutMs]: what is read then has every change in it. */
    suspend fun settle(space: String, timeoutMs: Long): Boolean = withTimeoutOrNull(timeoutMs) { of(space).job?.join(); true } ?: false

    private suspend fun send(s: Saving) {
        while (true) {
            val next = s.queue.firstOrNull() ?: break
            when (val out = call(next)) {
                is A2uiSessionStore.CallOutcome.Value -> { s.queue.removeFirst(); s.held = false; s.refused = null; s.savedAt = System.currentTimeMillis() }
                is A2uiSessionStore.CallOutcome.Failed -> if (out.unreachable) {
                    s.held = true
                    withTimeoutOrNull(retryMs) { connected.first { !it } }
                    connected.first { it }
                    delay(settleMs)
                } else {
                    s.queue.removeFirst()
                    s.held = false
                    s.refused = out.message ?: out.reason
                }
            }
            s.waiting = s.queue.size
        }
    }

    internal companion object {
        /** `a2ui.call` takes 4 KB; the rest is the name of the space and of the change. */
        const val MAX_PART = 3600

        /** One call when it fits, otherwise one for each change. */
        fun parts(ops: JsonArray): List<JsonArray> = when {
            ops.isEmpty() -> emptyList()
            ops.toString().toByteArray().size <= MAX_PART -> listOf(ops)
            else -> ops.map { JsonArray(listOf(it)) }
        }
    }
}

/** Pictures of spaces as files, for the page's own requests. Cleared with [A2uiImageCache]. */
internal object A2uiSpacePictures {
    private val cache = object : LruCache<String, ByteArray>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }

    fun clear() = cache.evictAll()

    suspend fun load(store: A2uiSessionStore?, surfaceId: String, space: String, file: String): ByteArray? {
        val key = "$space/$file"
        cache.get(key)?.let { return it }
        val out = store?.call(surfaceId, UUID.randomUUID().toString(), "spacePicture", JsonObject(mapOf("id" to JsonPrimitive(space), "file" to JsonPrimitive(file))))
        val bytes = ((out as? A2uiSessionStore.CallOutcome.Value)?.value.str("base64"))?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() } ?: return null
        cache.put(key, bytes)
        return bytes
    }
}

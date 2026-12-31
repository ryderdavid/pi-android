package app.pi.ui.a2ui

import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The owner's changes to spaces (openspec draw-assistant-packages D3): in order, each with a name so that one that
 * arrives twice counts once. A change is only called saved after the Mac said so. Main thread only.
 */
@Stable
internal class A2uiSpaceSaves(
    private val scope: CoroutineScope, private val connected: StateFlow<Boolean>, private val retryMs: Long = 3000, private val settleMs: Long = 300,
    /** Where waiting changes survive a restart (openspec spaces-in-the-timeline D8). */
    private val kept: A2uiSpaceWaiting? = null,
    /** The Mac took every change of this space; its answer holds the present data. */
    private val onSettled: (String, JsonElement?) -> Unit = { _, _ -> },
    private val call: suspend (JsonObject) -> A2uiSessionStore.CallOutcome,
) {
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
        /** Grows with every change, so that an answer overtaken by one can be told. */
        internal var edits = 0
        internal val queue = ArrayDeque<JsonObject>()
        internal var job: Job? = null
    }

    private val all = HashMap<String, Saving>()
    fun of(space: String): Saving = all.getOrPut(space) {
        Saving().also { s ->
            kept?.of(space)?.let(s.queue::addAll)
            s.waiting = s.queue.size
            if (s.queue.isNotEmpty()) s.job = scope.launch { send(space, s) }
        }
    }

    /** [ops] as the page gave them. The Mac checks what is in them; here only their size matters. */
    fun save(space: String, ops: JsonElement) {
        val list = (ops as? JsonArray) ?: JsonArray(listOf(ops))
        val s = of(space)
        s.edits++
        for (part in parts(list)) {
            if (part.toString().toByteArray().size > MAX_PART) { s.refused = "too large"; continue }
            val change = JsonObject(mapOf("id" to JsonPrimitive(space), "from" to JsonPrimitive(UUID.randomUUID().toString()), "ops" to part))
            s.queue.addLast(change)
            kept?.add(space, change)
        }
        s.waiting = s.queue.size
        if (s.job?.isActive != true) s.job = scope.launch { send(space, s) }
    }

    /** Returns when nothing waits any more, or after [timeoutMs]: what is read then has every change in it. */
    suspend fun settle(space: String, timeoutMs: Long): Boolean = withTimeoutOrNull(timeoutMs) { of(space).job?.join(); true } ?: false

    private suspend fun send(space: String, s: Saving) {
        while (true) {
            val next = s.queue.firstOrNull() ?: break
            when (val out = call(next)) {
                is A2uiSessionStore.CallOutcome.Value -> {
                    s.queue.removeFirst()
                    kept?.remove(space, next)
                    s.held = false; s.refused = null; s.savedAt = System.currentTimeMillis()
                    if (s.queue.isEmpty()) { s.waiting = 0; onSettled(space, out.value) }
                }
                is A2uiSessionStore.CallOutcome.Failed -> if (out.unreachable) {
                    s.held = true
                    withTimeoutOrNull(retryMs) { connected.first { !it } }
                    connected.first { it }
                    delay(settleMs)
                } else {
                    s.queue.removeFirst()
                    kept?.remove(space, next)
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

/** Waiting changes as files, one for each, in a folder for each space. The names keep their order. */
internal class A2uiSpaceWaiting(private val root: File) {
    private var last = 0L

    fun of(space: String): List<JsonObject> = files(space).mapNotNull { f -> runCatching { Json.parseToJsonElement(f.readText()) as JsonObject }.getOrNull() }

    fun add(space: String, change: JsonObject) {
        val dir = dir(space) ?: return
        last = maxOf(last + 1, System.currentTimeMillis())
        runCatching {
            dir.mkdirs()
            // A half-written file must never look like a change.
            val part = File(dir, "part")
            part.writeText(change.toString())
            part.renameTo(File(dir, "$last-${change.str("from")}.json"))
        }
    }

    fun remove(space: String, change: JsonObject) {
        val name = change.str("from") ?: return
        files(space).filter { it.name.endsWith("-$name.json") }.forEach { it.delete() }
    }

    private fun files(space: String): List<File> = dir(space)?.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }
    private fun dir(space: String): File? = File(root, space).takeIf { NAME.matches(space) }

    private companion object { val NAME = Regex("[a-z0-9][a-z0-9-]{0,63}") }
}

/** A change applied to the app's copy, as the page and `pi-spaces` (`ops.ts`) do it. */
internal object A2uiSpaceOps {
    /** [data] with [ops]; null when one doesn't fit, and then only the Mac knows. */
    fun apply(data: JsonElement, ops: JsonElement): JsonElement? = runCatching {
        ((ops as? JsonArray) ?: JsonArray(listOf(ops))).fold(data) { d, op ->
            val path = op.str("path")!!
            require(path.isEmpty() || path.startsWith("/"))
            val keys = if (path.isEmpty()) emptyList() else path.drop(1).split("/").map { it.replace("~1", "/").replace("~0", "~") }
            change(d, keys, op.str("op")!!, (op as JsonObject)["value"])
        }
    }.getOrNull()

    private fun change(node: JsonElement, keys: List<String>, op: String, value: JsonElement?): JsonElement {
        if (keys.isEmpty()) { require(op == "set"); return value!! }
        val key = keys.first(); val last = keys.size == 1
        return when (node) {
            is JsonArray -> {
                val list = node.toMutableList()
                val at = if (key == "-" && last && op == "add") list.size else if (key.startsWith("id=")) list.indexOfFirst { it.str("id") == key.drop(3) } else key.toInt()
                when {
                    !last -> list[at] = change(list[at], keys.drop(1), op, value)
                    op == "add" -> list.add(at, value!!)
                    op == "set" -> list[at] = value!!
                    else -> list.removeAt(at)
                }
                JsonArray(list)
            }
            is JsonObject -> {
                val old = node[key]
                when {
                    !last -> JsonObject(node + (key to change(old!!, keys.drop(1), op, value)))
                    op == "remove" -> JsonObject(node - key)
                    op == "add" && old is JsonArray -> JsonObject(node + (key to JsonArray(old + value!!)))
                    else -> JsonObject(node + (key to value!!))
                }
            }
            else -> error("nothing there")
        }
    }
}

/** Pictures of spaces as files, for the page's own requests. Cleared with [A2uiImageCache]. */
internal object A2uiSpacePictures {
    private val cache = object : LruCache<String, ByteArray>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }

    fun clear() = cache.evictAll()
    /** For a screen that is tried without a Mac. */
    @androidx.annotation.VisibleForTesting fun put(page: String, bytes: ByteArray) { cache.put("page/$page", bytes) }

    suspend fun load(store: A2uiSessionStore?, surfaceId: String, space: String, file: String): ByteArray? {
        val page = A2uiPage.isKey(space)
        val key = if (page) "page/$file" else "$space/$file"
        cache.get(key)?.let { return it }
        val out = store?.call(surfaceId, UUID.randomUUID().toString(), if (page) "pagePicture" else "spacePicture", JsonObject(if (page) mapOf("file" to JsonPrimitive(file)) else mapOf("id" to JsonPrimitive(space), "file" to JsonPrimitive(file))))
        val bytes = ((out as? A2uiSessionStore.CallOutcome.Value)?.value.str("base64"))?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() } ?: return null
        cache.put(key, bytes)
        return bytes
    }
}

package app.pi.studio.library

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.remote.Link
import app.pi.remote.RemoteTailscaleTransport
import app.pi.remote.StudioApi
import app.pi.remote.StudioHttpException
import app.pi.studio.StudioSettings
import app.pi.ui.screens.ArchivedSessionsStore
import app.pi.ui.screens.PinnedSessionsStore
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject

/**
 * The Mac's archive and pin record on this phone (openspec archive-on-mac D3, D8).
 *
 * [ArchivedSessionsStore] and [PinnedSessionsStore] read from here in a Mac session. The last reply
 * is cached for offline display, and changes wait in a saved queue until the Mac confirms them.
 * State is touched on the main thread only. With no record (phone-only sessions, or a daemon from
 * before the record) the stores use the phone's own preferences, as they always did.
 */
internal object SessionLibrarySync {
    private const val PREFS = "pi_studio_library.v1"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    private var primed = false
    private var host: String? = null
    private var api: StudioApi? = null
    private var base: LibraryRecord? = null
    private var queue: List<LibraryChange> = emptyList()
    private var linkJob: Job? = null
    private var clockJob: Job? = null

    /** The Mac's record with waiting changes applied; null when the phone's own record is in use. */
    var record by mutableStateOf<LibraryRecord?>(null)
        private set
    /** Chats archived as of now: a pending archive joins when its Undo time has passed. */
    var archivedSessions by mutableStateOf<Set<String>>(emptySet())
        private set
    /** The chat just left to be archived, for the drawer's Undo. */
    var leaving by mutableStateOf<LeavingChat?>(null)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Shows the cached record before the Mac answers. Cheap, and called when a screen first needs it. */
    fun prime(context: Context) {
        if (primed) return
        primed = true
        if (host == null && StudioSettings(context).remote) prefs(context).getString("host", null)?.let { load(context, it) }
    }

    private fun load(context: Context, name: String) {
        host = name
        val p = prefs(context)
        base = p.getString("record:$name", null)?.let { raw ->
            runCatching { Json.parseToJsonElement(raw).jsonObject.let { decodeLibrary(it, p.getLong("received:$name", 0L)) } }.getOrNull()
        }
        queue = decodeChanges(p.getString("queue:$name", null))
        publish()
    }

    /** Follows the engine now attached: a Mac's record, or the phone's own when [transport] is null. */
    fun connect(context: Context, transport: RemoteTailscaleTransport?) {
        val app = context.applicationContext
        primed = true
        linkJob?.cancel()
        api = transport?.api
        if (transport == null) {
            host = null; base = null; queue = emptyList()
            return publish()
        }
        if (host != transport.api.host) load(app, transport.api.host)
        linkJob = scope.launch { transport.status.collect { if (it == Link.LIVE) sync(app) } }
    }

    fun refresh(context: Context) { scope.launch { sync(context.applicationContext) } }

    /** Records [change] now and sends it when the Mac can be reached. */
    fun change(context: Context, change: LibraryChange?) {
        val name = host ?: return
        if (change == null) return
        queue = queue + change
        saveQueue(context, name)
        publish()
        refresh(context)
    }

    fun newOp(): String = UUID.randomUUID().toString()

    private fun saveQueue(context: Context, name: String) {
        prefs(context).edit().putString("queue:$name", encodeChanges(queue)).apply()
    }

    private fun publish() {
        val now = System.currentTimeMillis()
        val next = base?.with(queue)
        record = next
        archivedSessions = next?.archivedAt(now).orEmpty()
        app.pi.studio.attention.StudioAttention.publish()
        clockJob?.cancel()
        val at = next?.nextChange(now) ?: return
        clockJob = scope.launch { delay(at - now + 20L); publish() }
    }

    /** Sends waiting changes, then keeps the Mac's answer. False when the Mac could not be reached. */
    suspend fun sync(context: Context): Boolean = lock.withLock {
        val name = host ?: return false
        val link = api ?: return false
        val p = prefs(context)
        val copied = p.getBoolean("copied:$name", false)
        val copy = if (copied) emptyList() else {
            val install = p.getString("install", null) ?: newOp().also { p.edit().putString("install", it).apply() }
            ArchivedSessionsStore.loadOwn(context); PinnedSessionsStore.loadOwn(context)
            LibraryChanges.migration(install, ArchivedSessionsStore.ownSessions, ArchivedSessionsStore.ownProjects,
                PinnedSessionsStore.ownKeys, ArchivedSessionsStore.ownDays, ArchivedSessionsStore.ownKeepNamed, System.currentTimeMillis())
        }
        val sent = queue
        val reply = withContext(Dispatchers.IO) {
            runCatching { (copy + sent).chunked(200).forEach { send(link, it) }; link.library() }
        }
        if (host != name) return false
        val json = reply.getOrElse { error ->
            // 404: a daemon from before the record. Keep what is shown and what is waiting.
            android.util.Log.i("PiStudio", "library sync failed: " + ((error as? StudioHttpException)?.status ?: error.javaClass.simpleName))
            return false
        }
        val now = System.currentTimeMillis()
        val done = sent.mapTo(HashSet()) { it.op }
        queue = queue.filterNot { it.op in done }
        base = decodeLibrary(json, now)
        p.edit().putString("host", name).putString("record:$name", json.toString()).putLong("received:$name", now)
            .putBoolean("copied:$name", true).putString("queue:$name", encodeChanges(queue)).apply()
        publish()
        true
    }

    /** One refused change must not hold back the others: after a 400 they go one by one. */
    private fun send(link: StudioApi, changes: List<LibraryChange>) {
        try { link.changeLibrary(JsonArray(changes.map { it.body })) } catch (e: StudioHttpException) {
            if (e.status != 400) throw e
            if (changes.size > 1) changes.forEach { send(link, listOf(it)) }
        }
    }

    /** True the first time the Mac's request to leave a chat is seen, across restarts and reopening it. */
    fun claimLeave(context: Context, op: String): Boolean {
        val p = prefs(context)
        val seen = p.getString("left", null)?.split('\n').orEmpty()
        if (op in seen) return false
        p.edit().putString("left", (seen + op).takeLast(50).joinToString("\n")).apply()
        return true
    }
}

/** A chat the phone has left and that is archived at [until] unless the owner taps Undo. */
internal data class LeavingChat(val key: String, val title: String, val until: Long)

package app.pi.studio.feed

import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import app.pi.host.HostException
import app.pi.i18n.tr
import app.pi.studio.agent.AgentJson
import app.pi.studio.agent.AgentStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement

/** The feed on this phone (openspec add-feed). The assistant's process on the Mac keeps it. Main thread only. */
internal object FeedStore {
    private const val PREFS = "pi_studio_feed.v1"
    private const val POLL_MS = 2_500L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var polling: Job? = null
    private var whom: String? = null
    /** Counts what the owner did, so that an answer from before it does not undo it on screen. */
    private var turn = 0

    var state by mutableStateOf<FeedState?>(null); private set
    /** Why the last call did not work, in words for the owner. */
    var problem by mutableStateOf<String?>(null); private set
    var loading by mutableStateOf(false); private set
    var seen by mutableStateOf(0L); private set
    /** Everything up to here counts as read, and of what came later these. */
    private var readUpTo by mutableStateOf(0L)
    private var read by mutableStateOf<Set<String>>(emptySet())
    private val unreadIds by derivedStateOf { FeedRules.unread(state, readUpTo, read) }
    val unread: Int get() = unreadIds.size
    fun isUnread(item: FeedItem) = item.id in unreadIds

    /** Only the assistant that is a Pi session has a feed. */
    val offered: Boolean get() = him != null
    private val him: String? get() = AgentStore.view?.takeIf { it.onPi }?.id ?: AgentStore.summary?.takeIf { it.onPi }?.id
    val fresh: Boolean get() = FeedRules.fresh(state, seen)

    /** Reads the feed, and again while it is being filled. */
    fun load(context: Context) {
        val him = him ?: return
        if (him != whom) {
            whom = him; state = null; problem = null
            val kept = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            seen = kept.getLong("seen", 0L)
            // Counted for the first time: what he had seen before is read.
            if (!kept.contains("readUpTo")) kept.edit { putLong("readUpTo", seen) }
            readUpTo = kept.getLong("readUpTo", seen); read = kept.getStringSet("read", null).orEmpty().toSet()
        }
        call("feedLoad")
    }
    fun markSeen(context: Context) {
        val newest = state?.items?.maxOfOrNull { it.at } ?: return
        if (newest <= seen) return
        seen = newest
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putLong("seen", newest) }
    }

    /** The headline of [id] was on the screen for long enough. */
    fun markRead(context: Context, id: String) {
        if (id !in unreadIds) return
        val items = state?.items.orEmpty()
        read = (read + id).filterTo(HashSet()) { r -> items.any { it.id == r } }
        if (unreadIds.isEmpty()) { readUpTo = maxOf(readUpTo, items.maxOfOrNull { it.at } ?: 0L); read = emptySet() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putLong("readUpTo", readUpTo); putStringSet("read", read) }
    }

    /** Shown at once. If the Mac does not take it, its own state comes back with the reason. */
    fun set(id: String, to: String) {
        state = state?.let { FeedRules.with(it, id, to) }
        call("feedSet", "id" to JsonPrimitive(id), "state" to JsonPrimitive(to))
    }
    /** Back to what [item] was, also when it has left the list. */
    fun restore(item: FeedItem) {
        state = state?.let { s -> s.copy(items = (s.items.filterNot { it.id == item.id } + item).sortedByDescending { it.at }) }
        call("feedSet", "id" to JsonPrimitive(item.id), "state" to JsonPrimitive(item.state))
    }
    fun interest(id: String, on: Boolean) {
        state = state?.let { s -> s.copy(interests = s.interests.map { if (it.id == id) it.copy(on = on) else it }) }
        call("feedPrefs", "interest" to JsonPrimitive(id), "to" to JsonPrimitive(on))
    }
    fun read(name: String, on: Boolean) = call("feedPrefs", "read" to JsonPrimitive(name), "to" to JsonPrimitive(on))
    fun remove(id: String) = call("feedPrefs", "remove" to JsonPrimitive(id))
    fun suggest(name: String, accept: Boolean) = call("feedPrefs", "suggestion" to JsonPrimitive(name), "to" to JsonPrimitive(accept))
    fun add(name: String) = call("feedPrefs", "add" to JsonPrimitive(name))
    fun brief(text: String) = call("feedPrefs", "brief" to JsonPrimitive(text))
    fun switch(on: Boolean) { state = state?.copy(on = on); call("feedPrefs", "on" to JsonPrimitive(on)) }
    fun propose() = call("feedFill", "what" to JsonPrimitive("propose"))
    /** The owner agrees with the list, and it is filled now. */
    fun fill() {
        call("feedPrefs", "confirmed" to JsonPrimitive(true)) { call("feedFill") }
    }

    private fun call(name: String, vararg args: Pair<String, JsonElement>, then: () -> Unit = {}) {
        val him = whom ?: return
        val mine = if (name == "feedLoad") turn else ++turn
        loading = true
        scope.launch {
            try {
                val next = AgentJson.decodeFromJsonElement<FeedState>(AgentStore.ask(name, JsonObject(args.toMap())))
                if (him != whom) return@launch
                problem = null
                if (mine == turn) state = next
                poll()
                then()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (him != whom) return@launch
                val said = e as? HostException
                problem = when {
                    said?.code == "unsupported" || said?.code == "not_found" -> tr("你的 Mac 需要更新，才能显示信息流。", "Your Mac needs an update before it has a feed.")
                    said != null -> said.message
                    else -> tr("连不上电脑。", "Can’t reach the Mac.")
                }
                // It was shown as done, and it is not.
                if (name != "feedLoad" && mine == turn && said != null) runCatching { state = AgentJson.decodeFromJsonElement<FeedState>(AgentStore.ask("feedLoad", JsonObject(emptyMap()))) }
            } finally {
                loading = false
            }
        }
    }
    private fun poll() {
        if (state?.working == null || polling?.isActive == true) return
        polling = scope.launch {
            delay(POLL_MS)
            polling = null
            call("feedLoad")
        }
    }

    internal fun showForTest(next: FeedState?, seenAt: Long = 0L) { polling?.cancel(); whom = null; state = next; seen = seenAt; readUpTo = seenAt; read = emptySet(); problem = null }
}

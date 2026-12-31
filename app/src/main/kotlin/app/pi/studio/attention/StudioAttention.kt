package app.pi.studio.attention

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.remote.Link
import app.pi.remote.RemoteTailscaleTransport
import app.pi.remote.StudioApi
import app.pi.remote.StudioWatch
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.StudioCoding
import app.pi.studio.builds.StudioBuilds
import app.pi.studio.library.SessionLibrarySync
import app.pi.studio.research.ResearchStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Which Mac chats need the owner (openspec chat-attention). Lives as long as the process, which the
 * engine's foreground service keeps up in the background. State is touched on the main thread only.
 */
internal object StudioAttention {
    private const val PREFS = "pi_studio_attention.v1"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var app: Context? = null
    private var api: StudioApi? = null
    private var watch: StudioWatch? = null
    private var linkJob: Job? = null
    private var items: List<ChatAttention> = emptyList()
    private var macAhead = 0L
    private var received = false
    private var clearing: String? = null

    /** What the drawer and the Sessions button show, most urgent first. */
    var shown by mutableStateOf<List<ChatAttention>>(emptyList())
        private set
    /** A chat asked for by tapping its notification, until the app has opened it. */
    var opening by mutableStateOf<ChatAttention?>(null)

    private var onScreen: String? = null
    private var foreground = false

    /** Follows the Mac now attached, or nothing when [transport] is null. */
    fun connect(context: Context, transport: RemoteTailscaleTransport?) {
        app = context.applicationContext
        linkJob?.cancel()
        val next = transport?.api
        AgentStore.connect(context, next)
        StudioBuilds.connect(next)
        StudioCoding.connect(next)
        ResearchStore.connect(context, next)
        if (next == null) {
            watch?.close(); watch = null; api = null; items = emptyList(); received = true
            return publish()
        }
        if (watch == null || api?.host != next.host) {
            watch?.close()
            items = emptyList(); received = false
            shown = emptyList()
            watch = StudioWatch.attention(next, onLink = { up -> scope.launch { if (api?.host == next.host) AgentStore.link(up) } }) { list ->
                scope.launch { if (api === next || api?.host == next.host) take(list) }
            }
        }
        api = next
        linkJob = scope.launch { transport.status.collect { if (it == Link.LIVE) watch?.nudge() } }
    }

    private fun take(list: kotlinx.serialization.json.JsonObject) {
        (list["now"] as? JsonPrimitive)?.longOrNull?.let { macAhead = it - System.currentTimeMillis() }
        AgentStore.take(list)
        StudioBuilds.take(list, macAhead)
        StudioCoding.take(list)
        items = AttentionRules.parse(list) + listOfNotNull(AttentionRules.ofAgent(AgentStore.summary))
        received = true
        publish()
    }

    /** The chat the owner is looking at, or null; and whether the app is in front at all. */
    fun looking(chat: String?, foreground: Boolean) {
        if (chat == onScreen && foreground == this.foreground) return
        if (foreground && !this.foreground) watch?.nudge()
        onScreen = chat
        this.foreground = foreground
        publish()
    }

    /** Recomputes everything from [items]. Also called when a chat is archived or restored. */
    fun publish() {
        val context = app ?: return
        val next = AttentionRules.shown(items, onScreen, SessionLibrarySync.archivedSessions)
        if (next != shown) shown = next
        // Before the first list nothing is known, so nothing may be withdrawn either.
        if (!received) return
        items.firstOrNull { it.id == onScreen && it.clearable }?.let { seen(listOf(it)) }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raised = prefs.getStringSet("raised", null).orEmpty()
        AttentionNotifier.withdraw(context, next.mapTo(HashSet()) { it.id })
        AttentionRules.toNotify(next, raised, foreground, System.currentTimeMillis() + macAhead)
            .forEach { AttentionNotifier.raise(context, it) }
        // Everything listed now is dealt with: raised, on screen, or seen in the app. A quiet one may still get something to say.
        val keys = items.filterNot { it.quiet }.mapTo(HashSet()) { it.key }
        // While the Mac is still reconnecting to the agent it reports nothing for it. That is not "dealt with".
        if (AgentStore.summary?.link != "live") raised.filterTo(keys) { it.startsWith(AttentionRules.agentKey("")) }
        if (keys != raised) prefs.edit().putStringSet("raised", keys).apply()
    }

    /** Tells the Mac these were seen. The Mac's next list removes them here and on other devices. */
    fun seen(chats: List<ChatAttention>) {
        val link = api ?: return
        // Rakazo keeps the agent's read state.
        if (chats.any { it.agent && it.kind != AttentionKind.Question }) AgentStore.seen()
        val marks = chats.filter { it.clearable && !it.agent }
        val batch = marks.joinToString { it.key }
        if (marks.isEmpty() || batch == clearing) return
        clearing = batch
        scope.launch(Dispatchers.IO) {
            val done = runCatching { marks.forEach { link.attentionSeen(it.id, it.at) } }
            // Not retried here: the next list or the next look at the chat asks again.
            done.exceptionOrNull()?.let { Log.i("PiStudio", "attention seen failed: " + it.javaClass.simpleName) }
            launch(Dispatchers.Main.immediate) { if (clearing == batch) clearing = null }
        }
    }
}

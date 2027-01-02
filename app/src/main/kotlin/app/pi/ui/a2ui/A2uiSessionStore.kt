package app.pi.ui.a2ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.host.HostException
import app.pi.protocol.AssistantText
import app.pi.protocol.TranscriptItem
import app.pi.protocol.a2ui.A2uiActions
import app.pi.protocol.a2ui.A2uiErrors
import app.pi.protocol.a2ui.A2uiFenceSource
import app.pi.protocol.a2ui.A2uiFoldView
import app.pi.protocol.a2ui.A2uiProblem
import app.pi.protocol.a2ui.A2uiReceiptBook
import app.pi.protocol.a2ui.A2uiRepairBudget
import app.pi.protocol.a2ui.A2uiSessionFold
import app.pi.protocol.a2ui.A2uiTranscriptIndex
import dev.ynagai.a2ui.compose.A2uiRenderer
import dev.ynagai.a2ui.core.function.UrlOpener
import dev.ynagai.a2ui.core.protocol.AgentToRendererMessage
import androidx.lifecycle.viewModelScope
import app.pi.studio.chat.engineLive
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Everything a surface row needs to know about the session, as one immutable value. */
@Immutable
data class A2uiStoreView(
    val fold: A2uiFoldView = A2uiFoldView.EMPTY,
    val receipts: A2uiReceiptBook = A2uiReceiptBook.EMPTY,
    val toolUrls: Set<String> = emptySet(),
    val fencesByItem: Map<String, List<A2uiFenceSource>> = emptyMap(),
    /** Surface id → summary of an action sent but not yet back as a receipt. */
    val sending: Map<String, String> = emptyMap(),
    /** Surface id → why the last send failed (offline, refused). */
    val sendFailed: Map<String, String> = emptyMap(),
    /** Repair subjects (surface id, or `fence:<key>`) with an `a2ui.error` out and no resend yet. */
    val repairing: Set<String> = emptySet(),
    /** Repair subjects whose automatic attempts are used up ("Try again" only). */
    val exhausted: Set<String> = emptySet(),
    /** Surface id → monotonic time of its last update from a later answer (Live chip, D2). */
    val liveAt: Map<String, Long> = emptyMap(),
    /** How many scheduled looks reported; a card reads its routine again when this grows. */
    val routineRuns: Int = 0,
) {
    /** The fence key a drawn fence of [itemKey] with [body] belongs to, or null. */
    fun fenceKey(itemKey: String, body: String): String? {
        val fences = fencesByItem[itemKey] ?: return null
        fences.firstOrNull { it.body == body }?.let { return it.key }
        // The row and the store may be one streamed chunk apart: match on a shared prefix.
        return fences.firstOrNull { it.body.startsWith(body) || body.startsWith(it.body) }?.key
    }
}

/** Where a store's actions go: the SDK host of a Pi session, or the owner's agent. Throws when nothing arrived. */
fun interface A2uiLink {
    suspend fun call(command: String, args: JsonObject, timeoutMs: Long?): JsonObject
}

/**
 * The session's A2UI state: one renderer holding every surface, fed from the transcript
 * (D1, D2), plus the action, error and agent-function paths to the host (D5, D7, D11).
 *
 * One per session view model, created lazily the first time a row needs it, so a session
 * without surfaces never starts it. Parsing and folding run on [Dispatchers.Default]; only
 * the resulting messages are applied on the main thread, in order.
 */
@Stable
class A2uiSessionStore internal constructor(
    private val scope: CoroutineScope,
    transcript: Flow<List<TranscriptItem>>,
    connected: Flow<Boolean>,
    private val link: () -> A2uiLink?,
    /** False: a card that cannot be drawn is never reported by itself, and "Try again" is offered at once. */
    private val repairs: Boolean = true,
    /** Takes an address that means a place in this app, and says whether it did. */
    openPlace: (String) -> Boolean = { false },
    /** Changes to spaces that wait for the connection, across restarts. */
    waiting: A2uiSpaceWaiting? = A2uiSpaceWaiting(java.io.File(app.pi.PiApplication.context.noBackupFilesDir, "spaces-waiting")),
) {
    /** Surface id → the receipt id being changed (Change reopened it; D6). UI state only. */
    val changing = androidx.compose.runtime.mutableStateMapOf<String, String>()

    /** Surfaces that can be edited on their card, and whether they are being edited now. */
    val editors = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

    /** Set when the owner taps a link (`openUrl`); the host asks before opening it (D13). */
    var pendingUrl by mutableStateOf<String?>(null)

    private val urlOpener = UrlOpener { url -> if (!openPlace(url)) pendingUrl = url }
    private val config = PiChatCatalogDefinition.config(urlOpener)

    /** Replaced (never mutated in place) when the transcript stops extending the folded one. */
    var renderer by mutableStateOf(A2uiRenderer(config))
        private set

    private val _view = MutableStateFlow(A2uiStoreView())
    val view: StateFlow<A2uiStoreView> = _view.asStateFlow()

    val connected: StateFlow<Boolean> = connected.distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, false)

    private val index = A2uiTranscriptIndex()
    private val fold = A2uiSessionFold()
    private val budget = A2uiRepairBudget()
    private val liveItems = HashSet<String>()
    private val sources = HashMap<String, String>()
    /** Surface id → the receipt id it had when an action was sent (main thread only). */
    private val awaiting = HashMap<String, String?>()

    init {
        register(this)
        scope.launch {
            transcript.distinctUntilChanged().conflate().collect { items ->
                val step = withContext(Dispatchers.Default) { project(items) }
                publish(step)
            }
        }
        // Each time the Mac is back: which blocks this app draws (openspec assistant-made-elements D3). Where nothing
        // listens, such as in a coding chat, it is refused and that is all.
        scope.launch { this@A2uiSessionStore.connected.collect { if (it) call("element", java.util.UUID.randomUUID().toString(), "elementClient", A2uiElementCards.client) } }
    }

    private class Step(
        val reset: Boolean,
        val messages: List<AgentToRendererMessage>,
        val projection: A2uiTranscriptIndex.Projection,
        val view: A2uiFoldView,
        val repairs: List<Triple<String, A2uiProblem, Int>>,
        val routineRuns: Int,
    )

    /** Off the main thread: project the transcript and fold the fences. */
    private fun project(items: List<TranscriptItem>): Step = synchronized(fold) {
        for (item in items) if (item is AssistantText && item.streaming) liveItems += item.key
        val projection = index.project(items)
        val delta = fold.feed(projection.fences)
        if (delta.reset) budget.clear()
        for (f in projection.fences) sources[f.key] = f.body
        val repairs = delta.newProblems.mapNotNull { (key, problem) ->
            // Only fences this client watched stream repair themselves; history never sends by itself.
            if (!repairs || key.substringBeforeLast('#') !in liveItems) return@mapNotNull null
            budget.next(key, problem)?.let { Triple(key, problem, it) }
        }
        Step(delta.reset, delta.messages, projection, delta.view, repairs, app.pi.protocol.a2ui.RoutineRuns.of(items).finished)
    }

    private fun publish(step: Step) {
        if (step.reset) renderer = A2uiRenderer(config)
        val r = renderer
        for (m in step.messages) runCatching { r.apply(m) }
        val old = _view.value
        val now = System.nanoTime() / 1_000_000
        val live = LinkedHashMap(old.liveAt)
        for ((id, rev) in step.view.remoteRevisions) {
            if (rev != old.fold.remoteRevisions[id]) live[id] = now
        }
        val receipts = step.projection.receipts
        // A send is over once a receipt other than the one answered before it is back.
        val sending = old.sending.filterKeys { id -> receipts.answered[id]?.id == awaiting[id] }
        awaiting.keys.retainAll(sending.keys)
        val order = step.projection.fences.map { it.key }
        val repairing = (old.repairing + step.repairs.map { subject(it.first, it.second) }).filterTo(LinkedHashSet()) { s ->
            if (s.startsWith("fence:")) {
                // A fence-level failure names no surface; the repair is over once a later fence arrives.
                val key = s.removePrefix("fence:")
                order.indexOf(key).let { it >= 0 && it == order.lastIndex }
            } else {
                s in step.view.failed
            }
        }
        _view.value = old.copy(
            fold = step.view,
            receipts = receipts,
            toolUrls = step.projection.toolUrls,
            fencesByItem = step.projection.fencesByItem,
            sending = if (step.reset) emptyMap() else sending,
            repairing = repairing,
            exhausted = exhaustedSubjects(step.view),
            liveAt = if (step.reset) emptyMap() else live,
            routineRuns = step.routineRuns,
        )
        for ((key, problem, attempt) in step.repairs) sendError(key, listOf(problem), attempt)
    }

    private fun subject(fenceKey: String, problem: A2uiProblem) = problem.surfaceId ?: "fence:$fenceKey"

    private fun exhaustedSubjects(view: A2uiFoldView): Set<String> = synchronized(fold) {
        val out = LinkedHashSet<String>()
        if (!repairs) {
            out += view.failed.keys
            for ((key, problems) in view.problems) problems.mapTo(out) { subject(key, it) }
            return@synchronized out
        }
        for (id in view.failed.keys) if (budget.exhausted(id)) out += id
        for (key in view.problems.keys) if (budget.exhausted("fence:$key")) out += "fence:$key"
        out
    }

    // ------------------------------------------------------------------ actions (D5, D6)

    /**
     * Sends [action] as `a2ui.action`. Returns false (and sends nothing) while disconnected
     * or when the action is outside the limits; nothing is ever queued (D6, Offline).
     */
    fun act(action: A2uiActions.Outgoing): Boolean {
        val host = link() ?: return false
        if (!connected.value || action.violation() != null) return false
        val id = action.surfaceId
        awaiting[id] = _view.value.receipts.answered[id]?.id
        _view.value = _view.value.let { it.copy(sending = it.sending + (id to action.summary), sendFailed = it.sendFailed - id) }
        scope.launch {
            val failure = runCatching { host.call("a2ui.action", action.commandArgs(), SEND_TIMEOUT_MS) }.exceptionOrNull()
            if (failure != null) {
                _view.value = _view.value.let {
                    it.copy(sending = it.sending - id, sendFailed = it.sendFailed + (id to reason(failure)))
                }
            }
        }
        return true
    }

    private fun sendError(fenceKey: String, problems: List<A2uiProblem>, attempt: Int) {
        val host = link() ?: return
        val args = A2uiErrors.commandArgs(fenceKey, problems, sources[fenceKey].orEmpty(), attempt)
        scope.launch { runCatching { host.call("a2ui.error", args, SEND_TIMEOUT_MS) } }
    }

    /** "Try again" on a card whose automatic repairs are used up: one more `a2ui.error`. */
    fun retry(fenceKey: String) {
        val problems = _view.value.fold.problems[fenceKey].orEmpty()
        if (problems.isEmpty() || !connected.value) return
        val subject = subject(fenceKey, problems.first())
        val attempt = synchronized(fold) { budget.manual(subject); budget.used(subject) }
        _view.value = _view.value.let { it.copy(repairing = it.repairing + subject, exhausted = it.exhausted - subject) }
        sendError(fenceKey, problems, attempt)
    }

    /** Cancel is not an action (D5): it stops the running turn with the existing `session.abort`. */
    fun abort() {
        val host = link() ?: return
        scope.launch { runCatching { host.call("session.abort", JsonObject(emptyMap()), null) } }
    }

    // ------------------------------------------------------------- agent functions (D11)

    sealed interface CallOutcome {
        data class Value(val value: JsonElement?) : CallOutcome
        data class Failed(val reason: String, val message: String? = null) : CallOutcome {
            /** The Mac did not answer, so the same call may still work later. Otherwise it said no. */
            val unreachable: Boolean get() = message == "timeout" || reason !in setOf("rejected", "not_found", "bad_args", "unsupported")
        }
    }

    /** Changes to spaces on their way to the Mac. They outlive the page they were made in. */
    internal val spaces: A2uiSpaceSaves = A2uiSpaceSaves(scope, this.connected, kept = waiting, onSettled = { space, answer -> spaceApps.of(space).settled(answer) }) { args -> call("space", java.util.UUID.randomUUID().toString(), "spaceSave", args) }

    /** The spaces shown in this chat, each running at most once (openspec spaces-in-the-timeline D1). */
    internal val spaceApps: A2uiSpaceApps by lazy { A2uiSpaceApps(scope, spaces, { space, file -> A2uiSpacePictures.load(this, "space", space, file) }) { name, args -> call("space", java.util.UUID.randomUUID().toString(), name, args) } }

    /** What he thinks of the graphics in this chat (openspec graphics-library). */
    internal val verdicts: GraphicVerdicts by lazy { GraphicVerdicts { name, args -> call("graphic", java.util.UUID.randomUUID().toString(), name, args) } }

    /** The versions of the pages in this chat, by the key of the first (openspec redraw-with-note). */
    private val histories = HashMap<String, GraphicHistory>()
    internal fun history(key: String, html: String): GraphicHistory = histories.getOrPut(key) { GraphicHistory(key, html, scope) { name, args -> graphicCall(name, args) } }
    /** For a screen that is tried without a Mac. */
    @androidx.annotation.VisibleForTesting internal var graphicCall: suspend (String, JsonObject) -> CallOutcome = { name, args -> call("graphic", java.util.UUID.randomUUID().toString(), name, args) }

    /** Versions of the assistant's own cards, and what the owner likes (openspec assistant-made-elements D10). */
    internal val elements: ElementBook by lazy { ElementBook { name, args -> call("element", java.util.UUID.randomUUID().toString(), name, args) } }

    suspend fun call(surfaceId: String, callId: String, name: String, args: JsonObject): CallOutcome {
        val host = link() ?: return CallOutcome.Failed("disconnected")
        val body = JsonObject(
            mapOf(
                "surfaceId" to kotlinx.serialization.json.JsonPrimitive(surfaceId),
                "callId" to kotlinx.serialization.json.JsonPrimitive(callId),
                "name" to kotlinx.serialization.json.JsonPrimitive(name),
                "args" to args,
            ),
        )
        return runCatching { host.call("a2ui.call", body, CALL_TIMEOUT_MS) }.fold(
            onSuccess = { reply ->
                val response = reply["agentFunctionResponse"] as? JsonObject
                CallOutcome.Value(response?.get("value"))
            },
            onFailure = { CallOutcome.Failed(reason(it), it.message) },
        )
    }

    fun cancel(callId: String) {
        val host = link() ?: return
        scope.launch {
            runCatching {
                host.call("a2ui.cancel", JsonObject(mapOf("callId" to kotlinx.serialization.json.JsonPrimitive(callId))), null)
            }
        }
    }

    private fun reason(t: Throwable): String = (t as? HostException)?.code ?: "io"

    /** Drops what can be rebuilt (the per-item projection cache); surfaces stay. */
    internal fun trim() {
        synchronized(fold) { index.clear() }
    }

    companion object {
        private const val SEND_TIMEOUT_MS = 30_000L
        private const val CALL_TIMEOUT_MS = 65_000L

        private val stores = ArrayList<WeakReference<A2uiSessionStore>>()

        /** The store of [vm]'s session: its transcript, its connection, its host commands. */
        internal fun forSession(vm: app.pi.ui.PiSessionViewModel) = A2uiSessionStore(
            scope = vm.viewModelScope,
            transcript = vm.state.map { it.transcript },
            connected = vm.state.map { it.engineLive() },
            link = { vm.hostCommands()?.let { host -> A2uiLink { command, args, timeoutMs -> host.call(command, args, timeoutMs).data } } },
        )

        private fun register(store: A2uiSessionStore) = synchronized(stores) {
            stores.removeAll { it.get() == null }
            stores += WeakReference(store)
        }

        /** [app.pi.ui.PiMemoryTrimmer]: drop rebuildable caches of every live store. */
        internal fun trimAll() {
            val live = synchronized(stores) { stores.mapNotNull { it.get() } }
            live.forEach { it.trim() }
        }
    }
}

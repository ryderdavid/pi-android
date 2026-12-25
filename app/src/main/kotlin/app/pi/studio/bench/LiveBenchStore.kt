package app.pi.studio.bench

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import app.pi.protocol.AssistantText
import app.pi.protocol.HookMessage
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolDiff
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.protocol.a2ui.PiChatCatalog
import app.pi.protocol.a2ui.isFinal
import app.pi.remote.RemoteTailscaleTransport
import app.pi.remote.StudioHttpException
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.PiSessionViewModel
import app.pi.ui.a2ui.A2uiStoreView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The live bench of one session view model: watches the conversation, reads the plan and test
 * counts from the Mac, and holds the cards on show (openspec add-live-bench). Main thread only,
 * apart from the projection of the transcript and the network calls.
 */
@Stable
internal class LiveBenchStore(private val vm: PiSessionViewModel) {
    var facts by mutableStateOf(BenchFacts())
        private set
    var plan by mutableStateOf<BenchPlan?>(null)
        private set
    var tests by mutableStateOf<BenchTests?>(null)
        private set
    /** The chats that worked on each change, or null while unknown. */
    var chats by mutableStateOf<Map<String, List<SpecChat>>?>(null)
        private set
    /** The chat that holds each claimed bead, or null while unknown. */
    var claims by mutableStateOf<Map<String, SpecChat>?>(null)
        private set
    /** The project the plan is of, as the app names it. */
    val project: String? get() = transport?.let { app.pi.studio.projectLabel(it.workspace) }
    /** Record keys of the chats Pi is working in now. */
    var runningChats by mutableStateOf<Set<String>>(emptySet())
        private set
    var surfaces by mutableStateOf<List<BenchSurface>>(emptyList())
        private set
    /** What is on the bench, or summed up in the bar. */
    var cards by mutableStateOf<List<BenchCard>>(emptyList())
        private set
    /** Surfaces the owner keeps on the bench. They belong to the conversation. */
    var pinned by mutableStateOf<Set<String>>(emptySet())
        private set
    /** The question put away with Later. */
    private var later by mutableStateOf<String?>(null)

    private val prefs = vm.getApplication<Application>().getSharedPreferences("live-bench", Context.MODE_PRIVATE)
    private var collapsedState by mutableStateOf(prefs.getBoolean(COLLAPSED, false))
    var collapsed: Boolean
        get() = collapsedState
        set(value) {
            collapsedState = value
            prefs.edit().putBoolean(COLLAPSED, value).apply()
        }

    /** The surface asking something, unless it was put away. */
    val question: String? by derivedStateOf {
        cards.asSequence().filterIsInstance<BenchCard.Surface>().map { it.id }
            .firstOrNull { id -> id != later && surfaces.any { it.id == id && it.question && it.latest } }
    }

    val change: BenchPlan.Change? by derivedStateOf {
        cards.firstNotNullOfOrNull { it as? BenchCard.Change }?.let { plan?.change(it.name) }
    }

    fun putAway(id: String) { later = id }

    fun pin(id: String, on: Boolean) {
        pinned = if (on) pinned + id else pinned - id
        settle()
    }

    private var transport: RemoteTailscaleTransport? = null
    private var signature: List<Any> = emptyList()
    private var streaming = false
    private var between = true
    private var conversation: String? = null
    private var planJob: Job? = null
    private var planTouches = -1
    private var planUnsupported = false
    private var testsJob: Job? = null
    private val scanned = HashSet<String>()
    private var watchingSurfaces = false
    private var surfacesFrom: List<Any?> = emptyList()

    private class Moment(val transcript: List<TranscriptItem>, val streaming: Boolean, val session: String?, val transport: RemoteTailscaleTransport?)

    init {
        vm.viewModelScope.launch {
            combine(vm.state, vm.host.session) { ui, engine ->
                Moment(ui.transcript, ui.streaming, ui.meta.sessionId, engine?.process as? RemoteTailscaleTransport)
            }.distinctUntilChanged { a, b ->
                a.transcript === b.transcript && a.streaming == b.streaming && a.session == b.session && a.transport === b.transport
            }.conflate().collect(::take)
        }
    }

    private suspend fun take(now: Moment) {
        if (now.session != conversation || now.transport !== transport) reset(now)
        val edge = now.streaming != streaming
        streaming = now.streaming
        between = (now.transcript.lastOrNull() as? AssistantText)?.streaming != true
        // Text arriving changes the transcript many times a second; the tool calls are what the facts read.
        val calls = now.transcript.filter { it is ToolCall || it is ToolDiff }
        val next = calls.map { if (it is ToolCall) it.key to it.status else it.key } + streaming
        if (next != signature) {
            signature = next
            facts = withContext(Dispatchers.Default) { LiveBench.facts(calls, streaming) }
        }
        if (!watchingSurfaces && hasFence(now.transcript)) watchSurfaces()
        readSurfaces(now.transcript)
        refreshPlan(edge && !streaming)
        followTests()
        update(settle = edge || !streaming)
    }

    private fun reset(now: Moment) {
        val moved = now.session != conversation
        conversation = now.session
        transport = now.transport
        planJob?.cancel()
        planTouches = -1
        planUnsupported = false
        tests = null
        if (!moved) return
        plan = null
        chats = null
        claims = null
        pinned = emptySet()
        later = null
        cards = emptyList()
        surfaces = emptyList()
        surfacesFrom = emptyList()
        signature = emptyList()
        scanned.clear()
    }

    private fun update(settle: Boolean) {
        val wanted = LiveBench.wanted(facts, plan, transport?.workspace, surfaces, pinned, streaming)
        val here = surfaces.mapTo(HashSet()) { it.id }
        val gone = cards.mapNotNullTo(HashSet()) { c -> (c as? BenchCard.Surface)?.id?.takeIf { it !in here } }
        // The first read of the plan takes about a second. Opening before it is back would put the change
        // under cards it belongs above, so new cards wait for it.
        val waiting = plan == null && planJob?.isActive == true
        val next = LiveBench.commit(cards, wanted, settle && !waiting, between && !waiting, gone)
        if (next != cards) cards = next
    }

    private fun settle() = update(settle = true)

    // ------------------------------------------------------------------------ surfaces

    /** True once any settled answer holds an `a2ui` fence. Each answer is looked at once. */
    private fun hasFence(items: List<TranscriptItem>): Boolean =
        items.any { it is AssistantText && !it.streaming && scanned.add(it.key) && "```a2ui" in it.text }

    private fun watchSurfaces() {
        watchingSurfaces = true
        vm.viewModelScope.launch {
            vm.a2ui.view.map { listOf(it.fold, it.receipts, it.sending) }.distinctUntilChanged().collect {
                readSurfaces(vm.state.value.transcript)
                update(settle = !streaming)
            }
        }
    }

    private fun readSurfaces(items: List<TranscriptItem>) {
        if (!watchingSurfaces) return
        val view = vm.a2ui.view.value
        // Runs on every streamed chunk: nothing here can change unless one of these did.
        val asked = items.lastOrNull(::fromOwner)?.key
        val now = listOf(view.fold, view.receipts, asked)
        if (surfacesFrom.size == 3 && surfacesFrom[0] === now[0] && surfacesFrom[1] === now[1] && surfacesFrom[2] == now[2]) return
        surfacesFrom = now
        val at = items.withIndex().associate { it.value.key to it.index }
        val turn = items.indexOfLast(::fromOwner)
        val next = view.fold.owners.mapNotNull { (id, fence) -> surface(view, id, (at[fence.substringBeforeLast('#')] ?: -1) > turn) }
        if (next != surfaces) surfaces = next
    }

    private fun fromOwner(item: TranscriptItem) = item is UserMessage || (item is HookMessage && item.markdown.startsWith("A2UI action: "))

    private fun surface(view: A2uiStoreView, id: String, latest: Boolean): BenchSurface? {
        if (id in view.fold.deleted || id in view.fold.failed) return null
        val surface = vm.a2ui.renderer.state.surfaces[id]?.takeIf { it.isRenderable } ?: return null
        val control = PiChatCatalog.spec(view.fold.rootTypes[id] ?: "")?.live == true
        val done = isFinal(surface.dataModel) || (id in view.receipts.answered && !control)
        val asks = surface.components.values.any { c ->
            "action" in c.properties || PiChatCatalog.spec(c.component)?.actions.orEmpty().any { it.substringAfter('.') in c.properties }
        }
        return BenchSurface(id, question = asks && !done, live = (view.fold.remoteRevisions[id] ?: 0) > 0 && !done, latest = latest)
    }

    // ---------------------------------------------------------------- plan and tests (Mac)

    /** Reads the plan when a call may have moved it, and when a turn that touched it ends (D8). */
    private fun refreshPlan(turnEnded: Boolean) {
        val mac = transport ?: return
        val cares = facts.worked.isNotEmpty() || facts.read.isNotEmpty() || facts.lookedAtPlan || mac.workspace.startsWith("worktree:")
        if (!cares || planUnsupported || (!turnEnded && facts.planTouches == planTouches)) return
        val first = planTouches < 0
        planTouches = facts.planTouches
        planJob?.cancel()
        planJob = vm.viewModelScope.launch {
            if (!first && !turnEnded) delay(PLAN_SETTLE_MS)
            val read = runCatching { withContext(Dispatchers.IO) { BenchPlan.parse(mac.api.plan(mac.workspace)) } }
            if (!currentCoroutineContext().isActive || transport !== mac) return@launch
            planJob = null
            read.onSuccess { plan = it }.onFailure {
                // An older Mac service has no such route. Anything else may pass: the next touch asks again.
                if ((it as? StudioHttpException)?.status == 404) planUnsupported = true
            }
            update(settle = !streaming)
        }
    }

    /**
     * Reads which chats worked on the changes on show, when their list appears or the plan changes. A read lost to
     * a reconnect is asked again, since nothing else would.
     */
    suspend fun followChats() {
        var pause = 1_000L
        while (!readChats()) {
            delay(pause)
            pause = (pause * 2).coerceAtMost(30_000L)
        }
    }

    private suspend fun readChats(): Boolean {
        val mac = transport ?: return false
        val (found, live) = withContext(Dispatchers.IO) {
            runCatching { mac.api.specChats(mac.workspace).let { BenchChats.parse(it) to BenchChats.claims(it) } }
                .onFailure { android.util.Log.i("PiStudio", "spec chats failed: " + it.javaClass.simpleName) } to
                runCatching { mac.api.liveSessions() }.getOrNull().orEmpty()
        }
        if (transport !== mac) return false
        found.getOrNull()?.let { chats = it.first; claims = it.second }
        runningChats = live.filter { it.running }.mapNotNullTo(HashSet()) { s -> s.sessionFile?.let { sessionRecordKey(it) } }
        // An older Mac service has no such route, and never will while it runs.
        return found.isSuccess || (found.exceptionOrNull() as? StudioHttpException)?.status == 404
    }

    private fun followTests() {
        val step = facts.running?.takeIf { it.gradle }
        val mac = transport
        if (step == null || mac == null) {
            testsJob?.cancel(); testsJob = null
            return
        }
        if (testsJob?.isActive == true) return
        tests = null
        testsJob = vm.viewModelScope.launch {
            while (isActive) {
                val read = runCatching { withContext(Dispatchers.IO) { BenchTests.parse(mac.api.tests(mac.sessionId)) } }
                if ((read.exceptionOrNull() as? StudioHttpException)?.status == 404) return@launch
                // A run from before this command is not this command's.
                val age = System.currentTimeMillis() - step.startedAt + CLOCK_SLACK_MS
                tests = read.getOrNull()?.takeIf { it.startedMsAgo <= age }
                delay(TESTS_EVERY_MS)
            }
        }
    }

    private companion object {
        const val COLLAPSED = "collapsed"
        const val PLAN_SETTLE_MS = 700L
        const val TESTS_EVERY_MS = 1_000L
        const val CLOCK_SLACK_MS = 2_000L
    }
}

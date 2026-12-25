package app.pi.studio.side

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import app.pi.engine.PiEngineSession
import app.pi.host.HostException
import app.pi.i18n.tr
import app.pi.studio.chat.StudioPendingDraft
import app.pi.ui.PiSessionViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The side chat of the chat on screen (openspec btw-side-chat). The host owns the thread; this keeps what is
 * drawn, whether the side chat is open, and what the owner is writing in it. Main thread only.
 */
@Stable
internal class SideChatStore(private val vm: PiSessionViewModel) {
    enum class Page { Thread, Pins, BringBack }

    /** Null until the host has answered, and for a host without a side chat. */
    var view by mutableStateOf<SideView?>(null)
        private set
    /** The answer being written. Apart from [view], so a new word redraws only the answer. */
    var writing by mutableStateOf("")
        private set
    var open by mutableStateOf(false)
        private set
    var page by mutableStateOf(Page.Thread)
        private set
    var draft by mutableStateOf("")
    /** A question on its way to the host. */
    var asking by mutableStateOf(false)
        private set

    /** Pinned ideas of the project's board; null while they have not been read. */
    var pins by mutableStateOf<List<PinnedIdea>?>(null)
        private set
    var pinsFailed by mutableStateOf(false)
        private set
    /** Pins being saved, edited or undone. */
    var busyPins by mutableStateOf<Set<String>>(emptySet())
        private set

    /** The text about to be brought back; null while it is being written. */
    var digest by mutableStateOf<String?>(null)
    var whole by mutableStateOf(false)
        private set
    var digestFailed by mutableStateOf(false)
        private set

    val available: Boolean get() = view != null
    /** The pill is lit: an answer has arrived that was not on screen. */
    val lit: Boolean get() = view?.unread == true && !open

    private var engine: PiEngineSession? = null
    private var digestJob: Job? = null
    private var pinsJob: Job? = null
    private val written = HashMap<Boolean, String>()

    init {
        vm.viewModelScope.launch {
            combine(vm.host.session, vm.state) { engine, ui -> engine to ui.meta.sessionId }
                .distinctUntilChanged { a, b -> a.first === b.first && a.second == b.second }
                .collectLatest { (next, id) -> follow(next, id) }
        }
    }

    private suspend fun follow(next: PiEngineSession?, sessionId: String?) {
        if (next !== engine || view?.sessionId != sessionId) {
            // Another chat has another side chat. What was written for this one does not belong there.
            if (view != null && view?.sessionId != sessionId) { close(); draft = "" }
            view = null; writing = ""; pins = null
        }
        engine = next
        if (next == null || sessionId == null) return
        vm.viewModelScope.launch { load(next) }.let { loading ->
            try {
                next.hostEvents.collect { event ->
                    when (event.name) {
                        "side" -> take(SideRules.view(event.data))
                        "side.text" -> writing += ((event.data as? JsonObject)?.get("delta") as? JsonPrimitive)?.contentOrNull.orEmpty()
                    }
                }
            } finally { loading.cancel() }
        }
    }

    private suspend fun load(from: PiEngineSession) {
        // The first screen of a chat comes first; the pill can wait a moment.
        delay(LOAD_AFTER_MS)
        repeat(LOAD_TRIES) {
            try {
                val read = SideRules.view(from.commands.call("side.state").data)
                if (engine === from) take(read)
                return
            } catch (e: HostException) {
                if (e.code == "unknown_cmd" || e.code == HostException.CLOSED) return
            }
            delay(LOAD_AGAIN_MS)
        }
    }

    private fun take(next: SideView?) {
        if (next == null) return
        val before = view
        view = next
        writing = next.writing
        if (before?.pins?.board != next.pins.board) pins = null
        if (open) {
            if (next.unread && !next.running) seen()
            if (before != null && before.items.count { it.role == "pin" } != next.items.count { it.role == "pin" }) loadPins()
        }
        if (before?.items != next.items) written.clear()
    }

    private fun args(vararg fields: Pair<String, Any?>) =
        JsonObject(fields.mapNotNull { (k, v) -> v?.let { k to if (it is Boolean) JsonPrimitive(it) else JsonPrimitive(it.toString()) } }.toMap())

    /** Sends a command whose answer is the whole state. Returns null when it worked, else what went wrong. */
    private suspend fun send(command: String, args: JsonObject = JsonObject(emptyMap()), timeoutMs: Long = 60_000): String? {
        val to = engine ?: return tr("没有连接", "Not connected")
        return try {
            val reply = to.commands.call(command, args, timeoutMs)
            if (engine === to) take(SideRules.view(reply.data))
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: HostException) {
            e.message ?: e.code
        }
    }

    // ------------------------------------------------------------------ the thread

    fun show() {
        open = true
        page = Page.Thread
        if (view?.unread == true) seen()
        if (view?.pins?.board != null) loadPins()
    }
    fun close() { open = false; page = Page.Thread; digestJob?.cancel() }
    fun back() { page = Page.Thread; digestJob?.cancel() }

    private fun seen() {
        view = view?.copy(unread = false)
        vm.viewModelScope.launch { send("side.seen") }
    }

    /** Asks [text]; [about] is the answer it refers to. The words come back into the box when they did not arrive. */
    fun ask(text: String, about: String? = null) {
        val said = text.trim()
        if (said.isEmpty() || asking) return
        if (view?.running == true) { draft = said; return }
        asking = true
        vm.viewModelScope.launch {
            val failed = try { send("side.ask", args("text" to said, "about" to about)) } finally { asking = false }
            if (failed != null) {
                if (about == null && draft.isBlank()) draft = said
                vm.notifyUser(tr("旁聊没有收到：$failed", "The side chat did not get that: $failed"), warning = true)
            }
        }
    }
    fun sendDraft() { val said = draft; draft = ""; ask(said) }
    fun stop() { vm.viewModelScope.launch { send("side.stop") } }
    fun startOver() { vm.viewModelScope.launch { send("side.clear")?.let { vm.notifyUser(it, warning = true) } } }

    /** `/btw …` from the main message box. */
    fun fromComposer(question: String) {
        show()
        if (question.isNotEmpty()) ask(question)
    }

    // ------------------------------------------------------------------ pinned ideas

    fun pinAnswer(id: String) = ask(tr("把这个记下来，以后再说", "Pin that for later"), about = id)

    fun showPins() { page = Page.Pins; loadPins() }
    fun loadPins() {
        val from = engine ?: return
        if (view?.pins?.board == null) return
        pinsJob?.cancel()
        pinsJob = vm.viewModelScope.launch {
            try {
                val read = SideRules.pins(from.commands.call("side.pins", timeoutMs = 60_000).data)
                if (engine === from) { pins = read; pinsFailed = false }
            } catch (e: HostException) { pinsFailed = true }
        }
    }

    private fun onPin(id: String, command: String, args: JsonObject) {
        if (id in busyPins) return
        busyPins = busyPins + id
        vm.viewModelScope.launch {
            val failed = try { send(command, args) } finally { busyPins = busyPins - id }
            if (failed != null) vm.notifyUser(tr("看板没有更改：$failed", "The board was not changed: $failed"), warning = true)
            loadPins()
        }
    }
    fun pinOn(id: String, project: String) = onPin(id, "side.pinOn", args("id" to id, "project" to project))
    fun editPin(id: String, title: String, note: String) = onPin(id, "side.pinEdit", args("id" to id, "title" to title.trim(), "note" to note.trim()))
    fun undoPin(id: String) = onPin(id, "side.pinUndo", args("id" to id))

    fun start(idea: PinnedIdea) {
        StudioPendingDraft.text.value = SideRules.start(idea)
        close()
    }

    // ------------------------------------------------------------------ bringing back

    fun bringBack() { page = Page.BringBack; choose(whole = false) }
    fun choose(whole: Boolean) {
        // An edited text is kept while the other one is looked at.
        if (page == Page.BringBack && digest != null && this.whole != whole) written[this.whole] = digest!!
        this.whole = whole
        digestFailed = false
        digest = written[whole]
        digestJob?.cancel()
        if (digest != null) return
        val from = engine ?: return
        digestJob = vm.viewModelScope.launch {
            try {
                val text = (from.commands.call("side.digest", args("whole" to whole), DIGEST_MS).data["text"] as? JsonPrimitive)?.contentOrNull
                digest = text; digestFailed = text == null
            } catch (e: HostException) { digestFailed = true }
        }
    }
    fun addToMain() {
        val text = digest?.takeIf { it.isNotBlank() } ?: return
        val message = SideRules.broughtBack(text)
        if (vm.state.value.streaming) vm.sendFollowUp(message) else vm.send(message)
        digest = null
        written.clear()
        close()
    }

    private companion object {
        const val LOAD_AFTER_MS = 600L
        const val LOAD_AGAIN_MS = 1_500L
        const val LOAD_TRIES = 8
        const val DIGEST_MS = 120_000L
    }
}

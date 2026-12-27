package app.pi.studio.agent

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.edit
import app.pi.remote.StudioApi
import app.pi.remote.StudioHttpException
import app.pi.remote.StudioWatch
import app.pi.ui.a2ui.A2uiLink
import app.pi.ui.a2ui.A2uiSessionStore
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.longOrNull

/**
 * The owner's agent on this phone (openspec add-agent-chat). Rakazo owns the conversation and the Mac holds
 * the connection; this keeps what is on screen, and the messages the owner wrote until they have arrived.
 * State is touched on the main thread only.
 */
internal object AgentStore {
    private const val PREFS = "pi_studio_agent.v1"
    private const val RETRY_MS = 5_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var app: Context? = null
    private var api: StudioApi? = null
    private var watch: StudioWatch? = null
    private var sending: Job? = null
    private var retry: Job? = null
    private var loadingOlder: Job? = null
    private var viewers = 0

    /** Null: no agent is configured, or the Mac runs a daemon without one. */
    var summary by mutableStateOf<AgentSummary?>(null); private set
    var view by mutableStateOf<AgentView?>(null); private set
    var history by mutableStateOf(AgentHistory()); private set
    /** The reply being written, and what he is doing meanwhile. */
    var writing by mutableStateOf(""); private set
    /** Whether the Mac is being heard. */
    var heard by mutableStateOf(true); private set
    var outbox by mutableStateOf<List<AgentOutgoing>>(emptyList()); private set
    var draft by mutableStateOf(""); private set
    /** The cloud model for the next message only. Not kept: whatever is forgotten goes to the Mac. */
    var cloud by mutableStateOf<String?>(null); private set
    /** The cloud model the last message asked for and did not get, because he was already writing. */
    var missed by mutableStateOf<String?>(null); private set
    /** The Mac did not carry out the last change of his model. */
    var modelFailed by mutableStateOf(false); private set
    var page by mutableStateOf<AgentPage?>(null); private set
    var pageFailed by mutableStateOf(false); private set
    /** The card being answered right now, by message. */
    var answering by mutableStateOf<Set<String>>(emptySet()); private set

    // -------------------------------------------------------------- the Mac

    fun connect(context: Context, next: StudioApi?) {
        app = context.applicationContext
        val other = next?.host != api?.host
        api = next
        if (next == null || other) {
            closeWatch()
            computer?.close(); computer = null
            summary = null; view = null; history = AgentHistory(); writing = ""; page = null; heard = next != null; cloud = null; modelFailed = false; missed = null
            if (next != null) restore()
        }
        if (next != null && viewers > 0) openWatch()
    }

    /** The `agent` field of the attention list. Absent or null: nothing is configured. */
    fun take(frame: JsonObject) {
        summary = (frame["agent"] as? JsonObject)?.let { runCatching { AgentJson.decodeFromJsonElement<AgentSummary>(it) }.getOrNull() }
            ?.takeIf { it.id.isNotEmpty() && it.name.isNotEmpty() }
        if (summary != null) heard = true
        flush()
    }
    /** Whether the attention connection, which is always up, hears the Mac. */
    fun link(up: Boolean) {
        if (viewers == 0) heard = up
        if (up) { watch?.nudge(); flush() }
    }

    /** Where the character can be downloaded, or null while no Mac is connected. */
    fun artworkSource(): StudioApi? = api

    /** The agent's chat came on screen. Paired with [leave]. */
    fun enter() { if (viewers++ == 0) openWatch() }
    fun leave() { if (--viewers == 0) closeWatch() }

    private fun openWatch() {
        val link = api ?: return
        if (watch != null) return
        watch = StudioWatch.agent(link, onLink = { up -> scope.launch { if (api === link) { heard = up; if (up) flush() } } }) { frame ->
            scope.launch { if (api?.host == link.host) receive(frame) }
        }
    }
    private fun closeWatch() { watch?.close(); watch = null }

    internal fun receive(frame: JsonObject) {
        when ((frame["kind"] as? JsonPrimitive)?.contentOrNull) {
            "agent" -> {
                val next = runCatching { AgentJson.decodeFromJsonElement<AgentView>(frame) }.getOrNull() ?: return
                if (view != null && view?.id != next.id) { history = AgentHistory(); page = null }
                heard = true
                history = AgentRules.merge(history, next)
                writing = next.writing
                view = next
                keep(AgentRules.unsent(outbox, history.messages))
                flush()
            }
            "live" -> {
                writing = (frame["writing"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                view = view?.copy(activity = (frame["activity"] as? JsonPrimitive)?.contentOrNull)
            }
        }
    }

    // -------------------------------------------------------------- reading

    fun loadOlder() {
        val link = api ?: return
        val cursor = history.olderCursor ?: return
        if (loadingOlder?.isActive == true) return
        loadingOlder = scope.launch {
            val answer = attempt("older") { link.agentOlder(cursor) }
            if (answer == null) { delay(RETRY_MS); return@launch }
            val messages = (answer["messages"] as? JsonArray).orEmpty().mapNotNull { runCatching { AgentJson.decodeFromJsonElement<AgentMessage>(it) }.getOrNull() }
            history = AgentRules.prepend(history, cursor, messages, (answer["olderCursor"] as? JsonPrimitive)?.longOrNull)
        }
    }

    fun loadPage() {
        val link = api ?: return
        scope.launch {
            val answer = attempt("page") { link.agentPage() }
            pageFailed = answer == null
            if (answer != null) page = AgentPage.parse(answer)
        }
    }

    /** The owner has seen everything the Mac knows of. Cards that wait keep waiting. */
    fun seen() {
        val link = api ?: return
        val seq = maxOf(summary?.seq ?: 0.0, view?.messages?.lastOrNull()?.seq ?: 0.0)
        scope.launch { attempt("seen") { link.agentSeen(seq) } }
    }

    // -------------------------------------------------------------- answering

    fun stop() {
        val link = api ?: return
        view = view?.copy(stopping = true)
        scope.launch { if (attempt("stop") { link.agentStop() } == null) view = view?.copy(stopping = false) }
    }

    /** Deletes the conversation (openspec clear-agent-chat). The draft and what was not sent yet stay. */
    fun clear(onResult: (Boolean) -> Unit) {
        val link = api ?: return onResult(false)
        scope.launch {
            val done = attempt("clear") { link.agentClear() } != null
            // These arrived, and are deleted with the rest: they must not wait to be seen.
            if (done) keep(outbox.filter { it.seq == null })
            onResult(done)
        }
    }

    /**
     * Answers one card. Whatever happens, the card on screen ends up as the Mac says it is: an answer that
     * came too late changes nothing and shows what was decided instead.
     */
    fun answer(message: AgentMessage, block: AgentBlock, answer: String, onResult: (AnswerResult) -> Unit = {}) {
        val link = api ?: return
        if (message.id in answering) return
        answering = answering + message.id
        scope.launch {
            val reply = attempt("answer") { link.agentAnswer(message.id, block.runId, block.effectId.ifEmpty { null }, answer) }
            answering = answering - message.id
            if (reply == null) return@launch onResult(AnswerResult.Failed)
            val card = (reply["message"] as? JsonObject)?.let { runCatching { AgentJson.decodeFromJsonElement<AgentMessage>(it) }.getOrNull() }
            if (card != null) replace(card)
            onResult(if ((reply["accepted"] as? JsonPrimitive)?.contentOrNull == "true") AnswerResult.Applied else AnswerResult.TooLate)
            if (page != null) loadPage()
        }
    }
    enum class AnswerResult { Applied, TooLate, Failed }

    private fun replace(card: AgentMessage) {
        fun List<AgentMessage>.with() = map { if (it.id == card.id) card else it }
        history = history.copy(messages = history.messages.with())
        view = view?.copy(messages = view!!.messages.with(), waiting = view!!.waiting.with())
    }

    // -------------------------------------------------------------- his screen

    private var computer: AgentComputer? = null
    /** Takes the owner's answer to a request that came from a Pi chat: which one, and whether he did it. */
    var onHelped: ((String, Boolean) -> Unit)? = null
    /** His screen on the Mac now attached, made when it is first looked at (openspec agent-live-view). */
    fun computer(): AgentComputer? = computer ?: api?.let { AgentComputer(scope, MacComputer(it)) }?.also { computer = it }

    private class MacComputer(private val to: StudioApi) : ComputerLink {
        private suspend fun <T> ask(work: () -> T): T = withContext(Dispatchers.IO) {
            try { work() }
            catch (e: StudioHttpException) { if (e.status == 422) throw ComputerRefused() else throw e }
            catch (e: IllegalArgumentException) { throw java.io.IOException("unreadable") }
        }
        private fun JsonObject.word(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
        private fun read(o: JsonObject) = ComputerStatus(o.word("state").orEmpty(), o.word("screen") == "true", o.word("leaseId"))
        private fun body(vararg fields: Pair<String, kotlinx.serialization.json.JsonElement?>) = JsonObject(fields.mapNotNull { (k, v) -> v?.let { k to it } }.toMap())
        override suspend fun status() = ask { read(to.agentComputer()) }
        override suspend fun wake() = ask { read(to.agentComputer("wake", body())) }
        override suspend fun screen(lease: String?) = ask { to.agentComputer("screen", body("leaseId" to lease?.let(::JsonPrimitive))).word("url") }
        override suspend fun take() = ask { to.agentComputer("take", body()).word("leaseId") ?: throw java.io.IOException("unreadable") }
        override suspend fun keep(lease: String?, used: Boolean) { ask { to.agentComputer("keep", body("leaseId" to lease?.let(::JsonPrimitive), "used" to JsonPrimitive(used))) } }
        override suspend fun give(lease: String?, run: String?, done: Boolean) {
            if (summary?.chat != null) {
                if (lease != null) ask { to.agentComputer("give", body("leaseId" to JsonPrimitive(lease))) }
                if (run != null) (onHelped ?: throw ComputerRefused())(run, done)
                return
            }
            ask { to.agentComputer("give", body("leaseId" to lease?.let(::JsonPrimitive),
            "answer" to run?.let { body("reason" to JsonPrimitive(if (done) "done" else "skipped"), "runId" to JsonPrimitive(it)) })) }
        }
    }

    // -------------------------------------------------------------- cards

    var surfacesStarted = false; private set
    /** The interactive cards of the conversation (openspec agent-rich-replies). Made when the first one is drawn. */
    val surfaces: A2uiSessionStore by lazy {
        surfacesStarted = true
        A2uiSessionStore(
            scope = scope,
            transcript = snapshotFlow { history.messages }.map(::cardTranscript),
            connected = snapshotFlow { heard && view?.link == "live" },
            link = { api?.let { to -> A2uiLink { command, args, _ -> withContext(Dispatchers.IO) { card(to, command, args) } } } },
            repairs = false,
        )
    }
    /** The last answer that may or may not have arrived, and its name. */
    private var unsure: Pair<JsonObject, String>? = null

    private fun card(to: StudioApi, command: String, args: JsonObject): JsonObject {
        when (command) {
            "a2ui.action" -> {
                val answer = JsonObject(args.filterKeys { it != "steer" && it != "timestamp" })
                // Tapping again after a lost connection repeats the same answer under the same name.
                val id = unsure?.takeIf { it.first == answer }?.second ?: UUID.randomUUID().toString()
                unsure = answer to id
                to.agentCard(JsonObject(answer + ("id" to JsonPrimitive(id))))
                unsure = null
            }
            "a2ui.error" -> to.agentCardFailed(JsonObject(mapOf(
                "id" to JsonPrimitive(UUID.randomUUID().toString()), "surfaceId" to (args["surfaceId"] ?: JsonNull), "errors" to (args["errors"] ?: JsonArray(emptyList())),
            )))
            "session.abort" -> to.agentStop()
            // He has no functions a card could call.
            else -> throw UnsupportedOperationException(command)
        }
        return JsonObject(emptyMap())
    }

    // -------------------------------------------------------------- what he thinks with

    /** For the next message: a cloud model, or null for the Mac. Nothing leaves the phone yet. */
    /** The owner looks at the choice again: an old failure says nothing about it. */
    fun forgetModelFailure() { modelFailed = false }
    fun chooseCloud(id: String?) { cloud = id; modelFailed = false; missed = null }

    /** A cloud model until he is told otherwise, or with null the Mac's again. */
    fun useModel(id: String?, onDone: () -> Unit = {}) {
        val link = api ?: return
        cloud = null; modelFailed = false; missed = null
        scope.launch {
            if (attempt("model") { link.agentModel(id) } == null) { modelFailed = true; return@launch }
            // The Mac says so itself a moment later.
            view = view?.let { v -> v.copy(model = v.model?.let { m -> m.copy(now = m.choices.firstOrNull { it.id == id }, once = false) }) }
            onDone()
        }
    }

    // -------------------------------------------------------------- writing

    fun edit(text: String) {
        if (text == draft) return
        // He read it, and writes on.
        if (text.isNotEmpty()) missed = null
        draft = text
        prefs()?.edit { putString("draft", text) }
    }

    /** Takes the draft. It is on disk before it leaves the box, so it cannot be lost. */
    fun send() {
        if (draft.isBlank()) return
        say(draft, cloud?.takeIf { id -> view?.model?.choices.orEmpty().any { it.id == id } })
        cloud = null
        edit("")
    }
    /** Sends [text] as the owner's message, such as an option picked on a card. */
    fun say(text: String, model: String? = null) {
        val said = text.trim()
        if (said.isEmpty()) return
        keep(outbox + AgentOutgoing(UUID.randomUUID().toString(), said, System.currentTimeMillis(), model = model))
        flush()
    }
    fun discard(id: String) = keep(outbox.filterNot { it.id == id })

    private fun prefs() = app?.let { c -> api?.host?.let { c.getSharedPreferences(PREFS + "." + it.replace(':', '_'), Context.MODE_PRIVATE) } }
    private fun restore() {
        val p = prefs() ?: return
        draft = p.getString("draft", "").orEmpty()
        outbox = p.getString("outbox", null)?.let { runCatching { AgentJson.decodeFromString<List<AgentOutgoing>>(it) }.getOrNull() }.orEmpty()
    }
    private fun keep(next: List<AgentOutgoing>) {
        if (next == outbox) return
        outbox = next
        prefs()?.edit(commit = true) { putString("outbox", AgentJson.encodeToString(next)) }
    }

    /** Sends what waits, in the order it was written. A message is repeated under its own name until it is known to have arrived. */
    private fun flush() {
        val link = api ?: return
        // What was written for Rakazo stays here for it, should the owner go back.
        if (summary?.chat != null) return
        if (sending?.isActive == true || outbox.none { it.seq == null && !it.refused }) return
        retry?.cancel()
        sending = scope.launch {
            while (api === link) {
                val next = outbox.firstOrNull { it.seq == null && !it.refused } ?: return@launch
                try {
                    val (seq, joined) = withContext(Dispatchers.IO) { link.agentSend(next.id, next.text, next.model) }
                    if (joined) missed = next.model
                    keep(AgentRules.unsent(outbox.map { if (it.id == next.id) it.copy(seq = seq) else it }, history.messages))
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    if ((e as? StudioHttpException)?.status in listOf(400, 413, 422)) {
                        keep(outbox.map { if (it.id == next.id) it.copy(refused = true) else it })
                        continue
                    }
                    Log.i("PiStudio", "agent send waits: " + e.javaClass.simpleName)
                    retry = scope.launch { delay(RETRY_MS); flush() }
                    return@launch
                }
            }
        }
    }

    private suspend fun <T : Any> attempt(what: String, work: () -> T): T? = try {
        withContext(Dispatchers.IO) { work() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.i("PiStudio", "agent $what failed: " + e.javaClass.simpleName)
        null
    }

    internal fun resetForTest(context: Context?) {
        computer?.close(); computer = null
        closeWatch(); api = null; app = context; viewers = 0
        summary = null; view = null; history = AgentHistory(); outbox = emptyList(); draft = ""; page = null; writing = ""; heard = true; answering = emptySet(); cloud = null; modelFailed = false; missed = null
    }
}

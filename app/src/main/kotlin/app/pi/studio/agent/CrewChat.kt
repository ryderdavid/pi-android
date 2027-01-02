package app.pi.studio.agent

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.edit
import app.pi.host.HostException
import app.pi.i18n.tr
import app.pi.remote.StudioApi
import app.pi.remote.StudioHttpException
import app.pi.remote.StudioWatch
import app.pi.ui.a2ui.A2uiLink
import app.pi.ui.a2ui.A2uiSessionStore
import java.util.UUID
import kotlinx.coroutines.CancellationException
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
 * One side conversation with a specialist (openspec assistant-crew D7). The Mac owns it; this keeps what is on screen, and
 * what the owner wrote until it has arrived. State is touched on the main thread only.
 */
internal class CrewChat private constructor(val id: String, private val api: StudioApi, private val app: Context) : AgentTalk, FeedSource {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watch: StudioWatch? = null
    private var viewers = 0
    private var sending: Job? = null
    private var retry: Job? = null
    private var older: Job? = null
    private val prefs get() = app.getSharedPreferences("pi_studio_crew.v1." + api.host.replace(':', '_'), Context.MODE_PRIVATE)

    var view by mutableStateOf<AgentView?>(null); private set
    override var history by mutableStateOf(AgentHistory()); private set
    var writing by mutableStateOf(""); private set
    var heard by mutableStateOf(true); private set
    var draft by mutableStateOf(prefs.getString("draft.$id", "").orEmpty()); private set
    var outbox by mutableStateOf(prefs.getString("outbox.$id", null)?.let { runCatching { AgentJson.decodeFromString<List<AgentOutgoing>>(it) }.getOrNull() }.orEmpty()); private set
    override var answering by mutableStateOf<Set<String>>(emptySet()); private set

    /** What is known before the Mac has answered. */
    val about: CrewAbout get() = view?.thread ?: AgentStore.crew.thread(id).let { t -> CrewAbout(id, t?.who.orEmpty(), t?.title.orEmpty(), t?.state.orEmpty(), AgentStore.crew.member(t?.who.orEmpty())?.role.orEmpty()) }
    override val name: String? get() = view?.name?.ifBlank { null } ?: AgentStore.crew.member(about.who)?.name
    override val live: Boolean get() = heard && view != null
    override val busy: Boolean get() = view?.mood == "working" || outbox.isNotEmpty()

    fun enter() {
        if (viewers++ > 0) return
        watch = StudioWatch.crew(api, id, onLink = { up -> scope.launch { heard = up; if (up) flush() } }) { frame -> scope.launch { receive(frame) } }
    }
    fun leave() { if (--viewers == 0) { watch?.close(); watch = null } }
    private fun end() { watch?.close(); watch = null; sending?.cancel(); retry?.cancel(); older?.cancel() }

    internal fun receive(frame: JsonObject) {
        when ((frame["kind"] as? JsonPrimitive)?.contentOrNull) {
            "agent" -> {
                val next = runCatching { AgentJson.decodeFromJsonElement<AgentView>(frame) }.getOrNull() ?: return
                heard = true
                history = AgentRules.merge(history, next); writing = next.writing; view = next
                keep(AgentRules.unsent(outbox, history.messages))
                flush()
            }
            "live" -> {
                writing = (frame["writing"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                view = view?.copy(activity = (frame["activity"] as? JsonPrimitive)?.contentOrNull)
            }
        }
    }

    override fun loadOlder() {
        val cursor = history.olderCursor ?: return
        if (older?.isActive == true) return
        older = scope.launch {
            val answer = attempt("older") { api.crewOlder(id, cursor) } ?: return@launch delay(RETRY_MS)
            val messages = (answer["messages"] as? JsonArray).orEmpty().mapNotNull { runCatching { AgentJson.decodeFromJsonElement<AgentMessage>(it) }.getOrNull() }
            history = AgentRules.prepend(history, cursor, messages, (answer["olderCursor"] as? JsonPrimitive)?.longOrNull)
        }
    }

    fun stop() {
        view = view?.copy(stopping = true)
        scope.launch { attempt("stop") { api.crewStop(id, AgentStore.whom) }; view = view?.copy(stopping = false) }
    }

    override fun answer(message: AgentMessage, block: AgentBlock, answer: String, onResult: (AgentStore.AnswerResult) -> Unit) {
        if (message.id in answering) return
        answering = answering + message.id
        scope.launch {
            val reply = attempt("answer") { api.crewAnswer(id, message.id, block.runId, block.effectId.ifEmpty { null }, answer, AgentStore.whom, block.left) }
            answering = answering - message.id
            if (reply == null) return@launch onResult(AgentStore.AnswerResult.Failed)
            (reply["message"] as? JsonObject)?.let { runCatching { AgentJson.decodeFromJsonElement<AgentMessage>(it) }.getOrNull() }
                ?.let { card -> history = history.copy(messages = history.messages.map { if (it.id == card.id) card else it }) }
            onResult(if ((reply["accepted"] as? JsonPrimitive)?.contentOrNull == "true") AgentStore.AnswerResult.Applied else AgentStore.AnswerResult.TooLate)
        }
    }

    // ---- writing

    fun edit(text: String) { if (text != draft) { draft = text; prefs.edit { if (text.isEmpty()) remove("draft.$id") else putString("draft.$id", text) } } }
    fun send() { if (draft.isNotBlank()) { say(draft); edit("") } }
    override fun say(text: String) {
        val said = text.trim().ifEmpty { return }
        keep(outbox + AgentOutgoing(UUID.randomUUID().toString(), said, System.currentTimeMillis()))
        flush()
    }
    override fun discard(id: String) = keep(outbox.filterNot { it.id == id })
    private fun keep(next: List<AgentOutgoing>) {
        if (next == outbox) return
        outbox = next
        prefs.edit(commit = true) { if (next.isEmpty()) remove("outbox.$id") else putString("outbox.$id", AgentJson.encodeToString(next)) }
    }
    /** Sends what waits, in the order it was written, each under its own name until it is known to have arrived. */
    private fun flush() {
        if (sending?.isActive == true || outbox.none { it.seq == null && !it.refused }) return
        retry?.cancel()
        sending = scope.launch {
            while (true) {
                val next = outbox.firstOrNull { it.seq == null && !it.refused } ?: return@launch
                try {
                    val seq = withContext(Dispatchers.IO) { api.crewSend(id, next.id, next.text, AgentStore.whom) }
                    keep(AgentRules.unsent(outbox.map { if (it.id == next.id) it.copy(seq = seq) else it }, history.messages))
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if ((e as? StudioHttpException)?.status in listOf(400, 413, 422)) { keep(outbox.map { if (it.id == next.id) it.copy(refused = true) else it }); continue }
                    Log.i("PiStudio", "crew send waits: " + e.javaClass.simpleName)
                    retry = scope.launch { delay(RETRY_MS); flush() }
                    return@launch
                }
            }
        }
    }

    // ---- cards

    override var surfacesStarted by mutableStateOf(false); private set
    override val surfaces: A2uiSessionStore by lazy {
        surfacesStarted = true
        A2uiSessionStore(scope = scope, transcript = snapshotFlow { history.messages }.map(::cardTranscript), connected = snapshotFlow { live },
            link = { A2uiLink { command, args, _ -> withContext(Dispatchers.IO) { card(command, args) } } }, repairs = false)
    }
    /** The last answer that may or may not have arrived, and its name. */
    private var unsure: Pair<JsonObject, String>? = null
    private fun card(command: String, args: JsonObject): JsonObject {
        when (command) {
            "a2ui.action" -> {
                val answer = JsonObject(args.filterKeys { it != "steer" && it != "timestamp" })
                val name = unsure?.takeIf { it.first == answer }?.second ?: UUID.randomUUID().toString()
                unsure = answer to name
                api.crewCard(id, JsonObject(answer + ("id" to JsonPrimitive(name))), AgentStore.whom)
                unsure = null
            }
            "a2ui.error" -> api.crewCardFailed(id, JsonObject(mapOf("id" to JsonPrimitive(UUID.randomUUID().toString()), "surfaceId" to (args["surfaceId"] ?: JsonNull), "errors" to (args["errors"] ?: JsonArray(emptyList())))), AgentStore.whom)
            "session.abort" -> api.crewStop(id, AgentStore.whom)
            "a2ui.cancel" -> Unit
            // A specialist has none of the packages that a card could load from.
            "a2ui.call" -> throw HostException("rejected", tr("这张卡片无法在此处使用。", "This card doesn’t work here."))
            else -> throw UnsupportedOperationException(command)
        }
        return JsonObject(emptyMap())
    }

    private suspend fun <T : Any> attempt(what: String, work: () -> T): T? = try { withContext(Dispatchers.IO) { work() } }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Log.i("PiStudio", "crew $what failed: " + e.javaClass.simpleName); null }

    companion object {
        private const val RETRY_MS = 5_000L
        private const val KEPT = 6
        private val open = LinkedHashMap<String, CrewChat>(8, 0.75f, true)
        private var host: String? = null
        /** The conversation [id] on the Mac now attached. A few stay in memory, with what was not sent yet. */
        fun of(context: Context, id: String): CrewChat? {
            val api = AgentStore.artworkSource() ?: return open[id]
            if (api.host != host) { open.values.forEach { it.end() }; open.clear(); host = api.host }
            return open.getOrPut(id) { CrewChat(id, api, context.applicationContext) }.also {
                open.values.filter { c -> c.viewers == 0 && c !== it && c.outbox.isEmpty() }.take((open.size - KEPT).coerceAtLeast(0)).forEach { c -> c.end(); open.remove(c.id) }
            }
        }
    }
}

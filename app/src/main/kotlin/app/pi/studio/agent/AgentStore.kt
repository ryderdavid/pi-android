package app.pi.studio.agent

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.edit
import app.pi.bridge.DeviceLocationProvider
import app.pi.remote.StudioApi
import app.pi.host.HostException
import app.pi.i18n.tr
import app.pi.remote.StudioHttpException
import app.pi.remote.StudioWatch
import app.pi.studio.chat.StudioUploadTarget
import app.pi.studio.chat.StudioUploads
import app.pi.ui.StagedFile
import app.pi.ui.a2ui.A2uiLink
import app.pi.ui.a2ui.FromMac
import app.pi.ui.chat.formatAttachmentSize
import app.pi.ui.chat.inferImageMime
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
 * The owner's agent on this phone (openspec add-agent-chat). Rakazo or his Pi session owns the conversation and
 * the Mac holds the connection; this keeps what is on screen, and the messages the owner wrote until they have arrived.
 * State is touched on the main thread only.
 */
internal object AgentStore {
    private const val PREFS = "pi_studio_agent.v1"
    private const val RETRY_MS = 5_000L
    /** The Mac takes no more with one message. */
    const val MAX_FILES = 20
    /** The name by which the Mac knows the agent that is a Pi session. */
    private const val PI = "assistant"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var app: Context? = null
    private var api by mutableStateOf<StudioApi?>(null)
    /** The Mac of the last time: what is written before it is there again is kept for it. */
    private var lastHost: String? = null
    private var watch: StudioWatch? = null
    private var sending: Job? = null
    private var retry: Job? = null
    private var loadingOlder: Job? = null
    private var viewers = 0
    private var chats = 0

    /**
     * The agent all of this is about: what is on screen, the draft and the unsent messages. Every call names him, so that
     * nothing meant for one agent reaches another that takes his place. Empty: not known yet, as for what an app from
     * before this kept.
     */
    var whom by mutableStateOf(""); private set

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
    /** His specialists and what they have (openspec assistant-crew). It is newer than the rows in the conversation. */
    var crew by mutableStateOf(AgentCrew()); private set
    var pageFailed by mutableStateOf(false); private set
    /** The card being answered right now, by message. */
    var answering by mutableStateOf<Set<String>>(emptySet()); private set

    // -------------------------------------------------------------- the Mac

    /** At the start of the app, which begins with his chat (openspec app-tabs): the draft and what is not sent, before the Mac is there. */
    fun prepare(context: Context) {
        if (api != null || lastHost != null) return
        app = context.applicationContext
        lastHost = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("host", null) ?: return
        restore()
    }

    fun connect(context: Context, next: StudioApi?) {
        app = context.applicationContext
        val other = next?.host != (api?.host ?: lastHost)
        api = next
        if (next != null && next.host != lastHost) { lastHost = next.host; context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("host", next.host) } }
        if (next == null || other) {
            closeWatch(); unstage()
            computer?.close(); computer = null; crew = AgentCrew()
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
        summary?.let { belong(it.id) }
        flush()
    }
    /** Whether the attention connection, which is always up, hears the Mac. */
    fun link(up: Boolean) {
        if (viewers == 0) heard = up
        if (up) { watch?.nudge(); flush() }
    }

    /** Where the character can be downloaded, or null while no Mac is connected. */
    fun artworkSource(): StudioApi? = api

    /** Something shows what he does; [chat]: his own screen. Paired with [leave]. */
    fun enter(chat: Boolean = false) { if (chat) chats++; if (viewers++ == 0) openWatch() }
    fun leave(chat: Boolean = false) { if (chat) chats--; if (--viewers == 0) closeWatch() }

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
                belong(next.id)
                heard = true
                history = AgentRules.merge(history, next)
                writing = next.writing
                view = next
                crew = next.crew ?: AgentCrew()
                keep(AgentRules.unsent(AgentRules.placed(outbox, history.messages), history.messages, next.over))
                flush()
            }
            "crew" -> runCatching { AgentJson.decodeFromJsonElement<AgentCrew>(frame) }.getOrNull()?.let { crew = it }
            "live" -> {
                writing = (frame["writing"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                view = view?.copy(activity = (frame["activity"] as? JsonPrimitive)?.contentOrNull)
            }
            "location" -> locate((frame["id"] as? JsonPrimitive)?.contentOrNull ?: return, (frame["precise"] as? JsonPrimitive)?.contentOrNull == "true")
            "draw" -> draw((frame["id"] as? JsonPrimitive)?.contentOrNull ?: return, frame["surface"] as? JsonObject ?: return, frame)
        }
    }

    /** He asks where the owner is. Told only from his own screen; another phone may show it. Android asks the owner first, as in every chat. */
    private fun locate(id: String, precise: Boolean) {
        if (chats == 0) return
        val link = api ?: return
        val context = app ?: return
        val to = whom
        scope.launch {
            val place = try { where(context, precise) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
            attempt("location") { link.agentLocation(id, place, to) }
        }
    }
    /** Draws a card out of sight. Set by his screen while it is there (openspec assistant-made-elements D9). */
    internal var drawing: (suspend (JsonObject, JsonObject?) -> JsonObject)? = null

    private fun draw(id: String, surface: JsonObject, asked: JsonObject) {
        val draws = drawing ?: return
        val link = api ?: return
        val to = whom
        scope.launch {
            val value = try { draws(surface, asked) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                JsonObject(mapOf("error" to JsonPrimitive("not_drawn"), "message" to JsonPrimitive("The app could not draw it: ${e.message.orEmpty().take(200)}")))
            }
            attempt("drawn") { link.agentDrawn(id, value, to) }
        }
    }
    /** A picture of a card, fetched by the Mac so that its server does not see the phone (openspec load-card-pictures D4). */
    internal suspend fun picture(url: String): FromMac {
        val link = api ?: return FromMac.Away
        return withContext(Dispatchers.IO) {
            try { FromMac.Bytes(link.agentPicture(url)) }
            catch (e: app.pi.remote.StudioHttpException) { when (e.status) { 404 -> FromMac.NoRoute; 422 -> FromMac.None; else -> FromMac.Away } }
            catch (_: java.io.IOException) { FromMac.Away }
        }
    }

    internal var where: suspend (Context, Boolean) -> JsonObject = DeviceLocationProvider::getLocation

    // -------------------------------------------------------------- reading

    fun loadOlder() {
        val link = api ?: return
        val cursor = history.olderCursor ?: return
        val to = whom
        if (loadingOlder?.isActive == true) return
        loadingOlder = scope.launch {
            val answer = attempt("older") { link.agentOlder(cursor) }
            if (to != whom) return@launch
            if (answer == null) { delay(RETRY_MS); return@launch }
            val messages = (answer["messages"] as? JsonArray).orEmpty().mapNotNull { runCatching { AgentJson.decodeFromJsonElement<AgentMessage>(it) }.getOrNull() }
            history = AgentRules.prepend(history, cursor, messages, (answer["olderCursor"] as? JsonPrimitive)?.longOrNull)
        }
    }

    fun loadPage() {
        val link = api ?: return
        val to = whom
        scope.launch {
            val answer = attempt("page") { link.agentPage() }
            if (to != whom) return@launch
            pageFailed = answer == null
            if (answer != null) page = AgentPage.parse(answer)
        }
    }

    /** Where a session has something, or null if there is nothing any more (openspec coding-sessions-card D8). */
    fun place(session: String, kind: String, onResult: (Result<StudioPlace?>) -> Unit) {
        val link = api
        scope.launch {
            onResult(runCatching {
                val found = withContext(Dispatchers.IO) { (link ?: throw java.io.IOException("no Mac")).agentPlace(session, kind) }
                (found["place"] as? JsonObject)?.let { AgentJson.decodeFromJsonElement<StudioPlace>(it) }
            })
        }
    }

    /** The owner's hold on what he and a coding session say to each other. The list in Coding brings how it stands then. */
    fun connectCoding(session: String, to: String, onResult: (Boolean) -> Unit) {
        val link = api; val him = whom
        scope.launch { onResult(runCatching { withContext(Dispatchers.IO) { (link ?: throw java.io.IOException("no Mac")).agentCoding(session, to, him) } }.isSuccess) }
    }

    /** The owner has seen everything the Mac knows of. Cards that wait keep waiting. */
    fun seen() {
        val link = api ?: return
        val to = whom
        val seq = maxOf(summary?.seq ?: 0.0, view?.messages?.lastOrNull()?.seq ?: 0.0)
        scope.launch { attempt("seen") { link.agentSeen(seq, to) } }
    }

    // -------------------------------------------------------------- answering

    fun stop() {
        val link = api ?: return
        val to = whom
        view = view?.copy(stopping = true)
        scope.launch { if (attempt("stop") { link.agentStop(to) } == null && to == whom) view = view?.copy(stopping = false) }
    }

    /** Deletes the conversation (openspec clear-agent-chat). The draft and what was not sent yet stay. */
    fun clear(onResult: (Boolean) -> Unit) {
        val link = api ?: return onResult(false)
        val to = whom
        scope.launch {
            val done = attempt("clear") { link.agentClear(to) } != null
            // These arrived, and are deleted with the rest: they must not wait to be seen.
            if (done && to == whom) keep(outbox.filter { it.seq == null })
            if (done) app?.let { AgentPreviews.forget(it) }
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
        val to = whom
        answering = answering + message.id
        scope.launch {
            val reply = attempt("answer") { link.agentAnswer(message.id, block.runId, block.effectId.ifEmpty { null }, answer, to, block.left) }
            answering = answering - message.id
            if (to != whom) return@launch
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
    /** His screen on the Mac now attached, made when it is first looked at (openspec agent-live-view). */
    fun computer(): AgentComputer? = computer ?: api?.let { AgentComputer(scope, MacComputer(it, whom)) }?.also { computer = it }

    private class MacComputer(private val to: StudioApi, private val whom: String) : ComputerLink {
        private suspend fun <T> ask(work: () -> T): T = withContext(Dispatchers.IO) {
            try { work() }
            catch (e: StudioHttpException) { if (e.status == 422) throw ComputerRefused() else throw e }
            catch (e: IllegalArgumentException) { throw java.io.IOException("unreadable") }
        }
        private fun JsonObject.word(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
        private fun read(o: JsonObject) = ComputerStatus(o.word("state").orEmpty(), o.word("screen") == "true", o.word("leaseId"))
        private fun body(vararg fields: Pair<String, kotlinx.serialization.json.JsonElement?>) = JsonObject(fields.mapNotNull { (k, v) -> v?.let { k to it } }.toMap())
        override suspend fun status() = ask { read(to.agentComputer()) }
        override suspend fun wake() = ask { read(to.agentComputer("wake", body(), whom)) }
        override suspend fun screen(lease: String?) = ask { to.agentComputer("screen", body("leaseId" to lease?.let(::JsonPrimitive)), whom).word("url") }
        override suspend fun take() = ask { to.agentComputer("take", body(), whom).word("leaseId") ?: throw java.io.IOException("unreadable") }
        override suspend fun keep(lease: String?, used: Boolean) { ask { to.agentComputer("keep", body("leaseId" to lease?.let(::JsonPrimitive), "used" to JsonPrimitive(used)), whom) } }
        override suspend fun give(lease: String?, run: String?, done: Boolean) { ask { to.agentComputer("give", body("leaseId" to lease?.let(::JsonPrimitive),
            "answer" to run?.let { body("reason" to JsonPrimitive(if (done) "done" else "skipped"), "runId" to JsonPrimitive(it)) }), whom) } }
    }

    // -------------------------------------------------------------- cards

    var surfacesStarted by mutableStateOf(false); private set
    /** The interactive cards of the conversation (openspec agent-rich-replies). Made when the first one is drawn. */
    val surfaces: A2uiSessionStore by lazy {
        surfacesStarted = true
        A2uiSessionStore(
            scope = scope,
            transcript = snapshotFlow { history.messages }.map(::cardTranscript),
            connected = snapshotFlow { heard && view?.link == "live" },
            link = { api?.let { to -> val him = whom; A2uiLink { command, args, _ -> withContext(Dispatchers.IO) { card(to, him, command, args) } } } },
            repairs = false,
            openPlace = StudioPlaces::follow,
        )
    }
    /** The last answer that may or may not have arrived, and its name. */
    private var unsure: Pair<JsonObject, String>? = null

    private fun card(to: StudioApi, whom: String, command: String, args: JsonObject): JsonObject {
        when (command) {
            "a2ui.action" -> {
                val answer = JsonObject(args.filterKeys { it != "steer" && it != "timestamp" })
                // Tapping again after a lost connection repeats the same answer under the same name.
                val id = unsure?.takeIf { it.first == answer }?.second ?: UUID.randomUUID().toString()
                unsure = answer to id
                to.agentCard(JsonObject(answer + ("id" to JsonPrimitive(id))), whom)
                unsure = null
            }
            "a2ui.error" -> to.agentCardFailed(JsonObject(mapOf(
                "id" to JsonPrimitive(UUID.randomUUID().toString()), "surfaceId" to (args["surfaceId"] ?: JsonNull), "errors" to (args["errors"] ?: JsonArray(emptyList())),
            )), whom)
            "session.abort" -> to.agentStop(whom)
            "a2ui.call" -> {
                val out = try { to.agentCardCall(args, whom) } catch (e: StudioHttpException) {
                    if (e.status == 404) throw HostException("unsupported", tr("你的 Mac 需要更新，才能在这里使用这张卡片。", "Your Mac needs an update before this card works here."))
                    throw e
                }
                (out["error"] as? JsonPrimitive)?.contentOrNull?.let { throw HostException((out["code"] as? JsonPrimitive)?.contentOrNull ?: "rejected", it) }
                return JsonObject(mapOf("agentFunctionResponse" to JsonObject(mapOf("value" to (out["value"] ?: JsonNull)))))
            }
            // The Mac ends a call by itself.
            "a2ui.cancel" -> Unit
            else -> throw UnsupportedOperationException(command)
        }
        return JsonObject(emptyMap())
    }

    /** What a page of its own asks his process, without a turn (openspec add-feed D2). Throws what the owner should hear as [HostException]. */
    suspend fun ask(name: String, args: JsonObject): kotlinx.serialization.json.JsonElement {
        val to = api ?: throw java.io.IOException("no Mac")
        val him = whom
        val body = JsonObject(mapOf("surfaceId" to JsonPrimitive(name), "callId" to JsonPrimitive(UUID.randomUUID().toString()), "name" to JsonPrimitive(name), "args" to args))
        val out = withContext(Dispatchers.IO) { card(to, him, "a2ui.call", body) }
        return (out["agentFunctionResponse"] as? JsonObject)?.get("value") ?: JsonNull
    }

    // -------------------------------------------------------------- what he thinks with

    /** For the next message: a cloud model, or null for the Mac. Nothing leaves the phone yet. */
    /** The owner looks at the choice again: an old failure says nothing about it. */
    fun forgetModelFailure() { modelFailed = false }
    fun chooseCloud(id: String?) { cloud = id; modelFailed = false; missed = null }

    /** A cloud model until he is told otherwise, or with null the Mac's again. */
    fun useModel(id: String?, onDone: () -> Unit = {}) {
        val link = api ?: return
        val to = whom
        cloud = null; modelFailed = false; missed = null
        scope.launch {
            if (attempt("model") { link.agentModel(id, to) } == null) { modelFailed = true; return@launch }
            // The Mac says so itself a moment later.
            view = view?.let { v -> v.copy(model = v.model?.let { m -> m.copy(now = m.choices.firstOrNull { it.id == id }, once = false, usual = null) }) }
            onDone()
        }
    }

    // -------------------------------------------------------------- files (openspec assistant-attachments)

    private val stagedFiles = mutableStateOf<List<StagedFile>>(emptyList())
    private val uploads = StudioUploads(scope, stagedFiles)
    /** What goes with the next message, some of it still on its way to the Mac. */
    val staged: List<StagedFile> get() = stagedFiles.value
    /** Whether he takes files. */
    val takesFiles: Boolean get() = view?.files ?: summary?.files ?: false
    /** What Send would send now is complete. */
    val ready: Boolean get() = AgentRules.ready(draft, draftFor != null, staged)

    fun attach(name: String, length: Long?, open: () -> java.io.InputStream?) {
        val link = api ?: return
        if (staged.size < MAX_FILES) uploads.add(name, length, StudioUploadTarget(link), open)
    }
    fun retry(file: StagedFile) { file.uploadId?.let(uploads::retry) }
    fun remove(files: List<StagedFile>) { stagedFiles.value = staged - files.toSet(); uploads.discard(files) }
    private fun unstage() { if (staged.isNotEmpty()) remove(staged) }

    // -------------------------------------------------------------- writing

    /** The field that waited when the owner began to type this draft. A field that opens later is not what it was typed for. */
    private var draftFor: String? = null

    /** Whom the draft is for, from its first letter on, so that nobody else gets it (openspec one-room D5). */
    var writingTo by mutableStateOf<AgentRoom?>(null); private set
    /** Who gets what is written now. */
    val room: AgentRoom? get() = writingTo ?: view?.room
    fun edit(text: String, typed: Boolean = true) {
        if (text == draft) return
        if (text.isBlank()) writingTo = null else if (draft.isBlank()) writingTo = view?.room
        if (text.isBlank()) draftFor = null else if (draft.isBlank()) draftFor = if (typed) AgentRules.field(view) else null
        // He read it, and writes on.
        if (text.isNotEmpty()) missed = null
        draft = text
        // What is typed into a field may be anything, and is not written to storage. The field still waits after a restart.
        prefs()?.edit { putString(at("draft"), if (draftFor == null) text else "") }
    }

    /**
     * Takes the draft. It is on disk before it leaves the box, so it cannot be lost. What was typed for a field
     * goes to that one or nowhere: it is no message for the conversation. Returns the message's name.
     */
    fun send(): String? {
        if (!ready) return null
        val going = if (AgentRules.takesFiles(draft, draftFor != null)) staged else emptyList()
        val name = say(draft, cloud?.takeIf { id -> view?.model?.choices.orEmpty().any { it.id == id } }, draftFor,
            going.mapNotNull { f -> f.stored?.let { AgentFile(it, f.displayName, formatAttachmentSize(f.sizeBytes), inferImageMime(null, f.displayName) != null) } })
        // These belong to the conversation now.
        uploads.sent(going); stagedFiles.value = staged - going.toSet()
        cloud = null
        edit("")
        return name
    }
    /** Sends [text] as the owner's message, such as an option picked on a card. */
    fun say(text: String, model: String? = null, answers: String? = null, files: List<AgentFile> = emptyList()): String? {
        val said = text.trim()
        if (said.isEmpty() && files.isEmpty()) return null
        val name = UUID.randomUUID().toString()
        keep(outbox + AgentOutgoing(name, said, System.currentTimeMillis(), model = model, answers = answers, files = files, to = room?.thread))
        flush()
        return name
    }
    fun discard(id: String) = keep(outbox.filterNot { it.id == id })
    /** Gives somebody the word. What was being written goes with the owner. */
    fun turnTo(to: String) {
        val link = api ?: return; val him = whom
        val who = if (to.isEmpty()) "" else crew.thread(to)?.who ?: to
        view = view?.copy(room = AgentRoom(crew.thread(to)?.id.orEmpty(), who)); if (writingTo != null) writingTo = view?.room
        scope.launch { attempt("room") { link.agentRoom(to, him) } }
    }
    /** The last message was meant for the one before. */
    fun keepWith() { val link = api ?: return; val him = whom; scope.launch { attempt("keep") { link.agentKeep(him) } } }

    private fun prefs() = app?.let { c -> (api?.host ?: lastHost)?.let { c.getSharedPreferences(PREFS + "." + it.replace(':', '_'), Context.MODE_PRIVATE) } }
    private fun restore() {
        val p = prefs() ?: return
        whom = p.getString("whom", "").orEmpty()
        read(p)
    }
    /** The agent on the other side is [id]. */
    private fun belong(id: String) {
        val p = prefs() ?: return
        if (id.isEmpty() || id == whom) return
        sending?.cancel(); sending = null; retry?.cancel()
        // Before this, everything was written to the agent in Rakazo. It waits for him, also when the other one comes first.
        val old = id != PI
        p.edit(commit = true) {
            putString("whom", id)
            if (old) for (name in listOf("draft", "outbox")) { p.getString(name, null)?.let { if (!p.contains("$name.$id")) putString("$name.$id", it) }; remove(name) }
        }
        // Nothing of the one before may be looked at, answered or cleared as if it were his.
        computer?.close(); computer = null; loadingOlder?.cancel(); unstage()
        view = null; crew = AgentCrew(); history = AgentHistory(); writing = ""; page = null; pageFailed = false; answering = emptySet()
        if (summary?.id != id) summary = null
        whom = id
        cloud = null; missed = null; modelFailed = false; unsure = null
        read(p)
    }
    private fun at(name: String) = if (whom.isEmpty()) name else "$name.$whom"
    private fun read(p: android.content.SharedPreferences) {
        draft = p.getString(at("draft"), "").orEmpty(); draftFor = null
        outbox = p.getString(at("outbox"), null)?.let { runCatching { AgentJson.decodeFromString<List<AgentOutgoing>>(it) }.getOrNull() }.orEmpty()
    }
    private fun keep(next: List<AgentOutgoing>) {
        if (next == outbox) return
        outbox = next
        prefs()?.edit(commit = true) { putString(at("outbox"), AgentJson.encodeToString(next.filter { it.answers == null })) }
    }

    /** Sends what waits, in the order it was written. A message is repeated under its own name until it is known to have arrived. */
    private fun flush() {
        val link = api ?: return
        if (sending?.isActive == true || outbox.none { it.seq == null && !it.refused }) return
        // Not before the Mac has said who is there.
        val to = whom.ifEmpty { return }
        if (summary?.id != to && view?.id != to) return
        retry?.cancel()
        sending = scope.launch {
            while (api === link) {
                val next = outbox.firstOrNull { it.seq == null && !it.refused } ?: return@launch
                // The next word from the Mac tries again. A daemon that does not know files would refuse them for good.
                if (next.files.isNotEmpty() && !takesFiles) return@launch
                try {
                    val (seq, joined, after) = withContext(Dispatchers.IO) { link.agentSend(next.id, next.text, next.model, to, next.answers, next.files.map { it.id }, next.to) }
                    if (joined) missed = next.model
                    keep(AgentRules.unsent(outbox.map { if (it.id == next.id) it.copy(seq = seq, after = after) else it }, history.messages, view?.over.orEmpty()))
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

    internal fun acceptedForTest(id: String, seq: Long) = keep(AgentRules.unsent(outbox.map { if (it.id == id) it.copy(seq = seq) else it }, history.messages, view?.over.orEmpty()))

    internal fun stageForTest(files: List<StagedFile>) { stagedFiles.value = files }
    internal fun resetForTest(context: Context?) {
        computer?.close(); computer = null; stagedFiles.value = emptyList()
        closeWatch(); api = null; lastHost = null; app = context; viewers = 0; chats = 0; whom = ""
        summary = null; view = null; crew = AgentCrew(); history = AgentHistory(); outbox = emptyList(); draft = ""; draftFor = null; page = null; writing = ""; heard = true; answering = emptySet(); cloud = null; modelFailed = false; missed = null
    }
}

package app.pi.remote

import app.pi.protocol.transport.WorkspaceFileProvider
import app.pi.protocol.transport.WorkspaceEntry
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType

internal fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
data class Workspace(val id: String, val name: String, val path: String, val aliases: List<String> = emptyList())

/** A session process live on the Mac, from `GET /api/v1/sessions`. */
data class LiveSession(val id: String, val workspace: String, val sessionFile: String?, val running: Boolean)
enum class StudioSourceProblem {
    MAIL_AUTH, CALENDAR_SETUP, CALENDAR_AUTH, UNAVAILABLE;
    companion object {
        internal fun decode(body: String) = when (runCatching {
            Json.parseToJsonElement(body).jsonObject.text("problem")
        }.getOrNull()) {
            "mail_auth" -> MAIL_AUTH
            "calendar_setup" -> CALENDAR_SETUP
            "calendar_auth" -> CALENDAR_AUTH
            else -> UNAVAILABLE
        }
    }
}

/** A file the Mac has received whole. [path] is absolute, on the Mac. */
data class StudioUpload(val id: String, val path: String, val name: String, val size: Long)

/** The phone could not read the file it was asked to send. */
class UploadSourceException(cause: Throwable? = null) : IOException("Source unreadable", cause)

/**
 * A daemon session as `POST /api/v1/sessions` answers it. [headSeq] counts the frames its host has
 * sent: `host.ready` is the first, and the reply to `session.open` comes after it.
 */
data class StudioSession(val id: String, val headSeq: Long) {
    /**
     * True when [remembered] names this session and its host already holds an open Pi session, so
     * the client reads its state and must not open it again. A session that was only reserved (a
     * handoff) or whose first open never arrived has sent nothing past `host.ready`: it has no
     * state to read, and it needs the ordinary `session.open`.
     */
    fun resumes(remembered: String?) = remembered == id && headSeq > 1
}

class StudioHttpException(
    val status: Int, val problem: StudioSourceProblem = StudioSourceProblem.UNAVAILABLE,
    /** Why the assistant's chat is not there, in the Mac's words. */
    val reason: String? = null,
) : IOException("Studio HTTP $status")

class StudioApi internal constructor(
    endpoint: String, private val token: String,
    internal val http: OkHttpClient, allowTestLoopback: Boolean
) {
    constructor(endpoint: String, token: String) : this(endpoint, token, client, false)
    private val root = endpoint.toHttpUrl()
    /** True when [endpoint] is the computer this talks to. */
    fun serves(endpoint: String) = runCatching { endpoint.toHttpUrl() }.getOrNull() == root
    init {
        require((root.isHttps && root.host.endsWith(".ts.net")) ||
            (allowTestLoopback && (root.host == "127.0.0.1" || root.host == "10.0.2.2")))
        require(root.encodedPath == "/" && root.query == null && root.fragment == null)
        require(root.username.isEmpty() && root.password.isEmpty())
        require(token.matches(Regex("[0-9a-f]{64}")))
    }
    companion object {
        private const val MAX_SHEET_BYTES = 8L * 1024 * 1024
        /**
         * Debug builds only: a daemon on this device's own loopback, or on the emulator's
         * host alias 10.0.2.2, so a test image without tailnet DNS can still be exercised.
         */
        fun debugLoopback(endpoint: String, token: String) = StudioApi(endpoint, token, client, true)
        internal val client = OkHttpClient.Builder().followRedirects(false)
            .followSslRedirects(false).retryOnConnectionFailure(false)
            .pingInterval(15, TimeUnit.SECONDS).connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS).build()
    }
    internal fun request(vararg segments: String, query: Map<String,String> = emptyMap()): Request.Builder {
        val url = root.newBuilder()
        segments.forEach { url.addPathSegment(it) }
        query.forEach { (k,v) -> url.addQueryParameter(k,v) }
        return Request.Builder().url(url.build()).header("Authorization", "Bearer " + token)
    }
    private fun execute(req: Request.Builder, transport: OkHttpClient = http): JsonObject {
        return transport.newCall(req.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val problem = if (response.code == 503 && response.request.url.encodedPath == "/api/v1/control/search") {
                    StudioSourceProblem.decode(response.peekBody(256L).string())
                } else StudioSourceProblem.UNAVAILABLE
                val reason = if (response.code != 503 || response.request.url.encodedPath != "/api/v1/sessions") null else runCatching {
                    Json.parseToJsonElement(response.peekBody(4096L).string()).jsonObject["reason"]?.jsonPrimitive?.contentOrNull
                }.getOrNull()
                throw StudioHttpException(response.code, problem, reason)
            }
            Json.parseToJsonElement(response.body.string()).jsonObject
        }
    }
    fun control(path: String, payload: JsonObject? = null): JsonObject {
        require(path.matches(Regex("[A-Za-z0-9_/-]{1,160}")))
        val req = request("api","v1","control",*path.split('/').toTypedArray())
        if (payload != null) req.post(payload.toString().toRequestBody("application/json".toMediaType()))
        return if (path == "handoff") execute(req, http.newBuilder().readTimeout(180, TimeUnit.SECONDS).build()) else execute(req)
    }
    fun health() = execute(request("api","v1","health"))
    /** The Mac's archived and pinned chats (openspec archive-on-mac). 404 from a daemon without them. */
    fun library(): JsonObject = execute(request("api","v1","library"))
    /** Applies [ops]; one already applied is skipped, so a retry is safe. */
    fun changeLibrary(ops: JsonArray): JsonObject = execute(request("api","v1","library")
        .post(buildJsonObject { put("ops", ops) }.toString().toRequestBody("application/json".toMediaType())))
    /** The owner has seen what [id] had to say up to [at], a time from the Mac (openspec chat-attention D5). */
    fun attentionSeen(id: String, at: Long) {
        execute(request("api","v1","attention","seen").post(buildJsonObject { put("id",id); put("at",at) }
            .toString().toRequestBody("application/json".toMediaType())))
    }
    /** Asks the chat of a build in line to add what it lacks (openspec show-builds-in-line). The Mac may have to open that chat first. */
    fun askBuild(id: String) {
        execute(request("api","v1","builds",id,"ask").post("{}".toRequestBody("application/json".toMediaType())),
            http.newBuilder().readTimeout(75, TimeUnit.SECONDS).build())
    }
    /** Sends finished work [ids] as one build to the end of the line (openspec send-ready-builds). 409: not all of it is ready any more. */
    fun sendBuilds(ids: List<String>) {
        execute(request("api","v1","builds","send").post(buildJsonObject { put("ready", JsonArray(ids.map(::JsonPrimitive))) }.toString()
            .toRequestBody("application/json".toMediaType())), http.newBuilder().readTimeout(75, TimeUnit.SECONDS).build())
    }
    internal fun attentionSocket() = request("ws","v1","attention").build()
    // ---- the owner's agent (openspec add-agent-chat). Every call is a 404 from a daemon without it.
    /** For the app where it only draws his cards (openspec draw-cards-without-the-phone D2). */
    internal fun drawerSocket() = request("ws","v1","agent","drawer").build()
    internal fun agentSocket() = request("ws","v1","agent").header("X-Pi-Agent","assistant").header("X-Pi-Room","1").build()
    /** [whom]: the agent this is meant for. A Mac that has another one by now answers 409 and does nothing. An older one ignores it. */
    private fun agentPost(call: String, body: JsonObject, whom: String? = null, transport: OkHttpClient = http) =
        execute(request("api","v1","agent",*call.split('/').toTypedArray()).apply { if (!whom.isNullOrEmpty()) header("X-Pi-Agent", whom) }.post(body.toString().toRequestBody("application/json".toMediaType())), transport)
    /** `{messages, olderCursor}` before the message at [before]. */
    fun agentOlder(before: Long): JsonObject = execute(request("api","v1","agent","messages",query=mapOf("before" to before.toString())))
    /** `{items}` of what he made for the owner, or of those with all words of [find] in them (openspec made-things-gallery D4). */
    fun agentMade(find: String = ""): JsonObject = execute(request("api","v1","agent","made",query=if (find.isBlank()) emptyMap() else mapOf("q" to find.take(200))))
    /** `{text}` of a card or a report. */
    fun agentMadeText(key: String): JsonObject = execute(request("api","v1","agent","made","text",query=mapOf("key" to key)))
    /** Pins, renames or archives one: `{item}` as it is now. */
    fun agentMadeMark(change: JsonObject, whom: String? = null): JsonObject = agentPost("made", change, whom)
    /** His team as the owner sets it (openspec assistant-team): read with null, else one change. The answer is the whole team. His model may write for up to a minute. */
    fun agentTeam(call: String?, body: JsonObject, whom: String? = null): JsonObject = if (call == null) execute(request("api","v1","agent","team"))
        else agentPost("team/$call", body, whom, if (call == "write") http.newBuilder().readTimeout(70, TimeUnit.SECONDS).build() else http)
    /** `{place}`: where a coding session has [kind], or null. 404 from a daemon without the route. */
    fun agentPlace(session: String, kind: String): JsonObject = execute(request("api","v1","agent","place",query=mapOf("session" to session,"kind" to kind)))
    /** Lets him and a coding session talk: on, paused or off (openspec quiet-coding-handoffs D5). */
    fun agentCoding(session: String, link: String, whom: String? = null) { agentPost("coding", buildJsonObject { put("session", session); put("link", link) }, whom) }
    fun agentPage(): JsonObject = execute(request("api","v1","agent","page"))
    /** The message's position, and whether it joined a reply that was being written, so that its own model was not used. */
    data class AgentSent(val seq: Long, val joined: Boolean, /** It went to a specialist: from this place on it stands in the thread (openspec one-room). */ val after: Double? = null)
    /** Sends once however often it is repeated with the same [id]. [answers]: the open field, by its message, that this was typed for. */
    fun agentSend(id: String, text: String, model: String? = null, whom: String? = null, answers: String? = null, files: List<String> = emptyList(), to: String? = null): AgentSent =
        agentPost("send", buildJsonObject { put("id",id); put("text",text); to?.let { put("to",it) }; model?.let { put("model",it) }; answers?.let { put("answers",it) }
            if (files.isNotEmpty()) put("files", kotlinx.serialization.json.JsonArray(files.map { kotlinx.serialization.json.JsonPrimitive(it) })) }, whom)
            .let { val seq = it.text("seq").toDouble(); AgentSent(seq.toLong(), "joined" in it, seq.takeIf { s -> s % 1.0 != 0.0 }) }
    /** Gives somebody the word: a conversation, a specialist by its id, or the assistant if empty (openspec one-room). */
    fun agentRoom(to: String, whom: String? = null) { agentPost("room", buildJsonObject { put("to",to) }, whom) }
    /** The last message went to the wrong one: it goes back to whom it was written. */
    fun agentKeep(whom: String? = null) { agentPost("room/keep", buildJsonObject { }, whom) }
    /** Uses a cloud model until it is called with null (openspec agent-mail-and-model). */
    fun agentModel(model: String?, whom: String? = null) { agentPost("model", buildJsonObject { put("model",model) }, whom) }
    fun agentStop(whom: String? = null) { agentPost("stop", buildJsonObject { }, whom) }
    // His computer (openspec agent-live-view). 422: refused; asking again would not help.
    fun agentComputer(): JsonObject = execute(request("api","v1","agent","computer"))
    /** [call] is one of wake, screen, take, keep, give. Waking may build the computer again, which takes a while. */
    fun agentComputer(call: String, body: JsonObject, whom: String? = null): JsonObject =
        execute(request("api","v1","agent","computer",call).apply { if (!whom.isNullOrEmpty()) header("X-Pi-Agent", whom) }.post(body.toString().toRequestBody("application/json".toMediaType())),
            if (call == "wake") http.newBuilder().readTimeout(130, TimeUnit.SECONDS).build() else http)
    /** Deletes the conversation for good. */
    fun agentClear(whom: String? = null) { agentPost("clear", buildJsonObject { }, whom) }
    /** `{accepted, message}`: whether this answer was applied, and the card as it is now. */
    fun agentAnswer(message: String, run: String, effect: String?, answer: String, whom: String? = null, left: List<String> = emptyList()): JsonObject = agentPost("answer", buildJsonObject {
        put("messageId",message); put("runId",run); put("answer",answer); effect?.let { put("effectId",it) }; if (left.isNotEmpty()) put("left",JsonArray(left.map(::JsonPrimitive)))
    }, whom)
    /** The owner's answer to a card. Once however often it is repeated with the same `id`. */
    fun agentCard(answer: JsonObject, whom: String? = null) { agentPost("card", answer, whom) }
    /** What a card loads or saves by itself (openspec assistant-live-cards): `{value}`, or `{error, code}` when it was refused. 404 from an older Mac. */
    fun agentAbout(body: JsonObject, whom: String): JsonObject = agentPost("about", body, whom)
    fun agentCardCall(call: JsonObject, whom: String? = null): JsonObject = agentPost("card/call", call, whom, http.newBuilder().readTimeout(65, TimeUnit.SECONDS).build())
    /** Asks him to send a card again that could not be drawn. */
    fun agentCardFailed(report: JsonObject, whom: String? = null) { agentPost("card/failed", report, whom) }
    /** Where this phone is, for the question [id] he asked. Null: it cannot say. */
    fun agentLocation(id: String, value: JsonObject?, whom: String? = null) { agentPost("location", buildJsonObject { put("id",id); put("value",value ?: JsonNull) }, whom) }
    /** Pictures of a card he wants to see before he shows it, or why there are none (openspec assistant-made-elements D9). */
    fun agentDrawn(id: String, value: JsonObject, whom: String? = null) { agentPost("drawn", buildJsonObject { put("id",id); put("value",value) }, whom, http.newBuilder().writeTimeout(30, TimeUnit.SECONDS).build()) }
    /** The picture at [url], fetched by the Mac (openspec load-card-pictures D3). 404 from a daemon without the route, 422 when there is none. */
    fun agentPicture(url: String): ByteArray = http.newBuilder().readTimeout(60, TimeUnit.SECONDS).build().newCall(request("api","v1","agent","picture",query=mapOf("url" to url)).build()).execute().use { r ->
        if (!r.isSuccessful) throw StudioHttpException(r.code)
        val bytes = r.body.source().let { it.request(MAX_SHEET_BYTES + 1); it.buffer.readByteArray() }
        if (bytes.size > MAX_SHEET_BYTES) throw IOException("Picture too large")
        bytes
    }
    // ---- a side conversation of one of his specialists (openspec assistant-crew D7), in the same terms as his own.
    internal fun crewSocket(id: String) = request("ws","v1","agent","crew",id).build()
    fun crewOlder(id: String, before: Long): JsonObject = execute(request("api","v1","agent","crew",id,"messages",query=mapOf("before" to before.toString())))
    fun crewSend(id: String, name: String, text: String, whom: String? = null): Long = agentPost("crew/$id/send", buildJsonObject { put("id",name); put("text",text) }, whom).text("seq").toDouble().toLong()
    fun crewStop(id: String, whom: String? = null) { agentPost("crew/$id/stop", buildJsonObject { }, whom) }
    fun crewAnswer(id: String, message: String, run: String, effect: String?, answer: String, whom: String? = null, left: List<String> = emptyList()): JsonObject = agentPost("crew/$id/answer", buildJsonObject {
        put("messageId",message); put("runId",run); put("answer",answer); effect?.let { put("effectId",it) }; if (left.isNotEmpty()) put("left",JsonArray(left.map(::JsonPrimitive)))
    }, whom)
    fun crewCard(id: String, answer: JsonObject, whom: String? = null) { agentPost("crew/$id/card", answer, whom) }
    fun crewCardFailed(id: String, report: JsonObject, whom: String? = null) { agentPost("crew/$id/card/failed", report, whom) }
    fun agentSeen(seq: Double, whom: String? = null) { agentPost("seen", buildJsonObject { put("seq",seq) }, whom) }
    /** How to cut the character's spritesheet, or null when the Mac has none. */
    /** [who]: one of his specialists, or himself (openspec assistant-crew). */
    fun agentArtwork(who: String? = null): JsonObject? = try { execute(request("api","v1","agent","artwork",query=whose(who))) }
        catch (e: StudioHttpException) { if (e.status == 404) null else throw e }
    private fun whose(who: String?) = who?.let { mapOf("who" to it) }.orEmpty()
    fun agentSheet(who: String? = null): ByteArray = http.newCall(request("api","v1","agent","artwork","sheet",query=whose(who)).build()).execute().use { r ->
        if (!r.isSuccessful) throw StudioHttpException(r.code)
        val length = r.body.contentLength()
        if (length > MAX_SHEET_BYTES) throw IOException("Artwork too large")
        val bytes = r.body.source().let { it.request(MAX_SHEET_BYTES + 1); it.buffer.readByteArray() }
        if (bytes.size > MAX_SHEET_BYTES) throw IOException("Artwork too large")
        bytes
    }

    /** Progress on a project's OpenSpec changes and Beads issues. 404 from a daemon that has no such route. */
    fun plan(workspace: String): JsonObject = execute(request("api","v1","workspaces",workspace,"plan"))
    /** `{chats}`: per change with open tasks, the chats that worked on it. 404 from a daemon without the route. */
    fun specChats(workspace: String): JsonObject = execute(request("api","v1","workspaces",workspace,"spec-chats"))
    /** `{chats}`: the change and bead each chat is on, by conversation file. 404 from a daemon without the route. */
    fun changes(scope: String, project: String, query: String, offset: Int): JsonObject =
        execute(request("api","v1","changes",query=mapOf("board" to "1","scope" to scope,"project" to project,"q" to query.take(200),"offset" to offset.toString())))
    fun change(id: String, offset: Int = 0): JsonObject =
        execute(request("api","v1","changes",id,query=mapOf("offset" to offset.toString())))
    /** The owner's answer to a checklist of a change (openspec answer-checks-in-changes). 409: it is not open like that any more. 404: an older Mac. */
    fun answerChange(id: String, answer: JsonObject) {
        execute(request("api","v1","changes",id,"answer").post(answer.toString().toRequestBody("application/json".toMediaType())),
            http.newBuilder().readTimeout(75, TimeUnit.SECONDS).build())
    }
    fun requestChecklist(id: String) {
        execute(request("api","v1","changes",id,"checklist").post("{}".toRequestBody("application/json".toMediaType())),
            http.newBuilder().readTimeout(75, TimeUnit.SECONDS).build())
    }
    fun changeDocument(id: String, doc: String): JsonObject =
        execute(request("api","v1","changes",id,query=mapOf("doc" to doc)))

    fun work(): JsonObject = execute(request("api","v1","work"))
    /** `{source, workers}`: the chats of this chat's handoffs. 404 from a daemon without the route. */
    fun handoffs(session: String): JsonObject = execute(request("api","v1","sessions",session,"handoffs"))
    /** `{run}`: the newest Gradle test task the session started, or null. */
    fun tests(session: String): JsonObject = execute(request("api","v1","sessions",session,"tests"))
    fun branch(workspace: String) = execute(request("api","v1","workspaces",workspace,"branch")).text("branch")
    data class MacFolder(val name: String, val subfolders: Int?)
    data class FolderLevel(val root: String, val path: String, val writable: Boolean, val folders: List<MacFolder>)
    data class FolderSelection(val folder: Workspace, val entries: List<Workspace>)

    /** The Mac lists one level. A new child opens there but is not yet a project. */
    fun folderLevel(root: String?, path: String, newName: String? = null): FolderLevel {
        val reply = control("project-folders", buildJsonObject {
            put("action", if (newName == null) "list" else "create")
            root?.let { put("expected", it) }
            put("path", path)
            newName?.let { put("name", it) }
        })
        return FolderLevel(reply.text("root"), reply.text("path"), reply.getValue("writable").jsonPrimitive.boolean,
            reply.getValue("folders").jsonArray.map {
                val row = it.jsonObject
                MacFolder(row.text("name"), row.getValue("count").jsonPrimitive.intOrNull)
            }.sortedBy { it.name.lowercase() })
    }

    fun useFolder(root: String, path: String): FolderSelection {
        val reply = control("project-folders", buildJsonObject {
            put("action", "use"); put("expected", root); put("path", path)
        })
        val entries = reply.workspaceRows()
        return FolderSelection(entries.single { it.id == reply.text("id") }, entries)
    }

    /** What the last answer of each of these chats says, by chat (openspec add-research-tab D8). */
    fun conclusions(ids: List<String>): Map<String, String> = execute(request("api","v1","research","conclusions")
        .post(buildJsonObject { put("ids", kotlinx.serialization.json.JsonArray(ids.take(200).map { kotlinx.serialization.json.JsonPrimitive(it) })) }.toString().toRequestBody("application/json".toMediaType())))
        .getValue("conclusions").jsonObject.mapValues { it.value.jsonPrimitive.content }
    /** Saves the last answer to the owner's notes and returns where. 422: there is none yet. 503: the notes cannot be reached. */
    fun saveNote(session: String): String = execute(request("api","v1","sessions",session,"note").post("{}".toRequestBody("application/json".toMediaType()))).text("path")
    /** `{services}` of a live research session (openspec add-research-tab D7). */
    fun levels(session: String): JsonObject = execute(request("api","v1","sessions",session,"levels"))

    fun workspaces() = execute(request("api","v1","workspaces")).workspaceRows()
    private fun JsonObject.workspaceRows() = getValue("workspaces").jsonArray.map {
        val row = it.jsonObject
        Workspace(row.text("id"),row.text("name"),row.text("path"),
            row["aliases"]?.jsonArray?.map { alias -> alias.jsonPrimitive.content }.orEmpty())
    }
    fun session(workspace: String, existing: String? = null): String = open(workspace, existing).id
    /** Opens [existing] on the daemon, or a new session, and reports how far its host has got. */
    fun open(workspace: String, existing: String? = null, /** A new conversation that may be open already (openspec add-research-tab D11). Only for a Mac that knows Research. */ fresh: Boolean = false): StudioSession {
        val body = buildJsonObject {
            put("workspaceId",workspace)
            if (fresh) put("fresh",true)
            existing?.let { put("sessionId",it) }
        }.toString().toRequestBody("application/json".toMediaType())
        val reply = execute(request("api","v1","sessions").post(body))
        return StudioSession(reply.text("sessionId"), reply["headSeq"]?.jsonPrimitive?.longOrNull ?: Long.MAX_VALUE)
    }
    /**
     * The daemon's live session processes, including those a previous daemon still runs, or null
     * when the daemon is a release from before the listing.
     */
    fun liveSessions(): List<LiveSession>? = try {
        execute(request("api","v1","sessions")).getValue("sessions").jsonArray.map {
            val row = it.jsonObject
            LiveSession(row.text("sessionId"), row.text("workspaceId"),
                row["sessionFile"]?.jsonPrimitive?.contentOrNull, row["running"]?.jsonPrimitive?.booleanOrNull == true)
        }
    } catch (e: StudioHttpException) {
        if (e.status == 404) null else throw e
    }
    /**
     * A session process holding [sessionFile] in [workspace]: the live one if there is one, else a
     * fresh one the daemon opens on that file. The client attaches to it and never opens it again.
     */
    fun openFile(workspace: String, sessionFile: String): StudioSession {
        val body = buildJsonObject {
            put("workspaceId",workspace)
            put("sessionFile",sessionFile)
        }.toString().toRequestBody("application/json".toMediaType())
        return StudioSession(execute(request("api","v1","sessions").post(body)).text("sessionId"), Long.MAX_VALUE)
    }
    /**
     * Copies the Scratch conversation in [session] into [workspace] (unify-chat-into-idea-mode D6) and
     * returns the copy's file there; the original stays in Scratch. 409 while a turn runs.
     */
    fun move(session: String, workspace: String): String {
        val body = buildJsonObject { put("workspaceId",workspace) }.toString().toRequestBody("application/json".toMediaType())
        return execute(request("api","v1","sessions",session,"move").post(body)).text("sessionFile")
    }
    /** Without [messages], only what is needed to attach. A daemon from before the parameter sends them anyway. */
    internal fun history(session: String, messages: Boolean = true) = execute(request("api","v1","sessions",session,"history",
        query = if (messages) emptyMap() else mapOf("messages" to "0")))
    /** [host] is the process [cursor] counts in, when known: a position never carries over to another one. */
    internal fun socket(session: String, cursor: Long, host: String?) =
        request("ws","v1","sessions",session,query=buildMap {
            put("afterSeq",cursor.toString())
            host?.let { put("host",it) }
        }).build()
    /** Which Mac this is, for telling a file sent there from one kept elsewhere. */
    val host: String get() = root.host + ":" + root.port

    /**
     * Sends one file to the Mac (openspec upload-attachments) and returns only when the Mac holds every
     * byte: its size and SHA-256 must match what was read here. [open] is called once. Cancelling the
     * coroutine stops the transfer, and the daemon then drops what it had.
     */
    suspend fun upload(name: String, length: Long?, onProgress: (Long) -> Unit, open: () -> java.io.InputStream?): StudioUpload {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        var sent = 0L
        val body = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            // A provider's length is a claim, not a fact, so the body is always sent in chunks.
            override fun contentLength() = -1L
            override fun isOneShot() = true
            override fun writeTo(sink: okio.BufferedSink) {
                val input = try { open() } catch (e: Exception) { throw UploadSourceException(e) } ?: throw UploadSourceException()
                input.use {
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = try { it.read(buffer) } catch (e: IOException) { throw UploadSourceException(e) }
                        if (n < 0) break
                        sink.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        sent += n
                        onProgress(sent)
                    }
                }
            }
        }
        val call = http.newBuilder().writeTimeout(60, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()
            .newCall(request("api","v1","attachments",query=mapOf("name" to name)).post(body).build())
        val reply = kotlinx.coroutines.suspendCancellableCoroutine<JsonObject> { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: IOException) = cont.resumeWith(Result.failure(e))
                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) = cont.resumeWith(runCatching {
                    response.use {
                        if (!it.isSuccessful) throw StudioHttpException(it.code)
                        Json.parseToJsonElement(it.body.string()).jsonObject
                    }
                })
            })
        }
        val upload = StudioUpload(reply.text("id"), reply.text("path"), reply.text("name"), reply.text("size").toLong())
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (upload.size != sent || reply.text("sha256") != hash) {
            runCatching { withContext(Dispatchers.IO) { deleteUpload(upload.id) } }
            throw IOException("Upload differs")
        }
        return upload
    }

    /** Writes the chat [session] as Pi exports it into [target], which exists only when all of it arrived. */
    fun export(session: String, jsonl: Boolean, theme: String?, target: java.io.File) {
        val query = buildMap { put("format", if (jsonl) "jsonl" else "html"); theme?.let { put("theme", it) } }
        val slow = http.newBuilder().readTimeout(150, TimeUnit.SECONDS).build()
        try {
            slow.newCall(request("api","v1","sessions",session,"export",query=query).build()).execute().use { r ->
                if (!r.isSuccessful) throw StudioHttpException(r.code)
                target.outputStream().use { r.body.byteStream().copyTo(it) }
            }
        } catch (e: Throwable) { target.delete(); throw e }
    }

    /** Removes an upload whose message was never sent. */
    /** An uploaded picture as a small JPEG, or null when the Mac has none (openspec assistant-attachments D5). */
    fun uploadPreview(id: String): ByteArray? = http.newCall(request("api","v1","attachments",id,"preview").build()).execute().use { r ->
        if (r.code == 404) null else if (!r.isSuccessful) throw StudioHttpException(r.code) else r.body.bytes()
    }
    fun deleteUpload(id: String) {
        http.newCall(request("api","v1","attachments",id).delete().build()).execute().close()
    }

    fun workspace(id: String): WorkspaceFileProvider = object : WorkspaceFileProvider {
        // Per browser and workspace, at most 16 x 256 KiB. Refresh creates
        // a new provider and no Studio file contents are written to disk.
        private val blocks = object : LinkedHashMap<Triple<String,Long,Int>,Pair<Long,ByteArray>>(16,0.75f,true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Triple<String,Long,Int>,Pair<Long,ByteArray>>) = size > 16
        }
        private fun files(query: Map<String,String>) = execute(request("api","v1","workspaces",id,"files",query=query))
        override suspend fun listFiles(path: String) = withContext(Dispatchers.IO) {
            files(mapOf("path" to path)).getValue("files").jsonArray.map {
                WorkspaceEntry(it.jsonObject.text("path"), it.jsonObject.text("type")=="directory")
            }
        }
        override suspend fun readFile(path: String, offset: Long, length: Int) = withContext(Dispatchers.IO) {
            require(offset >= 0 && length in 1..262144)
            val key = Triple(path,offset,length)
            val hit = synchronized(blocks) { blocks[key] }
            if (hit != null && System.nanoTime() - hit.first < 5_000_000_000L) return@withContext hit.second.copyOf()
            val response = files(mapOf("path" to path,"offset" to offset.toString(),"length" to length.toString()))
            val bytes = Base64.getDecoder().decode(response.text("base64"))
            synchronized(blocks) { blocks[key] = System.nanoTime() to bytes.copyOf() }
            bytes
        }
        override suspend fun changes() = withContext(Dispatchers.IO) {
            execute(request("api","v1","workspaces",id,"changes"))
        }
    }
}

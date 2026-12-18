package app.pi.studio.chat

import app.pi.remote.StudioApi
import app.pi.remote.StudioHttpException
import app.pi.remote.Workspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/**
 * One heartbeat briefing from `GET /api/v1/control/heartbeat` (pi-remote-daemon/src/heartbeat.ts,
 * `cardSchema`). Only the fields the phone shows are kept; paths on the Mac are not.
 */
internal data class StudioBriefing(
    val id: String,
    /** research, repo, calendar or digest. */
    val category: String,
    val title: String,
    val summary: String,
    val createdAtMs: Long?,
    /** low, normal or high. */
    val priority: String,
    /** unread or opened (dismissed cards never reach the phone). */
    val status: String,
) {
    val unread: Boolean get() = status == "unread"
}

internal data class StudioFeed(
    val cards: List<StudioBriefing>,
    /** Sources the daemon could not read on its last scan, e.g. "Calendar". */
    val unavailable: List<String>,
) {
    val unread: List<StudioBriefing> get() = cards.filter { it.unread }
}

/** What `POST control/handoff/preview` says it will create. Nothing exists yet. */
internal data class HandoffPreview(
    val nonce: String,
    val branch: String,
    /** Absolute worktree path on the Mac. */
    val destination: String,
    /** Base commit, or null for a new repository. */
    val head: String?,
    /** "local" (the repository's own Beads board) or "personal". */
    val board: String,
    /** The quoted conversation text that goes into the proposal. */
    val brief: String,
    /** Files written inside [destination], relative to it. */
    val files: List<String>,
    /** When the daemon forgets this preview (epoch ms). */
    val expiresAtMs: Long,
)

/** What `POST control/handoff` created. */
internal data class HandoffResult(
    val workspaceId: String,
    val cwd: String,
    val branch: String,
    val epic: String?,
    val sessionId: String?,
)

/** Pure parsing and validation, kept apart from the network so it can be unit-tested. */
internal object StudioControlJson {
    /** `heartbeat.ts` keeps a preview for 10 minutes (`expires:Date.now()+600000`). */
    const val PREVIEW_LIFETIME_MS = 600_000L

    private val BRIEFING_ID = Regex("^hb_[0-9a-z]{24,32}$")
    private val NONCE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    /** `handoff.ts` `slug`. */
    private val CHANGE = Regex("^[a-z][a-z0-9-]{1,47}$")
    /** `handoff.ts` `repoName`. */
    private val REPO = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,90}$")
    private val WORKSPACE_ID = Regex("^[A-Za-z0-9:._-]{1,200}$")
    /** The daemon only accepts the Chat session as a handoff source (`planSchema.sourceSessionId`). */
    private val CHAT_SESSION = Regex("^sess_knowledge_[a-zA-Z0-9_-]+$")

    fun validBriefingId(id: String) = BRIEFING_ID.matches(id)
    fun validChange(name: String) = CHANGE.matches(name)
    fun validRepo(name: String) = REPO.matches(name) && ".." !in name && !name.endsWith(".git")
    fun validChatSession(id: String) = CHAT_SESSION.matches(id)

    /** Turns a model-written change name ("Add Offline Search!") into the daemon's kebab form. */
    fun suggestChange(raw: String?): String {
        if (raw == null) return ""
        val kebab = raw.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trimStart { it == '-' || it.isDigit() }
            .take(48)
            .trim('-')
        return if (validChange(kebab)) kebab else ""
    }

    fun feed(obj: JsonObject): StudioFeed {
        val cards = obj.objects("cards").mapNotNull(::briefing).filter { it.status != "dismissed" }
        val unavailable = (obj["unavailable"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        return StudioFeed(cards.distinctBy { it.id }, unavailable)
    }

    fun briefing(obj: JsonObject): StudioBriefing? {
        val id = obj.string("id") ?: return null
        if (!validBriefingId(id)) return null
        val title = obj.string("title")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return StudioBriefing(
            id = id,
            category = obj.string("category") ?: "digest",
            title = title,
            summary = obj.string("summary")?.trim().orEmpty(),
            createdAtMs = obj.string("createdAt")?.let(::isoMillis),
            priority = obj.string("priority") ?: "normal",
            status = obj.string("status") ?: "unread",
        )
    }

    /** `POST control/heartbeat/<id>` answers `{card, seed}`; seed is only present for "opened". */
    fun seed(obj: JsonObject): String? = obj.string("seed")?.takeIf { it.isNotBlank() }

    fun preview(obj: JsonObject, change: String, receivedAtMs: Long): HandoffPreview? {
        val nonce = obj.string("nonce")?.takeIf { NONCE.matches(it) } ?: return null
        val branch = obj.string("branch")?.takeIf { it.isNotBlank() } ?: return null
        val destination = obj.string("destination")?.takeIf { it.isNotBlank() } ?: return null
        val files = (obj["files"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            ?.filter { it.isNotBlank() }
            ?.takeIf { it.isNotEmpty() }
            ?: defaultFiles(change)
        val expires = when (val raw = obj["expiresAt"] as? JsonPrimitive) {
            null -> null
            else -> if (raw.isString) raw.contentOrNull?.let(::isoMillis) else raw.doubleOrNull?.toLong()
        } ?: (receivedAtMs + PREVIEW_LIFETIME_MS)
        return HandoffPreview(
            nonce = nonce,
            branch = branch,
            destination = destination,
            head = obj.string("head")?.takeIf { it.isNotBlank() },
            board = obj.string("board") ?: "personal",
            brief = obj.string("brief").orEmpty(),
            files = files,
            expiresAtMs = expires,
        )
    }

    /** The files `handoff.ts` `prepare()` writes, relative to the new worktree. */
    fun defaultFiles(change: String): List<String> {
        val dir = "openspec/changes/$change"
        return listOf("$dir/proposal.md", "$dir/design.md", "$dir/tasks.md", "$dir/specs/$change/spec.md", "$dir/handoff.json")
    }

    fun result(obj: JsonObject): HandoffResult? {
        val workspaceId = obj.string("workspaceId")?.takeIf { WORKSPACE_ID.matches(it) } ?: return null
        return HandoffResult(
            workspaceId = workspaceId,
            cwd = obj.string("cwd").orEmpty(),
            branch = obj.string("branch").orEmpty(),
            epic = obj.string("epic")?.takeIf { it.isNotBlank() },
            sessionId = obj.string("sessionId")?.takeIf { it.isNotBlank() },
        )
    }

    /** Folders the user may hand a brief to: plain repositories, never Chat or prepared worktrees. */
    fun repositories(all: List<Workspace>): List<Workspace> =
        all.filter { it.id.startsWith("repo:") && validRepo(it.name) }.sortedBy { it.name.lowercase() }

    private fun isoMillis(value: String): Long? =
        runCatching { java.time.OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()

    private fun JsonObject.string(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private fun JsonObject.objects(key: String): List<JsonObject> =
        (get(key) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
}

/** Why a control call failed, in terms the UI can word plainly. */
internal enum class StudioControlFailure {
    Busy, Conflict, Empty, Forbidden, Missing, TooMany, Invalid, Offline,
    /** 412: a new change whose change, branch or worktree already exists. */
    Exists,
    /** 410: the source session is held by an earlier daemon in the relay chain. */
    Elsewhere,
    /** 423: the source session is busy or not open. */
    SourceBusy,
    /** 422 on a continue request: the project has no such change. */
    NoChange,
    /** 503: OpenSpec on the Mac gave no usable answer. */
    Unavailable,
}

internal class StudioControlException(val failure: StudioControlFailure, cause: Throwable? = null) :
    Exception(failure.name, cause)

/**
 * Typed wrappers over [StudioApi.control] for Chat mode: the "For you" feed and the
 * Chat-to-Code handoff. Every call runs on [Dispatchers.IO] and throws
 * [StudioControlException]; nothing here holds state.
 */
internal class StudioControl(private val api: StudioApi) {

    suspend fun feed(): StudioFeed = call { StudioControlJson.feed(api.control("heartbeat")) }

    /** Marks a briefing opened and returns its seed text (the source the chat should start from). */
    suspend fun open(id: String): String? = call {
        if (!StudioControlJson.validBriefingId(id)) throw StudioControlException(StudioControlFailure.Invalid)
        StudioControlJson.seed(api.control("heartbeat/$id", buildJsonObject { put("status", "opened") }))
    }

    suspend fun dismiss(id: String) {
        call {
            if (!StudioControlJson.validBriefingId(id)) throw StudioControlException(StudioControlFailure.Invalid)
            api.control("heartbeat/$id", buildJsonObject { put("status", "dismissed") })
        }
    }

    /** Asks what a handoff would create. Writes nothing on the Mac. */
    suspend fun preview(sourceSessionId: String, repo: String, change: String, newRepo: Boolean): HandoffPreview = call {
        if (!StudioControlJson.validChatSession(sourceSessionId) || !StudioControlJson.validRepo(repo) ||
            !StudioControlJson.validChange(change)
        ) throw StudioControlException(StudioControlFailure.Invalid)
        val response = api.control("handoff/preview", buildJsonObject {
            put("sourceSessionId", sourceSessionId)
            put("targetMode", if (newRepo) "new_repo" else "existing_repo")
            put("targetRepo", repo)
            put("branchOrWorktree", change)
            put("createOpenSpecSeed", true)
            put("initBeadsGraph", true)
            put("autoStartGoalLoop", false)
        })
        StudioControlJson.preview(response, change, System.currentTimeMillis())
            ?: throw StudioControlException(StudioControlFailure.Invalid)
    }

    /** Creates the branch, worktree, OpenSpec files and Beads epic described by a preview. */
    suspend fun prepare(nonce: String): HandoffResult = call {
        val response = api.control("handoff", buildJsonObject {
            put("nonce", nonce)
            put("approvePreparation", true)
            put("autoStartGoalLoop", false)
        })
        StudioControlJson.result(response) ?: throw StudioControlException(StudioControlFailure.Invalid)
    }

    suspend fun repositories(): List<Workspace> = call { StudioControlJson.repositories(api.workspaces()) }

    /** What the Mac's handoff supports. An unreachable Mac throws; an older one supports new changes only. */
    suspend fun capabilities(): StudioCapabilities = call { StudioContinueJson.capabilities(api.health()) }

    /** OpenSpec changes in a project (`repo:` or `worktree:` workspace). */
    suspend fun changes(workspaceId: String): List<StudioChange> = call(continuing = true) {
        if (!StudioContinueJson.validWorkspace(workspaceId)) throw StudioControlException(StudioControlFailure.Invalid)
        StudioContinueJson.changes(api.control("changes", buildJsonObject { put("workspaceId", workspaceId) }))
    }

    /** Asks what continuing [change] in [workspaceId] would open. Creates nothing on the Mac. */
    suspend fun continuePreview(sourceSessionId: String, workspaceId: String, change: String): ContinuePreview = call(continuing = true) {
        if (!StudioContinueJson.validSession(sourceSessionId) || !StudioContinueJson.validWorkspace(workspaceId) ||
            !StudioContinueJson.validChange(change)
        ) throw StudioControlException(StudioControlFailure.Invalid)
        val response = api.control("handoff/preview", buildJsonObject {
            put("intent", "continue_change")
            put("sourceSessionId", sourceSessionId)
            put("targetWorkspace", workspaceId)
            put("change", change)
        })
        StudioContinueJson.preview(response, System.currentTimeMillis()) ?: throw StudioControlException(StudioControlFailure.Invalid)
    }

    /** Confirms a continue preview. Repeating the same nonce returns the same session. */
    suspend fun continueConfirm(nonce: String): ContinueResult = call(continuing = true) {
        val response = api.control("handoff", buildJsonObject {
            put("intent", "continue_change")
            put("nonce", nonce)
            put("approveOpen", true)
        })
        StudioContinueJson.result(response) ?: throw StudioControlException(StudioControlFailure.Invalid)
    }

    private suspend fun <T> call(continuing: Boolean = false, block: () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: StudioControlException) {
            throw e
        } catch (e: StudioHttpException) {
            throw StudioControlException(failureFor(e.status, continuing), e)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw StudioControlException(StudioControlFailure.Offline, e)
        }
    }
}

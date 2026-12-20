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
    /** The daemon keeps a handoff preview for 10 minutes (`expires:Date.now()+600000`). */
    const val PREVIEW_LIFETIME_MS = 600_000L

    private val NONCE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    /** `handoff.ts` `slug`. */
    private val CHANGE = Regex("^[a-z][a-z0-9-]{1,47}$")
    /** `handoff.ts` `repoName`. */
    private val REPO = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,90}$")
    private val WORKSPACE_ID = Regex("^[A-Za-z0-9:._-]{1,200}$")
    /** Any daemon session may be the source of a new change (`planSchema.sourceSessionId`). */
    private val SOURCE_SESSION = Regex("^sess_[a-zA-Z0-9_-]+$")

    fun validChange(name: String) = CHANGE.matches(name)
    fun validRepo(name: String) = REPO.matches(name) && ".." !in name && !name.endsWith(".git")
    fun validSourceSession(id: String) = SOURCE_SESSION.matches(id)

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
 * Typed wrappers over [StudioApi.control] for cross-workspace handoffs.
 * Every call runs on [Dispatchers.IO] and throws [StudioControlException]; nothing here holds state.
 */
internal class StudioControl(private val api: StudioApi) {

    /** Asks what a handoff would create. Writes nothing on the Mac. */
    suspend fun preview(sourceSessionId: String, repo: String, change: String, newRepo: Boolean): HandoffPreview = call {
        if (!StudioControlJson.validSourceSession(sourceSessionId) || !StudioControlJson.validRepo(repo) ||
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

package app.pi.studio.chat

import app.pi.i18n.tr
import app.pi.remote.StudioApi
import app.pi.remote.StudioHttpException
import app.pi.remote.Workspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** What `POST control/handoff/preview` says it will create. Nothing exists yet. */
internal data class HandoffPreview(
    /** Confirms this preview. Null while [diagnostics] keep the brief from being set up. */
    val nonce: String?,
    val branch: String,
    /** Absolute worktree path on the Mac. */
    val destination: String,
    /** Base commit, or null for a new repository. */
    val head: String?,
    /** "local" (the repository's own Beads board) or "personal". */
    val board: String,
    /** The repository has no board yet; creating the change gives it one. */
    val createsBoard: Boolean,
    val diagnostics: List<HandoffDiagnostic>,
    val corrections: List<HandoffCorrection>,
    /** The planning files, exactly as they will be written. */
    val artifacts: List<HandoffArtifact>,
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
    /** Null when OpenSpec accepts the change; otherwise why it is not ready for implementation. */
    val problems: List<String>?,
)

/** Pure parsing and validation, kept apart from the network so it can be unit-tested. */
internal object StudioControlJson {
    /** The daemon keeps a handoff preview for 10 minutes (`expires:Date.now()+600000`). */
    const val PREVIEW_LIFETIME_MS = 600_000L

    private val NONCE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    const val CHANGE_MAX = 48
    /** `handoff-spec.ts` `changeName`: what OpenSpec accepts. */
    private val CHANGE = Regex("^[a-z][a-z0-9]*(-[a-z0-9]+)*$")
    /** `handoff.ts` `repoName`. */
    private val REPO = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,90}$")
    private val WORKSPACE_ID = Regex("^[A-Za-z0-9:._-]{1,200}$")
    /** Any daemon session may be the source of a new change (`planSchema.sourceSessionId`). */
    private val SOURCE_SESSION = Regex("^sess_[a-zA-Z0-9_-]+$")

    fun validChange(name: String) = name.length in 2..CHANGE_MAX && CHANGE.matches(name)
    fun validRepo(name: String) = REPO.matches(name) && ".." !in name && !name.endsWith(".git")
    fun validSourceSession(id: String) = SOURCE_SESSION.matches(id)

    /**
     * A valid name close to a model-written one ("Add Offline Search!"), cut at a word when it is too
     * long. Only a suggestion: the owner sees the original and accepts the replacement.
     */
    fun suggestChange(raw: String?): String {
        if (raw == null) return ""
        val kebab = raw.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trimStart { it == '-' || it.isDigit() }
            .trimEnd('-')
        if (kebab.length <= CHANGE_MAX) return kebab.takeIf(::validChange).orEmpty()
        return kebab.take(CHANGE_MAX + 1).substringBeforeLast('-').takeIf(::validChange)
            ?: kebab.take(CHANGE_MAX).trimEnd('-')
    }

    fun preview(obj: JsonObject, receivedAtMs: Long): HandoffPreview? {
        val complete = when (obj.string("planning")) { "complete" -> true; "blocked" -> false; else -> return null }
        val nonce = obj.string("nonce")?.takeIf { NONCE.matches(it) }
        val diagnostics = obj.objects("diagnostics").mapNotNull { d ->
            HandoffDiagnostic(d.string("code") ?: return@mapNotNull null, d.string("field") ?: return@mapNotNull null,
                (d["limit"] as? JsonPrimitive)?.doubleOrNull?.toInt())
        }
        val corrections = obj.objects("corrections").map { c ->
            // A correction this app cannot read must not be created unseen.
            HandoffCorrection(c.string("field") ?: return null, c.string("from"), c.string("to") ?: return null,
                (c["accept"] as? JsonPrimitive)?.booleanOrNull ?: return null)
        }
        val artifacts = obj.objects("artifacts").map { a ->
            HandoffArtifact(a.string("path") ?: return null, a.string("body") ?: return null)
        }
        if (complete && (nonce == null || artifacts.isEmpty() || diagnostics.isNotEmpty())) return null
        if (!complete && diagnostics.isEmpty()) return null
        return HandoffPreview(
            nonce = nonce.takeIf { complete },
            branch = obj.string("branch")?.takeIf { it.isNotBlank() } ?: return null,
            destination = obj.string("destination")?.takeIf { it.isNotBlank() } ?: return null,
            head = obj.string("head")?.takeIf { it.isNotBlank() },
            board = obj.string("board") ?: "personal",
            createsBoard = (obj["createsBoard"] as? JsonPrimitive)?.booleanOrNull == true,
            diagnostics = diagnostics,
            corrections = corrections,
            artifacts = artifacts,
            expiresAtMs = receivedAtMs + PREVIEW_LIFETIME_MS,
        )
    }

    fun result(obj: JsonObject): HandoffResult? {
        val workspaceId = obj.string("workspaceId")?.takeIf { WORKSPACE_ID.matches(it) } ?: return null
        return HandoffResult(
            workspaceId = workspaceId,
            cwd = obj.string("cwd").orEmpty(),
            branch = obj.string("branch").orEmpty(),
            epic = obj.string("epic")?.takeIf { it.isNotBlank() },
            sessionId = obj.string("sessionId")?.takeIf { it.isNotBlank() },
            problems = problems(obj["readiness"] as? JsonObject),
        )
    }

    /** Folders the user may hand a brief to: plain repositories, never Chat or prepared worktrees. */
    fun repositories(all: List<Workspace>): List<Workspace> =
        all.filter { it.id.startsWith("repo:") && validRepo(it.name) }.sortedBy { it.name.lowercase() }

    /** Only an explicit "ready" counts; silence is not readiness. */
    private fun problems(readiness: JsonObject?): List<String>? =
        if (readiness?.string("state") == "ready") null
        else (readiness?.get("diagnostics") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            .ifEmpty { listOf(tr("OpenSpec 没有确认这个变更可以开始。", "OpenSpec did not confirm that the change is ready.")) }

    private fun JsonObject.objects(key: String): List<JsonObject> = (get(key) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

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
    suspend fun preview(sourceSessionId: String, fingerprint: String, repo: String, change: String, newRepo: Boolean): HandoffPreview = call {
        if (!StudioControlJson.validSourceSession(sourceSessionId) || !StudioControlJson.validRepo(repo) ||
            !StudioControlJson.validChange(change)
        ) throw StudioControlException(StudioControlFailure.Invalid)
        val response = api.control("handoff/preview", buildJsonObject {
            put("sourceSessionId", sourceSessionId)
            put("targetMode", if (newRepo) "new_repo" else "existing_repo")
            put("targetRepo", repo)
            put("branchOrWorktree", change)
            put("briefFingerprint", fingerprint)
            put("createOpenSpecSeed", true)
            put("initBeadsGraph", true)
            put("autoStartGoalLoop", false)
        })
        StudioControlJson.preview(response, System.currentTimeMillis())
            ?: throw StudioControlException(StudioControlFailure.Invalid)
    }

    /**
     * Creates the branch, worktree, OpenSpec files and Beads epic described by a preview.
     * [accepted]: the corrections the owner agreed to; the Mac refuses when one is missing.
     */
    suspend fun prepare(nonce: String, accepted: List<HandoffCorrection>): HandoffResult = call {
        val response = api.control("handoff", buildJsonObject {
            put("nonce", nonce)
            put("approvePreparation", true)
            put("autoStartGoalLoop", false)
            if (accepted.isNotEmpty()) put("accepted", buildJsonObject { accepted.forEach { put(it.field, it.to) } })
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

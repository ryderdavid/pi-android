package app.pi.studio.chat

import app.pi.i18n.tr
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Continue an existing OpenSpec change in a fresh session (openspec bridge-handoffs-across-workspaces).
 * The daemon side is `pi-remote-daemon/src/continue.ts`; nothing in this flow creates files, branches
 * or tasks on the Mac, and nothing is sent until the owner sends the draft.
 */

/** What `GET /api/v1/health` says the Mac can do. An older daemon has no `capabilities`. */
internal data class StudioCapabilities(
    val newChange: Boolean,
    val continueChange: Boolean,
    /** The Mac sets up the exact brief it is told and explains what is missing. */
    val brief: Boolean = false,
)

/** One change from `POST control/changes`. */
internal data class StudioChange(val name: String, val completedTasks: Int, val totalTasks: Int, val status: String) {
    val open: Boolean get() = status != "complete" && (totalTasks == 0 || completedTasks < totalTasks)
}

/** A document of the change, by OpenSpec artifact id (proposal, design, specs, tasks), path relative to the project. */
internal data class ChangeDocument(val id: String, val path: String)

/** What `POST control/handoff/preview` with `intent: continue_change` shows. It creates nothing. */
internal data class ContinuePreview(
    val nonce: String,
    val workspaceId: String,
    /** Absolute project path on the Mac. */
    val path: String,
    val change: String,
    val branch: String?,
    val head: String?,
    val upstream: String?,
    val ahead: Int,
    val behind: Int,
    val completedTasks: Int,
    val totalTasks: Int,
    val pending: List<String>,
    val objective: String?,
    val documents: List<ChangeDocument>,
    val verify: List<String>,
    val warnings: List<String>,
    val expiresAtMs: Long,
)

/** What `POST control/handoff` with `intent: continue_change` reserved. Prepared, never started. */
internal data class ContinueResult(val workspaceId: String, val cwd: String, val sessionId: String, val change: String)

internal object StudioContinueJson {
    private val NONCE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    private val CHANGE = Regex("^[a-z][a-z0-9-]{1,47}$")
    private val WORKSPACE = Regex("^(repo:[A-Za-z0-9][A-Za-z0-9._-]{0,90}|worktree:[A-Za-z0-9][A-Za-z0-9._-]{0,90}:[a-z][a-z0-9-]{1,47})$")
    private val SESSION = Regex("^sess_[A-Za-z0-9_-]{1,200}$")
    private const val MAX_PENDING = 40

    fun validWorkspace(id: String) = WORKSPACE.matches(id)
    fun validSession(id: String) = SESSION.matches(id)
    fun validChange(name: String) = CHANGE.matches(name)

    fun capabilities(health: JsonObject): StudioCapabilities {
        val all = health["capabilities"] as? JsonObject
        val handoff = (all?.get("handoff") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        // A daemon that predates capabilities can only create new changes.
        return if (health["capabilities"] == null) StudioCapabilities(newChange = true, continueChange = false)
        else StudioCapabilities("new_change" in handoff, "continue_change" in handoff, (all?.int("brief") ?: 0) >= 1)
    }

    fun changes(obj: JsonObject): List<StudioChange> =
        (obj["changes"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().mapNotNull { c ->
            val name = c.string("name")?.takeIf(::validChange) ?: return@mapNotNull null
            StudioChange(name, c.int("completedTasks"), c.int("totalTasks"), c.string("status").orEmpty())
        }.distinctBy { it.name }

    fun preview(obj: JsonObject, receivedAtMs: Long): ContinuePreview? {
        if (obj.string("intent") != "continue_change") return null
        val nonce = obj.string("nonce")?.takeIf { NONCE.matches(it) } ?: return null
        val workspaceId = obj.string("workspaceId")?.takeIf(::validWorkspace) ?: return null
        val path = obj.string("path")?.takeIf { it.startsWith("/") } ?: return null
        val change = obj.string("change")?.takeIf(::validChange) ?: return null
        val expires = obj.string("expiresAt")?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: (receivedAtMs + StudioControlJson.PREVIEW_LIFETIME_MS)
        return ContinuePreview(
            nonce = nonce,
            workspaceId = workspaceId,
            path = path,
            change = change,
            branch = obj.string("branch")?.takeIf { it.isNotBlank() },
            head = obj.string("head")?.takeIf { it.isNotBlank() },
            upstream = obj.string("upstream")?.takeIf { it.isNotBlank() },
            ahead = obj.int("ahead"),
            behind = obj.int("behind"),
            completedTasks = obj.int("completedTasks"),
            totalTasks = obj.int("totalTasks"),
            pending = obj.strings("pending"),
            objective = obj.string("objective")?.takeIf { it.isNotBlank() },
            documents = (obj["documents"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().mapNotNull { d ->
                val id = d.string("id") ?: return@mapNotNull null
                val p = d.string("path")?.takeIf { it.isNotBlank() && !it.startsWith("/") && ".." !in it.split('/') } ?: return@mapNotNull null
                ChangeDocument(id, p)
            },
            verify = obj.strings("verify"),
            warnings = obj.strings("warnings"),
            expiresAtMs = expires,
        )
    }

    fun result(obj: JsonObject): ContinueResult? {
        if (obj.string("intent") != "continue_change") return null
        if ((obj["started"] as? JsonPrimitive)?.contentOrNull == "true") return null
        val workspaceId = obj.string("workspaceId")?.takeIf(::validWorkspace) ?: return null
        val sessionId = obj.string("sessionId")?.takeIf(::validSession) ?: return null
        val change = obj.string("change")?.takeIf(::validChange) ?: return null
        return ContinueResult(workspaceId, obj.string("cwd").orEmpty(), sessionId, change)
    }

    /**
     * The draft placed in the new session's composer. Same wording and layout as pi-handoff's
     * `buildPacket` (pi-studio-extensions/packages/pi-handoff/src/packet.ts); the unit test compares
     * it with a golden file that function produced.
     */
    fun draft(p: ContinuePreview, note: String? = null): String {
        val lines = mutableListOf("# Continue OpenSpec change: ${p.change}", "")
        p.objective?.let { lines += listOf(it, "") }
        lines += listOf("## Where", "", "- Project: ${p.path}")
        val tracking = p.upstream?.let { u -> ", tracking $u" + if (p.ahead != 0 || p.behind != 0) " (${p.ahead} ahead, ${p.behind} behind)" else "" }.orEmpty()
        lines += "- Branch: ${p.branch ?: "(detached HEAD)"}$tracking"
        p.head?.let { lines += "- Revision: $it" }
        lines += listOf("- Change: ${p.change}", "", "## Documents", "")
        val order = listOf("proposal", "design", "specs", "tasks")
        for (id in order) p.documents.filter { it.id == id }.forEach { lines += "- ${it.id}: ${it.path}" }
        p.documents.filter { it.id !in order }.forEach { lines += "- ${it.id}: ${it.path}" }
        lines += listOf("", "## Progress", "", "${p.completedTasks} of ${p.totalTasks} tasks done.")
        if (p.pending.isNotEmpty()) {
            lines += listOf("", "Open tasks:")
            p.pending.take(MAX_PENDING).forEach { lines += "- [ ] $it" }
            if (p.pending.size > MAX_PENDING) lines += "- … and ${p.pending.size - MAX_PENDING} more in tasks.md"
        }
        lines += ""
        if (p.verify.isNotEmpty()) {
            lines += listOf("## Verify", "")
            p.verify.forEach { lines += "- `$it`" }
            lines += ""
        }
        if (p.warnings.isNotEmpty()) {
            lines += listOf("## Warnings", "")
            p.warnings.forEach { lines += "- $it" }
            lines += ""
        }
        lines += listOf(
            "## Scope",
            "",
            "- Continue this change. Do not create another change, branch or worktree, and do not rewrite its documents unless a task says so.",
            "- Read the documents before changing code; they are the source of truth, not this note.",
            "- Do not commit, push, build releases or deploy unless asked.",
            "",
        )
        val owner = note?.replace(Regex("[\\u0000-\\u0008\\u000b-\\u001f\\u007f\\u2028\\u2029]"), "")?.trim()
        if (!owner.isNullOrEmpty()) lines += listOf("## Owner's note (written by the owner)", "", owner, "")
        return lines.joinToString("\n")
    }

    private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    private fun JsonObject.int(key: String): Int = (get(key) as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.coerceAtLeast(0) ?: 0
    private fun JsonObject.strings(key: String): List<String> =
        (get(key) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull }
}

/** HTTP status from a control call to a failure. `continuing` reads 422 as "no such change". */
internal fun failureFor(status: Int, continuing: Boolean = false): StudioControlFailure = when (status) {
    400 -> StudioControlFailure.Invalid
    403 -> StudioControlFailure.Forbidden
    404 -> StudioControlFailure.Missing
    409, 428 -> StudioControlFailure.Conflict
    410 -> StudioControlFailure.Elsewhere
    412 -> StudioControlFailure.Exists
    422 -> if (continuing) StudioControlFailure.NoChange else StudioControlFailure.Empty
    423 -> StudioControlFailure.SourceBusy
    429 -> StudioControlFailure.TooMany
    503 -> StudioControlFailure.Unavailable
    else -> StudioControlFailure.Offline
}

/** Plain words for a failed handoff step. [change] names the change where it helps. */
internal fun handoffMessage(failure: StudioControlFailure, change: String, creating: Boolean, continuing: Boolean): String = when (failure) {
    StudioControlFailure.Busy, StudioControlFailure.SourceBusy ->
        tr("请等当前回答结束后再试。", "Wait for the current answer to finish, then try again.")
    StudioControlFailure.Conflict -> when {
        continuing -> tr("预览之后这个变更或仓库有变化。请重新预览。", "The change or the repository changed after the preview. Preview again.")
        creating -> tr("预览之后对话或仓库有变化。请重新预览。", "The conversation or the repository changed after the preview. Preview again.")
        else -> tr("这个仓库里已有同名的变更或文件夹，或者 Pi 还在回答。换一个变更名称，或稍后再试。",
            "A change or folder with that name already exists, or Pi is still answering. Pick another change name, or wait.")
    }
    StudioControlFailure.Exists -> tr("这个仓库里已有变更 $change。请继续它，而不是新建。", "The change $change already exists here. Continue it instead.")
    StudioControlFailure.NoChange -> tr("这个项目里没有变更 $change。", "This project has no change named $change.")
    StudioControlFailure.Elsewhere -> tr("这个会话还在旧版服务上运行。请先重新打开它。", "That session runs on an earlier version of the Mac service. Reopen it first.")
    StudioControlFailure.Unavailable -> tr("电脑上的 OpenSpec 没有返回结果。请稍后再试。", "OpenSpec on your computer gave no answer. Try again later.")
    StudioControlFailure.Empty -> tr("请先在这段对话里发一条消息。", "Send at least one message in this chat first.")
    StudioControlFailure.Forbidden -> tr("Pi 不能使用电脑上的这个文件夹。", "Pi can’t use that folder on your computer.")
    StudioControlFailure.Missing -> if (continuing) {
        tr("电脑上已找不到这个会话。请重新打开它再试。", "Your computer no longer has this session open. Reopen it and try again.")
    } else {
        tr("电脑上已找不到这段对话。请重新打开对话再试。", "Your computer no longer has this conversation open. Reopen it and try again.")
    }
    StudioControlFailure.TooMany -> tr("等待中的预览太多。请十分钟后再试。", "Too many previews are waiting. Try again in ten minutes.")
    StudioControlFailure.Invalid -> tr("请检查项目和变更名称。", "Check the project and the change name.")
    StudioControlFailure.Offline -> tr("连不上你的电脑。请检查连接后重试。", "Couldn’t reach your computer. Check the connection and try again.")
}

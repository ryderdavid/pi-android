package app.pi.studio.chat

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.i18n.tr
import app.pi.remote.Workspace

internal enum class ContinueStage { Loading, Unsupported, Projects, Changes, Preview, Opening, Opened, NotOpened }

/** What the Continue sheet needs from the Mac and the app. Faked in unit tests. */
internal interface ContinuePorts {
    suspend fun capabilities(): StudioCapabilities
    suspend fun projects(): List<Workspace>
    suspend fun changes(workspaceId: String): List<StudioChange>
    suspend fun preview(source: String, workspaceId: String, change: String): ContinuePreview
    suspend fun confirm(nonce: String): ContinueResult
    /** Switches to the destination, opens the reserved session and leaves [draft] unsent. True when attached. */
    suspend fun open(result: ContinueResult, draft: String): Boolean
    fun now(): Long
}

/**
 * The Continue flow, apart from Compose so it can be unit-tested: pick a project, pick one of its
 * open changes, review what will open, confirm once, then open a fresh session with the note as an
 * unsent draft. [source] is the session the owner is in (Chat or Code); nothing here sends a prompt.
 */
@Stable
internal class StudioContinueState(
    val source: String?,
    private val ports: ContinuePorts,
    private val presetWorkspace: String? = null,
    private val presetChange: String? = null,
) {
    var stage by mutableStateOf(ContinueStage.Loading)
    var projects by mutableStateOf<List<Workspace>>(emptyList())
    var project by mutableStateOf<Workspace?>(null)
    var changes by mutableStateOf<List<StudioChange>>(emptyList())
    var preview by mutableStateOf<ContinuePreview?>(null)
    var result by mutableStateOf<ContinueResult?>(null)
    var note by mutableStateOf("")
    /** Write the note as a `/goal`. */
    var goal by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set

    /** For a Mac without continue support: one self-contained note the owner can copy. */
    fun manualNote(): String {
        val change = presetChange ?: preview?.change ?: "<change>"
        val where = project?.name ?: presetWorkspace?.substringAfter(':') ?: "<project>"
        return "Continue the OpenSpec change $change in $where. Open a Code session in that project and run " +
            "`/handoff $change` (pi-handoff), or read openspec/changes/$change/ and continue its open tasks. " +
            "Do not create another change, branch or worktree."
    }

    private inline fun guarded(block: () -> Unit) {
        if (busy) return
        busy = true
        error = null
        try { block() } finally { busy = false }
    }

    private fun fail(e: Throwable, change: String = presetChange ?: preview?.change ?: "") {
        if (e is kotlinx.coroutines.CancellationException) throw e
        error = handoffMessage((e as? StudioControlException)?.failure ?: StudioControlFailure.Offline, change, creating = false, continuing = true)
    }

    suspend fun load() {
        if (source == null || !StudioContinueJson.validSession(source)) {
            error = tr("请在电脑上的会话里使用。", "Use this from a session on your computer.")
            stage = ContinueStage.Unsupported
            return
        }
        busy = true
        try {
            val caps = ports.capabilities()
            if (!caps.continueChange) { stage = ContinueStage.Unsupported; return }
            projects = ports.projects()
            stage = ContinueStage.Projects
        } catch (e: Exception) { fail(e); stage = ContinueStage.Projects } finally { busy = false }
        val preset = presetWorkspace?.let { id -> projects.firstOrNull { it.id == id } }
        if (preset != null) chooseProject(preset)
        if (preset != null && presetChange != null && changes.any { it.name == presetChange }) chooseChange(presetChange)
    }

    suspend fun chooseProject(workspace: Workspace) = guarded {
        project = workspace
        changes = emptyList()
        try {
            changes = ports.changes(workspace.id).filter { it.open }
            stage = ContinueStage.Changes
        } catch (e: Exception) { fail(e) }
    }

    suspend fun chooseChange(name: String) = guarded {
        val workspace = project ?: return@guarded
        try {
            preview = ports.preview(source!!, workspace.id, name)
            stage = ContinueStage.Preview
        } catch (e: Exception) { fail(e, name) }
    }

    fun back() {
        if (busy) return
        error = null
        stage = when (stage) {
            ContinueStage.Preview -> ContinueStage.Changes.also { preview = null }
            ContinueStage.Changes -> ContinueStage.Projects.also { project = null; changes = emptyList() }
            else -> stage
        }
    }

    fun draft(): String? = preview?.let(::draftFor)

    private fun draftFor(plan: ContinuePreview): String {
        val text = StudioContinueJson.draft(plan, note).trimEnd() + "\n\n## Tracking\n\n" +
            "- Use this repository's own Beads board (bd). Create one if it has none; do not use the personal board.\n"
        return if (goal) asGoal(plan.change, text) else text
    }

    /**
     * One confirmation. A second tap while one runs does nothing. After a lost response, tapping
     * again sends the same nonce, and the Mac returns the same session.
     */
    suspend fun confirm() = guarded {
        val plan = preview ?: return@guarded
        if (ports.now() >= plan.expiresAtMs) {
            preview = null
            stage = ContinueStage.Changes
            error = tr("这个预览已过期。请重新选择变更。", "This preview expired. Choose the change again.")
            return@guarded
        }
        val confirmed = result ?: try {
            ports.confirm(plan.nonce).also { result = it }
        } catch (e: Exception) {
            fail(e, plan.change)
            if ((e as? StudioControlException)?.failure == StudioControlFailure.Conflict) { preview = null; stage = ContinueStage.Changes }
            return@guarded
        }
        stage = ContinueStage.Opening
        val opened = try { ports.open(confirmed, draftFor(plan)) } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
        stage = if (opened) ContinueStage.Opened else ContinueStage.NotOpened
        if (!opened) {
            val where = project?.name ?: confirmed.workspaceId.substringAfter(':')
            error = tr("已在电脑上准备好，但没能打开。请在项目 $where 的会话列表里打开它。",
                "Prepared on your computer, but not opened. Open it from the session list of $where.")
        }
    }
}

package app.pi.studio

import app.pi.remote.Workspace
import app.pi.runtime.WorkspaceChoice
import java.io.File

/**
 * True when [file] lives in the Mac's `knowledge-sessions` folder (Scratch conversations, including
 * legacy `knowledge` sessions whose recorded cwd predates a configured Scratch folder).
 */
internal fun isScratchSessionFile(file: File): Boolean =
    file.parentFile?.name == "knowledge-sessions"

/**
 * Which Mac workspace a listed session belongs to, so the drawer can open it there.
 *
 * Built from the daemon's workspace list. A project session's folder must equal a workspace's path
 * exactly: a session started in a sub-folder is not attributed to the repository above it.
 * Sessions stored in `knowledge-sessions` always belong to [SCRATCH_WORKSPACE], regardless of
 * whether the currently attached engine is Scratch or a project.
 */
internal class StudioWorkspaceIndex(workspaces: List<Workspace>) {
    private val byPath = buildMap {
        for (workspace in workspaces) for (alias in workspace.aliases) {
            put(WorkspaceChoice.canonicalSessionCwd(alias), workspace)
        }
        // Current paths win over history.
        for (workspace in workspaces) if (workspace.path.isNotBlank()) {
            put(WorkspaceChoice.canonicalSessionCwd(workspace.path), workspace)
        }
    }

    /** The workspace id for a session in [cwd], or null when no available workspace holds it. */
    fun workspaceFor(cwd: String, scratchFile: Boolean = false): String? =
        if (scratchFile) SCRATCH_WORKSPACE else byPath[WorkspaceChoice.canonicalSessionCwd(cwd)]?.id

    fun pathFor(id: String): String? = byPath.values.firstOrNull { it.id == id }?.path

    /** Group saved paths with the current checkout without changing the session record. */
    fun currentPath(cwd: String): String? = byPath[WorkspaceChoice.canonicalSessionCwd(cwd)]?.path

    /** The workspace's own name for a folder, for group labels. */
    fun nameFor(cwd: String): String? = byPath[WorkspaceChoice.canonicalSessionCwd(cwd)]?.name

    private val scratch: Workspace? = workspaces.firstOrNull { it.id == SCRATCH_WORKSPACE && it.path.isNotBlank() }

    /** Canonical folder of the [SCRATCH_WORKSPACE] entry, or null when the Mac lists no Scratch workspace. */
    val scratchCwd: String? = scratch?.let { WorkspaceChoice.canonicalSessionCwd(it.path) }

    /** The Mac's own name for Scratch, or null when the Mac lists no Scratch workspace. */
    val scratchName: String? = scratch?.name?.takeIf { it.isNotBlank() }

    /** True when [cwd] is the Scratch workspace's own folder. */
    fun isScratchCwd(cwd: String): Boolean =
        scratchCwd != null && WorkspaceChoice.canonicalSessionCwd(cwd) == scratchCwd
}

/** Where tapping a session row should take it (openspec list-all-studio-projects-in-sessions D3). */
internal sealed interface SessionOpenRoute {
    /** Same engine and it is idle (or the engine runs on the phone): switch session files in place. */
    data object InPlace : SessionOpenRoute
    /** The conversation is the one on screen. */
    data object AlreadyOpen : SessionOpenRoute
    /** The conversation is live in another Mac process: attach to it, never reload it. */
    data class Attach(val sessionId: String, val workspaceId: String) : SessionOpenRoute
    /** Not live anywhere: the daemon opens it in a fresh process, then the phone attaches. */
    data class OpenFile(val workspaceId: String, val sessionFile: String) : SessionOpenRoute
    /** The folder is not an available workspace on the Mac. */
    data object Unavailable : SessionOpenRoute
    /** The daemon predates the live listing, and the session is in another project. */
    data object NeedsNewerDaemon : SessionOpenRoute
}

/**
 * A process that holds one conversation is never made to load another, so a turn in progress
 * keeps running wherever the phone goes.
 *
 * @param currentWorkspace the attached Mac workspace, or null when the engine runs on the phone.
 * @param currentSessionId the attached daemon session.
 * @param targetWorkspace the row's workspace from [StudioWorkspaceIndex.workspaceFor].
 * @param sessionFile the row's conversation file as the Mac names it.
 * @param live the daemon's live sessions, or null for a daemon without the listing.
 */
internal fun sessionOpenRoute(
    currentWorkspace: String?,
    currentSessionId: String?,
    targetWorkspace: String?,
    sessionFile: String?,
    live: List<app.pi.remote.LiveSession>?,
): SessionOpenRoute {
    if (currentWorkspace == null) return SessionOpenRoute.InPlace
    if (targetWorkspace == null || sessionFile == null) return SessionOpenRoute.Unavailable
    if (live == null) {
        return if (targetWorkspace == currentWorkspace) SessionOpenRoute.InPlace else SessionOpenRoute.NeedsNewerDaemon
    }
    val holder = live.firstOrNull { it.workspace == targetWorkspace && it.sessionFile == sessionFile }
    if (holder != null) {
        return if (holder.id == currentSessionId) SessionOpenRoute.AlreadyOpen
        else SessionOpenRoute.Attach(holder.id, targetWorkspace)
    }
    val current = live.firstOrNull { it.id == currentSessionId }
    if (targetWorkspace == currentWorkspace && current != null && !current.running) return SessionOpenRoute.InPlace
    return SessionOpenRoute.OpenFile(targetWorkspace, sessionFile)
}

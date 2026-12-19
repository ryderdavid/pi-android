package app.pi.studio

import app.pi.remote.Workspace
import app.pi.runtime.WorkspaceChoice
import app.pi.studio.chat.CHAT_WORKSPACE

/**
 * Which Mac workspace a listed session belongs to, so the drawer can open it there.
 *
 * Built from the daemon's workspace list. A session's folder must equal a workspace's path
 * exactly: a session started in a sub-folder is not attributed to the repository above it.
 * A Chat engine lists only Chat's own session folder, so every row it lists is Chat's.
 */
internal class StudioWorkspaceIndex(workspaces: List<Workspace>) {
    private val byPath: Map<String, Workspace> = workspaces
        .filter { it.path.isNotBlank() }
        .associateBy { WorkspaceChoice.canonicalSessionCwd(it.path) }

    /** The workspace id for a session in [cwd], or null when no available workspace holds it. */
    fun workspaceFor(cwd: String, chatEngine: Boolean): String? =
        if (chatEngine) CHAT_WORKSPACE else byPath[WorkspaceChoice.canonicalSessionCwd(cwd)]?.id

    /** The workspace's own name for a folder, for group labels. */
    fun nameFor(cwd: String): String? = byPath[WorkspaceChoice.canonicalSessionCwd(cwd)]?.name
}

/** Where tapping a session row should take it. */
internal sealed interface SessionOpenRoute {
    /** Same engine: switch session files in place. */
    data object InPlace : SessionOpenRoute
    /** Another Mac workspace: attach there first, then open the file. */
    data class SwitchWorkspace(val workspaceId: String) : SessionOpenRoute
    /** The folder is not an available workspace on the Mac. */
    data object Unavailable : SessionOpenRoute
}

/**
 * @param currentWorkspace the attached Mac workspace, or null when the engine runs on the phone.
 * @param targetWorkspace the row's workspace from [StudioWorkspaceIndex.workspaceFor].
 */
internal fun sessionOpenRoute(currentWorkspace: String?, targetWorkspace: String?): SessionOpenRoute = when {
    currentWorkspace == null -> SessionOpenRoute.InPlace
    targetWorkspace == null -> SessionOpenRoute.Unavailable
    targetWorkspace == currentWorkspace -> SessionOpenRoute.InPlace
    else -> SessionOpenRoute.SwitchWorkspace(targetWorkspace)
}

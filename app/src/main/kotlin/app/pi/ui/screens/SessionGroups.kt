package app.pi.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.runtime.WorkspaceChoice
import app.pi.session.SessionSummary
import app.pi.studio.StudioWorkspaceIndex
import app.pi.studio.isScratchSessionFile

// The Sessions drawer's project groups, kept apart from the screen so they can be tested on rows.

internal data class SessionGroup(
    val cwd: String,
    val label: String,
    val rows: List<SessionSummary>,
    val current: Boolean,
    /** False when, on Studio, the folder is not an available workspace on the Mac. */
    val available: Boolean = true,
)

/** Which project groups are folded. Kept for the app process, so it survives closing the drawer. */
internal object SessionGroupCollapse {
    var collapsed by mutableStateOf(emptySet<String>())
}

internal fun buildSessionGroups(
    rows: List<SessionSummary>,
    currentCwds: List<String>,
    workspacesRoot: String,
    labels: Map<String, String>,
    activeFile: String?,
    withEmptyCurrent: Boolean,
): List<SessionGroup> {
    val byCwd = LinkedHashMap<String, MutableList<SessionSummary>>()
    for (row in rows) byCwd.getOrPut(WorkspaceChoice.canonicalSessionCwd(row.cwd)) { mutableListOf() }.add(row)
    val groups = byCwd.map { (cwd, list) ->
        SessionGroup(
            cwd = cwd,
            label = WorkspaceChoice.sessionGroupLabel(cwd, workspacesRoot, labels),
            rows = list,
            current = cwd in currentCwds || list.any { it.isCurrent || (activeFile != null && it.file.name == activeFile) },
        )
    }.toMutableList()
    if (withEmptyCurrent && groups.none { it.current }) {
        currentCwds.firstOrNull()?.let { cwd ->
            groups += SessionGroup(cwd, WorkspaceChoice.sessionGroupLabel(cwd, workspacesRoot, labels), emptyList(), current = true)
        }
    }
    val currentRoots = groups.filter { it.current }.mapTo(HashSet()) { repoRootOf(it.cwd) }
    return groups.sortedWith(
        compareByDescending<SessionGroup> { it.current }
            .thenByDescending { it.cwd.isNotEmpty() && repoRootOf(it.cwd) in currentRoots }
            .thenByDescending { g -> g.rows.maxOfOrNull { it.lastActivityAt } ?: 0L },
    )
}

private fun repoRootOf(cwd: String): String = cwd.substringBefore("/.worktrees/")

/**
 * On the computer: each group takes the Mac's own name for its workspace, and a folder that is no
 * longer an available workspace is marked unavailable. Until the workspace list arrives, groups are
 * shown as listed.
 */
internal fun withStudioWorkspaces(groups: List<SessionGroup>, index: StudioWorkspaceIndex?): List<SessionGroup> =
    if (index == null) groups else groups.map { group ->
        val hasAvailableRow = group.rows.any {
            index.workspaceFor(group.cwd, scratchFile = isScratchSessionFile(it.file)) != null
        }
        group.copy(
            label = index.nameFor(group.cwd) ?: group.label,
            available = group.current || hasAvailableRow || index.workspaceFor(group.cwd) != null,
        )
    }

/** The "Current project" filter: the current group and any worktrees/parent sharing its repo root. */
internal fun visibleSessionGroups(groups: List<SessionGroup>, currentProjectOnly: Boolean): List<SessionGroup> {
    if (!currentProjectOnly) return groups
    val currentRoots = groups.filter { it.current }.mapTo(HashSet()) { repoRootOf(it.cwd) }
    return groups.filter { it.current || (it.cwd.isNotEmpty() && repoRootOf(it.cwd) in currentRoots) }
}

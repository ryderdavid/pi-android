package app.pi.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.runtime.WorkspaceChoice
import app.pi.session.SessionSummary
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.StudioWorkspaceIndex
import app.pi.studio.isScratchSessionFile
import app.pi.studio.projectLabel

// The Sessions drawer's project groups, kept apart from the screen so they can be tested on rows.

internal data class SessionGroup(
    val cwd: String,
    val label: String,
    val rows: List<SessionSummary>,
    val current: Boolean,
    /** False when, on Studio, the folder is not an available workspace on the Mac. */
    val available: Boolean = true,
    /** The pinned Scratch folder on Studio (openspec sessions-drawer-folder-layout D1). */
    val scratch: Boolean = false,
    /** The Mac workspace a new session in this folder starts in; null when unknown or unavailable. */
    val workspaceId: String? = null,
)

/** How the projects below Scratch and the current project are ordered (openspec sessions-drawer-folder-layout D2). */
internal enum class ProjectGroupSort { Recent, Alphabetical }

/** Drawer fold and sort state. Kept for the app process, so it survives closing the drawer. */
internal object SessionGroupCollapse {
    /** Non-Scratch groups (by cwd) the owner has folded. */
    var collapsed by mutableStateOf(emptySet<String>())
    /** The owner folded the top Pinned sessions section. */
    var pinnedCollapsed by mutableStateOf(false)
    /** The owner unfolded Scratch while another project is current. */
    var scratchExpanded by mutableStateOf(false)
    var projectSort by mutableStateOf(ProjectGroupSort.Recent)

    fun isCollapsed(group: SessionGroup): Boolean = isGroupCollapsed(group, collapsed, scratchExpanded)

    /** Flips [group]'s fold. Scratch flips [scratchExpanded]; when Scratch is current it always stays unfolded. */
    fun toggle(group: SessionGroup) {
        if (group.scratch) scratchExpanded = !scratchExpanded
        else collapsed = toggledCollapsedSet(group, collapsed)
    }
}

/**
 * Effective fold (openspec sessions-drawer-folder-layout D3): Scratch is folded unless it is
 * current or the owner unfolded it; every other group follows [collapsed].
 */
internal fun isGroupCollapsed(group: SessionGroup, collapsed: Set<String>, scratchExpanded: Boolean): Boolean =
    if (group.scratch) !(group.current || scratchExpanded) else group.cwd in collapsed

/** [collapsed] with [group]'s cwd flipped. Scratch is not kept in the set. */
internal fun toggledCollapsedSet(group: SessionGroup, collapsed: Set<String>): Set<String> = when {
    group.scratch -> collapsed
    group.cwd in collapsed -> collapsed - group.cwd
    else -> collapsed + group.cwd
}

internal fun buildSessionGroups(
    rows: List<SessionSummary>,
    currentCwds: List<String>,
    workspacesRoot: String,
    labels: Map<String, String>,
    activeFile: String?,
    withEmptyCurrent: Boolean,
    projectSort: ProjectGroupSort = ProjectGroupSort.Recent,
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
    return sortSessionGroups(groups, projectSort)
}

private fun repoRootOf(cwd: String): String = cwd.substringBefore("/.worktrees/")

private fun lastActivityOf(group: SessionGroup): Long = group.rows.maxOfOrNull { it.lastActivityAt } ?: 0L

/**
 * Three tiers (openspec sessions-drawer-folder-layout D2): Scratch first; then the non-Scratch
 * current project followed by worktrees sharing its repo root; then every other project by
 * [sort]. [sort] also orders groups within a tier.
 */
internal fun sortSessionGroups(groups: List<SessionGroup>, sort: ProjectGroupSort): List<SessionGroup> {
    val currentRoots = groups.filter { !it.scratch && it.current }.mapTo(HashSet()) { repoRootOf(it.cwd) }
    fun rank(g: SessionGroup): Int = when {
        g.scratch -> 0
        g.current -> 1
        g.cwd.isNotEmpty() && repoRootOf(g.cwd) in currentRoots -> 2
        else -> 3
    }
    val within: Comparator<SessionGroup> = when (sort) {
        ProjectGroupSort.Recent -> compareByDescending<SessionGroup> { lastActivityOf(it) }
            .thenBy { it.label.lowercase() }
            .thenBy { it.cwd }
        ProjectGroupSort.Alphabetical -> compareBy<SessionGroup> { it.label.lowercase() }
            .thenBy { it.cwd }
    }
    return groups.sortedWith(compareBy<SessionGroup> { rank(it) }.then(within))
}

/**
 * On the computer: each group takes the Mac's own name for its workspace and its workspace id, and
 * a folder that is no longer an available workspace is marked unavailable. Every Scratch row (the
 * Scratch folder and legacy `knowledge-sessions` rows recorded under older folders) is gathered into
 * one pinned Scratch group (openspec sessions-drawer-folder-layout D1). Until the workspace list
 * arrives, groups are shown as listed.
 *
 * @param withEmptyScratch add an empty Scratch group when it has no rows (not while searching or Named).
 * @param currentIsScratch the attached Mac workspace is Scratch.
 */
internal fun withStudioWorkspaces(
    groups: List<SessionGroup>,
    index: StudioWorkspaceIndex?,
    projectSort: ProjectGroupSort = ProjectGroupSort.Recent,
    withEmptyScratch: Boolean = false,
    currentIsScratch: Boolean = false,
): List<SessionGroup> {
    if (index == null) return sortSessionGroups(groups, projectSort)
    val scratchChunks = mutableListOf<SessionGroup>()
    var scratchCurrent = currentIsScratch
    val projects = mutableListOf<SessionGroup>()
    for (group in groups) {
        if (index.isScratchCwd(group.cwd)) {
            scratchChunks += group
            scratchCurrent = scratchCurrent || group.current
            continue
        }
        val (scratchRows, projectRows) = group.rows.partition { isScratchSessionFile(it.file) }
        if (scratchRows.isNotEmpty()) {
            scratchChunks += group.copy(rows = scratchRows)
            scratchCurrent = scratchCurrent || scratchRows.any { it.isCurrent } || (projectRows.isEmpty() && group.current)
            if (projectRows.isEmpty()) continue
        }
        val workspaceId = index.workspaceFor(group.cwd)
        projects += group.copy(
            label = index.nameFor(group.cwd) ?: group.label,
            rows = projectRows,
            available = group.current || workspaceId != null,
            workspaceId = workspaceId,
        )
    }
    val scratchCwd = index.scratchCwd ?: scratchChunks.firstOrNull()?.cwd
    val scratchGroup = when {
        scratchChunks.isNotEmpty() || (withEmptyScratch && index.scratchCwd != null) -> SessionGroup(
            cwd = scratchCwd.orEmpty(),
            label = index.scratchName ?: projectLabel(SCRATCH_WORKSPACE),
            // Each folder's rows stay together so forks keep their tree; newest folder first.
            rows = scratchChunks.sortedByDescending { lastActivityOf(it) }.flatMap { it.rows },
            current = scratchCurrent,
            available = true,
            scratch = true,
            workspaceId = SCRATCH_WORKSPACE,
        )
        else -> null
    }
    return sortSessionGroups(listOfNotNull(scratchGroup) + projects, projectSort)
}

/**
 * The "Current project" filter: the current group and any worktrees/parent sharing its repo root.
 * When Scratch is current, Scratch is what is shown.
 */
internal fun visibleSessionGroups(groups: List<SessionGroup>, currentProjectOnly: Boolean): List<SessionGroup> {
    if (!currentProjectOnly) return groups
    val currentRoots = groups.filter { it.current && !it.scratch }.mapTo(HashSet()) { repoRootOf(it.cwd) }
    return groups.filter { it.current || (!it.scratch && it.cwd.isNotEmpty() && repoRootOf(it.cwd) in currentRoots) }
}

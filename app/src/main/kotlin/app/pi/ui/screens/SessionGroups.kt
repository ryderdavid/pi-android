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
    /** The owner folded the Needs attention section. */
    var attentionCollapsed by mutableStateOf(false)
    /** The owner folded the Builds card. */
    var buildsCollapsed by mutableStateOf(false)
    /** The owner unfolded it while nothing was in line (openspec keep-builds-card D5). */
    var idleBuildsExpanded by mutableStateOf(false)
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
    studioIndex: StudioWorkspaceIndex? = null,
): List<SessionGroup> {
    val byCwd = LinkedHashMap<String, MutableList<SessionSummary>>()
    for (row in rows) {
        val path = if (studioIndex != null && !isScratchSessionFile(row.file)) studioIndex.currentPath(row.cwd) else null
        byCwd.getOrPut(WorkspaceChoice.canonicalSessionCwd(path ?: row.cwd)) { mutableListOf() }.add(row)
    }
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

/** The repo a worktree folder belongs to (`…/repo/.worktrees/x` → `…/repo`); other folders map to themselves. */
internal fun repoRootOf(cwd: String): String = cwd.substringBefore("/.worktrees/")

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

// ------------------------------------------------------ Recent view (sessions-archive-and-chat-pin D8) --

/** One row of the flat Recent view with the folder it came from (project chip, Scratch tint, current folder). */
internal data class FlatSessionRow(val summary: SessionSummary, val group: SessionGroup)

/**
 * The flat Recent view: every row of [groups] in one list, newest `lastActivityAt` first.
 *
 * Pass the groups the By-project view would show, i.e. already archive-partitioned and narrowed by
 * the Current filter (Named is applied by the session list query) and without the chats in the Pinned
 * card ([withoutPinned]), so both views list the same sessions. Archived rows are never here: they stay behind the bottom `Archived` row.
 *
 * Ties fall back to the newer `startedAt`, then the file path, so the order does not depend on how
 * folders were sorted. A row listed twice keeps its first folder. Fork-tree data is dropped
 * (depth 0), since the flat list draws no tree.
 */
internal fun flattenRecentSessions(groups: List<SessionGroup>): List<FlatSessionRow> {
    val seen = HashSet<String>()
    val rows = ArrayList<FlatSessionRow>()
    for (group in groups) {
        for (row in group.rows) {
            if (!seen.add(row.file.absolutePath)) continue
            val flat = if (row.depth == 0 && row.isLast && row.ancestorContinues.isEmpty()) {
                row
            } else {
                row.copy(depth = 0, isLast = true, ancestorContinues = emptyList())
            }
            rows += FlatSessionRow(flat, group)
        }
    }
    return rows.sortedWith(
        compareByDescending<FlatSessionRow> { it.summary.lastActivityAt }
            .thenByDescending { it.summary.startedAt }
            .thenBy { it.summary.file.absolutePath },
    )
}

/**
 * [groups] without the chats the Pinned card shows (openspec sessions-drawer-pinned-card D2). It takes
 * what is [shown], not the stored pins, so a pin that is filtered out never hides a chat altogether.
 * A project whose chats are all pinned leaves the drawer; the current one and Scratch keep their header.
 */
internal fun withoutPinned(groups: List<SessionGroup>, shown: List<PinnedSessionEntry>): List<SessionGroup> {
    if (shown.isEmpty()) return groups
    val pinned = shown.mapTo(HashSet()) { app.pi.studio.library.sessionRecordKey(it.summary.file.absolutePath) }
    return groups.mapNotNull { group ->
        val kept = group.rows.filterNot { app.pi.studio.library.sessionRecordKey(it.file.absolutePath) in pinned }
        when {
            kept.size == group.rows.size -> group
            kept.isEmpty() && !group.current && !group.scratch -> null
            else -> group.copy(rows = relinkSessionTree(group.rows, kept))
        }
    }
}

// ------------------------------------------------- archive partition (sessions-archive-and-chat-pin) --

/** Everything [partitionArchivedGroups] needs besides the groups. Archived and pinned keys are session IDs; running keys are `summary.file.absolutePath`. */
internal data class SessionArchiveInputs(
    val archivedProjectCwds: Set<String> = emptySet(),
    val archivedSessionKeys: Set<String> = emptySet(),
    val pinnedKeys: Set<String> = emptySet(),
    /** Sessions live and replying on Studio, by session key. */
    val runningSessionKeys: Set<String> = emptySet(),
    val autoArchiveDays: Int = AUTO_ARCHIVE_OFF,
    val keepNamed: Boolean = true,
    val nowMs: Long,
    /** File name of the open session, matched the same way the drawer marks the active row. */
    val activeFile: String? = null,
)

/** One hidden session and why it is hidden. */
internal data class ArchivedSessionRow(val summary: SessionSummary, val reason: ArchiveReason)

/**
 * One project's share of the Archived sheet.
 *
 * @property group the original group with [SessionGroup.rows] narrowed to its archived rows.
 * @property projectArchived the owner archived this folder (header shows `Project archived` + Unarchive).
 * @property rolledUp the folder header is omitted from the default drawer.
 */
internal data class ArchivedSessionGroup(
    val group: SessionGroup,
    val rows: List<ArchivedSessionRow>,
    val projectArchived: Boolean,
    val rolledUp: Boolean,
)

/**
 * The drawer split into what is shown and what sits behind the bottom `Archived` row.
 *
 * @property active groups for the default drawer, in input order, with archived rows removed.
 * @property archived groups for the Archived sheet, in input order.
 * @property reasons archive reason per session key, for badges on search hits.
 */
internal data class ArchivePartition(
    val active: List<SessionGroup>,
    val archived: List<ArchivedSessionGroup>,
    val reasons: Map<String, ArchiveReason>,
) {
    /** Folders hidden from the drawer as a whole. */
    val archivedProjectCount: Int get() = archived.count { it.rolledUp }

    /** Sessions hidden from the drawer. */
    val archivedSessionCount: Int get() = reasons.size

    /** Nothing archived: the drawer renders no `Archived` row. */
    val isEmpty: Boolean get() = archived.isEmpty()

    fun reasonFor(summary: SessionSummary): ArchiveReason? = reasons[summary.file.absolutePath]
}

/**
 * Splits [groups] into active and archived parts (openspec sessions-archive-and-chat-pin D2, D3).
 *
 * Each row is classified by [classifySessionArchive]: the current, running and pinned sessions are
 * never archived. The project rule never applies to Scratch, whose old sessions move individually
 * and whose header always stays. A non-Scratch, non-current folder is rolled up (its header leaves
 * the drawer) when it is archived or has at least one archived session, and none of its sessions
 * is still visible apart from pinned ones, which the top Pinned section shows. A running session keeps
 * its folder visible. The current folder always stays. The rows left in an active folder have their
 * fork-tree data recomputed by [relinkSessionTree].
 *
 * Resolve the Pinned section against the groups passed in here, not [ArchivePartition.active], so
 * pinned sessions in rolled-up folders remain reachable.
 */
internal fun partitionArchivedGroups(groups: List<SessionGroup>, inputs: SessionArchiveInputs): ArchivePartition {
    val active = ArrayList<SessionGroup>(groups.size)
    val archived = ArrayList<ArchivedSessionGroup>()
    val reasons = LinkedHashMap<String, ArchiveReason>()
    val archivedProjects = inputs.archivedProjectCwds.mapTo(HashSet(), WorkspaceChoice::canonicalSessionCwd)
    for (group in groups) {
        val projectArchived = !group.scratch && WorkspaceChoice.canonicalSessionCwd(group.cwd) in archivedProjects
        val visible = ArrayList<SessionSummary>(group.rows.size)
        val hidden = ArrayList<ArchivedSessionRow>()
        for (row in group.rows) {
            val key = row.file.absolutePath
            val reason = classifySessionArchive(
                summary = row,
                isCurrent = row.isCurrent || (inputs.activeFile != null && row.file.name == inputs.activeFile),
                isRunning = key in inputs.runningSessionKeys,
                isPinned = app.pi.studio.library.sessionRecordKey(key) in inputs.pinnedKeys,
                projectArchived = projectArchived,
                archivedSessionKeys = inputs.archivedSessionKeys,
                autoArchiveDays = inputs.autoArchiveDays,
                keepNamed = inputs.keepNamed,
                nowMs = inputs.nowMs,
            )
            if (reason == null) visible += row else {
                hidden += ArchivedSessionRow(row, reason)
                reasons[key] = reason
            }
        }
        val rolledUp = !group.scratch && !group.current &&
            (projectArchived || hidden.isNotEmpty()) &&
            visible.all { app.pi.studio.library.sessionRecordKey(it.file.absolutePath) in inputs.pinnedKeys }
        // Hidden forks must not leave dangling tree guide lines on the rows that stay.
        if (!rolledUp) active += if (hidden.isEmpty()) group else group.copy(rows = relinkSessionTree(group.rows, visible))
        if (rolledUp || hidden.isNotEmpty() || projectArchived) {
            archived += ArchivedSessionGroup(
                group = group.copy(rows = hidden.map { it.summary }),
                rows = hidden,
                projectArchived = projectArchived,
                rolledUp = rolledUp,
            )
        }
    }
    return ArchivePartition(active, archived, reasons)
}

/** What the long-press sheet of an archived search hit offers (openspec sessions-archive-and-chat-pin D4). */
internal enum class ArchiveBadgeAction {
    /** Hidden with its folder: unarchive the project. */
    UnarchiveProject,

    /** Archived on its own: unarchive the session. */
    UnarchiveSession,

    /** Auto-archived by age: pinning keeps it visible. */
    KeepPinned,
}

/** The muted pill on an archived row and its matching action. */
internal data class SessionArchiveBadge(val reason: ArchiveReason, val action: ArchiveBadgeAction)

internal fun sessionArchiveBadge(reason: ArchiveReason?): SessionArchiveBadge? = when (reason) {
    null -> null
    ArchiveReason.ProjectArchived -> SessionArchiveBadge(reason, ArchiveBadgeAction.UnarchiveProject)
    ArchiveReason.ManualSession -> SessionArchiveBadge(reason, ArchiveBadgeAction.UnarchiveSession)
    is ArchiveReason.AutoAged -> SessionArchiveBadge(reason, ArchiveBadgeAction.KeepPinned)
}

/** Badge for a search hit, or null when [summary] is not archived. */
internal fun searchArchiveBadge(summary: SessionSummary, partition: ArchivePartition): SessionArchiveBadge? =
    sessionArchiveBadge(partition.reasonFor(summary))

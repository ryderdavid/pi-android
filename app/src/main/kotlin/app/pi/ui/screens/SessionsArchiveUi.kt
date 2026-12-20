package app.pi.ui.screens

import app.pi.i18n.tr
import app.pi.runtime.WorkspaceChoice
import app.pi.session.SessionSummary

// Pure decisions behind the Sessions drawer's archive UI (openspec sessions-archive-and-chat-pin
// tasks 2.1–2.4), kept apart from SessionsScreen so they can be tested on plain rows.

// ------------------------------------------------------------------ footer --

/** What the bottom `Archived` row counts (D3). Public because Settings passes it through `PiSettingsStack`. */
data class ArchivedFooterCounts(val projects: Int, val sessions: Int)

/**
 * The bottom `Archived` row's counts, or null when nothing is archived and the row is omitted.
 * A project counts when its folder left the drawer or the owner archived it (the current project
 * can be archived while it stays visible for its open session).
 */
internal fun archivedFooterCounts(partition: ArchivePartition): ArchivedFooterCounts? {
    if (partition.isEmpty) return null
    return ArchivedFooterCounts(
        projects = partition.archived.count { it.rolledUp || it.projectArchived },
        sessions = partition.archivedSessionCount,
    )
}

/** `Archived · 18`, or `Archived · 2 projects, 18 sessions` once a project is archived. */
internal fun archivedFooterLabel(counts: ArchivedFooterCounts): String {
    val p = counts.projects
    val s = counts.sessions
    val projects = tr("$p 个项目", if (p == 1) "1 project" else "$p projects")
    val sessions = tr("$s 个会话", if (s == 1) "1 session" else "$s sessions")
    return when {
        p > 0 && s > 0 -> tr("已归档 · $projects，$sessions", "Archived · $projects, $sessions")
        p > 0 -> tr("已归档 · $projects", "Archived · $projects")
        else -> tr("已归档 · $s", "Archived · $s")
    }
}

// --------------------------------------------------------- settings card (3.1) --

/** An auto-archive threshold as Settings shows it: `Off` or `30 days`. */
internal fun autoArchiveDaysLabel(days: Int): String {
    val clean = normalizeAutoArchiveDays(days)
    return if (clean == AUTO_ARCHIVE_OFF) tr("关闭", "Off") else tr("$clean 天", "$clean days")
}

/** The picker's rows, in [AUTO_ARCHIVE_DAY_OPTIONS] order: day value to label. */
internal fun autoArchiveDayChoices(): List<Pair<Int, String>> = AUTO_ARCHIVE_DAY_OPTIONS.map { it to autoArchiveDaysLabel(it) }

/**
 * `Manage archived (18)`: the count is the drawer footer's session count, omitted when no session
 * is hidden (nothing archived, or only folders whose sessions all stay visible).
 */
internal fun manageArchivedTitle(counts: ArchivedFooterCounts?): String {
    val n = counts?.sessions ?: 0
    return if (n > 0) tr("管理已归档（$n）", "Manage archived ($n)") else tr("管理已归档", "Manage archived")
}

/** The `Manage archived` row's supporting line: the drawer footer's own label, or an empty state. */
internal fun manageArchivedSupporting(counts: ArchivedFooterCounts?): String =
    if (counts == null) {
        tr("暂无归档。归档只会隐藏会话，不会删除，搜索仍可找到。", "Nothing archived. Archiving only hides sessions; search still finds them.")
    } else {
        archivedFooterLabel(counts)
    }

/** The muted pill on an archived row: `Project archived`, `Archived` or `Auto > 30d`. */
internal fun archiveReasonLabel(reason: ArchiveReason): String = when (reason) {
    ArchiveReason.ProjectArchived -> tr("项目已归档", "Project archived")
    ArchiveReason.ManualSession -> tr("已归档", "Archived")
    is ArchiveReason.AutoAged -> tr("自动 > ${reason.days} 天", "Auto > ${reason.days}d")
}

// ------------------------------------------------------------- project sheet --

/**
 * What a project header's long-press sheet offers (D2 guardrails).
 *
 * @property archived the folder is archived now: the sheet offers `Unarchive project`.
 * @property block why `Archive project` is unavailable (shown disabled with a reason); null when allowed or archived.
 * @property familyCwds folders `Archive repo & worktrees` archives; empty hides the action. Only
 *   offered when the folder can be archived and another folder sharing its repo root can be too.
 */
internal data class ProjectArchiveOptions(
    val archived: Boolean,
    val block: ProjectArchiveBlock?,
    val familyCwds: List<String>,
) {
    val canArchive: Boolean get() = !archived && block == null
}

internal fun projectArchiveOptions(
    group: SessionGroup,
    allGroups: List<SessionGroup>,
    archivedProjectCwds: Set<String>,
): ProjectArchiveOptions {
    val archivedSet = archivedProjectCwds.mapTo(HashSet(), WorkspaceChoice::canonicalSessionCwd)
    fun isArchived(g: SessionGroup) = !g.scratch && g.cwd.isNotBlank() && WorkspaceChoice.canonicalSessionCwd(g.cwd) in archivedSet
    val archived = isArchived(group)
    val block = if (archived) null else projectArchiveBlock(group)
    val family = if (archived || block != null) {
        emptyList()
    } else {
        val root = repoRootOf(group.cwd)
        val members = allGroups.filter { !it.scratch && it.cwd.isNotEmpty() && repoRootOf(it.cwd) == root }
        val archivable = members.filter { canArchiveProject(it) && !isArchived(it) }.map { it.cwd }.distinct()
        if (members.size >= 2 && archivable.size >= 2) archivable else emptyList()
    }
    return ProjectArchiveOptions(archived = archived, block = block, familyCwds = family)
}

// ------------------------------------------------------------- session sheet --

/** The archive slot of a session's action sheet (D2, D4, D7). */
internal enum class SessionArchiveAction {
    Archive,
    UnarchiveSession,

    /** The session is hidden (or kept visible only while open) with its folder. */
    UnarchiveProject,

    /** Auto-archived by age: pinning keeps it in the drawer. */
    KeepPinned,

    /** The open session cannot be archived; shown disabled with a reason. */
    BlockedCurrent,
}

/**
 * Picks the archive slot. A hidden row follows its [reason] ([sessionArchiveBadge]); a visible row
 * that is still recorded as archived (open, pinned or running) offers to undo that record; the open
 * session cannot be archived; anything else can.
 */
internal fun sessionArchiveAction(
    isCurrent: Boolean,
    reason: ArchiveReason?,
    projectArchived: Boolean,
    manuallyArchived: Boolean,
): SessionArchiveAction {
    sessionArchiveBadge(reason)?.let { badge ->
        return when (badge.action) {
            ArchiveBadgeAction.UnarchiveProject -> SessionArchiveAction.UnarchiveProject
            ArchiveBadgeAction.UnarchiveSession -> SessionArchiveAction.UnarchiveSession
            ArchiveBadgeAction.KeepPinned -> SessionArchiveAction.KeepPinned
        }
    }
    return when {
        projectArchived -> SessionArchiveAction.UnarchiveProject
        manuallyArchived -> SessionArchiveAction.UnarchiveSession
        isCurrent -> SessionArchiveAction.BlockedCurrent
        else -> SessionArchiveAction.Archive
    }
}

// -------------------------------------------------------------- tree relink --

/**
 * Recomputes the fork-tree guide data after rows were hidden, following the official
 * `flattenSessionTree` rules: a child's `ancestorContinues` is its parent's plus whether the parent
 * (below depth 0) has later siblings, and `isLast` marks the last child of a parent.
 *
 * [original] is the folder's rows in their preorder; [kept] is the subset still shown. A kept row
 * whose parent was hidden moves up to the nearest kept ancestor; with none, it takes the place of
 * its topmost in-folder ancestor (keeping that row's depth, so forks from another folder still
 * line up as before). Rows are returned in [original] order; a list without nesting is returned as is.
 */
internal fun relinkSessionTree(original: List<SessionSummary>, kept: List<SessionSummary>): List<SessionSummary> {
    if (kept.size == original.size || original.none { it.depth > 0 }) return kept
    val keepKeys = kept.mapTo(HashSet()) { it.file.absolutePath }
    val n = original.size
    val parent = IntArray(n) { -1 }
    val path = ArrayList<Int>()
    for (i in 0 until n) {
        val d = original[i].depth.coerceAtLeast(0)
        while (path.size > d) path.removeAt(path.lastIndex)
        while (path.size < d) path.add(-1)
        parent[i] = if (d > 0) path[d - 1] else -1
        path.add(i)
    }
    val keptIdx = (0 until n).filter { original[it].file.absolutePath in keepKeys }
    val isKept = BooleanArray(n).also { arr -> keptIdx.forEach { arr[it] = true } }
    val keptParent = IntArray(n) { -1 }
    val top = IntArray(n) { it }
    val depth = IntArray(n)
    val siblingKey = arrayOfNulls<String>(n)
    for (i in keptIdx) {
        var p = parent[i]
        var t = i
        while (p != -1 && !isKept[p]) {
            t = p
            p = parent[p]
        }
        if (p == -1) {
            // No kept ancestor: walk to the folder's topmost ancestor of this row.
            var q = parent[t]
            while (q != -1) {
                t = q
                q = parent[q]
            }
        }
        keptParent[i] = p
        top[i] = t
        depth[i] = if (p != -1) depth[p] + 1 else original[t].depth.coerceAtLeast(0)
        siblingKey[i] = when {
            p != -1 -> "p:$p"
            depth[i] == 0 -> "root"
            else -> "slot:$t"
        }
    }
    val isLast = BooleanArray(n)
    val seen = HashSet<String>()
    for (i in keptIdx.asReversed()) {
        val key = siblingKey[i]!!
        val lastInKey = seen.add(key)
        isLast[i] = lastInKey && (keptParent[i] != -1 || depth[i] == 0 || original[top[i]].isLast)
    }
    val continues = arrayOfNulls<List<Boolean>>(n)
    for (i in keptIdx) {
        val p = keptParent[i]
        continues[i] = if (p != -1) {
            continues[p]!! + (depth[p] > 0 && !isLast[p])
        } else if (depth[i] == 0) {
            emptyList()
        } else {
            original[top[i]].ancestorContinues
        }
    }
    return keptIdx.map { i ->
        original[i].copy(depth = depth[i], isLast = isLast[i], ancestorContinues = continues[i]!!)
    }
}

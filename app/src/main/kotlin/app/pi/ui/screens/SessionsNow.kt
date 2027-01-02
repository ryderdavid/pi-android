package app.pi.ui.screens

import app.pi.runtime.WorkspaceChoice
import app.pi.session.SessionSummary
import app.pi.studio.StudioWorkspaceIndex
import app.pi.studio.attention.ChatAttention
import app.pi.studio.library.sessionRecordKey

// The list by what is happening, and its projects (openspec app-tabs D6).

/** Chats that nobody touched for this long are behind one line. */
internal const val OLDER_AFTER_MS = 7 * 86_400_000L

/** The flat list in its parts, each newest first. */
internal data class SessionsNow(val working: List<FlatSessionRow>, val recent: List<FlatSessionRow>, val older: List<FlatSessionRow>)

internal fun sessionRows(index: List<SessionSummary>, attention: List<ChatAttention>, fallback: (ChatAttention) -> SessionSummary): List<SessionSummary> {
    val seen = HashSet<String>()
    return buildList {
        for (row in index) if (seen.add(sessionRecordKey(row.file.absolutePath))) add(row)
        for (chat in attention) if (!chat.agent && chat.sessionFile.isNotBlank() && seen.add(chat.id)) add(fallback(chat))
    }
}

/** Only actively running rows leave chronological Recent. */
internal fun sessionsNow(rows: List<FlatSessionRow>, running: (SessionSummary) -> Boolean, now: Long, fold: Boolean): SessionsNow {
    val (working, still) = rows.partition { running(it.summary) }
    val (older, recent) = still.partition { fold && now - it.summary.lastActivityAt > OLDER_AFTER_MS }
    // Nothing else to show: then the old ones are what there is.
    return if (recent.isEmpty() && working.isEmpty()) SessionsNow(emptyList(), older, emptyList()) else SessionsNow(working, recent, older)
}

/** What a filter goes by: a project with its worktrees, or Scratch. */
internal fun projectKeyOf(group: SessionGroup): String = if (group.scratch) "scratch" else repoRootOf(group.cwd)

/** One group for each project that has chats: that of the open chat first, then by their last chat. */
internal fun sessionProjects(groups: List<SessionGroup>): List<SessionGroup> = groups.filter { it.cwd.isNotEmpty() || it.scratch }.groupBy(::projectKeyOf)
    .mapNotNull { (key, same) ->
        val last = same.maxOf { g -> g.rows.maxOfOrNull { it.lastActivityAt } ?: 0L }
        if (last == 0L && same.none { it.current }) null
        else Triple(same.firstOrNull { it.cwd == key } ?: same.first(), same.any { it.current }, last)
    }.sortedWith(compareByDescending<Triple<SessionGroup, Boolean, Long>> { it.second }.thenByDescending { it.third }).map { it.first }

/** A project to choose, for Sessions and for Changes. [key]: [projectKeyOf]. [name]: what Changes calls it. */
internal data class ProjectChoice(val key: String, val label: String, val name: String)

/** The projects with sessions, then those that only have changes. The Mac's workspace `repo:<name>` joins folder and name. */
internal fun projectChoices(projects: List<SessionGroup>, changed: List<String>, index: StudioWorkspaceIndex?): List<ProjectChoice> {
    val own = projects.map { p ->
        val key = projectKeyOf(p)
        ProjectChoice(key, p.label, index?.workspaceFor(key)?.takeIf { it.startsWith(REPO) }?.removePrefix(REPO) ?: p.label)
    }
    val names = own.mapTo(HashSet()) { it.name }
    return (own + changed.filterNot { it in names }.map { ProjectChoice(index?.pathFor(REPO + it)?.let(WorkspaceChoice::canonicalSessionCwd) ?: (REPO + it), it, it) }).distinctBy { it.key }
}
private const val REPO = "repo:"

/** The groups of one project, or all of them. */
internal fun visibleSessionGroups(groups: List<SessionGroup>, project: String?): List<SessionGroup> =
    if (project == null) groups else groups.filter { projectKeyOf(it) == project }

/** Where a chat can start from the list. Scratch is there also when a filter leaves none of its chats (openspec start-bar-scratch). */
internal fun startPlaces(projects: List<SessionGroup>, groups: List<SessionGroup>, picked: SessionGroup?, index: StudioWorkspaceIndex?): List<SessionGroup> =
    (projects + groups + listOfNotNull(picked) + withStudioWorkspaces(emptyList(), index, withEmptyScratch = true)).distinctBy(::projectKeyOf).filterNot { it.scratch && app.pi.studio.research.ResearchStore.offered }

/** What the owner picked in the bar, else the project he filtered the list to, else Scratch. Without a Mac there is no Scratch: then the open chat's project. */
internal fun startPlace(places: List<SessionGroup>, picked: SessionGroup?, filter: String?): SessionGroup? =
    picked ?: places.firstOrNull { projectKeyOf(it) == filter } ?: places.firstOrNull { it.scratch } ?: places.firstOrNull { it.current } ?: places.firstOrNull()

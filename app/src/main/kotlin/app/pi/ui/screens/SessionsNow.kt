package app.pi.ui.screens

import app.pi.session.SessionSummary

// The list by what is happening, and its projects (openspec app-tabs D6).

/** Chats that nobody touched for this long are behind one line. */
internal const val OLDER_AFTER_MS = 7 * 86_400_000L

/** The flat list in its parts, each newest first. */
internal data class SessionsNow(val working: List<FlatSessionRow>, val recent: List<FlatSessionRow>, val older: List<FlatSessionRow>)

/** [elsewhere]: rows that already stand above, in the section that asks for the owner. [fold]: old ones get their own part. */
internal fun sessionsNow(rows: List<FlatSessionRow>, elsewhere: Set<String>, running: (SessionSummary) -> Boolean, now: Long, fold: Boolean): SessionsNow {
    val here = rows.filterNot { it.summary.file.absolutePath in elsewhere }
    val (working, still) = here.partition { running(it.summary) }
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

/** The groups of one project, or all of them. */
internal fun visibleSessionGroups(groups: List<SessionGroup>, project: String?): List<SessionGroup> =
    if (project == null) groups else groups.filter { projectKeyOf(it) == project }

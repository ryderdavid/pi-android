package app.pi.ui.screens

import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.remote.Workspace
import app.pi.session.SessionSummary
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.StudioWorkspaceIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The drawer's project groups on the computer (openspec list-all-studio-projects-in-sessions 2.3, 5.1, 5.2;
 * sessions-drawer-folder-layout D1–D3).
 */
class SessionGroupsTest {
    private val code = "/Users/r/Code"
    private val scratchCwd = "$code/HomeAgentic/PiChat"
    private val legacyKnowledgeCwd = "/Users/r/.pi/knowledge"

    private fun row(cwd: String, name: String, lastActivity: Long, dir: String = "sessions", isCurrent: Boolean = false) = SessionSummary(
        file = File("/refs/$dir/$name.jsonl"), id = name, cwd = cwd, cwdShort = cwd, pathShort = name,
        startedAt = 0, lastActivityAt = lastActivity, name = name, firstMessage = "", messageCount = 1, parentSession = null,
        isCurrent = isCurrent,
    )

    private val rows = listOf(
        row("$code/pi-android", "branch question", 500),
        row("$code/pi-android", "drawer", 100),
        row("$code/thought-catalog", "tokens audit", 300),
        row("$code/BubbleKeyboard", "key spacing", 400),
        row("$code/BubbleKeyboard", "haptics", 50),
        row("$code/old-experiment", "prototype sync", 10),
    )
    private val scratchRows = listOf(
        row(scratchCwd, "scratch idea", 600, dir = "knowledge-sessions"),
        row(legacyKnowledgeCwd, "old knowledge", 250, dir = "knowledge-sessions"),
    )
    private val projects = listOf(
        Workspace("repo:pi-android", "pi-android", "$code/pi-android"),
        Workspace("repo:thought-catalog", "thought-catalog", "$code/thought-catalog"),
        Workspace("repo:BubbleKeyboard", "BubbleKeyboard", "$code/BubbleKeyboard"),
    )
    private val index = StudioWorkspaceIndex(projects)
    private val scratchIndex = StudioWorkspaceIndex(listOf(Workspace(SCRATCH_WORKSPACE, "Scratch", scratchCwd)) + projects)

    private fun groups(rows: List<SessionSummary> = this.rows, searching: Boolean = false) = withStudioWorkspaces(
        buildSessionGroups(rows, listOf("$code/pi-android"), "/guest/projects", emptyMap(), activeFile = null, withEmptyCurrent = !searching),
        index,
    )

    /** The drawer as SessionsScreen builds it on Studio once Scratch is pinned. */
    private fun studioGroups(
        rows: List<SessionSummary>,
        current: String = "$code/pi-android",
        idx: StudioWorkspaceIndex = scratchIndex,
        sort: ProjectGroupSort = ProjectGroupSort.Recent,
        searching: Boolean = false,
    ) = withStudioWorkspaces(
        buildSessionGroups(rows, listOf(current), "/guest/projects", emptyMap(), activeFile = null, withEmptyCurrent = !searching, projectSort = sort),
        idx,
        projectSort = sort,
        withEmptyScratch = !searching,
        currentIsScratch = current == scratchCwd,
    )

    /** openspec standard-session-storage D3: a moved Scratch chat lies in `sessions/--<folder>--/`. */
    @Test fun recentCodingIgnoresFolderOrderAndDuplicatesAndSkipsResearchAndUnavailableProjects() {
        val chats = (1..7).map { row("/reader", "chat-$it", it.toLong()) }
        val groups = listOf(
            SessionGroup("/reader", "reader", chats + chats.last(), true),
            SessionGroup("/other", "other", listOf(row("/other", "other", 8)), false),
            SessionGroup("/gone", "gone", listOf(row("/gone", "gone", 9)), false, available = false),
            SessionGroup("/scratch", "scratch", listOf(row("/scratch", "research", 10)), false, scratch = true),
        )
        assertEquals(listOf(8L, 7L, 6L, 5L, 4L), recentCodingRows(groups, true).map { it.summary.lastActivityAt })
        assertEquals("scratch", recentCodingRows(groups, false).first().group.label)
        assertTrue(recentCodingRows(emptyList(), false).isEmpty())
    }

    @Test fun scratchChatsInStandardFoldersStayInScratch() {
        val idx = StudioWorkspaceIndex(
            listOf(Workspace(SCRATCH_WORKSPACE, "Scratch", scratchCwd, aliases = listOf(legacyKnowledgeCwd))) + projects,
        )
        val moved = listOf(
            row(scratchCwd, "scratch idea", 600, dir = "sessions/--Users-r-Code-HomeAgentic-PiChat--"),
            row(legacyKnowledgeCwd, "old knowledge", 250, dir = "sessions/--Users-r-.pi-knowledge--"),
            row(scratchCwd, "not moved yet", 200, dir = "knowledge-sessions"),
        )
        for (current in listOf("$code/pi-android", scratchCwd)) {
            val groups = withStudioWorkspaces(
                buildSessionGroups(rows + moved, listOf(current), "/guest/projects", emptyMap(), null, true, studioIndex = idx),
                idx, withEmptyScratch = true, currentIsScratch = current == scratchCwd,
            )
            val scratch = groups.single { it.scratch }
            assertEquals(moved.map { it.name }.toSet(), scratch.rows.map { it.name }.toSet())
            assertEquals(moved.size, scratch.rows.size)
            assertEquals(rows.size, groups.filter { !it.scratch }.sumOf { it.rows.size })
        }
        // Tapping one opens it in Scratch.
        for (row in moved.take(2)) assertEquals(SCRATCH_WORKSPACE, idx.workspaceFor(row.cwd))
    }

    @Test fun movedProjectHistorySharesTheCurrentFolderGroup() {
        val current = "$code/pi-android"
        val moved = StudioWorkspaceIndex(listOf(projects.first().copy(aliases = listOf("/old/pi-android"))))
        val rows = listOf(row("/old/pi-android", "before", 50), row(current, "after", 100))
        val group = buildSessionGroups(rows, listOf(current), "/guest/projects", emptyMap(), null, true, studioIndex = moved).single()
        assertEquals(current, group.cwd)
        assertTrue(group.current)
        assertEquals(rows, group.rows)
    }

    @Test fun everyProjectIsAGroupCurrentFirstThenByRecentActivity() {
        val g = groups()
        assertEquals(listOf("pi-android", "BubbleKeyboard", "thought-catalog", "old-experiment"), g.map { it.label })
        assertTrue(g.first().current)
        assertEquals(listOf(2, 2, 1, 1), g.map { it.rows.size })
        assertEquals(6, g.sumOf { it.rows.size })
    }

    @Test fun aFolderThatIsNoLongerAWorkspaceIsUnavailable() {
        val g = groups().associateBy { it.label }
        assertFalse(g.getValue("old-experiment").available)
        assertTrue(listOf("pi-android", "thought-catalog", "BubbleKeyboard").all { g.getValue(it).available })
    }

    @Test fun everyAvailableGroupCarriesItsWorkspaceId() {
        val g = studioGroups(rows + scratchRows).associateBy { it.label }
        assertEquals(SCRATCH_WORKSPACE, g.getValue("Scratch").workspaceId)
        assertEquals("repo:pi-android", g.getValue("pi-android").workspaceId)
        assertEquals("repo:thought-catalog", g.getValue("thought-catalog").workspaceId)
        assertEquals("repo:BubbleKeyboard", g.getValue("BubbleKeyboard").workspaceId)
        assertNull(g.getValue("old-experiment").workspaceId)
        assertTrue(g.values.filter { it.available }.all { it.workspaceId != null })
    }

    @Test fun withoutTheWorkspaceListGroupsShowAsListed() {
        val g = withStudioWorkspaces(buildSessionGroups(rows, listOf("$code/pi-android"), "/guest/projects", emptyMap(), null, true), null)
        assertTrue(g.all { it.available })
        assertTrue(g.none { it.scratch })
        assertEquals(4, g.size)
    }

    @Test fun oneProjectIsShown() {
        val g = groups()
        assertEquals(listOf("pi-android"), visibleSessionGroups(g, "$code/pi-android").map { it.label })
        assertEquals(g, visibleSessionGroups(g, null))
        val inScratch = studioGroups(rows + scratchRows, current = scratchCwd)
        assertEquals(listOf("Scratch"), visibleSessionGroups(inScratch, "scratch").map { it.label })
    }

    /** openspec app-tabs D6: the filters above the list. */
    @Test fun theProjectOfTheOpenChatIsFirstAndAWorktreeHasNoFilterOfItsOwn() {
        val g = studioGroups(rows + scratchRows + row("$code/pi-android/.worktrees/x", "worktree task", 1))
        val filters = sessionProjects(g)
        assertEquals("pi-android", filters.first().label)
        assertEquals(filters.size, filters.map(::projectKeyOf).toSet().size)
        assertTrue(filters.any { it.scratch } && filters.none { "/.worktrees/" in it.cwd })
        val last = filters.drop(1).map { p -> g.filter { projectKeyOf(it) == projectKeyOf(p) }.maxOf { x -> x.rows.maxOf { it.lastActivityAt } } }
        assertEquals("then by their last chat", last.sortedDescending(), last)
    }

    /** openspec start-bar-scratch. */
    @Test fun aChatFromTheListStartsInScratchUnlessAProjectIsChosen() {
        val g = studioGroups(rows + scratchRows)
        val places = startPlaces(sessionProjects(g), g, null, scratchIndex)
        val keyboard = g.single { it.label == "BubbleKeyboard" }
        assertEquals("another project's chat is open", "Scratch", startPlace(places, null, null)?.label)
        assertEquals("the filter", "thought-catalog", startPlace(places, null, "$code/thought-catalog")?.label)
        assertEquals("picked in the bar", "BubbleKeyboard", startPlace(places, keyboard, "$code/thought-catalog")?.label)
        // Named only, and no chat of Scratch has a name.
        val named = studioGroups(rows, searching = true)
        assertTrue(named.none { it.scratch })
        assertEquals(SCRATCH_WORKSPACE, startPlace(startPlaces(sessionProjects(named), named, null, scratchIndex), null, null)?.workspaceId)
        val phone = buildSessionGroups(rows, listOf("$code/pi-android"), "/guest/projects", emptyMap(), null, true)
        assertEquals("without a Mac", "pi-android", startPlace(startPlaces(sessionProjects(phone), phone, null, null), null, null)?.label)
    }

    @Test fun theListGoesByWhatIsHappening() {
        val day = 86_400_000L; val now = 100 * day
        val at = listOf("a" to 0L, "b" to 2L, "c" to 9L, "d" to 30L).map { (n, days) -> row("$code/p", n, 0).copy(file = java.io.File("/s/$n.jsonl"), lastActivityAt = now - days * day) }
        val flat = at.map { FlatSessionRow(it, SessionGroup("$code/p", "p", at, current = true)) }
        fun names(l: List<FlatSessionRow>) = l.map { it.summary.file.nameWithoutExtension }
        val all = sessionsNow(flat, elsewhere = setOf("/s/b.jsonl"), running = { it.file.name == "c.jsonl" }, now = now, fold = true)
        assertEquals(listOf(listOf("c"), listOf("a"), listOf("d")), listOf(names(all.working), names(all.recent), names(all.older)))
        assertEquals("a project shows its old ones too", listOf("a", "b", "c", "d"), names(sessionsNow(flat, emptySet(), { false }, now, fold = false).recent))
        assertEquals("never only a line", listOf("d"), names(sessionsNow(flat.takeLast(1), emptySet(), { false }, now, fold = true).recent))
    }

    @Test fun worktreesOfCurrentRepoStayAdjacentAndVisibleInCurrentProjectFilter() {
        val worktreeCwd = "$code/pi-android/.worktrees/working-strip-fill-wash-progress"
        val withWorktree = rows + row(worktreeCwd, "worktree task", 200)
        val idx = StudioWorkspaceIndex(projects + Workspace(
            "worktree:pi-android:working-strip-fill-wash-progress", "pi-android / working-strip-fill-wash-progress", worktreeCwd,
        ))
        val g = withStudioWorkspaces(
            buildSessionGroups(withWorktree, listOf("$code/pi-android"), "/guest/projects", emptyMap(), activeFile = null, withEmptyCurrent = true),
            idx,
        )
        assertEquals(
            listOf("pi-android", "pi-android / working-strip-fill-wash-progress", "BubbleKeyboard", "thought-catalog", "old-experiment"),
            g.map { it.label },
        )
        assertEquals(
            listOf("pi-android", "pi-android / working-strip-fill-wash-progress"),
            visibleSessionGroups(g, "$code/pi-android").map { it.label },
        )
    }

    @Test fun scratchIsPinnedFirstAndCurrentProjectWithWorktreesSitsDirectlyBelow() {
        val worktreeCwd = "$code/pi-android/.worktrees/feature"
        val idx = StudioWorkspaceIndex(listOf(Workspace(SCRATCH_WORKSPACE, "Scratch", scratchCwd)) + projects +
            Workspace("worktree:pi-android:feature", "pi-android / feature", worktreeCwd))
        // The worktree is the oldest row of all, yet it stays beside its repository.
        val g = studioGroups(rows + scratchRows + row(worktreeCwd, "worktree task", 1), idx = idx)
        assertEquals(
            listOf("Scratch", "pi-android", "pi-android / feature", "BubbleKeyboard", "thought-catalog", "old-experiment"),
            g.map { it.label },
        )
        assertTrue(g[0].scratch && !g[0].current)
        assertTrue(g[1].current && !g[1].scratch)
    }

    @Test fun scratchStaysFirstEvenWhenItIsTheLeastRecent() {
        val g = studioGroups(rows + row(scratchCwd, "ancient note", 1, dir = "knowledge-sessions"))
        assertEquals(listOf("Scratch", "pi-android", "BubbleKeyboard", "thought-catalog", "old-experiment"), g.map { it.label })
    }

    @Test fun inScratchScratchIsFirstAndCurrentAndOtherProjectsFollow() {
        val g = studioGroups(rows + scratchRows, current = scratchCwd)
        assertEquals(listOf("Scratch", "pi-android", "BubbleKeyboard", "thought-catalog", "old-experiment"), g.map { it.label })
        assertTrue(g.first().scratch && g.first().current)
        assertEquals(1, g.count { it.current })
    }

    @Test fun anEmptyScratchIsStillPinnedFirst() {
        val g = studioGroups(rows)
        val scratch = g.first()
        assertTrue(scratch.scratch)
        assertTrue(scratch.rows.isEmpty())
        assertTrue(scratch.available)
        assertFalse(scratch.current)
        assertEquals(scratchCwd, scratch.cwd)
        assertEquals(SCRATCH_WORKSPACE, scratch.workspaceId)
        assertEquals("pi-android", g[1].label)
    }

    @Test fun anEmptyScratchThatIsCurrentIsOneGroupNotTwo() {
        val g = studioGroups(rows, current = scratchCwd)
        assertEquals(1, g.count { it.scratch })
        assertEquals(1, g.count { it.current })
        assertTrue(g.first().scratch && g.first().current && g.first().rows.isEmpty())
    }

    @Test fun noScratchGroupWithoutAScratchWorkspaceOrRows() {
        val g = studioGroups(rows, idx = index)
        assertTrue(g.none { it.scratch })
        assertEquals("pi-android", g.first().label)
    }

    @Test fun legacyKnowledgeRowsJoinTheSinglePinnedScratchGroup() {
        val combined = rows + scratchRows
        for (current in listOf(scratchCwd, "$code/pi-android")) {
            val g = studioGroups(combined, current = current)
            assertEquals(1, g.count { it.scratch })
            assertFalse("no separate knowledge header", g.any { it.label == "knowledge" })
            val scratch = g.first()
            assertEquals("Scratch", scratch.label)
            assertEquals(scratchCwd, scratch.cwd)
            assertEquals(listOf("scratch idea", "old knowledge"), scratch.rows.map { it.name })
            assertEquals(combined.size, g.sumOf { it.rows.size })
        }
    }

    @Test fun legacyKnowledgeRowsConsolidateEvenBeforeAScratchWorkspaceIsConfigured() {
        val g = studioGroups(rows + scratchRows.drop(1), idx = index)
        val scratch = g.first()
        assertTrue(scratch.scratch && scratch.available)
        assertEquals(legacyKnowledgeCwd, scratch.cwd)
        assertEquals(SCRATCH_WORKSPACE, scratch.workspaceId)
        assertEquals(listOf("old knowledge"), scratch.rows.map { it.name })
    }

    @Test fun scratchAndLegacyKnowledgeAndProjectsAllAppearTogetherFromEitherWorkspace() {
        val combined = rows + scratchRows
        // Default (pre-pia-eip.2) call shape: Scratch still consolidates and pins first.
        val fromScratch = withStudioWorkspaces(
            buildSessionGroups(combined, listOf(scratchCwd), "/guest/projects", emptyMap(), activeFile = null, withEmptyCurrent = true),
            scratchIndex,
        )
        assertEquals(listOf("Scratch", "pi-android", "BubbleKeyboard", "thought-catalog", "old-experiment"), fromScratch.map { it.label })
        assertTrue(fromScratch.first().current)
        val scratchMap = fromScratch.associateBy { it.label }
        assertTrue(scratchMap.getValue("Scratch").available)
        assertTrue(scratchMap.getValue("pi-android").available)
        assertFalse(scratchMap.getValue("old-experiment").available)

        val fromProject = withStudioWorkspaces(
            buildSessionGroups(combined, listOf("$code/pi-android"), "/guest/projects", emptyMap(), activeFile = null, withEmptyCurrent = true),
            scratchIndex,
        )
        assertEquals(listOf("Scratch", "pi-android", "BubbleKeyboard", "thought-catalog", "old-experiment"), fromProject.map { it.label })
        assertFalse(fromProject.first().current)
        assertTrue(fromProject[1].current)
        assertTrue(fromProject.first().available)
        assertFalse(fromProject.associateBy { it.label }.getValue("old-experiment").available)
    }

    @Test fun recentAndAlphabeticalSortOnlyTheProjectsBelowScratchAndCurrent() {
        val combined = rows + scratchRows + row("$code/Zeta", "zeta", 900) + row("$code/alpha", "alpha", 5)
        val recent = studioGroups(combined, sort = ProjectGroupSort.Recent)
        assertEquals(
            listOf("Scratch", "pi-android", "Zeta", "BubbleKeyboard", "thought-catalog", "old-experiment", "alpha"),
            recent.map { it.label },
        )
        val az = studioGroups(combined, sort = ProjectGroupSort.Alphabetical)
        assertEquals(
            listOf("Scratch", "pi-android", "alpha", "BubbleKeyboard", "old-experiment", "thought-catalog", "Zeta"),
            az.map { it.label },
        )
    }

    @Test fun alphabeticalSortWhileInScratchKeepsScratchFirst() {
        val g = studioGroups(rows + scratchRows, current = scratchCwd, sort = ProjectGroupSort.Alphabetical)
        assertEquals(listOf("Scratch", "BubbleKeyboard", "old-experiment", "pi-android", "thought-catalog"), g.map { it.label })
    }

    @Test fun recentTiesBreakByLabel() {
        val g = sortSessionGroups(
            listOf(
                SessionGroup("/b", "beta", listOf(row("/b", "b", 100)), current = false),
                SessionGroup("/a", "Alpha", listOf(row("/a", "a", 100)), current = false),
                SessionGroup("/c", "gamma", listOf(row("/c", "c", 200)), current = false),
            ),
            ProjectGroupSort.Recent,
        )
        assertEquals(listOf("gamma", "Alpha", "beta"), g.map { it.label })
    }

    @Test fun searchResultsStayUnderTheirProjects() {
        // The host filters by query (and by Named); the drawer groups whatever comes back.
        val hits = rows.filter { it.name in setOf("tokens audit", "haptics", "prototype sync") }
        val g = groups(hits, searching = true)
        assertEquals(setOf("thought-catalog", "BubbleKeyboard", "old-experiment"), g.map { it.label }.toSet())
        assertFalse("no empty Current group while searching", g.any { it.current && it.rows.isEmpty() })
        assertEquals(hits.size, g.sumOf { it.rows.size })
    }

    @Test fun searchingSynthesizesNeitherAnEmptyScratchNorAnEmptyCurrent() {
        val hits = rows.filter { it.name in setOf("tokens audit", "haptics") }
        for (current in listOf("$code/pi-android", scratchCwd)) {
            val g = studioGroups(hits, current = current, searching = true)
            assertTrue(g.none { it.scratch })
            assertTrue(g.none { it.rows.isEmpty() })
            assertEquals(listOf("thought-catalog", "BubbleKeyboard"), g.map { it.label })
        }
    }

    @Test fun searchHitsInScratchStillGroupUnderPinnedScratch() {
        val hits = rows.filter { it.name == "tokens audit" } + scratchRows.drop(1)
        val g = studioGroups(hits, searching = true)
        assertEquals(listOf("Scratch", "thought-catalog"), g.map { it.label })
        assertEquals(listOf("old knowledge"), g.first().rows.map { it.name })
    }

    @Test fun anEmptyCurrentProjectStillShowsItsGroup() {
        val g = groups(rows.filterNot { it.cwd.endsWith("pi-android") })
        assertTrue(g.first().current && g.first().rows.isEmpty())
        val pinned = studioGroups(rows.filterNot { it.cwd.endsWith("pi-android") })
        assertTrue(pinned[0].scratch)
        assertTrue(pinned[1].current && pinned[1].rows.isEmpty())
    }

    @Test fun scratchIsFoldedUnlessCurrentOrUnfolded() {
        val scratch = SessionGroup(scratchCwd, "Scratch", emptyList(), current = false, scratch = true)
        assertTrue(isGroupCollapsed(scratch, emptySet(), scratchExpanded = false))
        assertFalse(isGroupCollapsed(scratch, emptySet(), scratchExpanded = true))
        assertFalse(isGroupCollapsed(scratch.copy(current = true), emptySet(), scratchExpanded = false))
        // The cwd set does not fold Scratch; only scratchExpanded and current do.
        assertTrue(isGroupCollapsed(scratch, setOf(), scratchExpanded = false))
        assertFalse(isGroupCollapsed(scratch, setOf(scratchCwd), scratchExpanded = true))
    }

    @Test fun otherGroupsFollowTheCollapsedSet() {
        val project = SessionGroup("$code/BubbleKeyboard", "BubbleKeyboard", emptyList(), current = false)
        assertFalse(isGroupCollapsed(project, emptySet(), scratchExpanded = true))
        assertTrue(isGroupCollapsed(project, setOf(project.cwd), scratchExpanded = false))
        val current = project.copy(current = true)
        assertFalse(isGroupCollapsed(current, emptySet(), scratchExpanded = false))
        assertTrue(isGroupCollapsed(current, setOf(current.cwd), scratchExpanded = false))
        assertEquals(setOf(project.cwd), toggledCollapsedSet(project, emptySet()))
        assertEquals(emptySet<String>(), toggledCollapsedSet(project, setOf(project.cwd)))
    }

    @Test fun foldAndSortStateLiveOutsideTheScreen() {
        val scratch = SessionGroup(scratchCwd, "Scratch", emptyList(), current = false, scratch = true)
        val project = SessionGroup("$code/BubbleKeyboard", "BubbleKeyboard", emptyList(), current = false)
        try {
            SessionGroupCollapse.collapsed = setOf("$code/BubbleKeyboard")
            // The drawer reads this object again each time it opens.
            assertEquals(setOf("$code/BubbleKeyboard"), SessionGroupCollapse.collapsed)
            assertTrue(SessionGroupCollapse.isCollapsed(project))
            SessionGroupCollapse.toggle(project)
            assertFalse(SessionGroupCollapse.isCollapsed(project))

            assertFalse(SessionGroupCollapse.scratchExpanded)
            assertTrue(SessionGroupCollapse.isCollapsed(scratch))
            SessionGroupCollapse.toggle(scratch)
            assertFalse(SessionGroupCollapse.isCollapsed(scratch))
            assertEquals(emptySet<String>(), SessionGroupCollapse.collapsed)
            SessionGroupCollapse.toggle(scratch)
            assertTrue(SessionGroupCollapse.isCollapsed(scratch))

            assertEquals(ProjectGroupSort.Recent, SessionGroupCollapse.projectSort)
            SessionGroupCollapse.projectSort = ProjectGroupSort.Alphabetical
            assertEquals(ProjectGroupSort.Alphabetical, SessionGroupCollapse.projectSort)
        } finally {
            SessionGroupCollapse.collapsed = emptySet()
            SessionGroupCollapse.scratchExpanded = false
            SessionGroupCollapse.projectSort = ProjectGroupSort.Recent
        }
    }

    /** openspec fold-needs-attention: the latest, also when something older is more urgent. */
    @Test fun `the folded attention section names the latest chat`() {
        fun row(id: String, kind: AttentionKind, at: Long) = ChatAttention(id, kind, at, id, "", "repo:x", "/s/$id.jsonl").let { AttentionRow(it, it.row(), null) }
        assertEquals("new", latestAttention(listOf(row("asks", AttentionKind.Question, 1), row("new", AttentionKind.Done, 9), row("old", AttentionKind.Done, 2)))?.chat?.id)
        assertEquals(null, latestAttention(emptyList()))
    }
}

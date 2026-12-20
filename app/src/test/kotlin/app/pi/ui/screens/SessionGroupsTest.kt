package app.pi.ui.screens

import app.pi.remote.Workspace
import app.pi.session.SessionSummary
import app.pi.studio.StudioWorkspaceIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The drawer's project groups on the computer (openspec list-all-studio-projects-in-sessions 2.3, 5.1, 5.2). */
class SessionGroupsTest {
    private val code = "/Users/r/Code"
    private fun row(cwd: String, name: String, lastActivity: Long, dir: String = "sessions") = SessionSummary(
        file = File("/refs/$dir/$name.jsonl"), id = name, cwd = cwd, cwdShort = cwd, pathShort = name,
        startedAt = 0, lastActivityAt = lastActivity, name = name, firstMessage = "", messageCount = 1, parentSession = null,
    )

    private val rows = listOf(
        row("$code/pi-android", "branch question", 500),
        row("$code/pi-android", "drawer", 100),
        row("$code/thought-catalog", "tokens audit", 300),
        row("$code/BubbleKeyboard", "key spacing", 400),
        row("$code/BubbleKeyboard", "haptics", 50),
        row("$code/old-experiment", "prototype sync", 10),
    )
    private val index = StudioWorkspaceIndex(listOf(
        Workspace("repo:pi-android", "pi-android", "$code/pi-android"),
        Workspace("repo:thought-catalog", "thought-catalog", "$code/thought-catalog"),
        Workspace("repo:BubbleKeyboard", "BubbleKeyboard", "$code/BubbleKeyboard"),
    ))

    private fun groups(rows: List<SessionSummary> = this.rows, searching: Boolean = false) = withStudioWorkspaces(
        buildSessionGroups(rows, listOf("$code/pi-android"), "/guest/projects", emptyMap(), activeFile = null, withEmptyCurrent = !searching),
        index,
    )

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

    @Test fun withoutTheWorkspaceListGroupsShowAsListed() {
        val g = withStudioWorkspaces(buildSessionGroups(rows, listOf("$code/pi-android"), "/guest/projects", emptyMap(), null, true), null)
        assertTrue(g.all { it.available })
        assertEquals(4, g.size)
    }

    @Test fun currentProjectFilter() {
        val g = groups()
        assertEquals(listOf("pi-android"), visibleSessionGroups(g, currentProjectOnly = true).map { it.label })
        assertEquals(g, visibleSessionGroups(g, currentProjectOnly = false))
    }

    @Test fun worktreesOfCurrentRepoStayAdjacentAndVisibleInCurrentProjectFilter() {
        val worktreeCwd = "$code/pi-android/.worktrees/working-strip-fill-wash-progress"
        val withWorktree = rows + row(worktreeCwd, "worktree task", 200)
        val idx = StudioWorkspaceIndex(listOf(
            Workspace("repo:pi-android", "pi-android", "$code/pi-android"),
            Workspace("repo:thought-catalog", "thought-catalog", "$code/thought-catalog"),
            Workspace("repo:BubbleKeyboard", "BubbleKeyboard", "$code/BubbleKeyboard"),
            Workspace("worktree:pi-android:working-strip-fill-wash-progress", "pi-android / working-strip-fill-wash-progress", worktreeCwd),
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
            visibleSessionGroups(g, currentProjectOnly = true).map { it.label },
        )
    }

    @Test fun scratchAndLegacyKnowledgeAndProjectsAllAppearTogetherFromEitherWorkspace() {
        val scratchCwd = "$code/HomeAgentic/PiChat"
        val legacyKnowledgeCwd = "/Users/r/.pi/knowledge"
        val combined = rows +
            row(scratchCwd, "scratch idea", 600, dir = "knowledge-sessions") +
            row(legacyKnowledgeCwd, "old knowledge", 250, dir = "knowledge-sessions")
        val idx = StudioWorkspaceIndex(listOf(
            Workspace(app.pi.studio.SCRATCH_WORKSPACE, "Scratch", scratchCwd),
            Workspace("repo:pi-android", "pi-android", "$code/pi-android"),
            Workspace("repo:thought-catalog", "thought-catalog", "$code/thought-catalog"),
            Workspace("repo:BubbleKeyboard", "BubbleKeyboard", "$code/BubbleKeyboard"),
        ))

        // Opened from Scratch: Scratch is Current first, every available project + legacy knowledge is available, old-experiment is unavailable.
        val fromScratch = withStudioWorkspaces(
            buildSessionGroups(combined, listOf(scratchCwd), "/guest/projects", emptyMap(), activeFile = null, withEmptyCurrent = true),
            idx,
        )
        assertEquals(listOf("Scratch", "pi-android", "BubbleKeyboard", "thought-catalog", "knowledge", "old-experiment"), fromScratch.map { it.label })
        assertTrue(fromScratch.first().current)
        val scratchMap = fromScratch.associateBy { it.label }
        assertTrue(scratchMap.getValue("Scratch").available)
        assertTrue(scratchMap.getValue("pi-android").available)
        assertTrue(scratchMap.getValue("knowledge").available)
        assertFalse(scratchMap.getValue("old-experiment").available)

        // Opened from pi-android: pi-android is Current first, Scratch & legacy knowledge remain available.
        val fromProject = withStudioWorkspaces(
            buildSessionGroups(combined, listOf("$code/pi-android"), "/guest/projects", emptyMap(), activeFile = null, withEmptyCurrent = true),
            idx,
        )
        assertEquals(listOf("pi-android", "Scratch", "BubbleKeyboard", "thought-catalog", "knowledge", "old-experiment"), fromProject.map { it.label })
        assertTrue(fromProject.first().current)
        val projectMap = fromProject.associateBy { it.label }
        assertTrue(projectMap.getValue("Scratch").available)
        assertTrue(projectMap.getValue("knowledge").available)
        assertFalse(projectMap.getValue("old-experiment").available)
    }

    @Test fun searchResultsStayUnderTheirProjects() {
        // The host filters by query (and by Named); the drawer groups whatever comes back.
        val hits = rows.filter { it.name in setOf("tokens audit", "haptics", "prototype sync") }
        val g = groups(hits, searching = true)
        assertEquals(setOf("thought-catalog", "BubbleKeyboard", "old-experiment"), g.map { it.label }.toSet())
        assertFalse("no empty Current group while searching", g.any { it.current && it.rows.isEmpty() })
        assertEquals(hits.size, g.sumOf { it.rows.size })
    }

    @Test fun anEmptyCurrentProjectStillShowsItsGroup() {
        val g = groups(rows.filterNot { it.cwd.endsWith("pi-android") })
        assertTrue(g.first().current && g.first().rows.isEmpty())
    }

    @Test fun foldedGroupsLiveOutsideTheScreen() {
        SessionGroupCollapse.collapsed = setOf("$code/BubbleKeyboard")
        // The drawer reads this object again each time it opens.
        assertEquals(setOf("$code/BubbleKeyboard"), SessionGroupCollapse.collapsed)
        SessionGroupCollapse.collapsed = emptySet()
    }
}

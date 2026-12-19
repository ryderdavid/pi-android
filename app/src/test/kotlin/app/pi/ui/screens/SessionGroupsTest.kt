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
    private fun row(cwd: String, name: String, lastActivity: Long) = SessionSummary(
        file = File("/refs/$name.jsonl"), id = name, cwd = cwd, cwdShort = cwd, pathShort = name,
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
        index, scratchEngine = false,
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
        val g = withStudioWorkspaces(buildSessionGroups(rows, listOf("$code/pi-android"), "/guest/projects", emptyMap(), null, true), null, false)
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
            idx, scratchEngine = false,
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

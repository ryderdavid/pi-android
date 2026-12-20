package app.pi.ui.screens

import app.pi.i18n.PiLocale
import app.pi.session.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Drawer archive UI decisions (openspec sessions-archive-and-chat-pin tasks 2.1–2.4): project
 * sheet options, session sheet archive slot, the bottom Archived row, search badges and fork-tree
 * relinking. Test names follow the spec scenarios they prove.
 */
class SessionsArchiveUiTest {
    private val code = "/Users/r/Code"
    private val now = 1_000L * ARCHIVE_DAY_MS

    private fun row(
        cwd: String,
        id: String,
        lastActivity: Long = now,
        name: String? = null,
        isCurrent: Boolean = false,
        depth: Int = 0,
        isLast: Boolean = true,
        ancestorContinues: List<Boolean> = emptyList(),
    ) = SessionSummary(
        file = File("/s/${cwd.substringAfterLast('/')}/$id.jsonl"), id = id, cwd = cwd, cwdShort = cwd, pathShort = id,
        startedAt = 0, lastActivityAt = lastActivity, name = name, firstMessage = "first $id", messageCount = 3,
        parentSession = null, isCurrent = isCurrent, depth = depth, isLast = isLast, ancestorContinues = ancestorContinues,
    )

    private fun key(r: SessionSummary) = r.file.absolutePath

    private fun group(cwd: String, rows: List<SessionSummary>, current: Boolean = false, scratch: Boolean = false) =
        SessionGroup(cwd = cwd, label = cwd.substringAfterLast('/'), rows = rows, current = current, scratch = scratch)

    private fun inputs(
        projects: Set<String> = emptySet(),
        sessions: Set<String> = emptySet(),
        pinned: Set<String> = emptySet(),
        days: Int = AUTO_ARCHIVE_OFF,
    ) = SessionArchiveInputs(
        archivedProjectCwds = projects,
        archivedSessionKeys = sessions,
        pinnedKeys = pinned,
        autoArchiveDays = days,
        nowMs = now,
    )

    private val scratch = group("$code/HomeAgentic/PiChat", listOf(row("$code/HomeAgentic/PiChat", "idea")), scratch = true)
    private val app = group("$code/pi-android", listOf(row("$code/pi-android", "cur", isCurrent = true), row("$code/pi-android", "older")), current = true)
    private val voiceRows = listOf(row("$code/VoiceBar", "vb1"), row("$code/VoiceBar", "vb2", lastActivity = now - 40 * ARCHIVE_DAY_MS))
    private val voice = group("$code/VoiceBar", voiceRows)
    private val drawer = listOf(scratch, app, voice)

    // ------------------------------------------------ Manual project archiving --

    @Test fun archiveAProjectFromItsHeader() {
        val options = projectArchiveOptions(voice, drawer, emptySet())
        assertTrue(options.canArchive)
        assertFalse(options.archived)
        assertTrue("a lone folder gets no repo & worktrees action", options.familyCwds.isEmpty())

        val archived = withArchivedProject(emptySet(), voice.cwd)
        val p = partitionArchivedGroups(drawer, inputs(projects = archived))
        assertEquals(listOf(scratch.cwd, app.cwd), p.active.map { it.cwd })
        assertEquals(ArchivedFooterCounts(projects = 1, sessions = 2), archivedFooterCounts(p))
        // The same header now offers Unarchive.
        assertTrue(projectArchiveOptions(voice, drawer, archived).archived)
    }

    @Test fun guardrailsForScratchAndCurrentProject() {
        val s = projectArchiveOptions(scratch, drawer, emptySet())
        assertEquals(ProjectArchiveBlock.Scratch, s.block)
        assertFalse(s.canArchive)
        val c = projectArchiveOptions(app, drawer, emptySet())
        assertEquals(ProjectArchiveBlock.Current, c.block)
        assertFalse(c.canArchive)
        assertTrue(c.familyCwds.isEmpty())
        // A Scratch cwd in the store never reads as archived.
        assertFalse(projectArchiveOptions(scratch, drawer, setOf(scratch.cwd)).archived)
    }

    @Test fun undoOrUnarchiveRestoresTheProject() {
        val archived = withArchivedProject(emptySet(), voice.cwd)
        val manual = setOf(key(voiceRows[1]))
        val restored = partitionArchivedGroups(drawer, inputs(projects = withoutArchivedProject(archived, voice.cwd), sessions = manual))
        // The project returns with its sessions, except the one archived on its own.
        assertEquals(listOf("vb1"), restored.active.single { it.cwd == voice.cwd }.rows.map { it.id })
        assertTrue(restored.reasonFor(voiceRows[1]) == ArchiveReason.ManualSession)
    }

    @Test fun repoAndWorktreesActionOnlyWhenSiblingWorktreesShareTheRepoRoot() {
        val root = "$code/homeagentic"
        val parent = group(root, listOf(row(root, "p")))
        val wt1 = group("$root/.worktrees/feat-a", listOf(row("$root/.worktrees/feat-a", "a")))
        val wt2 = group("$root/.worktrees/feat-b", listOf(row("$root/.worktrees/feat-b", "b")))
        val all = drawer + listOf(parent, wt1, wt2)
        assertEquals(listOf(parent.cwd, wt1.cwd, wt2.cwd), projectArchiveOptions(wt1, all, emptySet()).familyCwds)
        // Already archived siblings are left out; with one archivable folder left there is no family action.
        assertEquals(listOf(parent.cwd, wt2.cwd), projectArchiveOptions(parent, all, setOf(wt1.cwd)).familyCwds)
        assertTrue(projectArchiveOptions(parent, all, setOf(wt1.cwd, wt2.cwd)).familyCwds.isEmpty())
        // The current folder's siblings are not offered from a folder that can't be archived.
        val currentParent = parent.copy(current = true)
        val withCurrent = drawer + listOf(currentParent, wt1, wt2)
        assertEquals(listOf(wt1.cwd, wt2.cwd), projectArchiveOptions(wt1, withCurrent, emptySet()).familyCwds)
        assertTrue(projectArchiveOptions(currentParent, withCurrent, emptySet()).familyCwds.isEmpty())
    }

    // ------------------------------------------------ Individual session archiving --

    @Test fun archiveASingleSession() {
        val target = voiceRows[0]
        assertEquals(SessionArchiveAction.Archive, sessionArchiveAction(false, null, projectArchived = false, manuallyArchived = false))
        val keys = withArchivedSession(emptySet(), key(target))
        val p = partitionArchivedGroups(drawer, inputs(sessions = keys))
        assertEquals(ArchiveReason.ManualSession, p.reasonFor(target))
        assertFalse(p.active.flatMap { it.rows }.any { it.id == target.id })
        assertEquals(
            SessionArchiveAction.UnarchiveSession,
            sessionArchiveAction(false, p.reasonFor(target), projectArchived = false, manuallyArchived = true),
        )
    }

    @Test fun theOpenSessionCannotBeArchived() {
        assertEquals(SessionArchiveAction.BlockedCurrent, sessionArchiveAction(true, null, projectArchived = false, manuallyArchived = false))
    }

    @Test fun deleteCleansUpArchiveState() {
        val target = voiceRows[0]
        assertTrue(withoutArchivedSession(setOf(key(target)), key(target)).isEmpty())
    }

    // ------------------------------------------------ Retrievable and searchable --

    @Test fun emptyArchiveLeavesZeroClutter() {
        assertNull(archivedFooterCounts(partitionArchivedGroups(drawer, inputs())))
    }

    @Test fun archivedFooterLabelCountsSessionsAndProjects() {
        val zh = PiLocale.isZh
        val onlySessions = archivedFooterLabel(ArchivedFooterCounts(projects = 0, sessions = 18))
        val both = archivedFooterLabel(ArchivedFooterCounts(projects = 2, sessions = 18))
        val single = archivedFooterLabel(ArchivedFooterCounts(projects = 1, sessions = 1))
        val projectOnly = archivedFooterLabel(ArchivedFooterCounts(projects = 1, sessions = 0))
        if (zh) {
            assertEquals("已归档 · 18", onlySessions)
            assertEquals("已归档 · 2 个项目，18 个会话", both)
            assertEquals("已归档 · 1 个项目", projectOnly)
        } else {
            assertEquals("Archived · 18", onlySessions)
            assertEquals("Archived · 2 projects, 18 sessions", both)
            assertEquals("Archived · 1 project, 1 session", single)
            assertEquals("Archived · 1 project", projectOnly)
        }
    }

    @Test fun footerCountsArchivedProjectThatStaysVisibleWhileCurrent() {
        // The current project can be archived and stays for its open session; it still counts as archived.
        val p = partitionArchivedGroups(listOf(app.copy(rows = app.rows.take(1))), inputs(projects = setOf(app.cwd)))
        assertEquals(ArchivedFooterCounts(projects = 1, sessions = 0), archivedFooterCounts(p))
    }

    @Test fun searchSurfacesArchivedSessionsWithABadge() {
        val p = partitionArchivedGroups(
            drawer,
            inputs(projects = setOf(voice.cwd), sessions = setOf(key(app.rows[1]))),
        )
        val manual = searchArchiveBadge(app.rows[1], p)!!
        val project = searchArchiveBadge(voiceRows[0], p)!!
        assertEquals(ArchiveBadgeAction.UnarchiveSession, manual.action)
        assertEquals(ArchiveBadgeAction.UnarchiveProject, project.action)
        assertNull(searchArchiveBadge(app.rows[0], p))
        assertEquals(SessionArchiveAction.UnarchiveSession, sessionArchiveAction(false, manual.reason, false, true))
        assertEquals(SessionArchiveAction.UnarchiveProject, sessionArchiveAction(false, project.reason, true, false))

        val aged = partitionArchivedGroups(drawer, inputs(days = 30))
        val auto = searchArchiveBadge(voiceRows[1], aged)!!
        assertEquals(ArchiveBadgeAction.KeepPinned, auto.action)
        assertEquals(SessionArchiveAction.KeepPinned, sessionArchiveAction(false, auto.reason, false, false))
        if (!PiLocale.isZh) {
            assertEquals("Archived", archiveReasonLabel(manual.reason))
            assertEquals("Project archived", archiveReasonLabel(project.reason))
            assertEquals("Auto > 30d", archiveReasonLabel(auto.reason))
        }
    }

    @Test fun openingAnArchivedSessionKeepsItVisibleWhileActive() {
        val opened = row(voice.cwd, "vb2", isCurrent = true)
        val groups = listOf(scratch, voice.copy(rows = listOf(voiceRows[0], opened), current = true))
        val p = partitionArchivedGroups(groups, inputs(projects = setOf(voice.cwd), sessions = setOf(key(opened))))
        assertTrue(p.active.single { it.cwd == voice.cwd }.rows.any { it.id == "vb2" })
        assertNull(p.reasonFor(opened))
        // Its sheet offers to undo the archive rather than being blocked as the open session.
        assertEquals(SessionArchiveAction.UnarchiveProject, sessionArchiveAction(true, null, projectArchived = true, manuallyArchived = true))
        assertEquals(SessionArchiveAction.UnarchiveSession, sessionArchiveAction(true, null, projectArchived = false, manuallyArchived = true))
    }

    @Test fun drawerCountReflectsVisibleActiveSessions() {
        val p = partitionArchivedGroups(drawer, inputs(sessions = setOf(key(app.rows[1]))))
        val total = drawer.sumOf { it.rows.size }
        assertEquals(total - 1, p.active.sumOf { it.rows.size })
        assertEquals(total - 1, visibleSessionGroups(p.active, currentProjectOnly = false).sumOf { it.rows.size })
    }

    // ------------------------------------------------ Fork-tree guide lines --

    /** A fork tree node; children in display order. */
    private class Node(val id: String, val children: List<Node> = emptyList())

    /** Mirrors the official `flattenSessionTree` (preorder, depth / isLast / ancestorContinues). */
    private fun flatten(
        roots: List<Node>,
        cwd: String = "$code/forks",
        baseDepth: Int = 0,
        baseContinues: List<Boolean> = emptyList(),
        baseLast: Boolean = true,
    ): List<SessionSummary> {
        val out = ArrayList<SessionSummary>()
        fun walk(n: Node, depth: Int, ac: List<Boolean>, isLast: Boolean) {
            out += row(cwd, n.id, depth = depth, isLast = isLast, ancestorContinues = ac)
            val continues = if (depth > 0) !isLast else false
            n.children.forEachIndexed { i, c -> walk(c, depth + 1, ac + continues, i == n.children.lastIndex) }
        }
        roots.forEachIndexed { i, r ->
            walk(r, baseDepth, baseContinues, if (baseDepth == 0) i == roots.lastIndex else baseLast && i == roots.lastIndex)
        }
        return out
    }

    private fun shape(rows: List<SessionSummary>) = rows.map { Triple(it.id, it.depth, it.isLast to it.ancestorContinues) }

    private fun relinked(full: List<Node>, hide: Set<String>): List<SessionSummary> {
        val original = flatten(full)
        return relinkSessionTree(original, original.filterNot { it.id in hide })
    }

    private val forest = listOf(
        Node("A", listOf(Node("B", listOf(Node("C"), Node("D"))), Node("E"))),
        Node("F"),
    )

    @Test fun hidingTheLastForkMakesThePreviousSiblingLast() {
        val expected = flatten(listOf(Node("A", listOf(Node("B", listOf(Node("C"), Node("D"))))), Node("F")))
        assertEquals(shape(expected), shape(relinked(forest, setOf("E"))))
    }

    @Test fun hidingAParentLiftsItsForksIntoItsPlace() {
        val expected = flatten(listOf(Node("A", listOf(Node("C"), Node("D"), Node("E"))), Node("F")))
        assertEquals(shape(expected), shape(relinked(forest, setOf("B"))))
    }

    @Test fun hidingARootPromotesItsForksToRoots() {
        val expected = flatten(listOf(Node("B", listOf(Node("C"), Node("D"))), Node("E"), Node("F")))
        assertEquals(shape(expected), shape(relinked(forest, setOf("A"))))
    }

    @Test fun hidingAForkFromAnotherFolderKeepsItsSlot() {
        // X forked from a session in another folder, so the folder starts at depth 1.
        val original = flatten(listOf(Node("X", listOf(Node("Y"), Node("Z")))), baseDepth = 1, baseContinues = listOf(false), baseLast = true)
        val expected = flatten(listOf(Node("Y"), Node("Z")), baseDepth = 1, baseContinues = listOf(false), baseLast = true)
        assertEquals(shape(expected), shape(relinkSessionTree(original, original.filterNot { it.id == "X" })))
    }

    @Test fun nothingHiddenOrNoNestingLeavesRowsUntouched() {
        val original = flatten(forest)
        assertSame(original, relinkSessionTree(original, original))
        val flat = listOf(row(voice.cwd, "a", isLast = true), row(voice.cwd, "b", isLast = true))
        val kept = flat.take(1)
        assertSame(kept, relinkSessionTree(flat, kept))
    }

    @Test fun partitionRelinksForkTreesOfTheRowsThatStay() {
        val rows = flatten(forest)
        val g = group("$code/forks", rows)
        val e = rows.single { it.id == "E" }
        val p = partitionArchivedGroups(listOf(app, g), inputs(sessions = setOf(key(e))))
        val active = p.active.single { it.cwd == g.cwd }.rows
        val b = active.single { it.id == "B" }
        assertTrue("B is now A's last fork", b.isLast)
        assertEquals(listOf(false, false), active.single { it.id == "C" }.ancestorContinues)
        assertNotNull(p.reasonFor(e))
    }
}

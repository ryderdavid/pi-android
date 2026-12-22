package app.pi.ui.screens

import app.pi.session.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Archive store, classification and drawer partition (openspec sessions-archive-and-chat-pin 1.2–1.4). */
class ArchivedSessionsStoreTest {
    private val code = "/Users/r/Code"
    private val scratchCwd = "$code/HomeAgentic/PiChat"
    private val now = 1_000L * ARCHIVE_DAY_MS
    private fun daysAgo(days: Long, extraMs: Long = 0L) = now - days * ARCHIVE_DAY_MS - extraMs

    private fun row(
        cwd: String,
        id: String,
        lastActivity: Long = now,
        name: String? = null,
        isCurrent: Boolean = false,
    ) = SessionSummary(
        file = File("/refs/${cwd.substringAfterLast('/')}/$id.jsonl"), id = id, cwd = cwd, cwdShort = cwd, pathShort = id,
        startedAt = 0, lastActivityAt = lastActivity, name = name, firstMessage = "first $id", messageCount = 3,
        parentSession = null, isCurrent = isCurrent,
    )

    private fun key(row: SessionSummary) = row.file.absolutePath

    private fun classify(
        summary: SessionSummary,
        isCurrent: Boolean = false,
        isRunning: Boolean = false,
        isPinned: Boolean = false,
        projectArchived: Boolean = false,
        archivedKeys: Set<String> = emptySet(),
        days: Int = AUTO_ARCHIVE_OFF,
        keepNamed: Boolean = true,
    ) = classifySessionArchive(summary, isCurrent, isRunning, isPinned, projectArchived, archivedKeys, days, keepNamed, now)

    // ------------------------------------------------------------------ codec --

    @Test fun encodeDecodeRoundTripsDeduplicatesAndCanonicalizesProjects() {
        val encoded = encodeArchivedEntries(listOf("$code/b", " ", "$code/a/", "$code/b"))
        assertEquals("$code/b\n$code/a/", encoded)
        assertEquals(listOf("$code/b", "$code/a"), decodeArchivedProjectCwds(encoded).toList())
        assertEquals(setOf("/data/data/pi/files/p"), decodeArchivedProjectCwds("/data/user/0/pi/files/p/\n/data/data/pi/files/p"))
        assertTrue(decodeArchivedProjectCwds(null).isEmpty())
        assertTrue(decodeArchivedSessionKeys("  \n ").isEmpty())
        val keys = decodeArchivedSessionKeys(encodeArchivedEntries(listOf("/s/b.jsonl", "/s/a.jsonl", "/s/b.jsonl")))
        assertEquals(listOf("/s/b.jsonl", "/s/a.jsonl"), keys.toList())
    }

    @Test fun manualProjectAndSessionArchiveAddAndRemove() {
        val projects = withArchivedProject(emptySet(), "$code/old-experiment/")
        assertEquals(setOf("$code/old-experiment"), projects)
        assertEquals(projects, withArchivedProject(projects, "$code/old-experiment"))
        assertEquals(projects, withArchivedProject(projects, "   "))
        assertTrue(withoutArchivedProject(projects, "$code/old-experiment/").isEmpty())

        val sessions = withArchivedSession(emptySet(), " /s/a.jsonl ")
        assertEquals(setOf("/s/a.jsonl"), sessions)
        assertEquals(sessions, withArchivedSession(sessions, ""))
        assertTrue(withoutArchivedSession(sessions, "/s/a.jsonl").isEmpty())
    }

    @Test fun deleteCleansUpArchiveState() {
        val target = row("$code/pi-android", "gone")
        val archived = withArchivedSession(setOf("/s/other.jsonl"), key(target))
        assertEquals(setOf("/s/other.jsonl"), withoutArchivedSession(archived, key(target)))
    }

    @Test fun autoArchiveDaysOnlyAcceptsOfferedChoices() {
        assertEquals(listOf(0, 7, 14, 30, 90), AUTO_ARCHIVE_DAY_OPTIONS)
        for (d in AUTO_ARCHIVE_DAY_OPTIONS) assertEquals(d, normalizeAutoArchiveDays(d))
        assertEquals(AUTO_ARCHIVE_OFF, normalizeAutoArchiveDays(3))
        assertEquals(AUTO_ARCHIVE_OFF, normalizeAutoArchiveDays(-7))
    }

    // --------------------------------------------------------- classification --

    @Test fun oldUnnamedSessionsSlipIntoArchived() {
        val old = row("$code/pi-android", "old", lastActivity = daysAgo(31))
        assertEquals(ArchiveReason.AutoAged(30), classify(old, days = 30))
    }

    @Test fun autoArchiveCutoffBoundary() {
        val atCutoff = row("$code/p", "at", lastActivity = daysAgo(30))
        val justUnder = row("$code/p", "under", lastActivity = daysAgo(30, extraMs = -1))
        val justOver = row("$code/p", "over", lastActivity = daysAgo(30, extraMs = 1))
        assertNull(classify(atCutoff, days = 30))
        assertNull(classify(justUnder, days = 30))
        assertEquals(ArchiveReason.AutoAged(30), classify(justOver, days = 30))
        assertEquals(ArchiveReason.AutoAged(7), classify(row("$code/p", "w", lastActivity = daysAgo(7, 1)), days = 7))
        assertNull(classify(row("$code/p", "w2", lastActivity = daysAgo(6)), days = 7))
    }

    @Test fun unknownActivityTimeIsNeverAutoArchived() {
        assertNull(classify(row("$code/p", "unknown", lastActivity = 0L), days = 7))
    }

    @Test fun exemptionsKeepImportantSessionsVisible() {
        val old = row("$code/p", "old", lastActivity = daysAgo(400))
        val manual = setOf(key(old))
        // Current, running and pinned beat every archive rule, including manual and project archive.
        assertNull(classify(old, isCurrent = true, projectArchived = true, archivedKeys = manual, days = 7))
        assertNull(classify(old, isRunning = true, projectArchived = true, archivedKeys = manual, days = 7))
        assertNull(classify(old, isPinned = true, projectArchived = true, days = 7))
        // Archiving a chat by hand wins over its pin (openspec archive-on-mac).
        assertEquals(ArchiveReason.ManualSession, classify(old, isPinned = true, archivedKeys = manual))
        // Named sessions stay visible under auto-archive while keepNamed is on.
        val named = row("$code/p", "named", lastActivity = daysAgo(400), name = "release notes")
        assertNull(classify(named, days = 30, keepNamed = true))
        assertEquals(ArchiveReason.AutoAged(30), classify(named, days = 30, keepNamed = false))
        // keepNamed only exempts from auto-archive, not from a manual archive.
        assertEquals(ArchiveReason.ManualSession, classify(named, archivedKeys = setOf(key(named)), days = 30))
        // A blank name is not a name.
        assertEquals(ArchiveReason.AutoAged(30), classify(row("$code/p", "blank", daysAgo(400), name = "  "), days = 30))
    }

    @Test fun classificationOrderProjectThenManualThenAuto() {
        val old = row("$code/p", "old", lastActivity = daysAgo(400))
        assertEquals(ArchiveReason.ProjectArchived, classify(old, projectArchived = true, archivedKeys = setOf(key(old)), days = 7))
        assertEquals(ArchiveReason.ManualSession, classify(old, archivedKeys = setOf(key(old)), days = 7))
        assertEquals(ArchiveReason.ManualSession, classify(row("$code/p", "fresh"), archivedKeys = setOf(key(row("$code/p", "fresh")))))
        assertNull(classify(old))
    }

    @Test fun guardrailsForScratchAndCurrentProject() {
        val scratch = SessionGroup(scratchCwd, "Scratch", emptyList(), current = false, scratch = true)
        val current = SessionGroup("$code/pi-android", "pi-android", emptyList(), current = true)
        val other = SessionGroup("$code/VoiceBar", "VoiceBar", emptyList(), current = false)
        val unknown = SessionGroup("", "Working directory not recorded", emptyList(), current = false)
        assertEquals(ProjectArchiveBlock.Scratch, projectArchiveBlock(scratch))
        assertEquals(ProjectArchiveBlock.Scratch, projectArchiveBlock(scratch.copy(current = true)))
        assertEquals(ProjectArchiveBlock.Current, projectArchiveBlock(current))
        assertEquals(ProjectArchiveBlock.NoFolder, projectArchiveBlock(unknown))
        assertNull(projectArchiveBlock(other))
        assertTrue(canArchiveProject(other))
        assertFalse(canArchiveProject(scratch))
        assertFalse(canArchiveProject(current))
    }

    // -------------------------------------------------------------- partition --

    private val piCurrent = row("$code/pi-android", "pi-now", isCurrent = true)
    private val piOld = row("$code/pi-android", "pi-old", lastActivity = daysAgo(60))
    private val vbFresh = row("$code/VoiceBar", "vb-fresh", lastActivity = daysAgo(1))
    private val vbOld = row("$code/VoiceBar", "vb-old", lastActivity = daysAgo(45))
    private val expOld = row("$code/old-experiment", "exp-old", lastActivity = daysAgo(120))
    private val scratchOld = row(scratchCwd, "scratch-old", lastActivity = daysAgo(90))
    private val scratchFresh = row(scratchCwd, "scratch-fresh", lastActivity = daysAgo(0))

    private fun drawer() = listOf(
        SessionGroup(scratchCwd, "Scratch", listOf(scratchFresh, scratchOld), current = false, scratch = true),
        SessionGroup("$code/pi-android", "pi-android", listOf(piCurrent, piOld), current = true),
        SessionGroup("$code/VoiceBar", "VoiceBar", listOf(vbFresh, vbOld), current = false),
        SessionGroup("$code/old-experiment", "old-experiment", listOf(expOld), current = false),
    )

    private fun inputs(
        projects: Set<String> = emptySet(),
        sessions: Set<String> = emptySet(),
        pinned: Set<String> = emptySet(),
        running: Set<String> = emptySet(),
        days: Int = AUTO_ARCHIVE_OFF,
        keepNamed: Boolean = true,
        activeFile: String? = null,
    ) = SessionArchiveInputs(projects, sessions, pinned, running, days, keepNamed, now, activeFile)

    private fun ArchivePartition.activeLabels() = active.map { it.label }
    private fun ArchivePartition.activeIds() = active.flatMap { g -> g.rows.map { it.id } }
    private fun ArchivePartition.archivedIds() = archived.flatMap { g -> g.rows.map { it.summary.id } }

    @Test fun emptyArchiveLeavesZeroClutter() {
        val groups = drawer()
        val p = partitionArchivedGroups(groups, inputs())
        assertTrue(p.isEmpty)
        assertEquals(0, p.archivedProjectCount)
        assertEquals(0, p.archivedSessionCount)
        assertEquals(groups, p.active)
    }

    @Test fun archiveAProjectFromItsHeader() {
        val p = partitionArchivedGroups(drawer(), inputs(projects = setOf("$code/VoiceBar/")))
        assertEquals(listOf("Scratch", "pi-android", "old-experiment"), p.activeLabels())
        val vb = p.archived.single()
        assertEquals("VoiceBar", vb.group.label)
        assertTrue(vb.projectArchived)
        assertTrue(vb.rolledUp)
        assertEquals(listOf("vb-fresh", "vb-old"), vb.group.rows.map { it.id })
        assertTrue(vb.rows.all { it.reason == ArchiveReason.ProjectArchived })
        assertEquals(1, p.archivedProjectCount)
        assertEquals(2, p.archivedSessionCount)
    }

    @Test fun undoOrUnarchiveRestoresTheProject() {
        val archived = withArchivedProject(emptySet(), "$code/VoiceBar")
        val restored = withoutArchivedProject(archived, "$code/VoiceBar")
        // A session archived on its own stays archived after its project returns.
        val p = partitionArchivedGroups(drawer(), inputs(projects = restored, sessions = setOf(key(vbOld))))
        assertEquals(listOf("Scratch", "pi-android", "VoiceBar", "old-experiment"), p.activeLabels())
        assertEquals(listOf("vb-fresh"), p.active.first { it.label == "VoiceBar" }.rows.map { it.id })
        assertEquals(listOf("vb-old"), p.archivedIds())
        assertEquals(ArchiveReason.ManualSession, p.reasonFor(vbOld))
    }

    @Test fun archiveASingleSession() {
        val p = partitionArchivedGroups(drawer(), inputs(sessions = setOf(key(vbOld))))
        assertFalse("vb-old" in p.activeIds())
        val vb = p.archived.single()
        assertFalse(vb.projectArchived)
        assertFalse(vb.rolledUp)
        assertEquals(listOf(ArchivedSessionRow(vbOld, ArchiveReason.ManualSession)), vb.rows)
        assertEquals(0, p.archivedProjectCount)
        assertEquals(1, p.archivedSessionCount)
    }

    @Test fun autoArchiveMovesOldSessionsAndScratchHeaderStays() {
        val p = partitionArchivedGroups(drawer(), inputs(days = 30))
        // pi-old (60d) is in the current project; vb-old 45d; exp-old 120d; scratch-old 90d.
        assertEquals(setOf("pi-old", "vb-old", "exp-old", "scratch-old"), p.archivedIds().toSet())
        assertTrue(p.reasons.values.all { it == ArchiveReason.AutoAged(30) })
        // old-experiment has nothing left and rolls up; the current project and Scratch keep their headers.
        assertEquals(listOf("Scratch", "pi-android", "VoiceBar"), p.activeLabels())
        assertEquals(listOf("scratch-fresh", "pi-now", "vb-fresh"), p.activeIds())
        val byLabel = p.archived.associateBy { it.group.label }
        assertFalse(byLabel.getValue("Scratch").rolledUp)
        assertFalse(byLabel.getValue("pi-android").rolledUp)
        assertTrue(byLabel.getValue("old-experiment").rolledUp)
        assertEquals(1, p.archivedProjectCount)
        assertEquals(4, p.archivedSessionCount)
    }

    @Test fun fullyArchivedNonCurrentFoldersRollUp() {
        val p = partitionArchivedGroups(drawer(), inputs(sessions = setOf(key(vbFresh)), days = 30))
        assertFalse("VoiceBar" in p.activeLabels())
        val vb = p.archived.first { it.group.label == "VoiceBar" }
        assertTrue(vb.rolledUp)
        assertFalse(vb.projectArchived)
        assertEquals(
            listOf(ArchiveReason.ManualSession, ArchiveReason.AutoAged(30)),
            vb.rows.map { it.reason },
        )
    }

    @Test fun scratchAndCurrentFoldersNeverRollUp() {
        val everything = drawer().flatMap { g -> g.rows.map(::key) }.toSet()
        val p = partitionArchivedGroups(
            drawer(),
            inputs(projects = setOf(scratchCwd, "$code/pi-android"), sessions = everything),
        )
        assertEquals(listOf("Scratch", "pi-android"), p.activeLabels())
        // The open chat stays; Scratch rows move individually and never as a project.
        assertEquals(listOf("pi-now"), p.activeIds())
        val byLabel = p.archived.associateBy { it.group.label }
        assertFalse(byLabel.getValue("Scratch").projectArchived)
        assertTrue(byLabel.getValue("Scratch").rows.all { it.reason == ArchiveReason.ManualSession })
        assertTrue(byLabel.getValue("pi-android").projectArchived)
        assertFalse(byLabel.getValue("pi-android").rolledUp)
        assertEquals(ArchiveReason.ProjectArchived, p.reasonFor(piOld))
    }

    @Test fun disablingAutoArchiveRestoresSessionsImmediately() {
        val groups = drawer()
        val manual = setOf(key(vbOld))
        val on = partitionArchivedGroups(groups, inputs(sessions = manual, days = 30))
        assertEquals(4, on.archivedSessionCount)
        val off = partitionArchivedGroups(groups, inputs(sessions = manual, days = AUTO_ARCHIVE_OFF))
        // Only the manually archived session remains hidden.
        assertEquals(listOf("vb-old"), off.archivedIds())
        assertEquals(listOf("Scratch", "pi-android", "VoiceBar", "old-experiment"), off.activeLabels())
        assertTrue(partitionArchivedGroups(groups, inputs(days = AUTO_ARCHIVE_OFF)).isEmpty)
    }

    @Test fun partitionHonorsCurrentRunningPinnedAndNamedExemptions() {
        val named = row("$code/old-experiment", "exp-named", lastActivity = daysAgo(200), name = "keeper")
        val groups = drawer().map { g -> if (g.label == "old-experiment") g.copy(rows = g.rows + named) else g }
        // Running keeps its folder visible; activeFile marks the open chat even without isCurrent.
        val p = partitionArchivedGroups(
            groups,
            inputs(running = setOf(key(vbOld)), pinned = setOf(key(scratchOld)), days = 7, activeFile = piOld.file.name),
        )
        assertTrue("pi-old" in p.activeIds())
        assertTrue("vb-old" in p.activeIds())
        assertTrue("scratch-old" in p.activeIds())
        assertTrue("exp-named" in p.activeIds())
        assertEquals(listOf("exp-old"), p.archivedIds())
        // keepNamed off: the named session ages out too and the folder rolls up.
        val strict = partitionArchivedGroups(groups, inputs(days = 7, keepNamed = false))
        assertFalse("old-experiment" in strict.activeLabels())
        assertEquals(ArchiveReason.AutoAged(7), strict.reasonFor(named))
    }

    @Test fun runningSessionKeepsArchivedProjectHeaderVisible() {
        val p = partitionArchivedGroups(drawer(), inputs(projects = setOf("$code/VoiceBar"), running = setOf(key(vbFresh))))
        assertEquals(listOf("vb-fresh"), p.active.first { it.label == "VoiceBar" }.rows.map { it.id })
        val vb = p.archived.single()
        assertTrue(vb.projectArchived)
        assertFalse(vb.rolledUp)
        assertEquals(listOf("vb-old"), vb.rows.map { it.summary.id })
    }

    @Test fun pinnedOnlyLeftoversStillRollUpAndStayReachableViaPinned() {
        val groups = drawer()
        val pinned = listOf(key(vbFresh))
        val p = partitionArchivedGroups(groups, inputs(projects = setOf("$code/VoiceBar"), pinned = pinned.toSet()))
        assertFalse("VoiceBar" in p.activeLabels())
        assertNull(p.reasonFor(vbFresh))
        assertEquals(listOf("vb-old"), p.archived.single().rows.map { it.summary.id })
        // The Pinned section resolves against the groups before partition.
        assertEquals(listOf("vb-fresh"), resolvePinnedSessions(pinned, groups).map { it.summary.id })
    }

    @Test fun pinnedSessionsWithNothingArchivedDoNotRollUp() {
        val pinned = drawer().flatMap { g -> g.rows.map(::key) }.toSet()
        assertTrue(partitionArchivedGroups(drawer(), inputs(pinned = pinned)).isEmpty)
    }

    @Test fun archivedEmptyProjectIsStillListedForUnarchive() {
        val groups = listOf(SessionGroup("$code/empty", "empty", emptyList(), current = false))
        val p = partitionArchivedGroups(groups, inputs(projects = setOf("$code/empty")))
        assertTrue(p.active.isEmpty())
        assertTrue(p.archived.single().projectArchived)
        assertEquals(1, p.archivedProjectCount)
        assertEquals(0, p.archivedSessionCount)
        assertFalse(p.isEmpty)
    }

    @Test fun openingAnArchivedSessionKeepsItVisibleWhileActive() {
        val groups = drawer().map { g -> if (g.label == "VoiceBar") g.copy(current = true) else g.copy(current = false) }
        val opened = partitionArchivedGroups(
            groups,
            inputs(projects = setOf("$code/VoiceBar"), sessions = setOf(key(expOld)), activeFile = vbOld.file.name),
        )
        assertTrue("VoiceBar" in opened.activeLabels())
        assertEquals(listOf("vb-old"), opened.active.first { it.label == "VoiceBar" }.rows.map { it.id })
        assertNull(opened.reasonFor(vbOld))
        // After switching away, it slips back into Archived without changing the stored rule.
        val away = partitionArchivedGroups(drawer(), inputs(projects = setOf("$code/VoiceBar"), sessions = setOf(key(expOld))))
        assertEquals(ArchiveReason.ProjectArchived, away.reasonFor(vbOld))
        assertFalse("VoiceBar" in away.activeLabels())
    }

    @Test fun searchSurfacesArchivedSessionsWithABadge() {
        val p = partitionArchivedGroups(
            drawer(),
            inputs(projects = setOf("$code/VoiceBar"), sessions = setOf(key(expOld)), days = 30),
        )
        assertEquals(SessionArchiveBadge(ArchiveReason.ProjectArchived, ArchiveBadgeAction.UnarchiveProject), searchArchiveBadge(vbOld, p))
        assertEquals(SessionArchiveBadge(ArchiveReason.ManualSession, ArchiveBadgeAction.UnarchiveSession), searchArchiveBadge(expOld, p))
        assertEquals(SessionArchiveBadge(ArchiveReason.AutoAged(30), ArchiveBadgeAction.KeepPinned), searchArchiveBadge(scratchOld, p))
        assertNull(searchArchiveBadge(scratchFresh, p))
        assertNull(searchArchiveBadge(piCurrent, p))
        assertNull(sessionArchiveBadge(null))
    }
}

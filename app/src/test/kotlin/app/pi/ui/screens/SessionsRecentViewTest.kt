package app.pi.ui.screens

import app.pi.session.SessionSummary
import app.pi.studio.attention.AttentionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The drawer's flat Recent view (openspec sessions-archive-and-chat-pin task 5.1, D8): the
 * persisted Recent / By project mode and the flatten-and-sort helper.
 */
class SessionsRecentViewTest {
    private val code = "/Users/r/Code"
    private val now = 1_000L * ARCHIVE_DAY_MS

    private fun row(
        cwd: String,
        id: String,
        lastActivity: Long,
        startedAt: Long = 0L,
        name: String? = null,
        isCurrent: Boolean = false,
        depth: Int = 0,
        isLast: Boolean = true,
        continues: List<Boolean> = emptyList(),
    ) = SessionSummary(
        file = File("/refs/${cwd.substringAfterLast('/')}/$id.jsonl"), id = id, cwd = cwd, cwdShort = cwd, pathShort = id,
        startedAt = startedAt, lastActivityAt = lastActivity, name = name, firstMessage = "first $id", messageCount = 3,
        parentSession = null, depth = depth, isLast = isLast, ancestorContinues = continues, isCurrent = isCurrent,
    )

    private fun key(row: SessionSummary) = row.file.absolutePath
    private fun ids(rows: List<FlatSessionRow>) = rows.map { it.summary.id }

    private val scratchRows = listOf(row("$code/HomeAgentic/PiChat", "s1", now - 5_000))
    private val scratch = SessionGroup("$code/HomeAgentic/PiChat", "Scratch", scratchRows, current = false, scratch = true)
    private val appRows = listOf(
        row("$code/pi-android", "a1", now - 1_000, isCurrent = true),
        row("$code/pi-android", "a2", now - 9_000, depth = 1, isLast = true),
        row("$code/pi-android", "a3", now - 40 * ARCHIVE_DAY_MS),
    )
    private val app = SessionGroup("$code/pi-android", "pi-android", appRows, current = true)
    private val worktree = SessionGroup(
        "$code/pi-android/.worktrees/fix",
        "fix",
        listOf(row("$code/pi-android/.worktrees/fix", "w1", now - 3_000)),
        current = false,
    )
    private val voiceRows = listOf(
        row("$code/VoiceBar", "v1", now - 2_000, name = "voice notes"),
        row("$code/VoiceBar", "v2", now - 7_000),
    )
    private val voice = SessionGroup("$code/VoiceBar", "VoiceBar", voiceRows, current = false, available = false)
    private val drawer = listOf(scratch, app, worktree, voice)

    // ------------------------------------------------------------ persistence --

    @Test fun drawerViewModeDefaultsToByProjectAndRoundTrips() {
        assertEquals(DrawerViewMode.ByProject, decodeDrawerViewMode(null))
        assertEquals(DrawerViewMode.ByProject, decodeDrawerViewMode(""))
        assertEquals(DrawerViewMode.ByProject, decodeDrawerViewMode("folders?"))
        for (mode in DrawerViewMode.entries) assertEquals(mode, decodeDrawerViewMode(encodeDrawerViewMode(mode)))
        assertEquals(DrawerViewMode.Recent, decodeDrawerViewMode(" recent "))
        // Stored wire values must stay stable across releases.
        assertEquals("recent", encodeDrawerViewMode(DrawerViewMode.Recent))
        assertEquals("by_project", encodeDrawerViewMode(DrawerViewMode.ByProject))
    }

    // ------------------------------------------------- Switch to Recent chats view --

    @Test fun switchToRecentChatsViewSortsAllProjectsNewestFirst() {
        val flat = flattenRecentSessions(drawer)
        assertEquals(listOf("a1", "v1", "w1", "s1", "v2", "a2", "a3"), ids(flat))
        // Each row keeps its folder for the project chip, the Scratch tint and the current folder.
        val byId = flat.associateBy { it.summary.id }
        assertEquals("VoiceBar", byId.getValue("v1").group.label)
        assertFalse(byId.getValue("v1").group.available)
        assertTrue(byId.getValue("s1").group.scratch)
        assertTrue(byId.getValue("a1").group.current)
        assertEquals("fix", byId.getValue("w1").group.label)
    }

    @Test fun recentViewDrawsNoForkTree() {
        val a2 = flattenRecentSessions(drawer).single { it.summary.id == "a2" }.summary
        assertEquals(0, a2.depth)
        assertTrue(a2.isLast)
        assertTrue(a2.ancestorContinues.isEmpty())
    }

    @Test fun tiesBreakOnStartedAtThenPathIndependentOfFolderOrder() {
        val t = now - 10_000
        val g1 = SessionGroup("$code/b", "b", listOf(row("$code/b", "x", t, startedAt = 1), row("$code/b", "y", t, startedAt = 5)), current = false)
        val g2 = SessionGroup("$code/a", "a", listOf(row("$code/a", "z", t, startedAt = 5)), current = false)
        val forward = ids(flattenRecentSessions(listOf(g1, g2)))
        val reversed = ids(flattenRecentSessions(listOf(g2, g1)))
        assertEquals(forward, reversed)
        assertEquals("x", forward.last())
        // Same start time: the file path decides (`/refs/a/z.jsonl` < `/refs/b/y.jsonl`).
        assertEquals(listOf("z", "y", "x"), forward)
    }

    @Test fun duplicateRowKeepsItsFirstFolder() {
        val dup = SessionGroup("$code/dup", "dup", listOf(appRows[0]), current = false)
        val flat = flattenRecentSessions(listOf(app, dup))
        assertEquals(1, flat.count { it.summary.id == "a1" })
        assertEquals("pi-android", flat.single { it.summary.id == "a1" }.group.label)
    }

    @Test fun recentViewRespectsCurrentAndNamedFilters() {
        // Current: the same groups the By-project view shows (current folder and its worktrees).
        val current = flattenRecentSessions(visibleSessionGroups(drawer, currentProjectOnly = true))
        assertEquals(listOf("a1", "w1", "a2", "a3"), ids(current))
        // Named is applied by the list query; flattening never adds rows the groups do not have.
        val namedOnly = drawer.map { g -> g.copy(rows = g.rows.filter { !it.name.isNullOrBlank() }) }
        assertEquals(listOf("v1"), ids(flattenRecentSessions(namedOnly)))
        assertTrue(flattenRecentSessions(emptyList()).isEmpty())
    }

    // --------------------------------------------- Pinned and Archived stay separated --

    @Test fun pinnedAndArchivedStaySeparated() {
        val pinnedKey = key(voiceRows[1])
        val archivedKey = key(appRows[1])
        val pinnedKeys = listOf(pinnedKey)
        val partition = partitionArchivedGroups(
            drawer,
            SessionArchiveInputs(
                archivedSessionKeys = setOf(archivedKey),
                pinnedKeys = pinnedKeys.toSet(),
                autoArchiveDays = 30,
                nowMs = now,
                activeFile = "a1.jsonl",
            ),
        )
        val pinned = resolvePinnedSessions(pinnedKeys, drawer)
        val flatIds = ids(flattenRecentSessions(withoutPinned(partition.active, pinned)))
        // Archived rows (manual and auto > 30d) stay behind the bottom Archived row.
        assertFalse("a2" in flatIds)
        assertFalse("a3" in flatIds)
        assertEquals(setOf(archivedKey, key(appRows[2])), partition.reasons.keys)
        // A pinned row is in the Pinned card and nowhere else.
        assertEquals(listOf(pinnedKey), pinned.map { key(it.summary) })
        assertEquals(listOf("a1", "v1", "w1", "s1"), flatIds)
    }

    @Test fun projectsKeepOnlyWhatIsNotPinned() {
        fun shown(vararg rows: SessionSummary) = resolvePinnedSessions(rows.map(::key), drawer)
        // Nothing pinned: the very same groups.
        assertTrue(withoutPinned(drawer, emptyList()) === drawer)
        // A folder whose chats are all pinned goes; Scratch and the current project keep their header.
        val groups = withoutPinned(drawer, shown(*voiceRows.toTypedArray(), *scratchRows.toTypedArray(), *appRows.toTypedArray()))
        assertEquals(listOf("Scratch", "pi-android", "fix"), groups.map { it.label })
        assertEquals(listOf(0, 0, 1), groups.map { it.rows.size })
        // A fork whose parent moved up stands on its own.
        val fork = withoutPinned(drawer, shown(appRows[0])).single { it.current }.rows.first()
        assertEquals("a2" to 0, fork.id to fork.depth)
        // A pin that is not shown, such as one outside the Current filter, hides nothing.
        val hidden = resolvePinnedSessions(listOf(key(voiceRows[0])), visibleSessionGroups(drawer, currentProjectOnly = true))
        assertTrue("v1" in ids(flattenRecentSessions(withoutPinned(drawer, hidden))))
    }

    @Test fun foldedPinnedHeaderShowsTheMostUrgent() {
        assertEquals(null, pinnedHeaderChip(emptyList(), running = false))
        assertEquals(SlimRowChip.Replying, pinnedHeaderChip(listOf(AttentionKind.Done), running = true))
        assertEquals(SlimRowChip.Attention(AttentionKind.Question), pinnedHeaderChip(listOf(AttentionKind.Done, AttentionKind.Question), running = true))
        assertEquals(SlimRowChip.Attention(AttentionKind.Failed), pinnedHeaderChip(listOf(AttentionKind.Done, AttentionKind.Failed), running = false))
    }

    @Test fun pinnedRowOfARolledUpFolderOnlyShowsInPinned() {
        val pinnedKey = key(voiceRows[1])
        val partition = partitionArchivedGroups(
            drawer,
            SessionArchiveInputs(archivedProjectCwds = setOf(voice.cwd), pinnedKeys = setOf(pinnedKey), nowMs = now),
        )
        val flatIds = ids(flattenRecentSessions(partition.active))
        assertFalse("v1" in flatIds)
        assertFalse("v2" in flatIds)
        assertEquals(listOf(pinnedKey), resolvePinnedSessions(listOf(pinnedKey), drawer).map { key(it.summary) })
    }
}

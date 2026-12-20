package app.pi.ui.screens

import app.pi.i18n.PiLocale
import app.pi.runtime.WorkspaceChoice
import app.pi.session.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Settings → Messages → Session archive (openspec sessions-archive-and-chat-pin task 3.1): picker
 * labels, the `Manage archived (N)` row and the shared count source that keeps N equal to the
 * drawer's bottom `Archived` row.
 */
class SessionArchiveSettingsTest {
    private val code = "/Users/r/Code"
    private val now = 1_000L * ARCHIVE_DAY_MS
    private val zh = PiLocale.isZh

    private fun row(cwd: String, id: String, lastActivity: Long = now, name: String? = null, isCurrent: Boolean = false) =
        SessionSummary(
            file = File("/s/${cwd.substringAfterLast('/')}/$id.jsonl"), id = id, cwd = cwd, cwdShort = cwd, pathShort = id,
            startedAt = 0, lastActivityAt = lastActivity, name = name, firstMessage = "first $id", messageCount = 3,
            parentSession = null, isCurrent = isCurrent, depth = 0, isLast = true, ancestorContinues = emptyList(),
        )

    // ------------------------------------------------------------ picker labels --

    @Test fun pickerOffersOffThenDayThresholdsInOrder() {
        val choices = autoArchiveDayChoices()
        assertEquals(listOf(AUTO_ARCHIVE_OFF, 7, 14, 30, 90), choices.map { it.first })
        assertEquals(if (zh) "关闭" else "Off", choices.first().second)
        assertEquals(if (zh) "30 天" else "30 days", autoArchiveDaysLabel(30))
    }

    @Test fun unknownThresholdReadsAsOff() {
        assertEquals(autoArchiveDaysLabel(AUTO_ARCHIVE_OFF), autoArchiveDaysLabel(3))
        assertEquals(autoArchiveDaysLabel(AUTO_ARCHIVE_OFF), autoArchiveDaysLabel(-1))
    }

    // ------------------------------------------------------- Manage archived (N) --

    @Test fun manageArchivedHidesZeroCount() {
        val bare = if (zh) "管理已归档" else "Manage archived"
        assertEquals(bare, manageArchivedTitle(null))
        // An archived folder whose sessions all stay visible (e.g. the open project) counts no sessions.
        assertEquals(bare, manageArchivedTitle(ArchivedFooterCounts(projects = 1, sessions = 0)))
        assertEquals(if (zh) "管理已归档（18）" else "Manage archived (18)", manageArchivedTitle(ArchivedFooterCounts(2, 18)))
    }

    @Test fun manageArchivedSupportingIsTheDrawerFooterLabel() {
        val counts = ArchivedFooterCounts(projects = 2, sessions = 18)
        assertEquals(archivedFooterLabel(counts), manageArchivedSupporting(counts))
        assertTrue(manageArchivedSupporting(null).isNotBlank())
    }

    // ------------------------------------------------------------- count source --

    @Test fun currentCwdsAreCanonicalAndDistinct() {
        assertEquals(
            listOf(WorkspaceChoice.canonicalSessionCwd("/root/project")),
            drawerCurrentCwds("/root/project", "/root/project"),
        )
        assertEquals(
            listOf(WorkspaceChoice.canonicalSessionCwd("/root/project"), WorkspaceChoice.canonicalSessionCwd("$code/pi-android")),
            drawerCurrentCwds("/root/project", "$code/pi-android"),
        )
        assertEquals(1, drawerCurrentCwds("/root/project", null).size)
    }

    @Test fun runningKeysMatchGuestPathsOnly() {
        val a = row("$code/app", "a")
        val b = row("$code/app", "b")
        val guest = mapOf(a.file to "/guest/a.jsonl", b.file to "/guest/b.jsonl")
        assertEquals(emptySet<String>(), runningSessionKeysOf(listOf(a, b), emptySet(), guest::get))
        assertEquals(setOf(a.file.absolutePath), runningSessionKeysOf(listOf(a, b), setOf("/guest/a.jsonl"), guest::get))
    }

    @Test fun localGroupsAreTheDrawerGroups() {
        val rows = listOf(row("$code/app", "cur", isCurrent = true), row("$code/voice", "v1"))
        val current = drawerCurrentCwds("$code/app", null)
        val shared = drawerSessionGroups(
            rows = rows, currentCwds = current, workspacesRoot = "", labels = emptyMap(), activeFile = "cur.jsonl",
            unfiltered = true, projectSort = ProjectGroupSort.Recent, studioActive = false, studioIndex = null,
            currentIsScratch = false,
        )
        val direct = buildSessionGroups(rows, current, "", emptyMap(), "cur.jsonl", withEmptyCurrent = true)
        assertEquals(direct, shared)
    }

    /** Settings leaves out folder labels; the archived counts must not depend on them. */
    @Test fun settingsCountEqualsDrawerFooterCount() {
        val rows = listOf(
            row("$code/app", "cur", isCurrent = true),
            row("$code/app", "old", lastActivity = now - 40 * ARCHIVE_DAY_MS),
            row("$code/voice", "v1", lastActivity = now - 60 * ARCHIVE_DAY_MS),
            row("$code/voice", "v2", lastActivity = now - 50 * ARCHIVE_DAY_MS, name = "kept"),
            row("$code/blog", "b1"),
        )
        val current = drawerCurrentCwds("$code/app", null)
        val inputs = SessionArchiveInputs(
            archivedProjectCwds = setOf("$code/blog"),
            autoArchiveDays = 30,
            keepNamed = false,
            nowMs = now,
            activeFile = "cur.jsonl",
        )
        fun groups(root: String, labels: Map<String, String>) = drawerSessionGroups(
            rows = rows, currentCwds = current, workspacesRoot = root, labels = labels, activeFile = "cur.jsonl",
            unfiltered = true, projectSort = ProjectGroupSort.Recent, studioActive = false, studioIndex = null,
            currentIsScratch = false,
        )
        val drawer = archivedFooterCounts(partitionArchivedGroups(groups(code, mapOf("$code/voice" to "Voice Bar")), inputs))
        val settings = archivedFooterCounts(partitionArchivedGroups(groups("", emptyMap()), inputs))
        assertEquals(drawer, settings)
        // old (auto), v1 + v2 (auto, keepNamed off), b1 (project archived); voice and blog roll up.
        assertEquals(ArchivedFooterCounts(projects = 2, sessions = 4), settings)
    }

    @Test fun nothingArchivedShowsNoCount() {
        val rows = listOf(row("$code/app", "cur", isCurrent = true), row("$code/voice", "v1"))
        val groups = drawerSessionGroups(
            rows = rows, currentCwds = drawerCurrentCwds("$code/app", null), workspacesRoot = "", labels = emptyMap(),
            activeFile = "cur.jsonl", unfiltered = true, projectSort = ProjectGroupSort.Recent, studioActive = false,
            studioIndex = null, currentIsScratch = false,
        )
        val counts = archivedFooterCounts(partitionArchivedGroups(groups, SessionArchiveInputs(nowMs = now)))
        assertNull(counts)
        assertEquals(if (zh) "管理已归档" else "Manage archived", manageArchivedTitle(counts))
    }
}

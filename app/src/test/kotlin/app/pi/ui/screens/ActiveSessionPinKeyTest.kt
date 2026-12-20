package app.pi.ui.screens

import app.pi.session.SessionLibrary
import app.pi.session.SessionSummary
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * openspec sessions-archive-and-chat-pin D6 / spec "Pin and unpin from the chat detail menu":
 * the chat menu's pin key must equal the drawer's `summary.file.absolutePath`.
 */
class ActiveSessionPinKeyTest {
    private val tmp = File(System.getProperty("java.io.tmpdir"), "pi-active-pin-key")

    /** A drawer row exactly as the library builds it from `session.list` (`summaryOf`). */
    private fun drawerRow(library: SessionLibrary, guestPath: String): SessionSummary {
        val progress = library.parseProgress(
            JsonObject(
                mapOf(
                    "scope" to JsonPrimitive("all"),
                    "loaded" to JsonPrimitive(1),
                    "total" to JsonPrimitive(1),
                    "rows" to JsonArray(
                        listOf(JsonObject(mapOf("path" to JsonPrimitive(guestPath), "id" to JsonPrimitive("id-1")))),
                    ),
                ),
            ),
        )
        return requireNotNull(progress?.rows?.single()) { guestPath }
    }

    private fun summary(file: String, current: Boolean) = SessionSummary(
        file = File(file),
        id = file,
        cwd = "/root/work",
        cwdShort = "work",
        pathShort = file,
        startedAt = 0,
        lastActivityAt = 0,
        name = null,
        firstMessage = "",
        messageCount = 1,
        parentSession = null,
        isCurrent = current,
    )

    @Test fun localGuestPathMapsToTheDrawerKey() {
        val local = SessionLibrary(File(tmp, "local/agent"), "/root/.pi/agent", null, { null })
        val guest = "/root/.pi/agent/sessions/--root-work--/2026-12-18T01-41-33-462Z_a.jsonl"
        val key = resolveActiveSessionPinKey(guest, { local.hostFileOf(it) }, emptyList())
        assertNotNull(key)
        assertEquals(drawerRow(local, guest).file.absolutePath, key)
    }

    @Test fun studioMacPathMapsToTheDrawerKey() {
        val studio = SessionLibrary(
            File(tmp, "studio-session-refs/link-1"),
            "/Users/ryder/.pi/agent",
            null,
            { null },
            extraSessionDirs = listOf("knowledge-sessions"),
        )
        for (
            guest in listOf(
                "/Users/ryder/.pi/agent/sessions/--Users-ryder-Code-pi-android--/2026-12-18T01-41-33-462Z_b.jsonl",
                "/Users/ryder/.pi/agent/knowledge-sessions/2026-12-17T23-10-39-197Z_c.jsonl",
            )
        ) {
            val key = resolveActiveSessionPinKey(guest, { studio.hostFileOf(it) }, emptyList())
            assertNotNull(guest, key)
            assertEquals(guest, drawerRow(studio, guest).file.absolutePath, key)
        }
    }

    @Test fun blankOrUnmappedPathFallsBackToTheCurrentRow() {
        val local = SessionLibrary(File(tmp, "local/agent"), "/root/.pi/agent", null, { null })
        val rows = listOf(summary("/x/other.jsonl", current = false), summary("/x/open.jsonl", current = true))
        for (file in listOf(null, "", "   ", "/elsewhere/not-a-session-root/a.jsonl")) {
            assertEquals(file.toString(), "/x/open.jsonl", resolveActiveSessionPinKey(file, { local.hostFileOf(it) }, rows))
        }
    }

    @Test fun nullWhenNothingResolves() {
        val rows = listOf(summary("/x/other.jsonl", current = false))
        assertNull(resolveActiveSessionPinKey(null, { null }, rows))
        assertNull(resolveActiveSessionPinKey("", { null }, emptyList()))
        assertNull(resolveActiveSessionPinKey("/root/.pi/agent/sessions/a.jsonl", { error("unmappable") }, emptyList()))
    }

    @Test fun chatMenuSeesManualAndProjectArchive() {
        val key = "/x/open.jsonl"
        assertEquals(true, chatSessionArchived(key, null, setOf(key), emptySet()))
        val projects = decodeArchivedProjectCwds("/root/work/")
        assertEquals(true, chatSessionArchived(key, "/root/work", emptySet(), projects))
        assertEquals(false, chatSessionArchived(key, null, emptySet(), projects))
        assertEquals(false, chatSessionArchived(key, "/root/other", setOf("/x/else.jsonl"), projects))
    }
}

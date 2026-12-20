package app.pi.ui.screens

import app.pi.session.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Unit tests for the Sessions drawer's Pinned section helpers (openspec sessions-drawer-pinned-section). */
class PinnedSessionsStoreTest {
    private fun row(dir: String, name: String) = SessionSummary(
        file = File("/refs/$dir/$name.jsonl"),
        id = name,
        cwd = "/Users/r/Code/$dir",
        cwdShort = dir,
        pathShort = name,
        startedAt = 0,
        lastActivityAt = 100,
        name = name,
        firstMessage = "",
        messageCount = 4,
        parentSession = null,
    )

    @Test fun toggleAddsToFrontAndRemovesExisting() {
        val step1 = togglePinnedKey(emptyList(), "/a.jsonl")
        assertEquals(listOf("/a.jsonl"), step1)
        val step2 = togglePinnedKey(step1, "/b.jsonl")
        assertEquals(listOf("/b.jsonl", "/a.jsonl"), step2)
        val step3 = togglePinnedKey(step2, "/a.jsonl")
        assertEquals(listOf("/b.jsonl"), step3)
    }

    @Test fun toggleIgnoresBlankAndHonorsMaxCap() {
        assertEquals(listOf("/a.jsonl"), togglePinnedKey(listOf("/a.jsonl"), "   "))
        val capped = togglePinnedKey(listOf("/b.jsonl", "/a.jsonl"), "/c.jsonl", maxPinned = 2)
        assertEquals(listOf("/c.jsonl", "/b.jsonl"), capped)
    }

    @Test fun encodeDecodeRoundTripsAndDeduplicates() {
        val encoded = encodePinnedKeys(listOf("/b.jsonl", " ", "/a.jsonl", "/b.jsonl"))
        assertEquals(listOf("/b.jsonl", "/a.jsonl"), decodePinnedKeys(encoded))
        assertTrue(decodePinnedKeys(null).isEmpty())
        assertTrue(decodePinnedKeys("  \n  ").isEmpty())
    }

    @Test fun resolvePreservesPinOrderAndAttachesGroup() {
        val piRow = row("pi-android", "drawer")
        val vbRow = row("VoiceBar", "dictation")
        val scratchRow = row("knowledge-sessions", "ideas")
        val groups = listOf(
            SessionGroup("/Users/r/Code/HomeAgentic/PiChat", "Scratch", listOf(scratchRow), current = false, scratch = true),
            SessionGroup("/Users/r/Code/pi-android", "pi-android", listOf(piRow), current = true),
            SessionGroup("/Users/r/Code/VoiceBar", "VoiceBar", listOf(vbRow), current = false),
        )
        val keys = listOf(vbRow.file.absolutePath, "/missing/deleted.jsonl", scratchRow.file.absolutePath, piRow.file.absolutePath)
        val resolved = resolvePinnedSessions(keys, groups)
        assertEquals(listOf("dictation", "ideas", "drawer"), resolved.map { it.summary.name })
        assertEquals(listOf("VoiceBar", "Scratch", "pi-android"), resolved.map { it.group.label })
        assertTrue(resolved[1].group.scratch)
    }

    @Test fun resolveRespectsCurrentProjectScopedGroups() {
        val piRow = row("pi-android", "drawer")
        val vbRow = row("VoiceBar", "dictation")
        val currentOnly = listOf(SessionGroup("/Users/r/Code/pi-android", "pi-android", listOf(piRow), current = true))
        val resolved = resolvePinnedSessions(listOf(vbRow.file.absolutePath, piRow.file.absolutePath), currentOnly)
        assertEquals(listOf("drawer"), resolved.map { it.summary.name })
    }
}

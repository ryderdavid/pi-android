package app.pi.studio.library

import app.pi.ui.decodeArchiveChatStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryRecordTest {
    private val id = "01a29fb9-17e3-704d-b1c5-dd0d2cb4edb7"
    private val name = "2026-12-22T21-47-17-348Z_$id.jsonl"

    @Test fun phoneAndMacPathsShareOneKey() {
        assertEquals(id, sessionRecordKey("/data/user/0/pi.mac/files/refs/sessions/$name"))
        assertEquals(id, sessionRecordKey("/Users/r/.pi/agent/sessions/$name"))
        assertEquals(id, sessionRecordKey("/Users/r/.pi/agent/sessions/--Users-r-Code-reader--/$name"))
        assertEquals(id, sessionRecordKey(id))
        assertEquals("/refs/a/one.jsonl", sessionRecordKey("/refs/a/one.jsonl"))
    }

    @Test fun pendingArchiveUsesTheMacClockAndCanBeUndone() {
        val json = Json.parseToJsonElement("""{"now":1000,"revision":1,"sessions":{"a":{"at":6000}},"projects":{"/c/p":{"at":1}},"pins":["x"],"policy":null}""").jsonObject
        val r = decodeLibrary(json, receivedAt = 501_000)
        assertEquals(emptySet<String>(), r.archivedAt(505_999))
        assertEquals(506_000L, r.nextChange(501_000))
        assertEquals(setOf("a"), r.archivedAt(506_000))
        assertEquals(emptyMap<String, Long>(), r.with(listOfNotNull(LibraryChanges.session("1", "unarchive", "a", 502_000))).sessions)
    }

    @Test fun waitingChangesSurviveARestartAndApplyInOrder() {
        val changes = listOfNotNull(
            LibraryChanges.session("1", "archive", "/x/$name", 100, delayMs = 5_000),
            LibraryChanges.session("2", "pin", "p", 100),
            LibraryChanges.session("3", "pin", "q", 100),
            LibraryChanges.session("4", "unpin", "p", 100),
            LibraryChanges.project("5", "archiveProject", "/c/p/", 100),
        )
        val back = decodeChanges(encodeChanges(changes))
        assertEquals(changes, back)
        val r = LibraryRecord().with(back)
        assertEquals(mapOf(id to 5_100L), r.sessions)
        assertEquals(listOf("q"), r.pins)
        assertEquals(setOf("/c/p"), r.projects)
        assertNull(LibraryChanges.session("6", "pin", "/refs/unsaved.jsonl", 0))
    }

    @Test fun migrationKeepsPinOrderAndTheMacsPolicy() {
        fun copy(at: Long) = LibraryChanges.migration("i", setOf("a"), setOf("/c/p", "/data/data/pi/files/w"), listOf("new", "old"), 30, false, at)
        val r = LibraryRecord(policyDays = 7).with(copy(1))
        assertEquals(listOf("new", "old"), r.pins)
        assertEquals(setOf("/c/p"), r.projects)
        assertEquals(7, r.policyDays)
        assertEquals(copy(1).map { it.op }, copy(2).map { it.op })
        assertEquals(copy(1).size, copy(1).map { it.op }.toSet().size)
    }

    @Test fun undoCountsWholeSecondsDown() {
        assertEquals(10, undoSecondsLeft(until = 10_000, now = 0))
        assertEquals(10, undoSecondsLeft(until = 10_000, now = 1))
        assertEquals(9, undoSecondsLeft(until = 10_000, now = 1_000))
        assertEquals(1, undoSecondsLeft(until = 10_000, now = 9_999))
        assertEquals(0, undoSecondsLeft(until = 10_000, now = 10_000))
        assertEquals(0, undoSecondsLeft(until = 10_000, now = 60_000))
    }

    @Test fun archiveStatusDecodes() {
        assertEquals("a", decodeArchiveChatStatus("""{"op":"o","id":"a"}""")?.id)
        assertNull(decodeArchiveChatStatus("yes"))
        assertNull(decodeArchiveChatStatus(null))
    }
}

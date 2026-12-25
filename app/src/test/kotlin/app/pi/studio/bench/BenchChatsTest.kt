package app.pi.studio.bench

import app.pi.ui.extension.isQuietStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec bench-jump-and-gutter D4: which chat the button opens. */
class BenchChatsTest {
    private fun chat(id: String, name: String? = id) = SpecChat("/s/2026-01-01T00-00-00-000Z_$id.jsonl", "repo:reader", "/r", name, "hello", 1, 2)
    private val newest = chat("aaaaaaaa")
    private val older = chat("bbbbbbbb")
    private fun jump(chats: List<SpecChat>?, current: String? = null, running: Set<String> = emptySet(), archived: Set<String> = emptySet()) =
        SpecJump.of(chats, current, running) { it.key in archived }

    @Test fun `the newest chat that is not archived is opened`() {
        assertEquals(SpecJump.Open(newest, false), jump(listOf(newest, older)))
        assertEquals(SpecJump.Open(older, false), jump(listOf(newest, older), archived = setOf("aaaaaaaa")))
    }

    @Test fun `a new chat stands in when there is none or all are archived`() {
        assertEquals(SpecJump.New(false), jump(emptyList()))
        assertEquals(SpecJump.New(true), jump(listOf(newest), archived = setOf("aaaaaaaa")))
        assertEquals(SpecJump.Unknown, jump(null))
    }

    @Test fun `a chat Pi is working in is never archived, and the open one is not a jump`() {
        assertEquals(SpecJump.Open(newest, true), jump(listOf(newest), running = setOf("aaaaaaaa"), archived = setOf("aaaaaaaa")))
        assertEquals(SpecJump.Here, jump(listOf(newest, older), current = "aaaaaaaa"))
        assertEquals(SpecJump.Open(newest, false), jump(listOf(newest, older), current = "bbbbbbbb"))
    }

    @Test fun `chats are read as drawer rows, and broken ones are left out`() {
        val parsed = BenchChats.parse(Json.parseToJsonElement("""{"chats":{"add-store":[
          {"file":"/s/2026-01-01T00-00-00-000Z_aaaaaaaa.jsonl","workspaceId":"repo:reader","cwd":"/r","name":null,"firstMessage":"Fix it","workedAt":5,"activeAt":6},
          {"workspaceId":"repo:reader"}],"fix-dock":[]}}""").jsonObject)
        assertEquals("Fix it", parsed.getValue("add-store").single().row().displayName)
        assertEquals("aaaaaaaa", parsed.getValue("add-store").single().key)
        assertTrue(parsed.getValue("fix-dock").isEmpty())
    }

    // openspec show-session-work D5.
    @Test fun `a running chat that moved on is not working on this now, and is not named as another chat on it`() {
        val moved = newest.copy(current = false)
        assertEquals(SpecJump.Open(moved, false), jump(listOf(moved), running = setOf("aaaaaaaa")))
        assertEquals(older, BenchChats.alsoOn(listOf(moved, older), null) { false })
        assertEquals(null, BenchChats.alsoOn(listOf(newest, older), "aaaaaaaa") { it.key == "bbbbbbbb" })
    }

    @Test fun `claims name one chat per bead, and are unknown from an older Mac service`() {
        val chat = """{"file":"/s/2026-01-01T00-00-00-000Z_aaaaaaaa.jsonl","workspaceId":"repo:reader","current":false}"""
        fun claims(json: String) = BenchChats.claims(Json.parseToJsonElement(json).jsonObject)
        val read = claims("""{"chats":{},"claims":{"demo-1":$chat,"demo-2":{}}}""")!!
        assertEquals(setOf("demo-1"), read.keys)
        assertFalse(read.getValue("demo-1").current)
        assertEquals(null, claims("""{"chats":{}}"""))
    }

    @Test fun `only the healthy Beads status is quiet`() {
        assertTrue(isQuietStatus("beads", "\u001b[2mbeads: enabled\u001b[0m"))
        assertFalse(isQuietStatus("beads", "beads: init needed"))
        assertFalse(isQuietStatus("other", "beads: enabled"))
    }
}

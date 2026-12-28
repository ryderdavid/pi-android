package app.pi.studio.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec link-handoff-chats D4 and D5. */
class HandoffLinksTest {
    private fun links(json: String) = HandoffLinks.parse(Json.parseToJsonElement(json).jsonObject)
    private fun chat(name: String?, more: String = "") =
        """{"file":"/s/2026_a.jsonl","workspaceId":"worktree:reader:x","cwd":"/c","name":${name?.let { "\"$it\"" }},"firstMessage":"Read the proposal","workedAt":1,"activeAt":2$more}"""

    @Test fun theNewestWorkerOfACardIsChosen() {
        val read = links("""{"source":null,"workers":[${chat("Second", ""","state":"waiting","brief":"b1"""")},${chat("First", ""","state":"idle","brief":"b1"""")},${chat("tidy", ""","state":"new","brief":null""")}]}""")
        assertEquals("Second", read.workerFor("b1")?.name)
        assertNull(read.workerFor("other"))
        assertEquals(listOf(HandoffChatState.Waiting, HandoffChatState.Idle, HandoffChatState.New), read.workers.map { it.state })
        assertEquals("worktree:reader:x", read.workers[0].chat.workspaceId)
        assertTrue(read.any)
    }

    @Test fun aSourceWithoutANameIsCalledByItsFirstMessage() {
        val read = links("""{"source":${chat(null, ""","state":"working"""")},"workers":[]}""")
        assertEquals("Read the proposal", read.source?.name)
        assertEquals(HandoffChatState.Working, read.source?.state)
    }

    @Test fun whatCannotBeReadIsLeftOut() {
        assertFalse(links("{}").any)
        assertFalse(links("""{"source":null,"workers":[{"name":"no file"},7]}""").any)
        assertEquals(HandoffChatState.Idle, links("""{"source":${chat("A", ""","state":"later"""")},"workers":[]}""").source?.state)
    }
}

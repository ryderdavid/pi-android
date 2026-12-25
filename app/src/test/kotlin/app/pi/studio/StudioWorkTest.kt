package app.pi.studio

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** openspec show-session-work D1, D2: what a chat's row says it is on. */
class StudioWorkTest {
    private fun parse(json: String) = StudioWork.parse(Json.parseToJsonElement(json).jsonObject)

    @Test fun `work is kept by record key, and empty work is left out`() {
        val work = parse("""{"chats":{
          "/s/2026-01-01T00-00-00-000Z_aaaaaaaa.jsonl":{"change":"add-store","issue":{"id":"demo-1","title":"Keep it"}},
          "/s/2026-01-01T00-00-00-000Z_bbbbbbbb.jsonl":{"change":null,"issue":{"id":"demo-2","title":"Loose"}},
          "/s/2026-01-01T00-00-00-000Z_cccccccc.jsonl":{"change":null,"issue":null}}}""")
        assertEquals(setOf("aaaaaaaa", "bbbbbbbb"), work.keys)
        assertEquals("add-store", work.getValue("aaaaaaaa").label)
        assertEquals("Loose", work.getValue("bbbbbbbb").label)
        assertEquals(emptyMap<String, ChatWork>(), parse("{}"))
    }
}

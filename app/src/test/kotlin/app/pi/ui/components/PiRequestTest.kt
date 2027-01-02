package app.pi.ui.components

import app.pi.studio.agent.AgentBlock
import app.pi.studio.agent.AgentJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec draw-readable-approvals: what the line afterwards says is what the Mac knows, and nothing is cut without a word. */
class PiRequestTest {
    private fun card(vararg states: String) = PiRequest(tone = "add", yes = "Add", items = states.mapIndexed { i, s -> "ABCDE"[i].toString().let { PiRequestItem(call = it, item = it, done = "Added $it", state = s) } })
    private fun line(state: String, vararg states: String) = card(*states).ended(state).let { "${it.first}: ${it.second} · ${it.third}" }

    @Test fun theLineNeverSaysMoreThanIsKnown() {
        java.util.Locale.setDefault(java.util.Locale.ENGLISH)
        assertEquals("Done: Added A · Approved", line("approved", "done"))
        assertEquals("Done: Added A and B · Approved, without C", line("approved", "done", "done", "left"))
        assertEquals("Waits: A · Approved, being done", line("approved", "doing"))
        assertEquals("Waits: A and B · Approved, being done", line("approved", "done", "doing"))
        assertEquals("No: A · Approved, but it did not work", line("approved", "failed"))
        assertEquals("No: Added A · Approved, but B did not work", line("approved", "done", "failed"))
        assertEquals("Unsure: A · Approved, but how it ended is not known", line("approved", "unsure"))
        assertEquals("No: A and B · Refused, nothing was done", line("denied", "", ""))
        assertEquals("No: A · Not answered, nothing was done", line("expired", ""))
        assertEquals("Done: Added A · Approved, always from now on", card("done").ended("approved", true).let { "${it.first}: ${it.second} · ${it.third}" })
        assertEquals("Done: Added A, B, C and 2 more · Approved", line("approved", "done", "done", "done", "done", "done"))
    }

    @Test fun aLongValueSaysThatItIsShortened() {
        assertNull(shortened("x".repeat(260)))
        val text = "word ".repeat(100); val short = shortened(text)!!
        assertTrue(short.endsWith("word…") && short.length in 200..221)
        assertEquals(0, shortened("a" + "\uD83D\uDE00".repeat(200))!!.dropLast(1).drop(1).length % 2)
    }

    @Test fun aCardFromTheMacIsReadAndAnythingElseIsNone() {
        val block = AgentJson.decodeFromString(AgentBlock.serializer(), """{"kind":"approval","effectId":"e","title":"T","state":"pending","request":{"tone":"add","place":"P","service":"S","yes":"Add","items":[{"call":"1","title":"T","item":"i","done":"d","rows":[{"label":"Phone","value":"1","id":null}],"exact":"x","new":1}]}}""")
        assertEquals("Phone", block.request!!.items[0].rows[0].label)
        assertNull(PiRequest.of(AgentJson.parseToJsonElement("""{"items":[]}"""))); assertNull(PiRequest.of(AgentJson.parseToJsonElement("7"))); assertNull(PiRequest.of(null))
    }
}

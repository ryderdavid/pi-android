package app.pi.studio.research

import app.pi.protocol.AssistantText
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.UserMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec graphics-library D21: a chart and its short answer while the model writes them. */
class ChartWritingTest {
    /** The chart of the owner's question of 2027-01-01, as the model wrote it. */
    private val whole = javaClass.getResource("/chart-call.json")!!.readText()
    private val args = Json.parseToJsonElement(whole).jsonObject
    private fun call(id: String, status: ToolStatus, writing: String? = null, args: JsonObject? = null, details: JsonObject? = null, tool: String = "chart") = ToolCall(id, 1, id, tool, args, status, writing = writing, details = details)

    @Test fun whatIsOpenIsClosedAndAValueThatMayGoOnIsLeftOut() {
        fun read(s: String, open: Boolean = false) = UnfinishedJson.read(s, open)?.toString()
        assertEquals("""{"a":[1,2]}""", read("""{"a":[1,2,3""")); assertEquals("""{"a":[1,2,3]}""", read("""{"a":[1,2,3]"""))
        assertEquals("{}", read("""{"a":"half""")); assertEquals("""{"a":"half"}""", read("""{"a":"half""", true)); assertEquals("""{"a":true}""", read("""{"a":true,"b":fal""")); assertEquals("{}", read("""{"a"""))
        assertEquals("""{"a":"x\"y"}""", read("""{"a":"x\"y""" + "\\", true)); assertEquals("""{"a":"°"}""", read("""{"a":"\u00b0\u00""", true)); assertEquals("""{"a":-1.5,"b":null}""", read("""{"a":-1.5,"b":null}"""))
        assertNull(read("no json")); assertNull(read("")); assertNull(read("""{"a":oops}"""))
    }

    @Test fun cutOffAnywhereItOnlyGrows() {
        var answer = ""; var points = 0; var top: String? = null; var charts = 0
        for (n in 1..whole.length) {
            val now = CallWriting.of("chart", whole.take(n))
            now.answer?.let { assertTrue("$n: $it", it.startsWith(answer)); answer = it }
            val html = now.html ?: continue; charts++
            val begins = html.substringBefore("<div id=\"c\">"); if (top == null) top = begins; assertEquals("its beginning never changes, or the page would be loaded anew", top, begins)
            val spec = Json.parseToJsonElement(html.substringAfter("getElementById('c'),").substringBeforeLast(")</script>")).jsonObject
            assertEquals(JsonPrimitive(true), spec["unfinished"]); val size = spec["rows"]!!.jsonArray.toString().length; assertTrue(size >= points); points = size
        }
        assertEquals(args["answer"], JsonPrimitive(answer)); assertTrue("it is there early: $charts of ${whole.length}", charts > whole.length / 2)
        val end = CallWriting.chart(args)!!; assertTrue("unfinished" !in end); assertTrue(end.contains("<h3>The worst is over before sunrise Saturday</h3>")); assertTrue(end.contains("99%"))
        assertEquals("only a chart is drawn from its call", null, CallWriting.of("page", whole).html)
    }

    @Test fun theChartStandsFromItsFirstValuesUntilTheAnswerHasIt() {
        val first = researchPlate(listOf(call("c1", ToolStatus.Pending, writing = whole.take(900))))!!; assertEquals("drawing", first.step); assertNotNull(first.html); assertEquals("c1", first.call)
        assertTrue(researchPlate(listOf(call("c0", ToolStatus.Pending, writing = "{\"name\":\"p")))!!.let { it.html == null && it.waits && it.step == "drawing" })
        assertEquals("checking", researchPlate(listOf(call("c1", ToolStatus.Pending, args = args)))!!.step)
        val made = call("c1", ToolStatus.Success, args = args, details = JsonObject(mapOf("html" to JsonPrimitive("<from the Mac>")))); researchPlate(listOf(made))!!.let { assertEquals("made", it.step); assertEquals("<from the Mac>", it.html) }
        // Looked at again: what stands goes on standing until the new one is complete.
        researchPlate(listOf(made, call("c2", ToolStatus.Pending, writing = whole.take(900))))!!.let { assertEquals("again", it.step); assertEquals("<from the Mac>", it.html); assertEquals("the same place", "c1", it.call) }
        researchPlate(listOf(made, call("c2", ToolStatus.Pending, args = args)))!!.let { assertEquals("again", it.step); assertEquals(CallWriting.chart(args), it.html) }
        assertEquals("an error of the first is put right in its place", "again", researchPlate(listOf(call("c1", ToolStatus.Error, args = args)))!!.step)
    }

    @Test fun theShortAnswerStandsBeforeTheCallThatHoldsIt() {
        val answer = "The heavy rain falls in the early hours"; val asked = UserMessage("u", 1, "Go deeper."); val before = AssistantText("a0", 1, "An earlier answer that is long enough to count as one that he has read.")
        fun shown(vararg items: app.pi.protocol.TranscriptItem) = answerFirst(listOf(before, asked) + items).drop(2)
        val writing = call("c1", ToolStatus.Pending, writing = whole.take(300)); shown(writing).let { assertEquals(2, it.size); (it[0] as AssistantText).let { a -> assertTrue(a.streaming); assertTrue(a.text.startsWith(answer)); assertEquals("c1/answer", a.key) }; assertEquals(writing, it[1]) }
        shown(call("c1", ToolStatus.Pending, args = args)).let { assertFalse((it[0] as AssistantText).streaming) }
        assertEquals("a page that is ordered has its answer, too", 2, shown(call("p", ToolStatus.Pending, writing = whole.take(300), tool = "page")).size)
        assertEquals("nothing is written of it yet", 1, shown(call("c1", ToolStatus.Pending, writing = "{\"name\":")).size); assertEquals("once it is a message", 2, shown(AssistantText("a1", 2, answer + " of Saturday."), writing).size); assertEquals(2, shown(AssistantText("a1", 2, "x".repeat(70)), writing).size)
        assertEquals("a few words on the way are not the answer", 3, shown(AssistantText("a1", 2, "Let me look."), writing).size); assertEquals(1, shown(call("c1", ToolStatus.Success, args = args)).size); assertEquals(1, shown(call("b", ToolStatus.Pending, writing = null, tool = "bash")).size)
    }
}

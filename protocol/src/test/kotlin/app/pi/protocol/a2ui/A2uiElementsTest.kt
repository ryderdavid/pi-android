package app.pi.protocol.a2ui

import dev.ynagai.a2ui.core.protocol.CreateSurfaceMessage
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Test

class A2uiElementsTest {
    @Test fun sharedCases() {
        val file = Json.parseToJsonElement(javaClass.getResource("/elements/cases.json")!!.readText()).jsonObject
        val frame = file.getValue("frame")
        val wrong = ArrayList<String>()
        var n = 0
        for (c in file.getValue("cases").jsonArray.map { it.jsonObject }) {
            val make = c["make"]?.jsonPrimitive?.int
            val parts: List<JsonElement> = if (make == null) c.getValue("components").jsonArray.let { l -> if (l.any { it.jsonObject["id"]!!.jsonPrimitive.content == "root" }) l else listOf(frame) + l } else {
                val ids = (0 until make).map { "t$it" }
                val lists = ids.chunked(50).mapIndexed { i, l -> buildJsonObject { put("id", "l$i"); put("component", "Column"); putJsonArray("children") { l.forEach { add(it) } } } }
                listOf(frame, buildJsonObject { put("id", "a"); put("component", "Column"); putJsonArray("children") { lists.indices.forEach { add("l$it") } } }) + lists + ids.map { buildJsonObject { put("id", it); put("component", "Text"); put("text", "x") } }
            }
            val line = buildJsonObject { put("version", "1.0"); putJsonObject("createSurface") { put("surfaceId", "s"); put("catalogId", "pi.chat/v1"); put("components", JsonArray(parts)) } }.toString()
            val message = (A2uiWire.parse(line) as A2uiWire.Line.Message).message as CreateSurfaceMessage
            val why = A2uiElements.refusal(message.components!!, message.dataModel)
            val want = c.getValue("refused").jsonPrimitive.contentOrNull
            if (if (want == null) why != null else why == null || want !in why) wrong += "${c["name"]}: wanted $want, got $why"
            n++
        }
        println("judged $n cases")
        assertEquals("", wrong.joinToString("\n"))
    }
}

package app.pi.protocol.a2ui

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AnswerMathTest {
    private fun calc(s: String, n: Double = 12.0) = AnswerMath.evaluate(Json.parseToJsonElement(s)) { n }

    @Test fun amountsAndAngles() {
        for (months in 3..48) {
            val payment = calc("""{"op":"round","args":[{"op":"div","args":[414500,{"path":"/ui/n"}]}]}""", months.toDouble())!!
            assertEquals((414500 + months / 2) / months, payment.toInt())
        }
        assertEquals(30.0, calc("""{"op":"mul","args":[0.25,{"@path":"/ui/t"}]}""", 120.0))
        assertEquals(3.0, calc("""{"op":"choose","args":[0,2,3]}"""))
    }

    @Test fun rejectsUnsafeAndUndefinedValues() {
        listOf("""{"op":"div","args":[1,0]}""", """{"op":"fetch","args":[1]}""", """{"path":"/admin"}""", """{"op":"mul","args":[1e10,1e10]}""",
            """{"op":"clamp","args":[1,5,0]}""", """{"op":"round","args":[""".repeat(6) + "1" + "]}".repeat(6)).forEach { assertNull(it, calc(it)) }
    }

    @Test fun liveSurfacesKeepValidation() {
        val body = """{"version":"1.0","createSurface":{"surfaceId":"answer-1","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Element","name":"QuickView","version":1,"live":true,"title":"Distance","child":"w"},{"id":"w","component":"Words","text":"{} km","calc":{"op":"mul","args":[2,{"@path":"/ui/n"}]}}],"dataModel":{"ui":{"n":80}}}}"""
        fun root(s: String) = A2uiSessionFold().feed(listOf(A2uiFenceSource("a#0", s, true))).view.rootTypes["answer-1"]
        assertEquals("Element", root(body))
        assertEquals("Card", root(body.replace("mul", "fetch")))
        assertEquals("Card", root(body.replace("\"live\":true,", "")))
    }

    @Test fun exactImageAddress() {
        val url = "https://example.com/a?fit=(300)"
        assertEquals(listOf(url), A2uiOutbound.urlsIn("($url).").toList())
        assertFalse(A2uiOutbound.autoLoads(url.dropLast(1), setOf(url)))
    }
}

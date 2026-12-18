package app.pi.ui.a2ui

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class A2uiCanvasTest {
    @Test fun `the CSP and the bridge come before the model's HTML`() {
        val doc = A2uiCanvas.document("<meta http-equiv=\"Content-Security-Policy\" content=\"default-src *\"><script>fetch('https://x')</script>")
        val csp = doc.indexOf(A2uiCanvas.CSP)
        assertTrue(csp in 0 until doc.indexOf("<body>"))
        assertTrue("the strict policy is default-src 'none'", A2uiCanvas.CSP.startsWith("default-src 'none'"))
        assertTrue("no network source is ever allowed", !A2uiCanvas.CSP.contains("http") && !A2uiCanvas.CSP.contains("connect-src"))
        assertTrue(doc.indexOf("window.pi.canvas") in 0 until doc.indexOf("<body>"))
    }

    @Test fun `receipt line names the canvas and the payload's fields`() {
        assertEquals("Solar: panels, battery", canvasSummary("Solar", JsonObject(mapOf("panels" to JsonPrimitive(12), "battery" to JsonPrimitive(true)))))
        assertEquals("Solar: submitted", canvasSummary("Solar", JsonPrimitive(3)))
    }

    @Test fun `caps match D8`() {
        assertEquals(512 * 1024, A2uiCanvas.MAX_BYTES)
    }
}

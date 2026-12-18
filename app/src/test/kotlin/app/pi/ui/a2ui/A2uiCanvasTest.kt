package app.pi.ui.a2ui

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun `only the canvas's own top-level document gets through`() {
        assertTrue("the data: document loadDataWithBaseURL creates must load", A2uiCanvas.admits("data", mainFrame = true))
        assertTrue(A2uiCanvas.admits("DATA", mainFrame = true))
        assertFalse("a data: subframe is still refused", A2uiCanvas.admits("data", mainFrame = false))
        for (scheme in listOf("https", "http", "file", "content", "blob", "javascript", null))
            assertFalse("$scheme is refused", A2uiCanvas.admits(scheme, mainFrame = true) || A2uiCanvas.admits(scheme, mainFrame = false))
    }

    @Test fun `theme colours sit after the CSP and before the model's HTML`() {
        val doc = A2uiCanvas.document("<style>body{background:red}</style><p>hi</p>", CanvasColors("#14161A", "#E6E8EB", dark = true))
        val base = doc.indexOf("background:#14161A")
        assertTrue(base > doc.indexOf(A2uiCanvas.CSP))
        assertTrue("the model's own CSS comes later and wins", base < doc.indexOf("background:red"))
        assertTrue(doc.contains("color-scheme:dark"))
        assertFalse("no colours without a theme", A2uiCanvas.document("<p>hi</p>").contains("color-scheme"))
        assertEquals("#14161A", cssHex(0xFF14161A.toInt()))
    }

    @Test fun `caps match D8`() {
        assertEquals(512 * 1024, A2uiCanvas.MAX_BYTES)
    }
}

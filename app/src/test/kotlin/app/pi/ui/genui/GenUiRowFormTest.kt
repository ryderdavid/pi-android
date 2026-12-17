package app.pi.ui.genui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenUiRowFormTest {
    @Test fun `comparison rows may be flat arrays with the label first`() {
        val parsed = parseGenBlock(
            """{"type":"comparison","columns":["A","B"],"rows":[["Setup","Low","High"],["Offline","yes"]]}""",
            closed = true,
        )
        assertTrue(parsed is GenParse.Ok)
        val block = (parsed as GenParse.Ok).block as GenBlock.Comparison
        assertEquals("Setup", block.rows[0].label)
        assertEquals(listOf("Low", "High"), block.rows[0].cells)
        assertEquals(listOf("yes", ""), block.rows[1].cells)
    }
}

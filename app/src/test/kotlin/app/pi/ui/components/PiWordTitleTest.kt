package app.pi.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PiWordTitleTest {
    private fun word(name: String) = name.take(PiWordTitle.wordEnd(name))

    @Test fun `the word in capitals at the start is found`() {
        assertEquals("KANBAN", word("KANBAN Month view fixes"))
        assertEquals("ÉCLAIR", word("ÉCLAIR Recipe for two"))
    }

    @Test fun `other names stay as they are`() {
        for (name in listOf("", "Fix the login bug", "CI/CD for merges", "AI news", "KANBAN", "KANBAN ", "Kanban board", "2027 plans", "修复登录 问题")) assertEquals(name, "", word(name))
    }

    @Test fun `the text itself does not change`() {
        assertEquals("KANBAN Month view fixes", PiWordTitle.text("KANBAN Month view fixes").text)
    }
}

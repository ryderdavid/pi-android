package app.pi.ui.a2ui

import app.pi.i18n.PiLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SignOffMarksTest {
    @Test fun `the button says what sending does`() {
        val en = !PiLocale.isZh
        if (!en) return
        assertNull(SignOffMarks.button(0, 0, 4))
        assertEquals("Close 3, fix 1", SignOffMarks.button(3, 1, 4))
        assertEquals("Close 2, leave 2", SignOffMarks.button(2, 0, 4))
        assertEquals("Fix 1, leave 3", SignOffMarks.button(0, 1, 4))
        assertEquals("Everything works, close it out", SignOffMarks.button(4, 0, 4))
        assertEquals("3 work, 1 problem", SignOffMarks.summary(3, 1, 4))
        assertEquals("1 works, 3 later", SignOffMarks.summary(1, 0, 4))
    }

    @Test fun `the sentence above the button says what closes`() {
        if (PiLocale.isZh) return
        val all = "When everything works, I’ll also archive the spec."; val rest = "The spec stays open until everything works."
        assertEquals(all, SignOffMarks.closing(4, 0, 4, all, rest)); assertEquals(all, SignOffMarks.closing(0, 0, 4, all, rest))
        assertEquals("Closes 3 tasks. $rest", SignOffMarks.closing(3, 1, 4, all, rest))
        assertEquals("Closes 1 task. $rest", SignOffMarks.closing(1, 0, 4, all, rest))
        assertEquals("Closes nothing yet. $rest", SignOffMarks.closing(0, 1, 4, all, rest))
        // A card from before this knows only what happens when everything works.
        assertEquals("Closes 3 tasks.", SignOffMarks.closing(3, 1, 4, all, null)); assertNull(SignOffMarks.closing(4, 0, 4, null, null))
    }

    @Test fun `a mark is one or the other, and can be taken back`() {
        val m = SignOffMarks().mark("a", true).mark("b", false).mark("a", false).mark("b", null)
        assertEquals(false, m.of("a")); assertNull(m.of("b"))
    }

    @Test fun `marks survive being written down, and damage counts as none`() {
        val m = SignOffMarks().mark("a", true).mark("b", false).copy(notes = mapOf("b" to "zu “langsam”\n慢"))
        assertEquals(m, SignOffMarks.decode(m.encode()))
        assertEquals(SignOffMarks(), SignOffMarks.decode("{"))
        assertEquals(SignOffMarks(), SignOffMarks.decode(null))
        assertEquals(setOf("a"), m.within(listOf("a")).works); assertEquals(emptySet<String>(), m.within(listOf("a")).problems)
    }
}

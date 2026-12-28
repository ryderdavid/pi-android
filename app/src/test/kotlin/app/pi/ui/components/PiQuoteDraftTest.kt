package app.pi.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.pi.ui.chat.quoted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PiQuoteDraftTest {
    private fun shown(text: String) = QuoteTransformation(Color.Red).filter(AnnotatedString(text)).text.text

    @Test fun `a quoted block shows without its markers`() {
        assertEquals("One\n\nTwo\n\nMy answer", shown(quoted("One\n\nTwo") + "My answer"))
        assertEquals(1, findDraftQuotes(quoted("One\n\nTwo") + "My answer").blocks.size)
    }

    @Test fun `text that is no quote stays as typed`() {
        for (text in listOf("", ">", "a > b", ">no space", "x\n>\ny", "->", "=> z", "1 >\n")) assertEquals(text, shown(text))
    }

    @Test fun `every offset maps into the text, in order, and back`() {
        for (text in listOf("> a", "> ", "> a\n>\n> b\n\nreply", "x\n> a\ny\n> b\n>", "> \n> ", "plain", "> a\n\n> b\n", ">\n> a")) {
            val result = QuoteTransformation(Color.Red).filter(AnnotatedString(text))
            val length = result.text.length
            var last = 0
            for (i in 0..text.length) {
                val t = result.offsetMapping.originalToTransformed(i)
                assertTrue("$i of ${text.length}", t in last..length)
                last = t
            }
            assertEquals(length, last)
            var lastOriginal = 0
            for (t in 0..length) {
                val i = result.offsetMapping.transformedToOriginal(t)
                assertTrue(i in lastOriginal..text.length)
                assertEquals(t, result.offsetMapping.originalToTransformed(i))
                lastOriginal = i
            }
            assertEquals(text.length, lastOriginal)
        }
    }

    @Test fun `backspace at the start of a quoted line leaves the quote`() {
        val before = TextFieldValue("> a\n> b", TextRange(6))
        val after = leaveQuoteOnBackspace(before, TextFieldValue("> a\n>b", TextRange(5)))
        assertEquals("> a\nb", after.text)
        assertEquals(TextRange(4), after.selection)
    }

    @Test fun `other edits are left alone`() {
        val before = TextFieldValue("> ab", TextRange(4))
        val after = TextFieldValue("> a", TextRange(3))
        assertSame(after, leaveQuoteOnBackspace(before, after))
    }

    @Test fun `the folded preview has no markers`() = assertEquals("a\nb", withoutQuoteMarkers("> a\n> b"))
}

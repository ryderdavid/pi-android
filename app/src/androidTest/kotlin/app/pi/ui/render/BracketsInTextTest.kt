package app.pi.ui.render

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What stands in brackets and is no link stays as it was written: "early December [1]" is not "early December 1". */
@RunWith(AndroidJUnit4::class)
class BracketsInTextTest {
    @get:Rule val rule = createComposeRule()

    @Test fun onlyLinksLoseTheirBrackets() {
        rule.setContent { PiTheme(dark = true) { Column {
            PiMarkdownText("Fixed in early December [1]. Rises 43% [2][3], see [**b** x].")
            PiMarkdownText("A [real one] and [another][r].\n\n[real one]: https://example.com/a\n[r]: https://example.com/b")
            PiMarkdownText("> [!NOTE]\n> Bring water [4].")
        } } }
        rule.waitForIdle()
        fun shown(part: String) = rule.onAllNodesWithText(part, substring = true).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.trim()
        assertEquals("Fixed in early December [1]. Rises 43% [2][3], see [b x].", shown("Fixed in"))
        assertEquals("A real one and another.", shown("A real one"))
        assertEquals("Bring water [4].", shown("water"))
    }
}

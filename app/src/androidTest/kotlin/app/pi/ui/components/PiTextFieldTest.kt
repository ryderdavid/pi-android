package app.pi.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PiTextFieldTest {
    @get:Rule val rule = createComposeRule()

    @Test fun oneLineIsCentredUnlessTheBoxHasRoomForMore() {
        rule.setContent {
            PiTheme {
                Column {
                    PiTextField("", {}, Modifier.testTag("empty"), placeholder = "Note", singleLine = false)
                    PiTextField("Words", {}, Modifier.testTag("filled"), singleLine = false)
                    PiTextField("Words", {}, Modifier.testTag("tall"), singleLine = false, minHeight = 96.dp)
                }
            }
        }
        fun box(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        fun input(tag: String) = rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag))).fetchSemanticsNode().boundsInRoot
        assertEquals(box("empty").center.y, rule.onNodeWithText("Note").fetchSemanticsNode().boundsInRoot.center.y, 1.5f)
        assertEquals(box("empty").center.y, input("empty").center.y, 1.5f)
        assertEquals(box("filled").center.y, input("filled").center.y, 1.5f)
        assertTrue(input("tall").bottom < box("tall").center.y)
    }
}

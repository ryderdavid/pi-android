package app.pi.ui.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Sessions drawer's bottom row on a device (openspec redesign-sessions-bottom-dock task 3.1). */
@RunWith(AndroidJUnit4::class)
class SessionsDockTest {
    @get:Rule val rule = createComposeRule()

    @Test fun oneSearchFieldAndOnePlusCentredTogether() {
        var created = 0
        rule.setContent { PiTheme(dark = true) { SessionsDock("", false, null, {}, { created++ }, 0.dp) } }
        rule.onAllNodesWithContentDescription("New session").assertCountEquals(1)
        val field = rule.onNodeWithTag("sessions-search").getBoundsInRoot()
        val plus = rule.onNodeWithTag("sessions-new").getBoundsInRoot()
        val fieldMid = (field.top + field.bottom) / 2
        val plusMid = (plus.top + plus.bottom) / 2
        assertEquals("centred on the field", fieldMid.value, plusMid.value, 0.5f)
        assertEquals("same height as the field", (field.bottom - field.top).value, (plus.bottom - plus.top).value, 1f)
        assertTrue("the + sits after the field", plus.left > field.right)
        rule.onNodeWithTag("sessions-new").performClick()
        rule.waitForIdle()
        assertEquals("one tap, one new session", 1, created)
    }

    @Test fun withAnErrorLineThePlusStaysLevelWithTheInput() {
        rule.setContent { PiTheme(dark = false) { SessionsDock("(", false, "Invalid regular expression", {}, {}, 0.dp) } }
        val field = rule.onNodeWithTag("sessions-search").getBoundsInRoot()
        val plus = rule.onNodeWithTag("sessions-new").getBoundsInRoot()
        assertTrue("the field grew for its error line", (field.bottom - field.top) > 46.dp)
        assertTrue("the + is near the top of the field, not its middle", plus.top - field.top < 6.dp)
    }
}

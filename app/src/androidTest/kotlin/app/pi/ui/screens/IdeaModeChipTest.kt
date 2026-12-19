package app.pi.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The composer's Idea mode bulb on a device (openspec unify-chat-into-idea-mode task 5.5). */
@RunWith(AndroidJUnit4::class)
class IdeaModeChipTest {
    @get:Rule val rule = createComposeRule()

    private fun state(text: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text)

    @Test fun tapTogglesAtOnceAndFollowsTheHost() {
        var host by mutableStateOf(false)
        var toggles = 0
        var infos = 0
        rule.setContent { PiTheme(dark = true) { IdeaModeChip(on = host, onToggle = { toggles++ }, onInfo = { infos++ }) } }
        rule.onNodeWithTag("idea-mode").assert(state("off"))
        rule.onAllNodesWithText("Idea").assertCountEquals(0)
        rule.onNodeWithTag("idea-mode").performClick()
        rule.waitForIdle()
        assertEquals(1, toggles)
        // Lit before the host answers.
        rule.onNodeWithTag("idea-mode").assert(state("on"))
        rule.onAllNodesWithText("Idea").assertCountEquals(1)
        // The host's status arrives and agrees; then it turns off elsewhere (another client).
        host = true
        rule.waitForIdle()
        rule.onNodeWithTag("idea-mode").assert(state("on"))
        host = false
        rule.waitForIdle()
        rule.onNodeWithTag("idea-mode").assert(state("off"))
        rule.onNodeWithTag("idea-mode").performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals(1, infos)
        assertEquals("a long press does not toggle", 1, toggles)
    }
}

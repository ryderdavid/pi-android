package app.pi.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The list's controls in the top bar (openspec sessions-controls-on-top). */
@RunWith(AndroidJUnit4::class)
class SessionsViewControlsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun searchThenViewThenPlus_andFiltersAreClearedAboveTheList() {
        var byProject by mutableStateOf(false); var project by mutableStateOf(false); var named by mutableStateOf(false)
        var searches = 0; var created = 0
        rule.setContent {
            PiTheme(dark = false) {
                val options = SessionsViewOptions(
                    byProject, { byProject = it }, project, { project = it }, "pi-android", named, { named = it },
                    alphabetical = false, onAlphabetical = if (byProject) { { } } else null, forkTree = true, onForkTree = if (byProject) { { } } else null,
                )
                Column(Modifier.width(400.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { SessionsBarControls(options, "67/85", { searches++ }, { created++ }) }
                    if (options.filtered) SessionsFilterLine(options, "14/85", null, null) { }
                }
            }
        }
        val search = rule.onNodeWithTag("sessions-search-open").getBoundsInRoot(); val view = rule.onNodeWithTag("sessions-view").getBoundsInRoot(); val plus = rule.onNodeWithTag("sessions-new").getBoundsInRoot()
        assertTrue("in order", search.right <= view.left && view.right <= plus.left)
        rule.onAllNodesWithContentDescription("New session").assertCountEquals(1)
        rule.onNodeWithTag("sessions-new").performClick(); rule.onNodeWithTag("sessions-search-open").performClick()
        assertEquals(1, created); assertEquals(1, searches)

        rule.onNodeWithTag("sessions-view").performClick()
        rule.onAllNodesWithText("Projects A–Z").assertCountEquals(0)
        rule.onNodeWithText("By project").performClick()
        rule.onNodeWithText("Projects A–Z").assertExists(); rule.onNodeWithText("Forks as a tree").assertExists()
        rule.onNodeWithText("This project only").performClick()
        rule.onNodeWithText("67/85 sessions").assertExists()
        assertTrue(byProject && project && !named)
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()
        rule.onNodeWithText("pi-android").performClick()
        rule.waitForIdle()
        assertFalse(project)
        rule.onAllNodesWithText("14/85").assertCountEquals(0)
    }
}

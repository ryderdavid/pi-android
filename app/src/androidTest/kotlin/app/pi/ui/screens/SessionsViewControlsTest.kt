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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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

/** How the list is shown, from its search (openspec app-tabs). */
@RunWith(AndroidJUnit4::class)
class SessionsViewControlsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theViewMenuChangesTheListAndAFilterIsClearedAboveIt() {
        var byProject by mutableStateOf(false); var named by mutableStateOf(false); var path by mutableStateOf(false); var imported = 0
        rule.setContent {
            PiTheme(dark = false) {
                val options = SessionsViewOptions(
                    byProject, { byProject = it }, named, { named = it },
                    alphabetical = false, onAlphabetical = if (byProject) { { } } else null, forkTree = true, onForkTree = if (byProject) { { } } else null,
                    showPath = path, onShowPath = { path = !path }, onImport = { imported++ },
                )
                Column(Modifier.width(400.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { SessionsViewButton(options, "67/85") }
                    if (options.namedOnly) SessionsFilterLine(options, "14/85", null, null) { }
                }
            }
        }
        rule.onNodeWithTag("sessions-view").performClick()
        rule.onAllNodesWithText("Projects A–Z").assertCountEquals(0)
        rule.onNodeWithText("By project").performClick()
        rule.onNodeWithText("Projects A–Z").assertExists(); rule.onNodeWithText("Forks as a tree").assertExists()
        rule.onNodeWithText("Show file paths").performClick()
        rule.onNodeWithText("67/85 sessions").assertExists()
        rule.onNodeWithText("Named only").performClick()
        assertTrue(byProject && named && path)
        rule.onNodeWithText("Import session (.jsonl)").performClick(); rule.waitForIdle()
        assertEquals(1, imported); rule.onAllNodesWithTag("sessions-view-menu").assertCountEquals(0)
        rule.onNodeWithText("Named only").performClick(); rule.waitForIdle()
        assertFalse(named)
        rule.onAllNodesWithText("14/85").assertCountEquals(0)
    }
}

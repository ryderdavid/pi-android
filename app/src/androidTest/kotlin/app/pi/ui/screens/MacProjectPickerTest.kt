package app.pi.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import app.pi.remote.StudioApi
import app.pi.remote.Workspace
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MacProjectPickerTest {
    @get:Rule val rule = createComposeRule()
    private val folder = Workspace("repo:Blank", "Blank", "/Code/Blank")
    private val data = StudioApi.ProjectFolders("/Code", listOf(Workspace("scratch", "Scratch", "/Scratch"), folder))
    @Volatile private var picked: Workspace? = null

    private fun show() {
        rule.setContent { PiTheme(dark = false) {
            MacProjectPicker({ data }, { root, name -> Workspace("repo:$name", name, "$root/$name") }, {}) { selected, rows ->
                check(selected in rows)
                picked = selected
            }
        } }
        rule.waitUntil(5000) { rule.onAllNodesWithTag("mac-folder-new").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun chooseEmptyProject() {
        show()
        rule.onNodeWithText("Scratch").assertDoesNotExist()
        rule.onNodeWithText("Blank").performClick()
        assertEquals(folder, picked)
    }

    @Test fun createOnlyOneFolder() {
        show()
        rule.onNodeWithTag("mac-folder-new").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("../escape")
        rule.onNodeWithTag("mac-folder-create").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextReplacement("Example")
        rule.onNodeWithTag("mac-folder-create").performClick()
        rule.waitUntil(5000) { picked != null }
        assertEquals(Workspace("repo:Example", "Example", "/Code/Example"), picked)
    }
}

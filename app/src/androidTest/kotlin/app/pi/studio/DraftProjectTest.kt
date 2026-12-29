package app.pi.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.i18n.tr
import app.pi.remote.Workspace
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DraftProjectTest {
    @get:Rule val rule = createComposeRule()

    @Test fun clearIsSeparateAndOnlyAddingAFolderLoadsTheDirectory() {
        var loads = 0
        rule.setContent {
            PiTheme {
                var current by remember { mutableStateOf("repo:pi-android") }
                var open by remember { mutableStateOf(false) }
                Column {
                    DraftProjectRow(current, "main", { open = true }, { current = SCRATCH_WORKSPACE })
                    if (open) DraftProjectSheet(current, listOf("repo:pi-android", "repo:reader"), load = {
                        loads++
                        listOf(Workspace("repo:pi-studio-extensions", "pi-studio-extensions", "/code/pi-studio-extensions"))
                    }, onSelect = { current = it; open = false }, onDismiss = { open = false })
                }
            }
        }
        rule.onNodeWithText("pi-android").assertIsDisplayed()
        rule.onNodeWithContentDescription(tr("清除项目", "Clear project")).performClick()
        val add = tr("添加文件夹", "Add folder")
        rule.onNodeWithText(add).assertDoesNotExist()
        rule.onNodeWithText(tr("无项目", "No project")).performClick()
        rule.onNodeWithText("reader").performClick()
        rule.onNodeWithText(add).assertDoesNotExist()
        rule.onNodeWithText("reader").performClick()
        rule.runOnIdle { assertEquals(0, loads) }
        rule.onNodeWithText(add).performClick()
        rule.onNodeWithText("pi-studio-extensions").performClick()
        rule.onNodeWithText("pi-studio-extensions").assertIsDisplayed()
        rule.onNodeWithText(add).assertDoesNotExist()
        rule.runOnIdle { assertEquals(1, loads) }
    }

    @Test fun namesAreInTheMiddleOfTheirRows() {
        rule.setContent {
            PiTheme {
                DraftProjectSheet("repo:pi-android", listOf("repo:pi-android", "repo:reader", "repo:notes"),
                    load = { emptyList() }, onSelect = {}, onDismiss = {})
            }
        }
        for (name in listOf("pi-android", "reader", "notes", tr("添加文件夹", "Add folder"))) {
            val row = rule.onNodeWithText(name).fetchSemanticsNode().boundsInRoot
            val text = rule.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("$name: the row is the merged node", row.height > text.height)
            assertEquals(name, row.center.y, text.center.y, 1.5f)
        }
    }
}

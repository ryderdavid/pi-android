package app.pi.studio.chat

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.i18n.tr
import app.pi.remote.Workspace
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The chosen project is in sight above a long list (openspec canvas-glass-and-picker D4). Pictures go to `files/handoff`. */
@RunWith(AndroidJUnit4::class)
class HandoffChosenRepositoryTest {
    @get:Rule val rule = createComposeRule()
    private var selected by mutableStateOf<String?>(null)
    private var scrolled = { 0 }

    private fun show(count: Int) {
        val repos = (1..count).map { Workspace("repo:project-$it", "project-$it", "/Users/me/Code/project-$it") }
        rule.setContent {
            PiTheme(dark = false) {
                val scroll = rememberScrollState()
                scrolled = { scroll.value }
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).testTag("page").verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    RepositoryPicker(repos, failed = false, paired = true, newRepo = false, onNewRepo = {}, selected = selected, onSelect = { selected = it },
                        newName = "", onNewName = {}, newNameOk = true, filter = "", onFilter = {}, enabled = true, onRetry = {})
                }
            }
        }
    }

    private fun inPlace(text: String) = rule.onNode(hasText(text) and (hasTestTag("chosen-repository") or hasAnyAncestor(hasTestTag("chosen-repository"))), useUnmergedTree = true)
    private fun inList(text: String) = rule.onNode(hasText(text) and hasClickAction())

    @Test fun aChoiceFarDownIsInSight() {
        selected = "project-28"
        show(30)
        inPlace("project-28").assertIsDisplayed()
        inList("project-28").assertIsNotDisplayed()
        picture("chosen")
        inList("project-20").performScrollTo()
        val at = rule.runOnIdle { scrolled() }
        inList("project-20").performClick()
        rule.waitForIdle()
        assertEquals("the list stays under the finger", at, rule.runOnIdle { scrolled() })
        inPlace("project-20").performScrollTo().assertIsDisplayed()
    }

    @Test fun saysThatNoneIsChosen() {
        show(30)
        inPlace(tr("还没有选择仓库", "No repository chosen yet")).assertIsDisplayed()
        picture("none-chosen")
    }

    @Test fun aShortListHasNoSuchRow() {
        selected = "project-2"
        show(4)
        rule.onNodeWithTag("chosen-repository").assertDoesNotExist()
    }

    private fun picture(name: String) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "handoff").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

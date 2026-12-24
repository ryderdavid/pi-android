package app.pi.studio.chat

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.i18n.tr
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The setup preview with a new board and the goal switch (openspec handoff-board-and-goal). Pictures go to `files/handoff`. */
@RunWith(AndroidJUnit4::class)
class HandoffGoalChoiceTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theSwitchStartsOffAndTheNewBoardIsNamed() {
        val plan = HandoffPreview(
            nonce = "3f2b8c1e-6a4d-4c3e-9b1a-2d5e6f7a8b9c", branch = "feat/add-library",
            destination = "/Users/me/Code/reader/.worktrees/add-library", head = "4b825dc642cb",
            board = "local", createsBoard = true, diagnostics = emptyList(),
            corrections = listOf(HandoffCorrection("change", "add-library-for-reading", "add-library", true)),
            artifacts = listOf(HandoffArtifact("openspec/changes/add-library/proposal.md", "# Library")),
            expiresAtMs = System.currentTimeMillis() + 600_000,
        )
        var goal by mutableStateOf(false)
        var dark by mutableStateOf(true)
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            PiTheme(dark = dark) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    Column(
                        Modifier.width(380.dp).background(MaterialTheme.colorScheme.surface).padding(16.dp).testTag("page"),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        GoalChoice(goal, { goal = it }, enabled = true)
                        HandoffReview(plan, "reader", newRepo = false, accepted = false, onAccepted = {}, enabled = true)
                    }
                }
            }
        }
        rule.onNodeWithText(tr("新的项目看板", "new project board"), useUnmergedTree = true).assertExists()
        val switches = rule.onAllNodes(isToggleable())
        val (choice, names) = switches.fetchSemanticsNodes().also { assertEquals(2, it.size) }.map { it.boundsInRoot }
        assertEquals("same width as “Use these names”", names.width, choice.width, 1f)
        assertTrue("a full touch target", choice.height >= with(rule.density) { 48.dp.toPx() } - 1f)
        switches[0].assertIsOff()
        picture("off")
        switches[0].performClick()
        switches[0].assertIsOn()
        dark = false
        scale = 1.3f
        rule.waitForIdle()
        picture("on-large")
    }

    private fun picture(name: String) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "handoff").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}

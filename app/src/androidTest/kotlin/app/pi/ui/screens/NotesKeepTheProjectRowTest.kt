package app.pi.ui.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.Notice
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.StudioProfile
import app.pi.studio.StudioSettings
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The owner's recording of 2026-12-30 on the chat itself (openspec notices-keep-the-welcome). Pictures are left for the eye. */
@RunWith(AndroidJUnit4::class)
class NotesKeepTheProjectRowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private val saved = on.targetContext.getSharedPreferences("studio.v1", Context.MODE_PRIVATE)
    private var lent = false
    private lateinit var vm: PiSessionViewModel

    /** The project row is only there with a Mac. */
    @Before fun pair() {
        val settings = StudioSettings(on.targetContext)
        lent = !settings.paired
        if (lent) settings.run { selectRemote(StudioProfile("http://127.0.0.1:9", "none", SCRATCH_WORKSPACE)); selectLocal() }
    }
    @After fun unpair() { if (lent) saved.edit(commit = true) { remove("profile") } }

    private fun put(vararg items: TranscriptItem) {
        rule.runOnUiThread { vm._state.value = vm._state.value.let { it.copy(boot = Boot.Ready, transcript = items.toList(), revision = it.revision + 1) } }
        rule.waitForIdle()
    }
    private fun picture(name: String) = File(File(on.targetContext.filesDir, "team-stack").apply { mkdirs() }, "notes-$name.png")
        .outputStream().use { on.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test fun theRowOutlastsANoteAndLeavesWithTheFirstMessage() {
        var height by mutableStateOf<Dp>(640.dp)
        rule.runOnUiThread { vm = PiSessionViewModel(rule.activity.application) }
        put()
        rule.setContent { PiTheme(dark = false) { Box(Modifier.fillMaxWidth().height(height)) { ChatScreen(PaddingValues(), vm, {}, {}, {}) } } }
        rule.waitForIdle()
        val row = "Choose a folder"
        rule.onNodeWithText(row).assertIsDisplayed()
        picture("1-empty")

        val note = Notice("beads", 1, "Beads is available but not initialized in this project. Run /beads:init to enable tracking.")
        put(note)
        rule.onNodeWithText("Beads is available", substring = true).assertIsDisplayed()
        rule.onNodeWithText(row).assertIsDisplayed()
        picture("2-note")

        // As with the keyboard on the owner's outer screen: about 145 dp between bar and message box, measured in his recording.
        // Bar, message box and the emulator's navigation keys take the other 300 dp.
        height = 445.dp
        rule.waitForIdle(); Thread.sleep(400); rule.waitForIdle()
        rule.onNodeWithText(row).assertIsDisplayed()
        picture("3-keyboard")

        put(note, UserMessage("u", 2, "Hello"))
        assertTrue("gone with the first message", rule.onAllNodesWithText(row).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText("Beads is available", substring = true).assertExists()
        picture("4-message")
    }
}

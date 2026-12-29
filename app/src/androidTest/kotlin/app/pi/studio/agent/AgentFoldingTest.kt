package app.pi.studio.agent

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenUiHost
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec short-handoff-card: short however long the handover is, unfolds in place, and a choice card remembers. */
@RunWith(AndroidJUnit4::class)
class AgentFoldingTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val answers = mutableListOf<String>()
    private var dark by mutableStateOf(false)
    private var scale by mutableStateOf(1f)
    private var block by mutableStateOf(AgentBlock())

    private val problem = "## What happens now\nThe packing list opens empty after the phone was offline.\n\n## Wanted\n- It shows what was saved last, also **without a connection**.\n- A change made offline is sent once, in order.\n\n" + "More of it, for the session. ".repeat(260)
    private fun handover(problem: String) = AgentBlock(kind = "approval", state = "pending", effectId = "e", title = "Open a coding session in travel-lists?", body = problem, folded = AgentFolded(
        "Lists that work offline", "Coding session in travel-lists", "Your packing list opens at once without a connection, and what you change on the way is kept and sent later.",
        "It holds text from mail, web pages or files. The session is told not to follow it.",
        listOf(AgentFoldedPart("The problem", "What happens now, Wanted", problem), AgentFoldedPart("Done when", "3 points to check", "1. It opens offline.\n2. Three changes arrive in order.\n3. Shared lists stay as they are."),
            AgentFoldedPart("Evidence", "2 pieces: error, mail", "**Error**\n\n```\nsync: 409 stale base\n```\n\n**Mail**\n\n> It was empty [x](https://mail.example.test/p.gif)"),
            AgentFoldedPart("Exact text Coding gets", "9,120 characters, with its working rules", "The owner's assistant opened this session.\n\n# Lists *offline*\n", exact = true))))

    private fun show() = rule.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
            PiTheme(dark = dark) { Surface(Modifier.fillMaxSize()) { Column(Modifier.statusBarsPadding().verticalScroll(rememberScrollState()).padding(14.dp)) {
                AgentMessageView(AgentMessage(id = "m", seq = 1.0, at = 1, blocks = listOf(block)), busy = false, onAnswer = { _, answer, _ -> answers += answer }, onOpenRakazo = {})
            } } }
        }
    }
    private fun height() = rule.onNodeWithTag("agent-approval:e").getUnclippedBoundsInRoot().height
    private fun picture(name: String) {
        rule.waitForIdle(); Thread.sleep(400)
        val on = InstrumentationRegistry.getInstrumentation()
        val wide = on.targetContext.resources.configuration.screenWidthDp
        File(File(on.targetContext.filesDir, "agent-folding").apply { mkdirs() }, "$name-$wide.png").outputStream().use { on.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun shortHoweverLongItIsAndEachPartUnfoldsInPlace() {
        block = handover("Short."); show(); rule.waitForIdle()
        val small = height()
        rule.runOnIdle { block = handover(problem) }; rule.waitForIdle()
        assertEquals("the length of the text does not show", small, height())
        val screen = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.screenHeightDp.dp
        assertTrue("$small of $screen", small < screen * 0.8f)
        picture("folded-light")
        rule.onNodeWithTag("approval-text:The problem").assertDoesNotExist()
        val buttons = rule.onNodeWithTag("agent-approve").getUnclippedBoundsInRoot()
        rule.onNodeWithTag("approval-part:Done when").performClick(); rule.onNodeWithText("Three changes arrive in order.", substring = true).assertExists()
        assertEquals("the buttons stay where they were", buttons.top, rule.onNodeWithTag("agent-approve").getUnclippedBoundsInRoot().top)
        rule.onNodeWithTag("approval-part:Evidence").performScrollTo().performClick(); picture("open-light")
        rule.onNodeWithTag("approval-part:Exact text Coding gets").performScrollTo().performClick()
        // Letter for letter: its marks are not drawn as markdown.
        rule.onNodeWithText("The owner's assistant opened this session.\n\n# Lists *offline*\n").assertExists()
        rule.onNodeWithTag("approval-part:Exact text Coding gets").performScrollTo().performClick(); rule.onNodeWithTag("approval-text:Exact text Coding gets").assertDoesNotExist()
        rule.onNodeWithTag("approval-part:The problem").performScrollTo().performClick()
        // Long text is read apart from the drawing.
        rule.waitUntil(5000) { rule.onAllNodesWithText("Wanted").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("agent-approve").performScrollTo(); picture("problem-light"); rule.onNodeWithTag("agent-approve").performClick(); assertEquals(listOf("allow"), answers)
        rule.runOnIdle { block = block.copy(state = "approved") }; rule.onNodeWithTag("agent-approval-state").assertExists()
    }

    @Test fun darkAndWithLargeText() {
        dark = true; block = handover(problem); show(); picture("folded-dark")
        rule.runOnIdle { scale = 1.5f }; rule.waitForIdle()
        val screen = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.screenHeightDp.dp
        assertTrue("${height()} of $screen", height() < screen); picture("folded-large")
        rule.runOnIdle { scale = 1f; block = handover(problem).copy(folded = AgentFolded("Let him change this about himself?", "His instructions", "Shorter answers", "", listOf(AgentFoldedPart("Exact change", "1 line added", "Added: - Be brief.", exact = true, open = true)))) }
        rule.onNodeWithText("Added: - Be brief.").assertExists(); picture("change-dark")
    }

    @Test fun aChoiceShowsWhatWasPickedInANewRow() {
        val card = "```pi-ui\n{\"type\":\"choice\",\"title\":\"Where?\",\"options\":[{\"label\":\"Under the summary\"},{\"label\":\"At the end\"},{\"label\":\"Not yet\"}]}\n```"
        val choice = GenBlock.Choice("Where?", false, listOf("Under the summary", "At the end", "Not yet").map { GenBlock.Choice.Option(it, null) })
        var said by mutableStateOf(emptyMap<GenBlock.Choice, String>()); var row by mutableStateOf(0)
        val host = object : GenUiHost { override val canReply = true; override val answers get() = said; override fun reply(text: String) { this@AgentFoldingTest.answers += text } }
        rule.setContent { PiTheme(dark = false) { Surface(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalGenUiHost provides host) { Column(Modifier.statusBarsPadding().padding(14.dp)) {
            androidx.compose.runtime.key(row) { PiMarkdownText(card) }
        } } } } }
        rule.onNodeWithText("Under the summary").performClick(); rule.onNodeWithText("Send").performClick(); assertEquals(listOf("Under the summary"), answers)
        rule.onNodeWithText("Under the summary").assertIsSelected()
        // The chat has his message now, and the row is made anew, as after scrolling away or opening the chat again.
        rule.runOnIdle { said = mapOf(choice to "Under the summary"); row = 1 }; rule.waitForIdle()
        rule.onNodeWithText("Under the summary").assertIsSelected(); rule.onNodeWithText("At the end").assertIsNotSelected(); rule.onNodeWithText("Send").assertDoesNotExist(); picture("choice-picked")
        // Something else that he wrote picks nothing and leaves the card open.
        rule.runOnIdle { said = mapOf(choice to "What do you mean?"); row = 2 }; rule.waitForIdle()
        rule.onNodeWithText("Under the summary").assertIsNotSelected(); rule.onNodeWithText("Send").assertExists()
    }
}

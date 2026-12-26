package app.pi.studio.agent

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec always-allow-ordinary-tools: the lasting answer is there for a tool and never for a payment. */
@RunWith(AndroidJUnit4::class)
class AgentStandingTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val answers = mutableListOf<String>()
    private var block by mutableStateOf(AgentBlock())
    private var dark by mutableStateOf(false)

    private val tool = AgentBlock(kind = "approval", state = "pending", effectId = "e", title = "Allow Tasks add item → Water the plants?", facts = listOf(AgentFact("List", "Home")),
        approveLabel = "Allow once", denyLabel = "Deny", standing = AgentStanding("tool"))

    private fun show(first: AgentBlock) {
        block = first
        rule.setContent { PiTheme(dark = dark) { Surface(Modifier.fillMaxSize()) { Column(Modifier.statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AgentMessageView(AgentMessage(id = "m", seq = 1.0, at = 1, blocks = listOf(block)), busy = false, onAnswer = { _, answer, _ -> answers += answer }, onOpenRakazo = {})
        } } } }
    }
    private fun now(next: AgentBlock) { rule.runOnIdle { block = next }; rule.waitForIdle() }
    private fun offered() = rule.onAllNodesWithTag("agent-always").fetchSemanticsNodes().size
    private fun picture(name: String) {
        rule.waitForIdle(); Thread.sleep(500)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        File(File(instrumentation.targetContext.filesDir, "agent-standing").apply { mkdirs() }, "$name.png").outputStream()
            .use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun aToolCanBeAllowedForGood() {
        show(tool)
        picture("tool-light")
        val always = rule.onNodeWithTag("agent-always").getUnclippedBoundsInRoot(); val refuse = rule.onNodeWithTag("agent-refuse").getUnclippedBoundsInRoot()
        assertTrue("apart from the two answers", always.top - refuse.bottom >= 8.dp)
        rule.onNodeWithText("Always allow this tool").performClick()
        assertEquals(listOf("always"), answers)
        now(tool.copy(state = "approved", always = true))
        assertEquals(0, offered())
        rule.onNodeWithText("Approved. This tool is always allowed now.").assertExists()
        rule.onNodeWithText("Undo it in Rakazo", substring = true).assertExists()
        picture("tool-allowed")
        now(tool.copy(state = "approved", standing = null))
        rule.onNodeWithText("Approved").assertExists()
        now(tool.copy(title = "Fetch news.example.test?", facts = emptyList(), standing = AgentStanding("site", "news.example.test")))
        rule.onNodeWithText("Always allow this site").assertExists()
        now(block.copy(state = "approved", always = true))
        rule.onNodeWithText("Approved. news.example.test is always allowed now.").assertExists()
        rule.runOnIdle { dark = true }
        now(tool); picture("tool-dark")
    }

    @Test fun aPaymentAndAnUnknownScopeHaveTwoAnswers() {
        show(tool.copy(title = "Pay on shop.example.test?", standing = null))
        assertEquals(0, offered())
        picture("payment")
        now(tool.copy(standing = AgentStanding("everything")))
        assertEquals(0, offered())
        rule.onNodeWithTag("agent-approve").performClick()
        assertEquals(listOf("allow"), answers)
    }
}

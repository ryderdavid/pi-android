package app.pi.studio.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.studio.OwnersTheme
import app.pi.studio.keepBoardPicture
import app.pi.ui.theme.PiTheme
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec draw-readable-approvals: the cards of the board `readable-approvals`, revision 6 in pi-studio-extensions, with the words that the Mac makes for it. */
@RunWith(AndroidJUnit4::class)
class AgentRequestTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val cards = InstrumentationRegistry.getInstrumentation().context.assets.open("readable-approvals.json").bufferedReader().use { AgentJson.parseToJsonElement(it.readText()).jsonObject }
    private fun message(name: String) = AgentJson.decodeFromJsonElement(AgentMessage.serializer(), cards.getValue(name))
    private var shown by mutableStateOf(AgentMessage()); private var dark by mutableStateOf(true); private var scale by mutableStateOf(1f); private var round by mutableStateOf(0)
    private val answers = mutableListOf<Pair<String, List<String>>>()

    private fun start() = rule.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) { OwnersTheme(dark) {
            Column(Modifier.fillMaxSize().background(PiTheme.palette.pageBg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(14.dp)) {
                key(round) { AgentMessageView(shown, busy = false, onAnswer = { block, answer, _ -> answers += answer to block.left }, onOpenRakazo = {}, onPi = true) }
            }
        } }
    }
    private fun show(name: String) { rule.runOnIdle { shown = message(name); round++; answers.clear() }; rule.waitForIdle() }
    private fun press(tag: String) { rule.onNodeWithTag(tag).performScrollTo().performClick(); rule.waitForIdle() }

    @Test fun theScreensOfTheBoard() {
        start()
        val names = mapOf("request-title" to "title", "request-place" to "service", "request-rows" to "rows", "request-items" to "items", "request-item:0" to "item-1", "request-item:1" to "item-2", "agent-approve" to "yes", "agent-refuse" to "no",
            "approval-part:Exact request" to "exact", "approval-part:Whole command" to "exact", "approval-part:Whole address" to "exact", "agent-always" to "always", "agent-approval:q" to "card", "request-note" to "note", "request-warn" to "warn").mapValues { listOf(it.value) }
        for (name in listOf("two", "contact", "event", "delete", "note", "unknown", "lock", "script", "send", "command", "command-delete", "press", "page", "connect", "after", "large", "narrow")) {
            dark = name != "narrow"; scale = if (name == "large") 1.5f else 1f
            show(name); keepBoardPicture(rule, rule.activity.window.decorView, "request-$name", names)
        }
    }

    @Test fun whatIsLeftOutIsSaid() {
        start(); show("two")
        rule.onNodeWithText("Add 2").assertExists()
        press("request-item:1"); rule.onNodeWithText("Add 1").assertExists()
        press("request-item:0"); rule.onNodeWithTag("agent-approve").assertIsNotEnabled(); rule.onNodeWithTag("agent-refuse").assertIsEnabled()
        press("request-item:0"); press("agent-approve"); assertEquals(listOf("allow" to listOf("c1")), answers)
        show("two"); press("agent-refuse"); assertEquals(listOf("deny" to emptyList<String>()), answers)
    }

    @Test fun aCommandIsShortAndItsLastingAnswerIsAThirdButton() {
        start(); show("command")
        rule.onNodeWithText("Download from 3 sites?").assertExists(); rule.onNodeWithText("curl -sL", substring = true).assertDoesNotExist()
        press("approval-part:Whole command"); rule.onNodeWithText("curl -sL -m 25", substring = true).assertExists()
        press("agent-always"); assertEquals(listOf("always" to emptyList<String>()), answers)
        show("connect"); assertTrue("no fold without an exact text, and no lasting answer", rule.onAllNodesWithTag("agent-always").fetchSemanticsNodes().isEmpty() && rule.onAllNodesWithTag("approval-part:Exact request").fetchSemanticsNodes().isEmpty())
    }

    @Test fun everythingCanBeReadAndStaysPlainText() {
        start(); show("note")
        press("request-more"); rule.onNodeWithText("sold at the store by the bridge until nine.", substring = true).assertExists()
        press("approval-part:Exact request"); rule.onNodeWithText("\"overwrite\": false", substring = true).assertExists()
        val odd = message("contact").let { m -> m.copy(blocks = m.blocks.map { b -> b.copy(request = b.request!!.copy(items = b.request!!.items.map { it.copy(rows = listOf(app.pi.ui.components.PiRequestRow("Note", "**Fine** [x](https://evil.example.test)"))) })) }) }
        rule.runOnIdle { shown = odd; round++ }; rule.onNodeWithText("**Fine** [x](https://evil.example.test)").assertExists()
    }

    @Test fun anAnsweredCardIsOneLineThatUnfolds() {
        start(); show("after")
        rule.onNodeWithText("Added Maya Lindqvist · Approved, without Jonas Abernathy-Whitcombe").assertExists(); rule.onNodeWithText("Changed “Dentist” · Approved").assertExists(); rule.onNodeWithText("Star party at the reservoir · Refused, nothing was done").assertExists()
        assertTrue(rule.onAllNodesWithTag("request-title").fetchSemanticsNodes().isEmpty())
        rule.onNodeWithText("Changed “Dentist” · Approved").performClick(); rule.onNodeWithTag("request-title").assertExists()
        assertTrue("it is over", rule.onAllNodesWithTag("agent-approve").fetchSemanticsNodes().isEmpty())
    }
}

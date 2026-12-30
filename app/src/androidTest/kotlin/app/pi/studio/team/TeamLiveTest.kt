package app.pi.studio.team

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.StudioApi
import app.pi.studio.agent.InTabs
import app.pi.studio.agent.AgentStore
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabs
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.applyPiSystemBars
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The assistant's team on the real screens and against a real daemon (openspec assistant-team), with the same lab and the same
 * arguments as CrewLiveTest. Pictures are left in the app's files as crew-team-*.png.
 */
@RunWith(AndroidJUnit4::class)
class TeamLiveTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val arguments = InstrumentationRegistry.getArguments()
    private val token = arguments.getString("crewLab")
    private val light = arguments.getString("light") == "yes"
    private val wide get() = instrumentation.targetContext.resources.configuration.screenWidthDp >= 600
    private lateinit var mac: StudioApi

    @Before fun open() {
        assumeTrue(token != null)
        mac = StudioApi.debugLoopback("http://127.0.0.1:4297", token!!)
        instrumentation.runOnMainSync { AgentStore.resetForTest(instrumentation.targetContext); AgentStore.connect(instrumentation.targetContext, mac); AgentStore.enter(); AppTabs.place = AppTab.Agents; TeamStore.showForTest(null) }
        until("he is there, with his team") { AgentStore.view?.link == "live" && AgentStore.crew.team }
        // As the app's own window does it: the screens make room for the keyboard themselves.
        rule.runOnUiThread { @Suppress("DEPRECATION") rule.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); applyPiSystemBars(rule.activity.window, dark = !light) }
        rule.setContent { PiTheme(dark = !light) { InTabs() } }
    }
    @After fun close() { if (token != null) instrumentation.runOnMainSync { AgentStore.leave(); AgentStore.resetForTest(null); AppTabs.place = AppTab.Agents } }

    private fun until(what: String, seconds: Int = 40, done: () -> Boolean) {
        try { rule.waitUntil(seconds * 1000L) { done() } } catch (e: Throwable) { runCatching { shot("failed") }; throw AssertionError("timed out: $what", e) }
    }
    /** What is typed into, inside of what has the tag. */
    private fun field(tag: String) = rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))
    private fun there(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun says(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun shot(name: String) {
        repeat(5) { rule.waitForIdle(); Thread.sleep(250) }
        File(instrumentation.targetContext.filesDir, "crew-team-$name${if (light) "-light" else ""}.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun back() { instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); rule.waitForIdle() }
    /** The last one, which the message box covers until the page is at its end. */
    private fun switch() { rule.onNodeWithTag("team-on").performScrollTo(); rule.onNodeWithTag("team-chosen").performTouchInput { swipeUp(startY = height * 0.6f, endY = height * 0.1f) }; rule.waitForIdle(); rule.onNodeWithTag("team-on").performClick() }
    private fun team() { rule.onNodeWithTag("agent-team").performClick(); until("the list") { there("team-menu:team") }; rule.onNodeWithTag("team-menu:team").performClick(); until("the row") { there("team-row") } }
    private val first get() = TeamStore.state!!.members[0]

    @Test fun someoneIsChangedAndBackAgain() {
        shot("0-chat")
        team(); shot("1-nobody-chosen")
        val before = first.text
        rule.onNodeWithTag("team-member:" + first.id).performClick()
        rule.onNodeWithTag("team-chosen").assertIsDisplayed(); shot("2-chosen")
        rule.onNodeWithTag("team-say").performClick(); rule.onNodeWithTag("team-say").performTextInput("Shorter reports, and look at what the family has planned.")
        shot("3-typing")
        rule.onNodeWithTag("team-say-send").performClick()
        until("he writes") { TeamStore.writing }; shot("4-writing")
        until("the difference") { there("team-change") }; shot("5-difference")
        assertEquals("nothing counts before he agrees", before, first.text)
        rule.onNodeWithTag("team-use").performClick()
        until("the new words") { first.text != before && !there("team-change") }
        assertTrue(first.text, "At most 100 words" in first.text)
        until("undo is offered") { there("team-undo") }; shot("6-changed")
        rule.onNodeWithTag("team-undo").performScrollTo().performClick()
        until("the words from before") { first.text == before }
        // By hand, and with something that cannot be done.
        rule.onNodeWithText("What goes to", substring = true).performClick()
        until("the field") { there("team-words") }; field("team-words").performTextReplacement("Only what grows."); shot("7-by-hand")
        rule.onNodeWithTag("team-save").performClick(); until("saved") { first.`when` == "Only what grows." && !there("team-words") }
        rule.onNodeWithTag("team-undo").performScrollTo().performClick(); until("back") { first.`when` != "Only what grows." }
        rule.onNodeWithTag("team-say").performClick(); rule.onNodeWithTag("team-say").performTextInput("The impossible"); rule.onNodeWithTag("team-say-send").performClick()
        until("why not") { there("team-problem") }; assertEquals("Sending mail stays with him.", TeamStore.problem); shot("8-cannot")
        rule.onNode(hasText("The impossible") and hasTestTag("team-say")).assertExists()
        instrumentation.runOnMainSync { TeamStore.forgetProblem() }
        for ((tag, name) in listOf("team-model" to "9-model", "team-notes" to "10-notes", "team-threads" to "11-threads")) { rule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().performClick(); rule.waitForIdle(); shot(name); back() }
        switch(); until("it gets nothing") { !first.on }; Thread.sleep(600); shot("12-off")
        until("his chat's list knows it") { AgentStore.crew.member(first.id)?.off == true }
        switch(); until("again") { AgentStore.crew.member(first.id)?.off == false }
    }

    @Test fun someoneNewJoinsAndLeaves() {
        team()
        val count = TeamStore.state!!.members.size
        rule.onNodeWithTag("team-add").performClick(); until("the form") { there("team-new") }; shot("20-new")
        field("team-new-name").performTextReplacement("Kestrel")
        field("team-new-job").performTextInput("Trips: routes, campsites, what to pack."); shot("21-new-typing")
        rule.onNodeWithTag("team-write").performScrollTo().performClick()
        until("what he wrote") { there("team-add-yes") }; shot("22-new-written")
        assertEquals("it does not count yet", count, TeamStore.state!!.members.size)
        rule.onNodeWithTag("team-add-yes").performScrollTo().performClick()
        until("in the row") { TeamStore.state!!.members.size == count + 1 && !there("team-new") }
        val id = TeamStore.state!!.members.last().id
        shot("23-joined")
        assertTrue("nothing to undo yet", !there("team-undo"))
        until("he knows the new one after he has started again", 60) { AgentStore.crew.member(id) != null && AgentStore.view?.link == "live" }
        rule.onNodeWithTag("team-more").performClick(); rule.onNodeWithText("Take out of the team").performClick(); shot("24-remove")
        rule.onNodeWithTag("team-remove-yes").performClick()
        until("gone") { TeamStore.state!!.members.size == count && !there("team-remove") }
        until("he has started again", 60) { AgentStore.crew.member(id) == null && AgentStore.view?.link == "live" }
    }

    @Test fun whoIsAtWorkIsSeenAndOpened() {
        instrumentation.runOnMainSync { AgentStore.say("Is the night on Saturday any good?") }
        until("at work") { AgentStore.crew.threads.any { it.state == "running" } }
        team(); until("in the list") { rule.onAllNodesWithTag("crew-thread:" + AgentStore.crew.threads.first().id).fetchSemanticsNodes().isNotEmpty() }; shot("30-at-work")
        rule.onAllNodesWithTag("crew-thread:" + AgentStore.crew.threads.first().id).onFirst().performClick()
        until("its conversation") { there("crew-screen") }; shot("31-conversation")
        assertEquals("the bar makes room for it", wide, there("pi-tab-bar"))
        back(); until("the team again") { there("team-row") && !there("crew-screen") }
        rule.onNodeWithTag("tab:feed").performClick(); until("the feed") { there("feed") }; shot("32-feed")
        back(); until("his part, as it was left") { there("team-row") }
        rule.onNodeWithTag("tab:agents").performClick(); until("his chat") { !there("team-row") && there("agent-screen") }
        until("done", 60) { AgentStore.crew.threads.none { it.state == "running" } }
        assertTrue(!says("Can’t reach"))
    }
}

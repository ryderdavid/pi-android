package app.pi.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.agent.AgentStore
import app.pi.studio.chat.engineLive
import app.pi.ui.navigation.AppTabs
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app's bar in the whole app (openspec app-tabs): `scripts/crew-lab.ts`, and the app paired to it first
 * (StudioPairingTest). Needs `-e wholeApp yes`. Pictures are left as crew-tabs-*.png.
 */
@RunWith(AndroidJUnit4::class)
class AppTabsLiveTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val wide get() = instrumentation.targetContext.resources.configuration.screenWidthDp >= 600
    private lateinit var vm: PiSessionViewModel
    private lateinit var scenario: ActivityScenario<MainActivity>

    // Under a test the app draws only when its clock is moved.
    private fun frames(ms: Long) { rule.mainClock.advanceTimeBy(ms); Thread.sleep(ms) }
    private fun shot(name: String) {
        repeat(12) { frames(100) }
        File(instrumentation.targetContext.filesDir, "crew-tabs-$name.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun until(what: String, seconds: Int = 40, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; frames(100) }
        shot("failed"); throw AssertionError("timed out: $what; place ${AppTabs.place}, offered ${AppTabs.offered}, overlay ${vm.overlay.value}")
    }
    private fun there(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun on(tab: String) = rule.onNodeWithTag("tab:$tab").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == true
    private fun tap(tab: String) { rule.onNodeWithTag("tab:$tab").performClick(); until("$tab is open") { on(tab) }; repeat(4) { frames(100) } }
    private fun back() { instrumentation.uiAutomation.executeShellCommand("input keyevent BACK").close(); repeat(6) { frames(100) } }
    /** Where the keyboard begins, or null. */
    private fun keyboardTop(): Int? {
        var top: Int? = null
        scenario.onActivity { a -> val root = a.window.decorView; androidx.core.view.ViewCompat.getRootWindowInsets(root)?.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())?.bottom?.takeIf { it > 0 }?.let { top = root.height - it } }
        return top
    }
    /** Back closes the keyboard first, as everywhere. */
    private fun leave() { if (keyboardTop() != null) { back(); until("no keyboard") { keyboardTop() == null } }; back() }
    private fun list() = there("sessions-new")
    private fun chat() = there("chat-title")

    private fun app(work: (ActivityScenario<MainActivity>) -> Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            this.scenario = scenario
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached", 90) { vm.state.value.engineLive() }
            until("he is known") { AgentStore.summary?.onPi == true && there("pi-tab-bar") }
            work(scenario)
        }
    }

    @Test fun everyTabKeepsItsPlaceAndBackLeadsHome() = app { scenario ->
        tap("agents"); until("his chat") { there("agent-screen") }; shot("1-agents")
        rule.onNodeWithTag("agent-team").performClick(); until("the team") { there("team-row") }; shot("2-team")
        tap("artifacts"); until("artifacts") { there("made-screen") }; shot("3-artifacts")
        tap("feed"); until("the feed") { there("feed") }; shot("4-feed")
        tap("agents"); until("the team, as it was left") { there("team-row") }
        tap("agents"); until("his chat, tapped again") { !there("team-row") }

        tap("coding"); until("the list") { list() }; shot("5-list")
        if (wide) assertTrue("both are there", chat())
        rule.onNodeWithTag("sessions-new").performClick(); until("a chat") { chat() && (wide || !list()) }; shot("6-chat")
        tap("feed"); tap("coding"); until("the same chat") { chat() && (wide || !list()) }
        if (!wide) {
            tap("coding"); until("the list, tapped again") { list() }
            rule.onNodeWithTag("sessions-new").performClick(); until("a chat") { chat() && !list() }
            leave(); until("back to the list") { list() }
            rule.onNodeWithTag("sessions-new").performClick(); until("a chat") { chat() && !list() }
            rule.onNodeWithTag("chat-title").performClick(); until("the list, from the chat") { list() }
        }
        leave(); until("the assistant") { on("agents") && there("agent-screen") }
        tap("artifacts"); back(); until("the assistant") { on("agents") }
        assertEquals(Lifecycle.State.RESUMED, scenario.state)
        back(); until("out of the app, which stays") { scenario.state < Lifecycle.State.RESUMED && scenario.state > Lifecycle.State.DESTROYED }
    }

    @Test fun whileTypingTheKeyboardCoversTheBar() = app { _ ->
        tap("coding"); if (!wide) { rule.onNodeWithTag("sessions-new").performClick(); until("a chat") { chat() && !list() } }
        val field = rule.onAllNodes(hasSetTextAction())[0]
        field.performClick(); repeat(12) { frames(100) }; shot("7-typing")
        until("the keyboard") { keyboardTop() != null }; repeat(5) { frames(100) }
        val keyboard = keyboardTop()!!
        val box = rule.onAllNodes(hasSetTextAction())[0].fetchSemanticsNode().boundsInWindow
        assertTrue("the box is above it: $box $keyboard", box.bottom <= keyboard)
        assertTrue("and close to it: $box $keyboard", keyboard - box.bottom < 110 * instrumentation.targetContext.resources.displayMetrics.density)
        back(); until("the bar is there again") { there("pi-tab-bar") }
        assertEquals(null, keyboardTop())

    }

    @Test fun theSettingsStayWhereTheyWere() = app { _ ->
        tap("coding")
        instrumentation.runOnMainSync { vm.requestNav(NavRequest.Settings) }
        until("the settings") { !list() && !chat() }; shot("8-settings")
        tap("feed"); tap("coding"); until("still the settings") { !list() && !chat() }
        tap("coding"); until("the list") { list() }
    }
}

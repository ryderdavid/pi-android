package app.pi.studio.team

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.agent.AgentStore
import app.pi.studio.chat.engineLive
import app.pi.ui.OverlaySlot
import app.pi.ui.OverlayView
import app.pi.ui.PiSessionViewModel
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The way to the team in the whole app (openspec assistant-team), from the chat over Sessions: `scripts/crew-lab.ts`, and the
 * app paired to it first (StudioPairingTest). Needs `-e wholeApp yes`. Pictures are left as crew-whole-*.png.
 */
@RunWith(AndroidJUnit4::class)
class TeamWholeAppTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theTabsAreThere() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun frames(ms: Long) { rule.mainClock.advanceTimeBy(ms); Thread.sleep(ms) }
        fun shot(name: String) {
            repeat(10) { frames(100) }
            File(instrumentation.targetContext.filesDir, "crew-whole-$name.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        fun until(what: String, seconds: Int = 60, done: () -> Boolean) {
            val end = System.currentTimeMillis() + seconds * 1000
            while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; frames(200) }
            shot("failed"); throw AssertionError("timed out: $what; summary ${AgentStore.summary} team ${AgentStore.crew.team} view ${AgentStore.view?.engine} ${AgentStore.view?.link}")
        }
        fun there(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        lateinit var vm: PiSessionViewModel
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached", 90) { vm.state.value.engineLive() }
            instrumentation.runOnMainSync { vm.raiseOverlay(OverlaySlot.SessionList, OverlayView.List) }
            until("he is in Sessions") { there("agent-session") }; shot("1-sessions")
            rule.onNodeWithTag("agent-session").performClick()
            until("his chat") { there("agent-screen") }; shot("2-chat")
            until("the tabs") { there("tab:team") && there("tab:feed") }
            rule.onNodeWithTag("tab:team").performClick(); until("the row") { there("team-row") }; shot("3-team")
            rule.onNodeWithTag("tab:feed").performClick(); until("the feed") { there("feed") }; shot("4-feed")
        }
    }
}

package app.pi.studio.feed

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.agent.AgentStore
import app.pi.studio.chat.engineLive
import app.pi.ui.PiSessionViewModel
import app.pi.ui.OverlaySlot
import app.pi.ui.OverlayView
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The feed in the whole app, with a real assistant, model and search (openspec add-feed 4.1): `scripts/assistant-lab.ts` with
 * web search on, and the app paired to it first (StudioPairingTest). Needs `-e wholeApp yes`. Pictures go to the app's cache.
 */
@RunWith(AndroidJUnit4::class)
class FeedLiveTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun fromTheFirstDayToStories() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Under a test the app draws only when its clock is moved.
        fun frames(ms: Long) { rule.mainClock.advanceTimeBy(ms); Thread.sleep(ms) }
        fun until(what: String, seconds: Int = 90, done: () -> Boolean) {
            val end = System.currentTimeMillis() + seconds * 1000
            while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; frames(200) }
            throw AssertionError("timed out: $what; ${FeedStore.problem} ${FeedStore.state?.error}")
        }
        fun shot(name: String) {
            repeat(10) { frames(100) }
            File(instrumentation.targetContext.cacheDir, "feed/live-$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        lateinit var vm: PiSessionViewModel
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.engineLive() }
            until("he is there") { AgentStore.summary?.onPi == true }
            instrumentation.runOnMainSync { vm.raiseOverlay(OverlaySlot.SessionList, OverlayView.List) }
            until("he is in Sessions") { rule.onAllNodesWithTag("agent-session").fetchSemanticsNodes().isNotEmpty() }
            shot("drawer")
            // It is a tab beside his chat (openspec assistant-team).
            rule.onNodeWithTag("agent-session").performClick()
            until("the tabs") { rule.onAllNodesWithTag("tab:feed").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithTag("tab:feed").performClick()
            until("the feed is known") { FeedStore.state != null }
            if (FeedStore.state?.confirmed != true) {
                until("interests", 180) { FeedStore.state!!.interests.isNotEmpty() && FeedStore.state!!.working == null }
                shot("first")
                rule.onNodeWithTag("feed-fill").performScrollTo().performClick()
            }
            until("stories", 240) { FeedStore.state!!.let { s -> s.working == null && s.items.any { it.news } } }
            until("drawn") { rule.onAllNodesWithTag("feed-list").fetchSemanticsNodes().isNotEmpty() }
            repeat(40) { frames(100) }
            shot("stories")
            assertFalse("what is on screen is no longer new", FeedStore.fresh)
            val first = FeedStore.state!!.items.first { it.news }
            instrumentation.runOnMainSync { FeedStore.set(first.id, "saved") }
            until("saved on the Mac") { !FeedStore.loading && FeedStore.state!!.items.first { it.id == first.id }.saved }
            instrumentation.runOnMainSync { FeedStore.load(instrumentation.targetContext) }
            until("still saved") { !FeedStore.loading && FeedStore.state!!.items.first { it.id == first.id }.saved }
            assertTrue(first.link!!.startsWith("http"))
        }
    }
}

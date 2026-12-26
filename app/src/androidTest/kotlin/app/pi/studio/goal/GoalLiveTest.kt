package app.pi.studio.goal

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.HookMessage
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import app.pi.studio.chat.openStudioConversation
import app.pi.ui.PiSessionViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * openspec goal-card with the real pi-goal-loop, against `pi-remote-daemon/scripts/idea-lab.ts` started with
 * `LAB_GOAL`. Opt-in (`-e goalLab yes`), paired as for `StudioMoveTest`.
 */
@RunWith(AndroidJUnit4::class)
class GoalLiveTest {
    private lateinit var vm: PiSessionViewModel
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private fun <T> main(block: () -> T): T {
        var out: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { out = runCatching(block) }
        return out!!.getOrThrow()
    }
    private fun until(what: String, test: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 60_000
        while (!main(test)) {
            check(SystemClock.elapsedRealtime() < end) {
                "Timed out: $what; view=${vm.goals.view} streaming=${vm.state.value.streaming} error=${vm.state.value.lastError} said=${said()}"
            }
            Thread.sleep(30)
        }
    }
    private fun said() = vm.state.value.transcript.filterIsInstance<HookMessage>().mapNotNull { GoalRules.message(it)?.news }
    private fun shot(name: String, wait: Long = 900) {
        Thread.sleep(wait)
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "goal-live-$name.png").outputStream()
            .use { automation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun find(node: AccessibilityNodeInfo?, text: String): AccessibilityNodeInfo? {
        node ?: return null
        if (node.text?.toString() == text) return node
        for (i in 0 until node.childCount) find(node.getChild(i), text)?.let { return it }
        return null
    }
    /** Taps what really is on the screen, in whichever window it is. */
    private fun tap(text: String) {
        val end = SystemClock.elapsedRealtime() + 8_000
        while (true) {
            var node = find(automation.rootInActiveWindow, text)
            while (node != null && !node.isClickable) node = node.parent
            if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return
            check(SystemClock.elapsedRealtime() < end) { "Nothing to tap: $text" }
            Thread.sleep(100)
        }
    }
    private fun fresh() {
        main { vm.openFreshStudioSession("repo:reader") }
        until("opened") { vm.state.value.fresh == null && vm.state.value.engineLive() && vm.state.value.commands.any { it.name == "goal" } }
        assertNull(main { vm.goals.view })
    }
    private fun lab(block: () -> Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("goalLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.engineLive() && vm.state.value.meta.sessionId != null }
            Thread.sleep(1_500)
            block()
        }
    }

    @Test fun aGoalFromTheFormToTheEnd() = lab {
        fresh()
        main { vm.goals.show() }
        assertEquals(GoalStore.Page.Form, main { vm.goals.page })
        main { vm.goals.draft = "Offline search finds articles, highlights and notes.\nAll tests pass." }
        shot("form")
        tap("\$10"); tap("4 h"); tap("Start goal")
        until("set") { vm.goals.view != null && vm.state.value.streaming }
        val goal = main { vm.goals.view!!.goal }
        assertEquals("Offline search finds articles, highlights and notes.\nAll tests pass.", goal.text)
        assertEquals(10.0, goal.maxCost!!, 0.0)
        assertEquals(4 * GoalRules.HOUR, goal.maxTime)
        shot("working")
        until("checked") { GoalNews.Unmet in said() && vm.goals.view?.goal?.turns == 1 }
        until("priced") { (vm.goals.view?.lastCheckCost ?: 0.0) > 0 }
        shot("unmet")
        tap("under a minute, checked once, not met yet")
        until("sheet") { vm.goals.page == GoalStore.Page.Goal }
        shot("sheet")
        tap("Edit goal")
        shot("edit")
        assertEquals(10.0, main { vm.goals.maxCost!! }, 0.0)
        main { vm.goals.close() }
        until("met") { vm.goals.view == null && GoalNews.Met in said() }
        val met = main { vm.goals.facts.entries.single { (k, _) -> vm.state.value.transcript.any { it.key == k && it is HookMessage && GoalRules.message(it)?.news == GoalNews.Met } }.value }
        assertEquals(2, met.checks)
        shot("met")
        assertEquals(listOf(GoalNews.Set, GoalNews.Unmet, GoalNews.Met), said())
    }

    @Test fun aPauseIsCarriedOnOnce() = lab {
        fresh()
        main { vm.goals.draft = "Search looks right to me; it needs me to look at it."; vm.goals.start() }
        until("paused") { vm.goals.view?.paused == true && !vm.state.value.streaming }
        shot("paused", 2_500)
        // Leaving and coming back: the extension does not send its line again.
        val (id, file) = main { vm.state.value.meta.sessionId!! to vm.state.value.meta.sessionFile }
        fresh()
        main { vm.openStudioConversation("repo:reader", sessionId = id, sessionFile = file) }
        until("back") { vm.state.value.meta.sessionId == id && vm.goals.view?.paused == true }
        shot("back", 2_500)
        val asked = main { vm.state.value.transcript.count { it is app.pi.protocol.UserMessage } }
        main { vm.goals.carryOn(); vm.goals.carryOn() }
        until("met") { vm.goals.view == null && GoalNews.Met in said() }
        assertEquals("one message", asked + 1, main { vm.state.value.transcript.count { it is app.pi.protocol.UserMessage } })
    }

    @Test fun stoppingLetsTheTurnEndAndNothingFollows() = lab {
        fresh()
        main { vm.goals.draft = "Offline search finds everything."; vm.goals.start() }
        until("working") { vm.goals.view != null && vm.state.value.streaming }
        Thread.sleep(1_500)
        main { vm.goals.show() }
        tap("Stop goal")
        until("cleared") { vm.goals.view == null }
        assertTrue("the turn goes on", vm.state.value.streaming)
        until("turn over") { !vm.state.value.streaming }
        Thread.sleep(7_000)
        assertFalse(vm.state.value.streaming)
        assertEquals(listOf(GoalNews.Set), said())
        shot("stopped")
    }

    @Test fun aGoalSetFarBackIsKnown() = lab {
        val id = "01a2a000-0000-7000-8000-00000000000d"
        val file = checkNotNull(InstrumentationRegistry.getArguments().getString("longChat")) { "-e longChat <the lab's file>" }
        main { vm.openStudioConversation("repo:reader", sessionId = null, sessionFile = file) }
        until("opened") { vm.state.value.meta.sessionId == id && vm.state.value.engineLive() }
        until("known") { vm.goals.view != null }
        assertTrue("its entry is not loaded", said().isEmpty())
        assertEquals("Offline search finds articles, highlights and notes, and all tests pass.", main { vm.goals.view!!.goal.text })
        shot("far-back")
        assertNotNull(find(automation.rootInActiveWindow, main { vm.goals.view!!.goal.text }))
    }
}

package app.pi.ui

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * openspec show-session-work, against `pi-remote-daemon/scripts/idea-lab.ts`. Reads the real screen.
 * Opt-in (`-e ideaLab yes`), paired as for `StudioMoveTest`.
 */
@RunWith(AndroidJUnit4::class)
class SessionWorkLiveTest {
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private lateinit var vm: PiSessionViewModel

    private fun main(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    private fun until(what: String, test: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 60_000
        while (!test()) { if (SystemClock.elapsedRealtime() >= end) shoot("timeout"); check(SystemClock.elapsedRealtime() < end) { "Timed out: $what; on screen: ${labels()}" }; Thread.sleep(100) }
    }
    private fun nodes(): List<Pair<String, Rect>> {
        val out = mutableListOf<Pair<String, Rect>>()
        fun walk(n: AccessibilityNodeInfo?) {
            n ?: return
            val at = Rect().also(n::getBoundsInScreen)
            listOfNotNull(n.text, n.contentDescription).forEach { out += it.toString() to at }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        // Without this the tree of a sheet that filled in later is the one first read.
        if (android.os.Build.VERSION.SDK_INT >= 34) automation.clearCache()
        automation.windows.forEach { walk(it.root) }
        return out
    }
    private fun labels() = nodes().map { it.first }
    private fun sees(text: String) = labels().any { text in it }
    private fun tap(text: String) {
        // A sheet still growing would move it away from under the tap.
        fun place() = nodes().last { text in it.first }.second
        var at = place()
        until("$text holds still") { Thread.sleep(400); place().let { now -> (now == at).also { at = now } } }
        automation.executeShellCommand("input tap ${at.centerX()} ${at.centerY()}").close()
        Thread.sleep(900)
    }
    private fun shoot(name: String) = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "work-$name.png").outputStream()
        .use { automation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun ask(word: String) {
        main { vm.openFreshStudioSession("repo:reader") }
        until("opened") { vm.state.value.fresh == null && vm.state.value.engineLive() }
        Thread.sleep(1_500)
        main { vm.send(word) }
        until("started") { vm.state.value.streaming }
        until("ended") { !vm.state.value.streaming }
        Thread.sleep(2_000)
    }

    @Test fun sessionsAndTheProjectListSayWhoIsOnWhat() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        automation.serviceInfo = automation.serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.engineLive() && vm.state.value.meta.sessionId != null }

            ask("next")
            until("pills") { sees("claimed: 2") }
            tap("claimed: 2")
            until("the chat of a claimed bead") { sees("“Bookmark positions”") }
            until("a bead nobody known claimed") { sees("chat not known") }
            shoot("list")
            main { vm.liveBench.collapsed = false }
            automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            Thread.sleep(800)

            ask("bench")
            until("spec pill") { sees("spec: 3/7") }
            tap("spec: 3/7")
            until("the other chat on it") { sees("Another chat is on this too") && sees("“Search index and first results”") }
            shoot("change")
            tap("All work in reader")
            until("project list") { sees("Changes in progress") }
            until("nested claim") { sees("Search screen") && sees("This chat") }
            shoot("all")
            automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            until("back to the cards") { sees("All work in reader") }
            assertFalse(sees("Claimed, no change"))
            automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            Thread.sleep(800)

            main { vm.requestNav(NavRequest.SessionList) }
            until("work in Sessions") { sees("offline-search") && sees("Bookmarks open at the wrong place") }
            Thread.sleep(1_500)
            shoot("sessions")
        }
    }
}

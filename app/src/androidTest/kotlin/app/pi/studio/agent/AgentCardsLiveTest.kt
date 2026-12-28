package app.pi.studio.agent

import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.StudioApi
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The cards of the real packages on the assistant's own screen (openspec assistant-live-cards), against
 * `LAB_ASSISTANT=1 LAB_PACKAGES=<pi-studio-extensions>/packages node pi-remote-daemon/scripts/idea-lab.ts 4299` and
 * `adb reverse tcp:4299 tcp:4299`. An ordinary
 * activity and real taps, because these cards wait for a network and hold a web page. Needs `-e cardsLab <token of the lab>`.
 */
@RunWith(AndroidJUnit4::class)
class AgentCardsLiveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = instrumentation.uiAutomation
    private val token = InstrumentationRegistry.getArguments().getString("cardsLab")
    private lateinit var scenario: ActivityScenario<ComponentActivity>

    @Before fun open() {
        assumeTrue(token != null)
        val mac = StudioApi.debugLoopback("http://127.0.0.1:4299", token!!)
        instrumentation.runOnMainSync {
            AgentStore.resetForTest(instrumentation.targetContext)
            AgentStore.connect(instrumentation.targetContext, mac)
            AgentStore.enter(chat = true)
        }
        until("he is there") { AgentStore.heard && AgentStore.view?.link == "live" }
        mac.agentClear("assistant")
        until("an empty chat") { AgentStore.view?.link == "live" && AgentStore.history.messages.isEmpty() }
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { it.setContent { PiTheme(dark = true) { AgentScreen(PaddingValues(), covered = false, onOpenSessions = {}, onLeave = {}) } } }
    }
    @After fun close() {
        if (token == null) return
        scenario.close()
        instrumentation.runOnMainSync { AgentStore.leave(chat = true); AgentStore.resetForTest(null) }
    }

    private fun until(what: String, seconds: Int = 45, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; Thread.sleep(150) }
        shot("failed"); throw AssertionError("timed out: $what")
    }
    private fun say(text: String) = instrumentation.runOnMainSync { AgentStore.say(text) }
    /** What is on the screen, also inside a page. */
    private fun see(text: String): AccessibilityNodeInfo? {
        fun find(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            n == null -> null
            n.isVisibleToUser && (n.text?.contains(text) == true || n.contentDescription?.contains(text) == true) -> n
            else -> (0 until n.childCount).firstNotNullOfOrNull { find(n.getChild(it)) }
        }
        // Otherwise a node keeps the text it had when it was first read.
        if (android.os.Build.VERSION.SDK_INT >= 34) ui.clearCache()
        return find(ui.rootInActiveWindow)
    }
    private fun shot(name: String) {
        Thread.sleep(900)
        File(instrumentation.targetContext.filesDir, "cards-$name.png").outputStream().use { ui.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun press(text: String) {
        val at = Rect()
        until(text) { see(text)?.also { it.getBoundsInScreen(at) } != null && at.height() > 8 }
        Thread.sleep(500); see(text)?.getBoundsInScreen(at)
        ui.executeShellCommand("input tap ${at.centerX()} ${at.centerY()}").close()
    }

    @Test fun aSpaceOpensAndKeepsWhatIsTicked() {
        say("stars"); press("Open"); until("the page") { see("Orion Nebula") != null }
        val messages = AgentStore.history.messages.size
        Thread.sleep(1200); press("Orion Nebula"); until("saved") { see("Saved on your Mac") != null }
        shot("space-saved")
        press("Close"); until("closed") { see("Stargazing with Sam") != null && see("Close") == null }; shot("space-card")
        press("Open"); until("still ticked") { see("1 of 3 seen") != null }
        assertEquals("no message", messages, AgentStore.history.messages.size)
    }

    @Test fun picturesLoadAndARoutineAnswersFromItsCard() {
        say("rainy"); until("choices") { see("Field Museum") != null }; Thread.sleep(4000); shot("pictures")
        say("train"); press("Past checks"); until("its history") { see("Hide past checks") != null }; shot("watch")
        press("Check now"); until("it was done") { see("Last check") != null || see("Checked 2") != null || see("Checked twice") != null }
        shot("checked")
    }
}

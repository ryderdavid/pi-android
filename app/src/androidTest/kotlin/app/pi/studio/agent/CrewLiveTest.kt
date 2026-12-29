package app.pi.studio.agent

import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.StudioApi
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Work handed to a specialist, on the real screens and against a real daemon (openspec assistant-crew):
 * `node pi-remote-daemon/scripts/crew-lab.ts 4297`, `adb reverse tcp:4297 tcp:4297`, and `-e crewLab <token it prints>`.
 * `-e light yes` for the light theme. Pictures are left in the app's files as crew-*.png.
 */
@RunWith(AndroidJUnit4::class)
class CrewLiveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = instrumentation.uiAutomation
    private val arguments = InstrumentationRegistry.getArguments()
    private val token = arguments.getString("crewLab")
    private val light = arguments.getString("light") == "yes"
    private val wide get() = instrumentation.targetContext.resources.configuration.screenWidthDp >= 600
    private lateinit var scenario: ActivityScenario<ComponentActivity>
    private lateinit var mac: StudioApi

    @Before fun open() {
        assumeTrue(token != null)
        mac = StudioApi.debugLoopback("http://127.0.0.1:4297", token!!)
        instrumentation.runOnMainSync {
            AgentStore.resetForTest(instrumentation.targetContext); AgentStore.connect(instrumentation.targetContext, mac); AgentStore.enter(chat = true); AgentTabs.tab = AgentTab.Chat
        }
        until("he is there, with his crew") { AgentStore.view?.link == "live" && AgentStore.crew.members.isNotEmpty() }
        // What an earlier run left open would count as the same work.
        for (t in AgentStore.crew.threads.filter { it.state == "running" || it.state == "needs_owner" }) mac.crewStop(t.id, "assistant")
        mac.agentClear("assistant")
        until("an empty chat") { AgentStore.view?.link == "live" && AgentStore.history.messages.isEmpty() }
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { it.setContent { PiTheme(dark = !light) { AgentScreen(PaddingValues(), covered = false, onOpenSessions = {}, onLeave = {}) } } }
    }
    @After fun close() {
        if (token == null) return
        scenario.close()
        instrumentation.runOnMainSync { AgentStore.leave(chat = true); AgentStore.resetForTest(null) }
    }

    private fun until(what: String, seconds: Int = 45, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; Thread.sleep(120) }
        if (::scenario.isInitialized) shot("failed")
        throw AssertionError("timed out: $what")
    }
    private fun say(text: String) = instrumentation.runOnMainSync { AgentStore.say(text) }
    private fun see(text: String, whole: Boolean = false): AccessibilityNodeInfo? {
        fun find(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            n == null -> null
            whole -> if (n.isVisibleToUser && n.text?.toString() == text) n else (0 until n.childCount).firstNotNullOfOrNull { find(n.getChild(it)) }
            n.isVisibleToUser && (n.text?.contains(text) == true || n.contentDescription?.contains(text) == true || n.hintText?.contains(text) == true) -> n
            // Beside each other the side conversation comes last, and it is the one meant.
            else -> (n.childCount - 1 downTo 0).firstNotNullOfOrNull { find(n.getChild(it)) }
        }
        if (android.os.Build.VERSION.SDK_INT >= 34) ui.clearCache()
        return find(ui.rootInActiveWindow)
    }
    private fun shot(name: String) {
        Thread.sleep(700)
        File(instrumentation.targetContext.filesDir, "crew-$name${if (light) "-light" else ""}.png").outputStream().use { ui.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** With large text the beginning of a report is above the screen. */
    private fun scrollBack() { val m = instrumentation.targetContext.resources.displayMetrics; ui.executeShellCommand("input swipe ${m.widthPixels / 4} ${m.heightPixels / 2} ${m.widthPixels / 4} ${m.heightPixels * 5 / 8} 300").close(); Thread.sleep(700) }
    private fun press(text: String, whole: Boolean = false) {
        val at = Rect()
        until(text) { see(text, whole)?.also { it.getBoundsInScreen(at) } != null && at.height() > 8 }
        Thread.sleep(400); see(text, whole)?.getBoundsInScreen(at)
        ui.executeShellCommand("input tap ${at.centerX()} ${at.centerY()}").close()
    }
    private fun thread(state: String, seconds: Int = 45): CrewThread { until(state, seconds) { AgentStore.crew.threads.first().state == state }; return AgentStore.crew.threads.first() }

    @Test fun workIsHandedOverOpenedAndComesBack() {
        say("Is the night on Saturday any good?")
        val row = thread("running")
        val name = AgentStore.crew.member(row.who)!!.name
        until("the row") { see("$name: ${row.title}") != null }
        until("his sentence stands above the row") { AgentStore.history.messages.any { m -> m.blocks.map { it.kind } == listOf("text", "crew") } }
        shot("1-working")
        press("$name: ${row.title}")
        until("the brief") { see("asked for") != null }
        shot("2-inside-working")
        until("it has finished", 60) { AgentStore.crew.thread(row.id)?.state == "finished" }
        until("the report inside") { see("I would look again") != null }
        shot("3-inside-finished")
        press("Message $name")
        Thread.sleep(700); ui.executeShellCommand("input text Which%sfilter").close()
        until("typed") { see("Which filter") != null }
        shot("4-typing")
        press("Send")
        until("its answer") { see("The narrow filter") != null }
        assertTrue("what is said there stays there", AgentStore.history.messages.none { m -> m.blocks.any { "narrow filter" in it.text } })
        // The keyboard first, then the conversation.
        ui.executeShellCommand("input keyevent BACK").close(); Thread.sleep(700)
        shot("5-inside-answered")
        press("Back to chat")
        // Below his header, which would take the tap.
        val header = instrumentation.targetContext.resources.displayMetrics.heightPixels / 4
        until("the report in his chat") { see("From $name")?.let { n -> Rect().also(n::getBoundsInScreen).top > header } == true || run { scrollBack(); false } }
        shot("6-report")
        press("From $name")
        until("the same conversation, with everything in it") { see("The narrow filter") != null }
        press("Back to chat"); Thread.sleep(500)
        if (wide) press("His crew") else press(AgentStore.view!!.name, whole = true); Thread.sleep(700)
        if (!wide) shot("7-page")
        if (!wide) press("His crew")
        // It is his team's tab (openspec assistant-team).
        until("everybody") { AgentTabs.shown == AgentTab.Team && AgentStore.crew.members.all { m -> see(m.name.substringAfterLast(' ')) != null } }
        shot("8-crew")
    }

    /** `-e reports peso,finances` with LAB_REPORTS: each is drawn whole, with every card in it. For looking at real ones. */
    @Test fun keptReportsAreDrawn() {
        val ids = arguments.getString("reports")?.split(',').orEmpty()
        assumeTrue(ids.isNotEmpty())
        val screen = instrumentation.targetContext.resources.displayMetrics
        for (id in ids) {
            mac.agentClear("assistant"); until("empty") { AgentStore.history.messages.isEmpty() }
            say("show $id")
            until("the report of $id") { AgentStore.history.messages.any { m -> m.blocks.any { it.kind == "crew" && it.report } } }
            Thread.sleep(3500)
            arguments.getString("tap")?.let { label ->
                until(label) { see(label) != null || run { scrollBack(); false } }
                shot("report-$id-button"); press(label)
                until("he has the answer") { AgentStore.history.messages.any { m -> m.blocks.any { it.kind == "receipt" } } }
                shot("report-$id-tapped"); return
            }
            for (page in 1..12) {
                shot("report-$id-$page")
                assertTrue("$id: a card is broken", see("couldn’t") == null && see("can't be shown") == null)
                if (see("show $id") != null) break
                ui.executeShellCommand("input swipe ${screen.widthPixels / 12} ${screen.heightPixels * 3 / 10} ${screen.widthPixels / 12} ${screen.heightPixels * 7 / 10} 500").close(); Thread.sleep(1500)
            }
        }
    }

    /** All of them side by side, in the header's size and in a row's, for comparing with the board (design D10). */
    @Test fun everyoneStandsAlike() {
        val ids = AgentStore.crew.members.map { it.id }
        scenario.onActivity { it.setContent { PiTheme(dark = !light) { Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 60.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            for (some in ids.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (id in some) StandingOnPlate(AgentPlate(id, AgentPlate.Tone.Name), AgentPose.Idle, false, who = id) }
            for (id in ids) CrewRow(AgentBlock(kind = "crew", id = "cr-none", who = id, label = "A row of $id", state = "finished")) { }
        } } } }
        Thread.sleep(2500); shot("13-everyone")
    }

    @Test fun twoWorkAtOnceAndHeGoesOn() {
        say("Look into both please")
        until("two at work") { AgentStore.crew.threads.count { it.state == "running" } == 2 }
        Thread.sleep(1200); shot("9-two")
        until("he goes on", 90) { see("Both are in") != null }
        shot("10-together")
        assertEquals("he is called once", 1, AgentStore.history.messages.count { m -> m.blocks.any { "Both are in" in it.text } })
    }

    @Test fun aQuestionIsAnsweredWhereItIsAsked() {
        say("Please ask about the way in")
        val row = thread("needs_owner"); val name = AgentStore.crew.member(row.who)!!.name
        until("the question in his chat") { see("north gate or the south gate") != null }
        shot("11-question")
        press("$name: ${row.title}")
        until("inside") { see("asked for") != null }
        press("Message $name"); Thread.sleep(700); ui.executeShellCommand("input text The%snorth%sone").close()
        until("typed") { see("The north one") != null }; press("Send")
        until("reported", 60) { AgentStore.history.messages.any { m -> m.blocks.any { "opens at 5 PM" in it.text } } }
        ui.executeShellCommand("input keyevent BACK").close(); Thread.sleep(500); press("Back to chat")
        until("in his chat") { see("opens at 5 PM") != null }
        say("Something you must allow")
        val asks = thread("needs_owner")
        press("$name: ${asks.title}")
        until("the permission") { see("Run this in his computer?") != null }
        shot("12-permission")
        press("Approve")
        until("it went on") { AgentStore.crew.thread(asks.id)?.state == "finished" }
    }
}

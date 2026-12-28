package app.pi.ui.a2ui

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.AssistantText
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import app.pi.ui.PiSessionViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * openspec draw-assistant-packages with the real packages, against `idea-lab.ts` with LAB_PACKAGES. Opt-in
 * (`-e assistantLab yes`), paired as for `StudioMoveTest`. Opens Messages and the calendar, and sends and saves nothing.
 */
@RunWith(AndroidJUnit4::class)
class AssistantPackagesLiveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui get() = instrumentation.uiAutomation
    private lateinit var vm: PiSessionViewModel

    @Before fun optIn() = assumeTrue(InstrumentationRegistry.getArguments().getString("assistantLab") == "yes")

    private fun <T : Any> until(what: String, seconds: Int = 45, find: () -> T?): T {
        val end = SystemClock.elapsedRealtime() + seconds * 1000
        while (true) {
            runCatching(find).getOrNull()?.let { return it }
            if (SystemClock.elapsedRealtime() >= end) shot("failed")
            check(SystemClock.elapsedRealtime() < end) { "Timed out: $what; ${vm.state.value.transcript.map { it.toString().take(300) }}" }
            Thread.sleep(100)
        }
    }
    private fun find(node: AccessibilityNodeInfo, text: String): AccessibilityNodeInfo? =
        if (node.isVisibleToUser && (node.text?.toString()?.let { if (text == "Send") it == text else text in it } == true || node.contentDescription?.toString()?.contains(text) == true || node.hintText?.contains(text) == true)) node
        else (0 until node.childCount).firstNotNullOfOrNull { i -> node.getChild(i)?.let { find(it, text) } }
    private fun see(text: String): AccessibilityNodeInfo? {
        // Otherwise a node keeps the text it had when it was first read.
        if (android.os.Build.VERSION.SDK_INT >= 34) ui.clearCache()
        return ui.rootInActiveWindow?.let { find(it, text) }
    }
    private fun tap(text: String, seconds: Int = 45) {
        val at = Rect()
        until("$text is there", seconds) { see(text)?.also { it.getBoundsInScreen(at) }?.takeIf { at.height() > 8 } }
        Thread.sleep(400); see(text)?.getBoundsInScreen(at)
        ui.executeShellCommand("input tap ${at.centerX()} ${at.centerY()}").close()
    }
    private fun shot(name: String) {
        Thread.sleep(900)
        val dir = File(instrumentation.targetContext.filesDir, "assistant").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { ui.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun chat(message: String, body: () -> Unit) {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
        until("attached") { vm.state.value.takeIf { it.engineLive() && it.meta.sessionId != null } }
        see("Show Again")?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        instrumentation.runOnMainSync { vm.openFreshStudioSession("repo:pi-android"); vm.send(message) }
        body()
        // Another app may be in front now, and a scenario can't close what it no longer sees.
        runCatching { scenario.close() }
    }
    private fun settled() = until("the answer") { vm.state.value.takeIf { !it.streaming && it.transcript.any { t -> t is AssistantText } } }

    @Test fun aSpaceArrivesRunsInTheChatAndKeepsWhatIsTicked() = chat("stars") {
        until("the page, without opening it", 90) { see("0 of 3 seen") }
        assertFalse("the tag is replaced in the live chat", vm.state.value.transcript.any { it is AssistantText && "[[space:" in it.text })
        Thread.sleep(1500)
        // Not a name that the step above the card has too.
        tap("The Seven Sisters")
        until("it is saved") { see("Saved on your Mac") }
        shot("space-card")
        tap("full screen")
        Thread.sleep(1200); tap("Orion Nebula")
        until("ticked there") { see("2 of 3 seen") }
        shot("space-open")
        tap("Ask Pi to change this"); Thread.sleep(1200); ui.executeShellCommand("input text hello").close(); Thread.sleep(800); tap("Send")
        until("an answer over the page") { see("Hide this")?.takeIf { see("is working on it") == null } }
        shot("space-asked")
        assertTrue("it names the space", vm.state.value.transcript.any { it is app.pi.protocol.UserMessage && "hello" in it.text && "stargazing-with-sam-" in it.text })
        ui.executeShellCommand("input keyevent 4").close()
        Thread.sleep(1200)
        assertTrue(until("in step in the chat") { see("2 of 3 seen") }.isVisibleToUser)
        assertTrue(until("the chat again") { see("Start with Saturn at 6:00") ?: see("full screen") }.isVisibleToUser)
    }

    /** The chat follows its newest message, and must not pull the field away from the owner (openspec spaces-in-the-timeline D6). */
    @Test fun aThingIsAddedInTheChat() = chat("things") {
        until("the page", 90) { see("12 to get") }; Thread.sleep(1500)
        fun run(command: String) = ui.executeShellCommand(command).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes().decodeToString() }
        val at = Rect()
        for (n in 1..4) if (see("New thing")?.also { it.getBoundsInScreen(at) } == null || at.height() < 60) {
            (see("Thing 5") ?: see("Thing 9"))!!.getBoundsInScreen(at)
            run("input swipe ${at.centerX()} ${at.centerY()} ${at.centerX()} ${at.centerY() - 500} 400"); Thread.sleep(900)
        }
        tap("New thing"); until("the keyboard") { true.takeIf { "mInputShown=true" in run("dumpsys input_method") } }; Thread.sleep(1500)
        shot("things-typing")
        val box = Rect().also { see("Message pi")!!.getBoundsInScreen(it) }
        see("New thing")!!.getBoundsInScreen(at)
        assertTrue("the field $at is above the message box $box", at.bottom <= box.top && at.height() > 60)
        run("input text Lemons"); run("input keyevent 66"); until("added") { see("Lemons") }; Thread.sleep(1200)
        shot("things-added")
        see("New thing")!!.getBoundsInScreen(at); assertTrue("still in sight: $at", at.bottom <= box.top && at.height() > 60)
    }

    /** For looking at a space made elsewhere: `-e space <id>`, copied into the lab's agent/spaces before. */
    @Test fun showASpace() {
        val id = InstrumentationRegistry.getArguments().getString("space"); assumeTrue(id != null)
        chat("show $id") {
            until("the card") { see("full screen") }; Thread.sleep(3000); shot("$id-card")
            tap("full screen"); Thread.sleep(3000); shot("$id-1")
            for (n in 2..3) { ui.executeShellCommand("input swipe 540 1700 540 600 500").close(); Thread.sleep(1500); shot("$id-$n") }
        }
    }

    @Test fun aTextOpensFilledInAndIsNotSent() = chat("maya") {
        tap("Open in Messages")
        until("his own app") { ui.rootInActiveWindow?.takeIf { it.packageName != instrumentation.targetContext.packageName } }
        until("with the text", 20) { see("Could you let him in?") }
        shot("text-messages")
        ui.executeShellCommand("am start -n ${instrumentation.targetContext.packageName}/${MainActivity::class.java.name}").close()
        until("the question") { see("Did you send it?") }
        shot("text-back")
        tap("Don’t send")
        until("dropped") { see("You decided not to send it") }
        assertEquals("no turn was started", 1, vm.state.value.transcript.count { it is app.pi.protocol.UserMessage })
    }

    @Test fun anInvitationOpensInTheCalendar() = chat("calendar") {
        settled(); shot("invite-card")
        tap("Open in Calendar")
        until("his own app") { ui.rootInActiveWindow?.takeIf { it.packageName != instrumentation.targetContext.packageName } }
        Thread.sleep(3000); shot("invite-calendar")
    }

    @Test fun aQuietCheckStaysOutOfTheChat() = chat("train") {
        until("the card", 90) { see("Watching for you") }
        settled(); shot("watch-new")
        until("a check ran", 150) { see("Checked 2 times") }
        Thread.sleep(2500)
        assertTrue("it is in the session", vm.state.value.transcript.any { it is AssistantText && "Nothing changed at the station" in it.text })
        assertEquals("and not in the chat", null, see("Nothing changed at the station"))
        shot("watch-quiet")
        tap("Stop watching")
        assertTrue(until("ended") { see("No longer watching") }.isVisibleToUser)
    }

    @Test fun aLowerPriceIsTold() = chat("cheaper") {
        until("the news", 200) { see("Lowest so far") }
        settled(); shot("watch-fell")
        tap("Show me how to book")
        assertTrue("routine.offer" in until("it is a request") { vm.state.value.transcript.firstOrNull { "routine.offer" in it.toString() } }.toString())
    }

    /** openspec watching-card-controls. The lab runs with LAB_SOON=900, so that no check comes by itself. */
    @Test fun aWatchIsCheckedAndChangedFromItsCard() = chat("train") {
        until("the card", 90) { see("Check now") }
        settled(); shot("now-before")
        tap("Check now")
        until("it is checked", 60) { see("Last check today") }
        Thread.sleep(2500)
        assertEquals("a check without a change is not in the chat", null, see("Nothing changed at the station"))
        tap("Past checks")
        until("what it found") { see("Still $267") }
        shot("now-past")
        tap("Change")
        tap("Every 2 hours")
        tap("Send")
        until("the watch is changed", 60) { vm.state.value.transcript.firstOrNull { it is app.pi.protocol.ToolCall && it.args.toString().contains("\"change\"") && it.status == app.pi.protocol.ToolStatus.Success } }
        settled(); shot("now-changed")
    }

    @Test fun choicesHavePictures() = chat("rainy") {
        until("the choice", 90) { see("Field Museum") }
        settled(); Thread.sleep(4000); shot("picks")
        assertEquals("loaded by themselves", null, see("Tap to load image"))
    }
}

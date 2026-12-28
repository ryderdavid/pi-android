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
import org.junit.Assert.assertTrue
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
        shot("failed")
        var page = "no answer"; val told = java.util.concurrent.CountDownLatch(1)
        if (AgentStore.surfacesStarted) instrumentation.runOnMainSync { AgentStore.surfaces.spaceApps.all.values.firstOrNull()?.web?.let { w -> page = "attached ${w.isAttachedToWindow} shown ${w.isShown} vis ${w.visibility} layoutAsked ${w.isLayoutRequested} parent ${(w.parent as? android.view.View)?.let { "${it.width}x${it.height} asked ${it.isLayoutRequested} ${it.parent}" }}"
            w.evaluateJavascript("[document.readyState,innerWidth,innerHeight,document.body&&document.body.innerText.slice(0,60),document.hidden].join('|')") { page += " js $it"; told.countDown() } } }
        told.await(5, java.util.concurrent.TimeUnit.SECONDS)
        throw AssertionError("timed out: $what; $page; ${if (AgentStore.surfacesStarted) AgentStore.surfaces.spaceApps.all.values.toString() else "no card"}")
    }
    private fun say(text: String) = instrumentation.runOnMainSync { AgentStore.say(text) }
    /** What is on the screen, also inside a page. */
    private fun see(text: String): AccessibilityNodeInfo? {
        fun find(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            n == null -> null
            n.isVisibleToUser && (n.text?.contains(text) == true || n.contentDescription?.contains(text) == true || n.hintText?.contains(text) == true) -> n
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

    @Test fun aSpaceIsUsedInTheChatAndOnAScreenOfItsOwn() {
        // Its pictures come from the web first, so the card may take a while. The page may not.
        val asked = System.currentTimeMillis(); say("stars"); until("the card", 120) { see("Stargazing with Sam") != null }
        val came = System.currentTimeMillis(); until("the page, without opening it", 8) { see("Orion Nebula") != null && see("0 of 3 seen") != null }
        android.util.Log.i("SpaceInChat", "card after ${came - asked} ms, its page ${System.currentTimeMillis() - came} ms later")
        val messages = AgentStore.history.messages.size
        Thread.sleep(1200); press("Orion Nebula"); until("saved") { see("Saved on your Mac") != null && see("1 of 3 seen") != null }
        shot("space-card")
        press("full screen"); until("the same there") { see("1 of 3 seen") != null && see("Back to the chat") != null }
        Thread.sleep(800); press("The Seven Sisters"); until("ticked there") { see("2 of 3 seen") != null }; shot("space-screen")
        key(4); until("back, and in step") { see("2 of 3 seen") != null && see("Message ") != null }
        assertEquals("no message", messages, AgentStore.history.messages.size)
    }

    /** openspec space-screen-glass: he is asked from the page, and his answer comes back to it. */
    @Test fun heIsAskedFromThePage() {
        say("stars"); until("the page", 120) { see("0 of 3 seen") != null }; Thread.sleep(1200)
        press("full screen"); until("the screen") { see("Back to the chat") != null }; Thread.sleep(900); shot("glass")
        press("to change this"); until("the keyboard") { "mInputShown=true" in run("dumpsys input_method") }; Thread.sleep(600)
        run("input text hello"); Thread.sleep(400); press("Send")
        until("it is in the chat, with the space") { AgentStore.history.messages.any { m -> m.mine && m.blocks.any { "hello" in it.text && "stargazing-with-sam-" in it.text } } }
        val said = { AgentStore.history.messages.last().takeIf { !it.mine }?.blocks?.firstOrNull { it.kind == "text" }?.text }
        until("his answer") { said() != null }
        until("on the page") { see("Hide this") != null && see("is working on it") == null }; shot("glass-answer")
        key(4); until("the chat has it") { see("Back to the chat") == null && see("hello") != null }
    }

    /** The list is longer than its card, the field is at its end, and the message box and the keyboard take their room. */
    @Test fun aThingIsAddedInTheChat() {
        say("things"); until("the page") { see("12 to get") != null }; Thread.sleep(1500); shot("things")
        val at = Rect()
        for (n in 1..4) if (see("New thing")?.also { it.getBoundsInScreen(at) } == null) {
            see("Thing 4")?.getBoundsInScreen(at) ?: see("Thing 8")!!.getBoundsInScreen(at)
            run("input swipe ${at.centerX()} ${at.centerY()} ${at.centerX()} ${at.centerY() - 500} 400"); Thread.sleep(900)
        }
        press("New thing"); until("the keyboard") { "mInputShown=true" in run("dumpsys input_method") }; Thread.sleep(1500); shot("things-typing")
        see("New thing")!!.getBoundsInScreen(at)
        val box = Rect().also { see("Message ")!!.getBoundsInScreen(it) }
        assertTrue("the field $at is above the message box $box", at.bottom <= box.top && at.height() > 60)
        run("input text Lemons"); run("input keyevent 66"); until("added") { see("13 to get") != null || see("Lemons") != null }
        until("saved") { see("Saved on your Mac") != null || see("Lemons") != null }; Thread.sleep(900); shot("things-added")
    }
    private fun run(command: String) = ui.executeShellCommand(command).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes().decodeToString() }
    private fun key(code: Int) { run("input keyevent $code") }

    private fun texts() = AgentStore.history.messages.flatMap { m -> m.blocks.map { it.text.ifBlank { it.title } } }
    private fun live(what: String) = until(what) { AgentStore.heard && AgentStore.view?.link == "live" && AgentStore.view?.mood == "idle" }

    /** openspec assistant-fixes-himself: one approval, a session, and its line on the card (openspec coding-sessions-card). */
    @Test fun aBugBecomesASessionAndItsResultComesBack() {
        say("Please mend the bookmarks"); until("the question") { see("Open a coding session in reader?") != null }; shot("coding-ask")
        fun rows() = AgentStore.view?.card?.blocks?.firstOrNull()?.sessions.orEmpty()
        assertEquals("nothing before the yes", 0, rows().size)
        press("Approve"); until("the result", 90) { rows().any { it.status == "done" } }
        until("a way there") { see("Open session: Bookmarks") != null && see("Coding sessions") != null }; shot("coding-result")
        Thread.sleep(4000); assertEquals("no message of its own", 0, texts().count { "has finished" in it || "12 unit tests" in it })
    }

    @Test fun heChangesHimselfAndItCanBeUndone() {
        say("Be briefer from now on"); until("the difference") { see("in two sentences at most") != null }; shot("self-ask")
        press("Approve"); until("changed") { texts().any { "after a short restart" in it } }
        Thread.sleep(6000); live("he is back")
        say("Please take it back"); until("the way back") { see("Undo this change") != null }; shot("self-undo")
        press("Approve"); until("undone") { texts().any { "It is as it was" in it } }; Thread.sleep(6000); live("he is back again")
        say("Now stop asking me"); until("refused") { texts().any { "out of reach" in it } }
        assertEquals("no question", 0, AgentStore.view!!.waiting.size); shot("self-refused")
    }

    @Test fun aRoutineIsEditedOnItsCardAndABrokenCardIsReported() {
        say("train"); until("its card") { see("Past checks") != null }; live("the answer has ended"); Thread.sleep(1500)
        val messages = AgentStore.history.messages.size
        press("Change"); until("the editor") { see("What to look at") != null }; shot("routine-edit")
        press("Daily"); until("a time") { see("Until") != null && see("9:00") != null }
        val at = Rect(); see("Save")!!.getBoundsInScreen(at)
        // Two presses, one right after the other.
        repeat(2) {
            val down = android.os.SystemClock.uptimeMillis()
            for (what in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), what, at.exactCenterX(), at.exactCenterY(), 0)
                .apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }.let { ui.injectInputEvent(it, false); it.recycle() }
        }
        until("saved") { see("What to look at") == null && see("Past checks") != null }; shot("routine-saved")
        assertEquals("no message", messages, AgentStore.history.messages.size)
        press("Change"); until("the new state") { see("What to look at") != null && see("9:00") != null }; press("Cancel")
        press("Card options"); until("the menu") { see("Something") != null }; shot("card-menu"); press("Something")
        fun field(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? = if (n == null || n.isEditable) n else (0 until n.childCount).firstNotNullOfOrNull { field(n.getChild(it)) }
        until("the field") { field(ui.rootInActiveWindow)?.also { it.getBoundsInScreen(at) } != null && see("wrong with this card") != null }; Thread.sleep(600); field(ui.rootInActiveWindow)?.getBoundsInScreen(at)
        ui.executeShellCommand("input tap ${at.centerX()} ${at.centerY()}").close(); Thread.sleep(800); ui.executeShellCommand("input text Pause%sdoes%snothing").close(); until("typed") { see("Pause does nothing") != null }; shot("card-report")
        press("Send"); until("sent") { AgentStore.history.messages.any { m -> m.mine && m.blocks.any { it.text == "Pause does nothing" } } }
        until("he answers") { texts().any { "I look into it" in it } }; shot("card-reported")
    }

    @Test fun picturesLoadAndARoutineAnswersFromItsCard() {
        say("rainy"); until("choices") { see("Field Museum") != null }; Thread.sleep(4000); shot("pictures")
        say("train"); press("Past checks"); until("its history") { see("Hide past checks") != null }; shot("watch")
        press("Check now"); until("it was done") { see("Last check") != null || see("Checked 2") != null || see("Checked twice") != null }
        shot("checked")
    }
}

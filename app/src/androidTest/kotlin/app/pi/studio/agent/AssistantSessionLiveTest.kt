package app.pi.studio.agent

import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.attention.AttentionRules
import app.pi.studio.attention.StudioAttention
import app.pi.studio.chat.engineLive
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.PiSessionViewModel
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Sessions that the assistant opened, in the whole app (openspec coding-updates-in-coding): the card in Coding leads to each place and Back to the list, the assistant's chat has a button for each and nothing more, and a button in his own card leads there and back to where he was. Run it folded. The same lab as [AgentCardsLiveTest], with the app paired to it first (StudioPairingTest). Needs `-e wholeApp yes`.
 */
@RunWith(AndroidJUnit4::class)
class AssistantSessionLiveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = instrumentation.uiAutomation
    private fun main(work: () -> Unit) = instrumentation.runOnMainSync(work)
    private fun until(what: String, seconds: Int = 90, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; Thread.sleep(150) }
        shot("timeout"); throw AssertionError("timed out: $what")
    }
    private fun run(command: String) = ui.executeShellCommand(command).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes().decodeToString() }
    private fun find(n: AccessibilityNodeInfo?, text: String): AccessibilityNodeInfo? = when {
        n == null -> null
        n.isVisibleToUser && (n.text?.contains(text) == true || n.contentDescription?.contains(text) == true) -> n
        else -> (0 until n.childCount).firstNotNullOfOrNull { find(n.getChild(it), text) }
    }
    /** What the system remembers of the screen can be from before it scrolled. */
    private fun see(text: String): AccessibilityNodeInfo? { ui.serviceInfo = ui.serviceInfo; if (android.os.Build.VERSION.SDK_INT >= 34) ui.clearCache(); return find(ui.rootInActiveWindow, text) }
    private fun place(text: String) = Rect().also { see(text)!!.getBoundsInScreen(it) }
    private fun press(text: String) { until("$text to press", 20) { see(text) != null }; Thread.sleep(500); place(text).let { run("input tap ${it.centerX()} ${it.centerY()}") } }
    private fun shot(name: String) { val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "coding").apply { mkdirs() }; ui.takeScreenshot()?.let { b -> File(dir, "live-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
    private fun sessions() = StudioCoding.rows
    private fun idle() = until("he has ended") { AgentStore.view?.mood == "idle" && AgentStore.outbox.isEmpty() }

    /** Opens a session by the word of the lab, and waits until the card shows how it ended. */
    private fun work(word: String, status: String) {
        val before = sessions().map { it.id }
        main { AgentStore.say("Please do the $word") }
        until("the question for $word") { AgentStore.view!!.waiting.isNotEmpty() }
        val card = AgentStore.view!!.waiting.first(); main { AgentStore.answer(card, card.blocks.first(), "allow") { } }
        until("$word: $status") { sessions().any { it.id !in before && it.status == status } }; idle()
    }

    @Test fun codingShowsThemAndHisChatDoesNot() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        lateinit var vm: PiSessionViewModel
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            fun shown() = vm.state.value.takeIf { it.fresh == null }?.meta?.sessionFile?.let(::sessionRecordKey)
            until("attached") { vm.state.value.engineLive() }
            until("he is there") { AgentStore.summary != null }
            main { StudioAttention.opening = AttentionRules.ofAgent(AgentStore.summary!!.copy(attention = AgentWish("done", 1)))!! }
            until("his chat") { see("Message Alex") != null && AgentStore.view?.link == "live" }; idle()
            work("mend", "done"); work("trial", "try"); work("drawings", "drawings"); work("release", "ok")
            // His chat: what was said, one button for each session, and no word about how they stand.
            val chat = AgentStore.history.messages
            assertEquals("one button each", 4, chat.flatMap { it.blocks }.count { it.kind == "session" })
            assertEquals("nothing tells of a session", 0, chat.count { m -> m.blocks.any { b -> b.sessions.isNotEmpty() || listOf("12 unit tests", "has finished", "Install build 12", "keep their order after").any { it in b.text } } })
            assertTrue("no card", see("need you") == null && see("Needs your OK") == null); assertEquals(null, AgentStore.summary?.attention?.takeIf { "build 12" in it.text }); Thread.sleep(1200); shot("his-chat")
            val size = ui.rootInActiveWindow.let { Rect().also(it::getBoundsInScreen) }
            // Coding keeps the chat he had there; tapped again it goes to the list.
            fun toList() { Thread.sleep(6000); press("Coding"); Thread.sleep(2500); if (see("3 need you") == null) press("Coding"); until("the card in Coding", 40) { see("3 need you") != null } }
            toList(); Thread.sleep(1500); shot("list")
            fun there(button: String, arrived: () -> Boolean, name: String) {
                for (i in 1..4) { if (see(button) != null) break; run("input swipe ${size.centerX()} ${size.centerY() + 200} ${size.centerX()} ${size.centerY() - 100} 400"); Thread.sleep(900) }
                press(button); until("$name is there", 60, arrived); Thread.sleep(1500); shot(name)
            }
            fun back(name: String) { run("input keyevent 4"); until("back in the list from $name", 30) { see("need you") != null && see("Message Alex") == null }; Thread.sleep(800); shot("$name-back") }
            val night = sessions().first { it.status == "ok" }
            there("Review and approve", { see("Install it on your phone?") != null && shown() == night.chat }, "approval"); back("approval")
            assertEquals("nothing was approved, and looking at it settles nothing", "ok", sessions().first { it.id == night.id }.status)
            there("See the drawings", { StudioPlaces.arriving == null && see("Close") != null && see("need you") == null }, "drawings")
            press("Close"); until("its chat", 30) { see("Close") == null && see("Two drawings are ready") != null }; Thread.sleep(2000); shot("drawings-chat"); back("drawings")
            // Back in his chat, at the end of it.
            press("Agents"); until("his chat again") { see("Message Alex") != null }; Thread.sleep(1200)
            assertEquals("still the same", chat.map { it.id }, AgentStore.history.messages.map { it.id })
            fun thereAndBack(button: String, arrived: () -> Boolean, name: String) {
                until("$button on the screen", 20) { see(button) != null }; Thread.sleep(700)
                val stood = place(button); press(button); until("$name is there", 60, arrived); Thread.sleep(1500); shot(name)
                run("input keyevent 4"); until("back from $name", 30) { see(button) != null && see("Message Alex") != null }; Thread.sleep(1200); shot("$name-back")
                assertTrue("$name: was at $stood, is at ${place(button)}", kotlin.math.abs(stood.top - place(button).top) <= 6)
            }
            // His own card has such a button.
            main { AgentStore.say("Give me a button") }; until("his card") { see("Open the session") != null }; idle(); Thread.sleep(1200)
            val count = AgentStore.history.messages.size
            thereAndBack("Open the session", { see("Install it on your phone?") != null }, "his-button")
            assertEquals("a way is no message", count, AgentStore.history.messages.size)
            // A checklist that is not at the end of its chat. Here no package holds one open, so the way is given.
            var trial: StudioPlace? = null
            main { AgentStore.place(sessions().first { it.status == "try" }.id, "session") { trial = it.getOrThrow() } }; until("where it is") { trial != null }
            main { StudioPlaces.show(trial!!.copy(kind = "checklist"), comesBack = true) }
            until("the checklist") { see("A page is read aloud") != null && StudioPlaces.arriving == null }; Thread.sleep(2500); shot("checklist")
            assertTrue("in the upper half: ${place("A page is read aloud")}", place("A page is read aloud").bottom < size.centerY() && place("A page is read aloud").top > size.height() / 14)
            run("input keyevent 4"); until("back from the checklist", 30) { see("Message Alex") != null }
            // What does not wait any more is said to be gone, and he stays.
            main { StudioPlaces.open(night.id, "checklist") }; until("the word", 20) { see("open any more") != null }; shot("gone"); assertTrue(see("Message Alex") != null)
        }
    }

    /** From his chat: the notice names the session, and a tap opens it in Coding, not here. */
    @Test fun aNoticeOpensTheSessionInCoding() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        lateinit var vm: PiSessionViewModel
        // Not closed at the end: the notice brings its own window, and the one from here never reports its end.
        ActivityScenario.launch(MainActivity::class.java).let { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.engineLive() }; until("he is there") { AgentStore.summary != null }
            main { StudioAttention.opening = AttentionRules.ofAgent(AgentStore.summary!!.copy(attention = AgentWish("done", 1)))!! }
            until("his chat") { see("Message Alex") != null && AgentStore.view?.link == "live" }; idle()
            work("trial", "try"); val chat = sessions().first { it.status == "try" }.chat
            Thread.sleep(7000); run("cmd statusbar expand-notifications"); until("the notice", 20) { see("Books can be read aloud now") != null }; shot("notice")
            press("Books can be read aloud now")
            until("its chat", 60) { vm.state.value.let { it.fresh == null && it.meta.sessionFile?.let(::sessionRecordKey) == chat } && see("Message pi") != null }; Thread.sleep(1500); shot("notice-chat")
            run("input keyevent 4"); until("the list", 30) { see("1 needs you") != null }; shot("notice-back")
            assertTrue("not his chat", see("Message Alex") == null)
        }
    }
}

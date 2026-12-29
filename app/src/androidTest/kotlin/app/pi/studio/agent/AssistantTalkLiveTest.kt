package app.pi.studio.agent

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.attention.AttentionRules
import app.pi.studio.attention.StudioAttention
import app.pi.studio.chat.engineLive
import app.pi.ui.PiSessionViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A session that asks the assistant (openspec quiet-coding-handoffs), in the whole app: one line in his chat, the talk and the hold on it in the coding chat. Opt-in with `-e wholeApp yes`, against idea-lab.ts with LAB_ASSISTANT. */
@RunWith(AndroidJUnit4::class)
class AssistantTalkLiveTest {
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
    private fun see(text: String): AccessibilityNodeInfo? { ui.serviceInfo = ui.serviceInfo; if (android.os.Build.VERSION.SDK_INT >= 34) ui.clearCache(); return find(ui.rootInActiveWindow, text) }
    private fun press(text: String) { until("$text to press", 20) { see(text) != null }; Thread.sleep(500); Rect().also { see(text)!!.getBoundsInScreen(it) }.let { run("input tap ${it.centerX()} ${it.centerY()}") } }
    private fun shot(name: String) { val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "talk").apply { mkdirs() }; ui.takeScreenshot()?.let { b -> File(dir, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }

    @Test fun oneLineInHisChatAndTheTalkInCoding() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        lateinit var vm: PiSessionViewModel
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.engineLive() }; until("he is there") { AgentStore.summary != null }
            main { StudioAttention.opening = AttentionRules.ofAgent(AgentStore.summary!!.copy(attention = AgentWish("done", 1)))!! }
            until("his chat") { see("Message Alex") != null && AgentStore.view?.link == "live" }
            main { AgentStore.say("Please do the puzzle") }
            until("the question") { see("Let me hand work to Coding?") != null }; Thread.sleep(800); shot("1-question")
            press("Always in reader")
            until("the line", 60) { see("I handed it over") != null && see("Reading") != null }; Thread.sleep(1200); shot("2-line")
            val said = AgentStore.view!!.messages.map { it.id }
            until("they have talked") { StudioCoding.rows.singleOrNull()?.let { it.status == "done" && it.said == 2 } == true }; Thread.sleep(1500); shot("3-line-done")
            assertEquals("his chat is as it was", said, AgentStore.view!!.messages.map { it.id }); assertTrue(see("HIDDEN") == null && see("Did it stop") == null)
            press("Reading in the dark"); until("the coding chat", 60) { see("Connected to your assistant") != null }; Thread.sleep(2500); shot("4-coding")
            press("After the sentence"); Thread.sleep(1200); shot("5-open")
            press("Pause"); until("paused", 20) { see("Paused with your assistant") != null }; Thread.sleep(600); shot("6-paused")
            press("Go on"); until("again", 20) { see("Connected to your assistant") != null }
            run("input keyevent 4"); until("back in his chat", 30) { see("Message Alex") != null }; shot("7-back")
        }
    }
}

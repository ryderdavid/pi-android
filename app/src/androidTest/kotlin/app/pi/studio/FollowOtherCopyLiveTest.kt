package app.pi.studio

import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.engine.PiEngineSession
import app.pi.protocol.AssistantText
import app.pi.protocol.ToolCall
import app.pi.protocol.UserMessage
import app.pi.studio.chat.engineLive
import app.pi.ui.PiSessionViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A chat on screen while another Pi on the computer writes in it (openspec follow-other-copy), in the whole app. Needs
 * pi-remote-daemon/scripts/follow-lab.ts, pairing with it (StudioPairingTest) and `-e wholeApp yes`.
 */
@RunWith(AndroidJUnit4::class)
class FollowOtherCopyLiveTest {
    @Test fun theOtherCopysWorkIsShownLive() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun until(what: String, seconds: Int = 60, done: () -> Boolean) {
            val end = System.currentTimeMillis() + seconds * 1000
            while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; Thread.sleep(100) }
            throw AssertionError("timed out: $what")
        }
        fun picture(name: String) {
            Thread.sleep(700)
            val out = File(instrumentation.targetContext.getExternalFilesDir(null), "follow-$name.png")
            out.outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        lateinit var vm: PiSessionViewModel
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            fun rows() = vm.state.value.transcript
            fun texts() = rows().mapNotNull { (it as? UserMessage)?.text ?: (it as? AssistantText)?.text }
            fun busy() = vm.state.value.engine == PiEngineSession.EngineState.Busy
            until("attached") { vm.state.value.engineLive() }
            instrumentation.runOnMainSync { vm.send("from the phone") }
            until("own reply") { texts() == listOf("from the phone", "done") && !busy() }

            until("the reply, while it is being written") { texts().lastOrNull() == "Written on the computer." && busy() }
            assertEquals(listOf("from the phone", "done", "from the desk", "Written on the computer."), texts())
            picture("writing")
            instrumentation.runOnMainSync { vm.send("me too") }
            until("tool output, while it runs") { rows().filterIsInstance<ToolCall>().lastOrNull()?.output?.contains("desk-output") == true && busy() }
            assertTrue("refused: ${texts()}", "me too" !in texts())
            picture("tool")
            until("the end") { !busy() && texts().lastOrNull() == "done" && texts().size == 5 }
            Thread.sleep(3000)
            val all = listOf("from the phone", "done", "from the desk", "Written on the computer.", "done")
            assertEquals(all, texts())
            assertEquals(1, rows().filterIsInstance<ToolCall>().size)
            assertEquals("no row twice", rows().size, rows().map { it.key }.toSet().size)
            picture("finished")
        }
    }
}

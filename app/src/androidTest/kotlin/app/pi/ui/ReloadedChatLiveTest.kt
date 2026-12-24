package app.pi.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.AssistantText
import app.pi.protocol.UserMessage
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import app.pi.ui.extension.ExtensionAnswer
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * openspec redraw-reloaded-chat, against `pi-remote-daemon/scripts/idea-lab.ts` with `pi-turn-lock`
 * loaded. Opt-in (`-e reloadLab yes`). While it runs, `tools/reload-lab.sh` on the Mac continues the chat
 * that says "hello phone" from a second Pi.
 */
@RunWith(AndroidJUnit4::class)
class ReloadedChatLiveTest {
    private lateinit var vm: PiSessionViewModel
    private fun <T> main(block: () -> T): T {
        var out: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { out = runCatching(block) }
        return out!!.getOrThrow()
    }
    private fun until(what: String, test: (PiSessionViewModel.UiState) -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 60_000
        while (!test(vm.state.value)) {
            check(SystemClock.elapsedRealtime() < end) {
                val s = vm.state.value
                "Timed out: $what; engine=${s.engine} error=${s.lastError} notices=${s.notices.map { it.message }} said=${s.said()}"
            }
            Thread.sleep(20)
        }
    }
    private fun PiSessionViewModel.UiState.said() = transcript.filterIsInstance<UserMessage>().map { it.text }
    private fun shot(name: String) {
        Thread.sleep(1_200)
        val i = InstrumentationRegistry.getInstrumentation()
        File(i.targetContext.filesDir, "$name.png").outputStream().use { i.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun takingOverShowsTheOtherCopysMessages() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("reloadLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { it.engineLive() && it.meta.sessionId != null }
            main { vm.openFreshStudioSession("repo:reader") }
            until("opened") { it.fresh == null && it.engineLive() }
            main { vm.send("hello phone") }
            until("answered") { s -> !s.streaming && s.transcript.any { it is AssistantText } }
            val id = vm.state.value.meta.sessionId
            until("continued elsewhere") { s -> s.transcript.any { "/sync" in it.toString() } } // Extension notices are drawn in the chat.
            assertEquals(listOf("hello phone"), vm.state.value.said())

            main { vm.send("typed on the phone") }
            until("asked") { it.extensionDialog != null }
            shot("reload-asked")
            assertEquals("the refused message is not shown as sent", listOf("hello phone"), vm.state.value.said())
            main { vm.answerDialog(vm.state.value.extensionDialog!!.id, ExtensionAnswer.Confirmed(true)) }
            until("redrawn") { it.said() == listOf("hello phone", "from the desktop") }
            Thread.sleep(1_500)
            val s = vm.state.value
            assertEquals("once each", listOf("hello phone", "from the desktop"), s.said())
            assertEquals(2, s.transcript.count { it is AssistantText })
            assertEquals(id, s.meta.sessionId)
            assertEquals("typed on the phone", main { vm.composerDraft.text.value })
            shot("reload-synced")

            main { vm.composerDraft.clear(); vm.send("typed on the phone") }
            until("continues") { x -> !x.streaming && x.transcript.count { it is AssistantText } == 3 }
            assertEquals(listOf("hello phone", "from the desktop", "typed on the phone"), vm.state.value.said())
        }
    }
}

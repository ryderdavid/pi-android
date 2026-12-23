package app.pi.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.AssistantText
import app.pi.protocol.UserMessage
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import app.pi.studio.chat.openStudioConversation
import app.pi.studio.chat.studioTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * openspec instant-new-chat, against `pi-remote-daemon/scripts/idea-lab.ts`. Opt-in (`-e ideaLab yes`),
 * paired as for `StudioMoveTest`, with `repo:pi-android` as the paired workspace.
 */
@RunWith(AndroidJUnit4::class)
class FreshChatLiveTest {
    private lateinit var vm: PiSessionViewModel
    private fun <T> main(block: () -> T): T {
        var out: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { out = runCatching(block) }
        return out!!.getOrThrow()
    }
    private fun until(what: String, test: (PiSessionViewModel.UiState) -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 45_000
        while (!test(vm.state.value)) {
            check(SystemClock.elapsedRealtime() < end) {
                val s = vm.state.value
                "Timed out: $what; engine=${s.engine} streaming=${s.streaming} busy=${s.busy} model=${s.meta.model?.id} error=${s.lastError} " +
                    "notices=${s.notices.map { it.message }} transcript=${s.transcript.map { it.toString().take(160) }}"
            }
            Thread.sleep(20)
        }
    }
    private fun PiSessionViewModel.UiState.said() = transcript.filterIsInstance<UserMessage>().map { it.text }

    private fun idle() {
        var calm = 0
        until("idle") { if (main { vm.turnRunning() }) calm = 0 else calm++; calm > 25 }
    }

    /** Starts a chat and sends in the same main-thread step: nothing can have opened in between. */
    private fun startAndSend(text: String, start: () -> Unit) {
        val before = vm.state.value.meta.sessionId
        val t0 = SystemClock.elapsedRealtime()
        main {
            start()
            val shown = vm.state.value.withFreshChat()
            assertTrue("the chat is empty at once", shown.transcript.isEmpty())
            assertNull(shown.meta.sessionId)
            start()
            vm.send(text)
            assertEquals(listOf(text), vm.state.value.withFreshChat().said())
        }
        until("opened: $text") { it.fresh == null }
        Log.i("FreshChatLive", "$text opened after ${SystemClock.elapsedRealtime() - t0}ms")
        until("answered: $text") { s -> !s.streaming && s.transcript.any { it is AssistantText } }
        assertEquals("delivered once, to the new session only", listOf(text), vm.state.value.said())
        assertNotEquals(before, vm.state.value.meta.sessionId)
    }

    @Test fun newChatShowsAtOnceAndEarlyMessagesReachOnlyTheNewSession() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { it.engineLive() && it.meta.sessionId != null }

            startAndSend("first") { vm.openFreshStudioSession("repo:pi-android") }

            // What the owner sees after the tap, with the session still opening behind it.
            idle()
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            val shots = mutableListOf<Triple<Long, Boolean, Bitmap>>()
            val t0 = SystemClock.elapsedRealtime()
            main { vm.openFreshStudioSession("repo:pi-android") }
            while (vm.state.value.fresh != null) {
                val at = SystemClock.elapsedRealtime() - t0
                val shot = automation.takeScreenshot()
                shots += Triple(at, vm.state.value.fresh != null, shot)
            }
            shots.forEachIndexed { i, (at, opening, shot) ->
                Log.i("FreshChatLive", "shot $i at ${at}ms opening=$opening")
                File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "fresh$i.png").outputStream()
                    .use { Bitmap.createScaledBitmap(shot, shot.width / 3, shot.height / 3, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            val process = main { vm.studioTransport()?.sessionId }

            idle()
            startAndSend("in place") { vm.newSession() }
            assertEquals("an idle session is replaced in its own process", process, main { vm.studioTransport()?.sessionId })
            startAndSend("own process") { vm.openFreshStudioSession("repo:pi-android") }
            startAndSend("other folder") { vm.openFreshStudioSession("repo:reader") }
            startAndSend("scratch") { vm.openFreshStudioSession(app.pi.studio.SCRATCH_WORKSPACE) }

            // A folder that does not exist: the previous chat and the unsent words both come back.
            val before = vm.state.value
            main { vm.openFreshStudioSession("repo:missing"); vm.send("keep me") }
            until("gave up") { it.fresh == null }
            assertEquals("keep me", main { vm.composerDraft.text.value })
            assertEquals(before.meta.sessionId, vm.state.value.meta.sessionId)
            assertEquals(before.said(), vm.state.value.said())
            assertNotNull(vm.state.value.notices.lastOrNull())
            main { vm.composerDraft.clear() }
        }
    }

    /**
     * openspec new-chat-fixes: a new chat is asked for, the Mac is slow to answer, and the owner opens
     * another conversation meanwhile. Whatever then becomes of the first request must not touch it.
     */
    private fun lateNewChat(whileWaiting: () -> Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { it.engineLive() && it.meta.sessionId != null }
            startAndSend("hello reader") { vm.openFreshStudioSession("repo:reader") }
            idle()
            val reader = main { vm.studioTransport()!!.sessionId }
            val readerSession = vm.state.value.meta.sessionId
            startAndSend("slow one") { vm.openFreshStudioSession("repo:pi-android") }
            idle()
            main { vm.newSession() }
            assertNotNull("the new chat is still opening", vm.state.value.fresh)
            Thread.sleep(500)
            main { vm.openStudioConversation("repo:reader", reader, null) }
            until("reader is back") { it.engineLive() && it.said() == listOf("hello reader") }
            whileWaiting()
            Thread.sleep(8_000)
            val s = vm.state.value
            assertEquals("the conversation on screen is untouched", listOf("hello reader"), s.said())
            assertEquals(readerSession, s.meta.sessionId)
            assertNull(s.fresh)
            val shown = s.notices.map { it.message } + listOfNotNull(s.lastError)
            assertTrue("no error about the chat that was left: $shown", shown.none { "session" in it.lowercase() || "会话" in it })
        }
    }

    @Test fun aLateNewChatReplyDoesNotEmptyTheConversationOnScreen() = lateNewChat {}

    @Test fun aNewChatRequestThatIsCutOffDoesNotReportOverTheConversationOnScreen() = lateNewChat { vm.host.closeParked() }

    @Test fun anUnsavedMacChatIsListedUnderItsProject() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { it.engineLive() && it.meta.sessionId != null }
            main { vm.openFreshStudioSession("repo:reader") }
            until("opened") { it.fresh == null && it.engineLive() }
            main { vm.refreshSessions() }
            Thread.sleep(2_000)
            val row = main { vm.applyActiveRow(); vm.sessionList.value.rows.single { it.isCurrent } }
            assertEquals("an empty chat has no messages yet", 0, row.messageCount)
            assertTrue("listed under ${row.cwd}", row.cwd.endsWith("/code/reader"))

            // A fork is made in the Mac's project too, not in a folder named after this phone's workspace.
            main { vm.send("fork me") }
            until("answered") { s -> !s.streaming && s.transcript.any { it is AssistantText } }
            idle()
            main { vm.refreshSessions() }
            Thread.sleep(2_000)
            val source = main { vm.sessionList.value.rows.single { it.isCurrent } }
            main { vm.forkSessionToCurrentWorkspace(source) }
            until("forked") { it.meta.sessionId != null && it.meta.sessionId != source.id }
            idle()
            assertEquals(listOf("fork me"), vm.state.value.said())
            assertTrue(main { vm.session!!.commands.stateStore.state.value!!.cwd!! }.endsWith("/code/reader"))
        }
    }
}

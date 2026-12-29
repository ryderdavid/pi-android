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
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.UserMessage
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.chooseDraftProject
import app.pi.studio.chat.openFreshStudioSession
import app.pi.studio.chat.openStudioConversation
import app.pi.studio.chat.openSessionRow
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

    private fun idle(calmFor: Int = 25) {
        var calm = 0
        until("idle") { if (main { vm.turnRunning() }) calm = 0 else calm++; calm > calmFor }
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

    @Test fun changingTheDraftProjectNeverResumesItsPreviousChat() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { it.engineLive() && it.meta.sessionId != null }
            startAndSend("old reader conversation") { vm.openFreshStudioSession("repo:reader") }
            idle()
            val old = main { vm.studioTransport()!!.sessionId }
            main {
                vm.composerDraft.text.value = "unsent"
                vm.chooseDraftProject(app.pi.studio.SCRATCH_WORKSPACE)
                assertTrue(vm.state.value.withFreshChat().transcript.isEmpty())
            }
            until("no project") { it.fresh == null && it.engineLive() }
            assertEquals(app.pi.studio.SCRATCH_WORKSPACE, main { vm.studioTransport()!!.workspace })
            assertEquals("unsent", main { vm.composerDraft.text.value })
            main { vm.composerDraft.clear() }
            startAndSend("new reader conversation") { vm.chooseDraftProject("repo:reader") }
            assertNotEquals(old, main { vm.studioTransport()!!.sessionId })
            main {
                vm.newSession()
                vm.chooseDraftProject("repo:pi-android")
                vm.chooseDraftProject(app.pi.studio.SCRATCH_WORKSPACE)
                vm.send("last choice")
            }
            until("last choice") { it.fresh == null && it.transcript.any { row -> row is AssistantText } }
            assertEquals(app.pi.studio.SCRATCH_WORKSPACE, main { vm.studioTransport()!!.workspace })
            assertEquals(listOf("last choice"), vm.state.value.said())
        }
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

    /** openspec fast-session-switch: the tapped conversation shows at once, however long it is. */
    @Test fun aTappedConversationShowsAtOnceAndTheLastTapWins() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { it.engineLive() && it.meta.sessionId != null }

            startAndSend("long 0") { vm.openFreshStudioSession("repo:pi-android") }
            for (n in 1..70) {
                idle(2)
                main { vm.send("long $n " + "word ".repeat(3_000)) }
                until("reply $n") { s -> !s.streaming && s.transcript.count { it is AssistantText } > n }
            }
            idle()
            main { vm.refreshSessions() }
            Thread.sleep(2_000)
            val long = main { vm.sessionList.value.rows.single { it.isCurrent } }
            startAndSend("short") { vm.openFreshStudioSession("repo:reader") }
            idle()
            main { vm.refreshSessions() }
            Thread.sleep(2_000)
            val short = main { vm.sessionList.value.rows.single { it.isCurrent } }

            fun open(what: String, row: app.pi.session.SessionSummary, workspace: String, forget: Boolean, check: (PiSessionViewModel.UiState) -> Unit) {
                val t0 = SystemClock.elapsedRealtime()
                main {
                    if (forget) RecentRows.clear()
                    vm.openSessionRow(row, workspace, isActive = false) {}
                    check(vm.state.value.withFreshChat())
                }
                until("opened $what") { it.fresh == null }
                Log.i("FreshChatLive", "$what opened after ${SystemClock.elapsedRealtime() - t0}ms")
                assertEquals("row=${row.file} guest=${main { vm.guestSessionPath(row.file) }} notices=${vm.state.value.notices.map { it.message }} error=${vm.state.value.lastError}",
                    row.file.name, vm.state.value.meta.sessionFile?.substringAfterLast('/'))
            }
            open("long, unseen", long, "repo:pi-android", forget = true) {
                assertTrue("nothing of the short one", it.transcript.isEmpty())
                assertNotNull("a loading mark, not the greeting", it.fresh?.existing)
                assertEquals(long.displayName, it.meta.sessionName)
            }
            assertTrue("newest message first", vm.state.value.said().last().startsWith("long 70 "))
            assertTrue("a bounded first page: ${vm.state.value.transcript.size}", vm.state.value.said().size < 40)
            until("the rest follows") { it.history?.reachedStart == true }
            assertEquals((0..70).toList(), vm.state.value.said().map { it.split(" ")[1].toInt() })

            open("short, seen", short, "repo:reader", forget = false) { assertEquals(listOf("short"), it.said()) }
            open("long, seen", long, "repo:pi-android", forget = false) { assertTrue(it.said().last().startsWith("long 70 ")) }

            // Two taps, and a message right after the second: only the second one gets it.
            idle()
            main {
                vm.openSessionRow(short, "repo:reader", isActive = false) {}
                vm.openSessionRow(long, "repo:pi-android", isActive = false) {}
                vm.openSessionRow(short, "repo:reader", isActive = false) {}
                vm.send("last tap")
            }
            until("answered") { s -> s.fresh == null && !s.streaming && s.transcript.count { it is AssistantText } == 2 }
            assertEquals(listOf("short", "last tap"), vm.state.value.said())

            // The same while the switch itself is running, then a new chat over it.
            idle()
            main { vm.openSessionRow(long, "repo:pi-android", isActive = false) {} }
            until("switching") { it.boot !is Boot.Ready || it.fresh == null }
            assertTrue("the list is still there", vm.sessionList.value.rows.any { it.file == short.file })
            main { vm.openSessionRow(short, "repo:reader", isActive = false) {} }
            until("short again") { it.fresh == null && it.said() == listOf("short", "last tap") }
            idle()
            main { vm.openSessionRow(long, "repo:pi-android", isActive = false) {} }
            startAndSend("over it") { vm.newSession() }
            Thread.sleep(3_000)
            assertEquals(listOf("over it"), vm.state.value.said())
        }
    }

    /** openspec reconnect-running-turn: the Mac goes on working while the app is elsewhere. */
    @Test fun aRunningCommandIsStillRunningAfterComingBack() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { it.engineLive() && it.meta.sessionId != null }
            fun tool() = vm.state.value.transcript.filterIsInstance<ToolCall>().singleOrNull()

            main { vm.openFreshStudioSession("repo:pi-android") }
            until("opened") { it.fresh == null && it.engineLive() }
            main { vm.send("sleep") }
            until("running") { it.streaming && tool()?.status == ToolStatus.Pending }
            val working = main { vm.studioTransport()!!.sessionId }

            fun leaveAndReturn(how: String, meanwhile: () -> Unit) {
                main { vm.openFreshStudioSession("repo:reader") }
                until("away") { it.fresh == null && it.engineLive() && it.said().isEmpty() && vm.studioTransport()?.sessionId != working }
                meanwhile()
                main { vm.openStudioConversation("repo:pi-android", working, null) }
                until("back") { it.fresh == null && it.engineLive() && it.said() == listOf("sleep") && tool() != null }
                assertEquals("$how: the command", ToolStatus.Pending, tool()!!.status)
                assertTrue("$how: the turn", vm.state.value.streaming)
            }
            leaveAndReturn("kept connection") {}
            leaveAndReturn("new connection") { main { vm.host.closeParked() } }
            Thread.sleep(1_500)
            File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "back.png").outputStream().use {
                InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
            }

            until("finished") { s -> !s.streaming && s.transcript.any { it is AssistantText } }
            assertEquals(ToolStatus.Success, tool()!!.status)
            assertTrue(tool()!!.output.contains("slept"))

            main { vm.openFreshStudioSession("repo:reader") }
            until("away") { it.fresh == null && it.engineLive() && it.said().isEmpty() }
            main { vm.openStudioConversation("repo:pi-android", working, null) }
            until("back") { it.fresh == null && it.engineLive() && it.said() == listOf("sleep") }
            assertTrue("a turn that ended stays ended", !vm.state.value.streaming)
        }
    }
}

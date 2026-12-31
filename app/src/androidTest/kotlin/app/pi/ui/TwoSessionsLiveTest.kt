package app.pi.ui

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.di.SessionPlace
import app.pi.protocol.AssistantText
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.UserMessage
import app.pi.service.PiEngineService
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.StudioSettings
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import app.pi.studio.chat.studioTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Coding and Research at the same time (openspec add-research-tab D1 to D3), against
 * `pi-remote-daemon/scripts/idea-lab.ts`. Opt-in (`-e ideaLab yes`), paired as for `FreshChatLiveTest`,
 * with `repo:pi-android` as the paired workspace.
 */
@RunWith(AndroidJUnit4::class)
class TwoSessionsLiveTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var coding: PiSessionViewModel
    private lateinit var research: PiSessionViewModel

    private fun <T> main(block: () -> T): T {
        var out: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { out = runCatching(block) }
        return out!!.getOrThrow()
    }
    private fun PiSessionViewModel.until(what: String, test: (PiSessionViewModel.UiState) -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 45_000
        while (!test(state.value)) {
            check(SystemClock.elapsedRealtime() < end) {
                val s = state.value
                "Timed out in $place: $what; boot=${s.boot} engine=${s.engine} streaming=${s.streaming} busy=${s.busy} error=${s.lastError} " +
                    "notices=${s.notices.map { it.message }} transcript=${s.transcript.map { it.toString().take(160) }}"
            }
            Thread.sleep(20)
        }
    }
    private fun PiSessionViewModel.said() = state.value.transcript.filterIsInstance<UserMessage>().map { it.text }
    private fun PiSessionViewModel.tool() = state.value.transcript.filterIsInstance<ToolCall>().singleOrNull()
    private fun PiSessionViewModel.at() = main { studioTransport()?.workspace }
    private fun PiSessionViewModel.freshChat(workspace: String) {
        val before = state.value.meta.sessionId
        main { openFreshStudioSession(workspace) }
        // The day and the model stand in it already; no message does.
        until("a new chat") { s -> s.fresh == null && s.engineLive() && s.meta.sessionId.let { it != null && it != before } &&
            s.transcript.none { it is UserMessage || it is AssistantText || it is ToolCall } }
    }

    private fun both(work: (ActivityScenario<MainActivity>) -> Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        StudioSettings(context).macKnowsResearch = true
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    coding = ViewModelProvider(activity)[PiSessionViewModel::class.java]
                    val factory = viewModelFactory { initializer { PiSessionViewModel(context.applicationContext as Application, SessionPlace.Research) } }
                    research = ViewModelProvider(activity.viewModelStore, factory)["research", PiSessionViewModel::class.java]
                }
                coding.until("attached") { it.engineLive() && it.meta.sessionId != null }
                main { research.boot() }
                research.until("attached") { it.engineLive() && it.meta.sessionId != null }
                work(scenario)
            }
        } finally {
            // Written before the process ends: a Coding that still believes in Research refuses Scratch, also in other tests.
            context.getSharedPreferences("studio.v1", android.content.Context.MODE_PRIVATE).edit().remove("research").commit()
        }
    }

    @Test fun eachHasItsOwnChatAndItsOwnTurn() = both {
        assertEquals(SCRATCH_WORKSPACE, research.at())
        assertNotEquals(SCRATCH_WORKSPACE, coding.at())
        coding.freshChat("repo:pi-android"); research.freshChat(SCRATCH_WORKSPACE)

        // Coding works on something long, and Research answers meanwhile.
        main { coding.send("sleep") }
        coding.until("the command runs") { it.streaming && coding.tool()?.status == ToolStatus.Pending }
        main { coding.composerDraft.text.value = "half a thought" }
        val t0 = SystemClock.elapsedRealtime()
        main { research.send("hello") }
        research.until("answered") { s -> !s.streaming && s.transcript.any { it is AssistantText } }
        Log.i("TwoSessionsLive", "answered beside a running turn after ${SystemClock.elapsedRealtime() - t0}ms")
        assertEquals(listOf("hello"), research.said())
        assertEquals(listOf("sleep"), coding.said())
        assertEquals("half a thought", main { coding.composerDraft.text.value })
        assertEquals("", main { research.composerDraft.text.value })
        assertTrue("coding goes on", coding.state.value.streaming)
        assertEquals(ToolStatus.Pending, coding.tool()?.status)
        assertTrue("the phone stays awake for it", PiEngineService.isWakeLockHeld())

        // A new question leaves the coding chat alone.
        val before = coding.state.value.meta.sessionId
        research.freshChat(SCRATCH_WORKSPACE)
        assertEquals(before, coding.state.value.meta.sessionId)
        assertEquals(ToolStatus.Pending, coding.tool()?.status)

        // Stopping one is not stopping the other.
        main { research.send("sleep") }
        research.until("its command runs") { it.streaming && research.tool()?.status == ToolStatus.Pending }
        main { research.stop() }
        research.until("stopped") { !it.streaming }
        assertTrue(coding.state.value.streaming)
        main { coding.stop() }
        coding.until("stopped") { !it.streaming }
    }

    @Test fun researchNeverMovesWhereCodingWorks() = both {
        research.freshChat(SCRATCH_WORKSPACE)
        assertNotEquals(SCRATCH_WORKSPACE, StudioSettings(context).load()!!.workspace)
        coding.freshChat("repo:reader")
        assertEquals("repo:reader", StudioSettings(context).load()!!.workspace)
        assertEquals(SCRATCH_WORKSPACE, research.at())
        main { research.send("still here") }
        research.until("answered") { s -> !s.streaming && s.transcript.any { it is AssistantText } }
        assertTrue("one connection each", main { coding.host.studioConnections().none { it.workspace == SCRATCH_WORKSPACE } })
        coding.freshChat("repo:pi-android")
    }

    @Test fun theServiceStaysWhileOneIsLeftAndStopReachesBoth() = both {
        research.until("the service") { PiEngineService.isRunning() }
        main { PiEngineService.stopServiceOnly(SessionPlace.Research) }
        Thread.sleep(1_000)
        assertTrue("coding still needs it", PiEngineService.isRunning())
        main { PiEngineService.stopIfRunning() }
        for (vm in listOf(coding, research)) vm.until("disconnected") { main { vm.host.session.value } == null }
        assertFalse(coding.state.value.engineLive() || research.state.value.engineLive())
    }
}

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
import app.pi.studio.library.SessionLibrarySync
import app.pi.ui.PiSessionViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * openspec progress-report-card, against `pi-remote-daemon/scripts/idea-lab.ts`: the report as the
 * prompt teaches it, a real tap on Proceed, and the step reaching the agent once. Opt-in
 * (`-e ideaLab yes`), paired as for `StudioMoveTest`.
 */
@RunWith(AndroidJUnit4::class)
class ProgressReportLiveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var vm: PiSessionViewModel

    private fun <T : Any> until(what: String, find: () -> T?): T {
        val end = SystemClock.elapsedRealtime() + 45_000
        while (true) {
            find()?.let { return it }
            check(SystemClock.elapsedRealtime() < end) { "Timed out: $what; transcript=${vm.state.value.transcript.map { it.toString().take(200) }}" }
            Thread.sleep(100)
        }
    }

    /** Compose does not answer findAccessibilityNodeInfosByText. */
    private fun find(node: AccessibilityNodeInfo, text: String): AccessibilityNodeInfo? =
        if (node.isVisibleToUser && node.text?.toString() == text) node
        else (0 until node.childCount).firstNotNullOfOrNull { i -> node.getChild(i)?.let { find(it, text) } }

    private fun said() = vm.state.value.transcript.filterIsInstance<AssistantText>().map { it.toString() }

    private fun shot(name: String) {
        Thread.sleep(800)
        File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png").outputStream()
            .use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun proceedStartsTheSuggestedStep() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.takeIf { it.engineLive() && it.meta.sessionId != null } }
            instrumentation.runOnMainSync {
                vm.openFreshStudioSession("repo:pi-android")
                vm.send("update?")
            }
            val button = until("Proceed is drawn") {
                // Android's 16 KB page warning covers debuggable builds.
                instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText("Show Again")
                    ?.firstOrNull()?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                instrumentation.uiAutomation.rootInActiveWindow?.let { find(it, "Proceed") }
                    .takeIf { !vm.state.value.streaming }
            }
            shot("progress-report")
            val at = Rect().also(button::getBoundsInScreen)
            instrumentation.uiAutomation.executeShellCommand("input tap ${at.centerX()} ${at.centerY()}").close()
            until("the step starts") { said().firstOrNull { "Starting: try it on the test phone" in it } }
            shot("progress-proceeded")
            assertEquals("sent once", 1, said().count { "Starting:" in it })
        }
    }

    private fun tap(node: AccessibilityNodeInfo) {
        val at = Rect().also(node::getBoundsInScreen)
        instrumentation.uiAutomation.executeShellCommand("input tap ${at.centerX()} ${at.centerY()}").close()
    }

    private fun all(node: AccessibilityNodeInfo, text: String): List<AccessibilityNodeInfo> =
        (if (node.isVisibleToUser && node.text?.toString() == text) listOf(node) else emptyList()) +
            (0 until node.childCount).flatMap { i -> node.getChild(i)?.let { all(it, text) }.orEmpty() }

    private fun screen(text: String) = instrumentation.uiAutomation.rootInActiveWindow?.let { find(it, text) }

    private fun undoButton() = (1..10).firstNotNullOfOrNull { screen("Undo · ${it}s") }

    /** Opens a chat whose work is finished and taps its Archive chat; returns the chat's id. */
    private fun archiveFinishedChat(): String {
        val before = vm.state.value.meta.sessionId
        instrumentation.runOnMainSync {
            vm.openFreshStudioSession("repo:reader")
            vm.send("finished?")
        }
        val button = until("Archive chat is drawn") {
            instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText("Show Again")
                ?.firstOrNull()?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            // Unfolded, the chat names the card and the button itself is in the canvas on the right.
            instrumentation.uiAutomation.rootInActiveWindow?.let { all(it, "Archive chat") }
                ?.maxByOrNull { node -> Rect().also(node::getBoundsInScreen).left }.takeIf { !vm.state.value.streaming && vm.state.value.meta.sessionId != before }
        }
        val id = vm.state.value.meta.sessionId!!
        tap(button)
        return id
    }

    /** openspec archive-button-countdown: no question and no agent turn, a countdown, and Undo. */
    @Test fun archiveButtonLeavesAtOnceAndCountsDown() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.takeIf { it.engineLive() && it.meta.sessionId != null } }

            val kept = archiveFinishedChat()
            until("the countdown") { undoButton() }
            shot("archive-countdown")
            assertTrue("pending", SessionLibrarySync.record!!.sessions.getValue(kept) > System.currentTimeMillis())
            tap(until("Undo") { undoButton() })
            until("taken back") { true.takeIf { SessionLibrarySync.record?.sessions?.containsKey(kept) == false } }
            until("the bar closes") { true.takeIf { undoButton() == null } }

            val gone = archiveFinishedChat()
            until("the countdown again") { undoButton() }
            assertFalse("not yet archived", gone in SessionLibrarySync.archivedSessions)
            until("archived") { true.takeIf { gone in SessionLibrarySync.archivedSessions } }
            until("the bar closes by itself") { true.takeIf { undoButton() == null } }
            assertFalse("Undo held", kept in SessionLibrarySync.archivedSessions)
            assertTrue("left the chat", vm.state.value.meta.sessionId != gone)
        }
    }
}

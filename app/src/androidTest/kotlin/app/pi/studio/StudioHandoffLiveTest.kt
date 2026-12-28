package app.pi.studio

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.UserMessage
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import app.pi.ui.PiSessionViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * openspec fix-openspec-brief-handoff, against `pi-remote-daemon/scripts/idea-lab.ts`: the card is
 * drawn, tapped, corrected, previewed and set up with real taps. Opt-in (`-e ideaLab yes`), paired as
 * for `StudioMoveTest`. Each run needs a fresh lab; `-e openspec blocked` expects one started with a
 * LAB_OPENSPEC that rejects the change. `-e goal yes` turns the goal on; `-e board new` expects a lab whose
 * `reader` had its `.beads` removed (openspec handoff-board-and-goal).
 */
@RunWith(AndroidJUnit4::class)
class StudioHandoffLiveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val arguments = InstrumentationRegistry.getArguments()
    private lateinit var vm: PiSessionViewModel
    private val name = "enable-editorial-visuals-with-shared-spend"

    private fun <T : Any> until(what: String, find: () -> T?): T {
        val end = SystemClock.elapsedRealtime() + 60_000
        while (true) {
            find()?.let { return it }
            check(SystemClock.elapsedRealtime() < end) { shot("timeout"); "Timed out: $what; on screen: ${texts()}" }
            Thread.sleep(150)
        }
    }

    private fun nodes(): List<AccessibilityNodeInfo> {
        // Without this the tree can lag behind the screen for good: a sheet's update event gets lost.
        if (android.os.Build.VERSION.SDK_INT >= 34) instrumentation.uiAutomation.clearCache()
        val out = mutableListOf<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo) { out += n; for (i in 0 until n.childCount) n.getChild(i)?.let(::walk) }
        instrumentation.uiAutomation.windows.forEach { w -> w.root?.let(::walk) }
        return out
    }
    private fun texts() = nodes().filter { it.isVisibleToUser }.mapNotNull { it.text?.toString() }
    private fun shows(part: String) = texts().any { part in it }

    /** A touch the system confirms it delivered; `input tap` in a shell reports nothing. */
    private fun touch(x: Float, fromY: Float, toY: Float = fromY) {
        val start = SystemClock.uptimeMillis()
        val steps = if (fromY == toY) 1 else 12
        fun send(action: Int, y: Float) {
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            check(instrumentation.uiAutomation.injectInputEvent(event, true)) { "The touch at $x, $y was not delivered" }
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, fromY)
        for (i in 1..steps) { Thread.sleep(20); if (fromY != toY) send(MotionEvent.ACTION_MOVE, fromY + (toY - fromY) * i / steps) }
        send(MotionEvent.ACTION_UP, toY)
    }

    /** Taps [text], scrolling down to it when it is below the edge. */
    private fun tap(text: String) {
        var looked = 0
        val at = until("“$text” to tap") {
            if (++looked % 20 == 0) touch(500f, 1500f, 1000f)
            nodes().firstOrNull { it.text?.toString() == "Show Again" }?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            nodes().lastOrNull { it.isVisibleToUser && it.text?.toString() == text }
        }.let { Rect().also(it::getBoundsInScreen) }
        touch(at.exactCenterX(), at.exactCenterY())
        Thread.sleep(700)
    }

    private fun shot(name: String) {
        Thread.sleep(600)
        File(instrumentation.targetContext.getExternalFilesDir(null), "handoff-$name.png").outputStream()
            .use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun said() = vm.state.value.transcript.filterIsInstance<UserMessage>().map { it.text }
    private fun draft(): String {
        var text = ""
        instrumentation.runOnMainSync { text = vm.composerDraft.text.value }
        return text
    }

    private fun card(words: String, block: () -> Unit) {
        assumeTrue(arguments.getString("ideaLab") == "yes")
        instrumentation.uiAutomation.serviceInfo = instrumentation.uiAutomation.serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.takeIf { it.engineLive() && it.meta.sessionId != null } }
            instrumentation.runOnMainSync {
                vm.openFreshStudioSession("repo:pi-android")
                vm.send(words)
            }
            until("answered") { vm.state.value.takeIf { !it.streaming && it.fresh == null && said() == listOf(words) && shows("Set up change") } }
            tap("Set up change")
            // Preview stays off until the Mac's projects are listed.
            until("the projects are listed") { ("Notes" in texts()).takeIf { it } }
            Thread.sleep(600)
            block()
        }
    }

    @Test fun aLongNameAndAPathAreCorrectedInTheOpen() = card("brief please") {
        until("the short name") { shows(name).takeIf { it } }
        until("the original name is shown") { shows("49 characters").takeIf { it } }
        shot("form")
        tap("Preview")
        until("the plan is complete") { shows("Different from the brief").takeIf { it } }
        assertTrue("the original name", shows("Brief: $name-guards"))
        assertTrue("its replacement", shows("Used: $name"))
        shot("preview")
        val goal = arguments.getString("goal") == "yes"
        if (goal) { tap("Keep going until it’s done"); shot("goal") }
        // Without the owner's agreement the button does nothing.
        tap("Create and open")
        assertTrue(shows("Turn on “Use these names” first"))
        tap("Use these names")
        tap("proposal.md")
        until("the file can be read") { shows("Essays are published without pictures").takeIf { it } }
        shot("file")
        tap("proposal.md")
        if (arguments.getString("board") == "new") until("a new board is named") {
            if (!shows("new project board")) { touch(500f, 1500f, 1000f); null } else true
        }
        tap("Create and open")
        if (arguments.getString("openspec") == "blocked") {
            until("OpenSpec’s reason") { shows("Created, but not ready").takeIf { it } }
            assertTrue(shows("No scenario in this lab"))
            shot("not-ready")
            tap("Open to correct it")
        }
        until("the worktree is open") { draft().takeIf { "openspec/changes/$name" in it } }
        assertEquals(arguments.getString("openspec") == "blocked", "Do not implement anything yet" in draft())
        assertEquals(goal, draft().startsWith("/goal The OpenSpec change $name is finished"))
        assertEquals("nothing was sent", emptyList<String>(), said())
        shot("opened")
    }

    /** openspec link-handoff-chats: the worker has its name before the first message, and both chats lead to each other. */
    @Test fun theChatsOfAHandoffLeadToEachOther() = card("brief please") {
        val origin = vm.state.value.meta.sessionFile
        until("the short name") { shows(name).takeIf { it } }
        tap("Preview")
        until("the plan is complete") { shows("Different from the brief").takeIf { it } }
        tap("Use these names")
        tap("Create and open")
        until("the worktree is open") { draft().takeIf { "openspec/changes/$name" in it } }
        val title = until("a name before the first message") { vm.state.value.meta.sessionName?.takeIf { it.isNotBlank() } }
        until("the header shows it") { (title in texts()).takeIf { it } }
        assertEquals("nothing was sent", emptyList<String>(), said())
        shot("worker-new")
        instrumentation.runOnMainSync { vm.composerDraft.clear(); vm.send("hello") }
        until("answered") { vm.state.value.takeIf { !it.streaming && said() == listOf("hello") } }
        val worker = vm.state.value.meta.sessionFile
        val from = until("the way back") { texts().firstOrNull { it.startsWith("From: ") } }
        shot("worker")
        tap(from)
        until("the original chat") { vm.state.value.takeIf { it.fresh == null && it.meta.sessionFile == origin } }
        until("the card knows its worker") { ("Open worker chat" in texts()).takeIf { it } }
        assertFalse(shows("Set up change"))
        assertTrue("its name on the card", title in texts())
        assertTrue("and in the strip", texts().any { it.startsWith("Worker · ") })
        shot("original")
        tap("Open worker chat")
        until("the worker chat again") { vm.state.value.takeIf { it.fresh == null && it.meta.sessionFile == worker && said() == listOf("hello") } }
        assertEquals(title, vm.state.value.meta.sessionName)
    }

    @Test fun aPlanWithGapsSaysWhichAndOffersToAskPi() = card("partial plan") {
        tap("Preview")
        until("blocked") { shows("This plan isn’t complete").takeIf { it } }
        assertTrue(shows("Requirement 1, acceptance condition (when): missing."))
        assertTrue(shows("Tasks: missing."))
        assertFalse(shows("Create and open"))
        shot("blocked")
        tap("Ask Pi to complete it")
        until("the request waits in the composer") { draft().takeIf { "Tasks: missing." in it } }
        assertEquals("nothing was sent", listOf("partial plan"), said())
        shot("asked")
        instrumentation.runOnMainSync { vm.composerDraft.clear() }
    }
}

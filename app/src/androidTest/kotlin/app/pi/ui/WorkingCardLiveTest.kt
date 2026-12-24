package app.pi.ui

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.AssistantText
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import app.pi.ui.chat.activity.ActivityDisplayMode
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * openspec working-in-activity-card, against `pi-remote-daemon/scripts/idea-lab.ts`, whose "patient" reply
 * waits before every step. Reads the real screen. Opt-in (`-e ideaLab yes`), paired as for `StudioMoveTest`.
 */
@RunWith(AndroidJUnit4::class)
class WorkingCardLiveTest {
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private lateinit var vm: PiSessionViewModel
    private data class Seen(val at: Long, val streaming: Boolean, val text: String, val top: Int, val wait: String?)

    private fun main(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    private fun until(what: String, test: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 45_000
        while (!test()) { check(SystemClock.elapsedRealtime() < end) { "Timed out: $what ${vm.state.value.lastError}" }; Thread.sleep(20) }
    }
    private fun texts(node: AccessibilityNodeInfo?, out: MutableList<Pair<String, Rect>>) {
        node ?: return
        node.text?.toString()?.let { out += it to Rect().also(node::getBoundsInScreen) }
        for (i in 0 until node.childCount) texts(node.getChild(i), out)
    }
    private fun shoot(name: String) = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "working-$name.png").outputStream()
        .use { automation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Sends [word] in a new chat and records each different card until half a second after the turn. */
    private fun watch(word: String): List<Seen> {
        main { vm.openFreshStudioSession("repo:pi-android") }
        until("opened") { vm.state.value.fresh == null && vm.state.value.engineLive() }
        Thread.sleep(1_500)
        val seen = mutableListOf<Seen>()
        val t0 = SystemClock.elapsedRealtime()
        main { vm.send(word) }
        var over = 0L
        while (over == 0L || SystemClock.elapsedRealtime() - over < 1_500) {
            check(SystemClock.elapsedRealtime() - t0 < 90_000) { "The turn did not end: $seen" }
            val streaming = vm.state.value.streaming
            if (!streaming && over == 0L && vm.state.value.transcript.any { it is AssistantText && !it.streaming }) over = SystemClock.elapsedRealtime()
            val all = mutableListOf<Pair<String, Rect>>().also { texts(automation.rootInActiveWindow, it) }
            val card = all.lastOrNull { (t, _) -> CARD.containsMatchIn(t) }
            val wait = card?.let { c -> all.firstOrNull { (t, r) -> WAIT.matches(t) && r.centerY() in c.second.top..c.second.bottom }?.first }
            val now = Seen(SystemClock.elapsedRealtime() - t0, streaming, card?.first.orEmpty(), card?.second?.top ?: -1, wait)
            if (seen.lastOrNull()?.copy(at = 0) != now.copy(at = 0)) {
                seen += now
                Log.i("WorkingCard", "$word $now")
                shoot("$word-${seen.size}")
            }
            Thread.sleep(30)
        }
        return seen
    }

    @Test fun theCardCoversEveryPauseAndHoldsStill() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.engineLive() && vm.state.value.meta.sessionId != null }

            val style = vm.state.value.prefs.toolDisplayMode
            try { folded() } finally { toolStyle(style) }
        }
    }

    private fun toolStyle(mode: String) {
        main {
            vm.settingsStore.write(ActivityDisplayMode.SETTING_KEY, JsonPrimitive(mode))
            vm.onSettingWritten(ActivityDisplayMode.SETTING_KEY)
        }
        until("tool style") { vm.state.value.prefs.toolDisplayMode == mode }
    }

    private fun folded() {
        toolStyle(ActivityDisplayMode.COMPACT)
        val patient = watch("patient")
        val live = patient.filter { it.streaming && it.at > 1_000 }
        assertTrue("something always says Pi is working: $patient", live.dropLast(1).all { it.text.isNotEmpty() })
        val first = patient.first { it.text == "Working…" }
        assertTrue("soon after sending: $first", first.at < 1_500)
        assertTrue("a long wait is counted: $patient", patient.any { it.text == "Working…" && it.wait != null })
        val tool = patient.first { it.text.startsWith("Running") }
        assertEquals("the first tool's card lands in the same place: $patient", first.top.toFloat(), tool.top.toFloat(), 2f)
        assertTrue("between tools: $patient", patient.any { it.streaming && it.text == "Working… · 2 steps" })
        assertFalse("not called completed while running: $patient", live.dropLast(1).any { it.text.startsWith("Completed") })
        assertFalse("gone when the turn ends", patient.last().text.startsWith("Working"))

        val plain = watch("plain")
        assertTrue("before a plain reply: $plain", plain.any { it.text == "Working…" })
        assertEquals("the reply takes its place, and nothing flashes after it: $plain",
            1, plain.zip(plain.drop(1)).count { (a, b) -> a.text == "Working…" && b.text != a.text })
        assertEquals("", plain.last().text)
    }

    private companion object {
        val CARD = Regex("^(Working…|Thinking…|Running |Ran |Completed |Thought)")
        val WAIT = Regex("\\d+(\\.\\d)?\\s?s")
    }
}

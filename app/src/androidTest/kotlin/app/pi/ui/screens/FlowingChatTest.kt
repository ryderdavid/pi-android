package app.pi.ui.screens

import android.animation.ValueAnimator
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.protocol.AssistantText
import app.pi.protocol.UserMessage
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.theme.PiTheme
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The chat itself while a long reply comes in fast (openspec calm-streaming-text, D4 and D5). */
@RunWith(AndroidJUnit4::class)
class FlowingChatTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var vm: PiSessionViewModel
    private val reply = (1..14).joinToString("\n\n") { "Paragraph $it. " + "The Moon is **the same size** all night, and a photo proves it to anyone who takes one. ".repeat(3) + "End $it." }

    private fun put(text: String, writing: Boolean) = rule.runOnUiThread {
        vm._state.value = vm._state.value.let {
            it.copy(boot = Boot.Ready, transcript = listOf(UserMessage("u", 1, "Why is the Moon so big?"), AssistantText("a", 2, text, streaming = writing)), revision = it.revision + 1, streaming = writing)
        }
    }
    private fun top(text: String): Float? = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes(false).firstOrNull()?.positionInRoot?.y

    private class Seen(val largestJump: Float, val backwards: Float, val medianMs: Double, val worstMs: Double)

    /** Sends [reply] in clumps, one frame at a time; [each] runs after every frame. */
    private fun play(perSecond: Int, each: (frame: Int, got: Int) -> Boolean = { _, _ -> true }): Seen {
        val random = Random(7); var got = 0; var next = 0.0; var now = 0.0; var frame = 0
        var jump = 0f; var back = 0f; val times = ArrayList<Double>(); var mark = 1; var y: Float? = null; var ended = 0
        while (ended < 150) {
            if (got < reply.length && next <= now) {
                val clump = random.nextInt(3, 50); got = minOf(reply.length, got + clump)
                next += clump * 1000.0 / perSecond * random.nextDouble(0.35, 1.65); put(reply.take(got), got < reply.length)
            }
            val began = System.nanoTime(); rule.mainClock.advanceTimeByFrame(); rule.runOnUiThread { }
            times += (System.nanoTime() - began) / 1e6
            // One paragraph is watched until it nears the top, then a later one.
            if (frame % 2 == 0) {
                val at = top("Paragraph $mark.")
                if (at != null && y != null && frame > 30) { jump = maxOf(jump, y!! - at); back = maxOf(back, at - y!!) }
                y = at
                val later = (reply.take(got).lastIndexOf("Paragraph ")).let { reply.substring(it + 10).substringBefore('.').toInt() }
                if (at == null || at < 420f) { mark = maxOf(mark, later - 1); y = null }
            }
            if (!each(frame, got)) break
            frame++; now += 16; if (got >= reply.length) ended++
        }
        times.sort()
        return Seen(jump, back, times[times.size / 2], times[times.size * 99 / 100])
    }

    private fun open() {
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { vm = PiSessionViewModel(rule.activity.application) }
        put("", true)
        rule.setContent { PiTheme(dark = false) { Box(Modifier.size(420.dp, 640.dp)) { ChatScreen(PaddingValues(), vm, {}, {}, {}) } } }
        rule.mainClock.advanceTimeBy(1500)
    }

    private fun animations(on: Boolean) { ValueAnimator::class.java.getMethod("setDurationScale", Float::class.java).invoke(null, if (on) 1f else 0f) }

    private fun follow(on: Boolean): Seen {
        rule.runOnUiThread { animations(on) }; open()
        val seen = play(450)
        Log.i("FlowingChat", "on=$on largest jump ${seen.largestJump}px in two frames, back ${seen.backwards}px, frame ${"%.1f".format(seen.medianMs)}ms, 99% ${"%.1f".format(seen.worstMs)}ms")
        val end = top("End 14."); assertTrue("the end is in sight", end != null && end < 640 * rule.activity.resources.displayMetrics.density)
        return seen
    }

    @Test fun itFollowsAndGlides() {
        val seen = follow(true); val line = rule.activity.resources.displayMetrics.density * 24
        assertTrue("no line at once: ${seen.largestJump} of $line", seen.largestJump < line * 0.8f)
        assertTrue("never back: ${seen.backwards}", seen.backwards < 3f)
    }

    // With `animations(false)` both measure the text as it was before: 147 px at once instead of about 40.
    /** The end of a very long reply costs hardly more than a short one. */
    @Test fun aVeryLongReplyStaysQuick() = long(true)

    private fun long(on: Boolean) {
        rule.runOnUiThread { animations(on) }; open()
        val long = (1..80).joinToString("\n\n") { "Earlier $it. " + "The Moon is **the same size** all night, and a photo proves it to anyone who takes one. ".repeat(3) }
        var got = 0; val times = ArrayList<Double>()
        put(long, true); rule.mainClock.advanceTimeBy(2000)
        repeat(240) {
            if (it % 6 == 0) { got = minOf(reply.length, got + 40); put(long + "\n\n" + reply.take(got), true) }
            val began = System.nanoTime(); rule.mainClock.advanceTimeByFrame(); times += (System.nanoTime() - began) / 1e6
        }
        times.sort(); Log.i("FlowingChat", "on=$on long ${long.length}: composing and laying out ${"%.1f".format(times[120])}ms, 90% ${"%.1f".format(times[216])}ms, 99% ${"%.1f".format(times[237])}ms")
        assertTrue("${times[216]}", times[216] < 40)
    }

    /** The same upper edge as in the assistant's chat (openspec mocks-are-specs D8). A picture is left for the eye, in the owner's theme. */
    @Test fun theConversationRunsUpBehindTheBar() {
        rule.runOnUiThread { vm = PiSessionViewModel(rule.activity.application) }
        put(reply, false)
        val solarized = app.pi.ui.theme.PiThemeStudio.masterPresets.first { it.id == "solarized" }
        rule.setContent { PiTheme(dark = true, palette = app.pi.ui.theme.PiThemeStudio.synthesize(solarized.canvasFor(true), solarized.accentHue), typographyProfile = app.pi.ui.theme.PiTypographyProfile.build(proseFont = "system")) { Box(Modifier.fillMaxSize()) { ChatScreen(PaddingValues(), vm, {}, {}, {}) } } }
        rule.waitForIdle(); Thread.sleep(2500); rule.waitForIdle()
        val on = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation(); val wide = on.targetContext.resources.configuration.screenWidthDp
        java.io.File(java.io.File(on.targetContext.filesDir, "team-stack").apply { mkdirs() }, "coding-$wide.png").outputStream().use { on.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("its end is in sight", top("End 14.") != null)
    }

    @Test fun scrollingAwayStays() {
        rule.runOnUiThread { animations(true) }; open()
        var held: Float? = null
        play(450) { frame, got ->
            if (frame == 260) {
                // A finger, with the screen drawing in between.
                rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(400f, 500f)) }
                repeat(12) { rule.onRoot().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 60f)) }; rule.mainClock.advanceTimeByFrame(); rule.runOnUiThread { } }
                rule.mainClock.advanceTimeBy(200); rule.onRoot().performTouchInput { up() }; rule.mainClock.advanceTimeBy(800)
            }
            if (frame == 270) held = watched()
            if (frame == 420) { assertEquals("stays where he put it", held!!, watched()!!, 2f) }
            frame < 421
        }
    }
    private var held = ""
    private fun watched(): Float? {
        if (held.isEmpty()) held = (1..14).first { n -> (top("Paragraph $n.") ?: -1f) > 300f }.let { "Paragraph $it." }
        return top(held)
    }
}

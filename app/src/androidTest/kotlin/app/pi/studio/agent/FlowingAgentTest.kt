package app.pi.studio.agent

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The assistant's chat while he writes, and when the finished message takes the place of what he wrote (openspec calm-streaming-text, D7). */
@RunWith(AndroidJUnit4::class)
class FlowingAgentTest {
    @get:Rule val rule = createComposeRule()
    private val reply = "It’s an illusion.\n\n" + (1..5).joinToString("\n\n") { "Paragraph $it. The Moon is **the same size** all night, and a photo proves it to anyone who takes one at moonrise. End $it." }
    private val older = (1..8).map { AgentMessage("m$it", it.toDouble(), if (it % 2 == 0) "agent" else "owner", it.toLong(), blocks = listOf(AgentBlock("text", "Earlier words number $it."))) }
    private var messages by mutableStateOf(older); private var writing by mutableStateOf("")
    private val source = object : FeedSource {
        override val answering = emptySet<String>()
        override fun loadOlder() {}
        override fun answer(message: AgentMessage, block: AgentBlock, answer: String, onResult: (AgentStore.AnswerResult) -> Unit) {}
        override fun discard(id: String) {}
    }
    private fun show() = rule.setContent { PiTheme(dark = false) { Box(Modifier.size(400.dp, 600.dp).background(MaterialTheme.colorScheme.background).testTag("page")) {
        Feed(itemsOf(messages, emptyList(), writing, emptyList()).asReversed(), LazyListState().let { androidx.compose.runtime.remember { it } }, Modifier, 60.dp, follow = true, {}, 20.dp, true, false, {}, null, source)
    } } }
    private fun picture(name: String): Bitmap {
        val map = rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "flowing").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return map
    }
    private fun ink(map: Bitmap): Long {
        val px = IntArray(map.width * map.height); map.getPixels(px, 0, map.width, 0, 0, map.width, map.height); val paper = px[px.lastIndex]
        return px.sumOf { kotlin.math.abs((it and 255) - (paper and 255)).toLong() }
    }
    private fun top(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes(false).firstOrNull()?.positionInRoot?.y

    @Test fun theFinishedMessageGoesOnWhereHeWasWriting() {
        rule.mainClock.autoAdvance = false; show(); rule.mainClock.advanceTimeBy(300)
        val line = rule.density.density * 24; var jump = 0f; var back = 0f; var y = top("Earlier words number 8"); var got = 0; var swap = -1
        repeat(420) { frame ->
            if (frame % 6 == 0 && got < reply.length) { got = minOf(reply.length, got + 28); writing = reply.take(got) }
            // As the Mac does it: in one step.
            if (got >= reply.length && swap < 0) { swap = frame; picture("agent-before"); writing = ""; messages = older + AgentMessage("m9", 9.0, "agent", 9, blocks = listOf(AgentBlock("text", reply))) }
            rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            if (swap == frame) assertTrue("the end is not there at once", top("End 5.") == null)
            if (frame == 60 || frame == swap + 1) picture("agent-$frame")
            val now = top("Earlier words number 8"); if (y != null && now != null) {  jump = maxOf(jump, y!! - now); back = maxOf(back, now - y!!) }; y = now
        }
        Log.i("FlowingChat", "assistant: largest jump ${jump}px in a frame of a ${line}px line, back ${back}px, swap at $swap")
        assertTrue("$jump", jump < line * 0.6f); assertTrue("$back", back < 2f)
        val flowed = ink(picture("agent-end")); messages = messages.dropLast(1) + messages.last().copy(id = "other"); rule.mainClock.advanceTimeBy(500)
        assertEquals("nothing stays hidden", ink(picture("agent-plain")).toDouble(), flowed.toDouble(), flowed * 0.001)
    }
}

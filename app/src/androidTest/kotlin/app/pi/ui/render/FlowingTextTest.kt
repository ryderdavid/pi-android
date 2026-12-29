package app.pi.ui.render

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.AssistantText
import app.pi.ui.blocks.AssistantTextBlock
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A reply on the screen while it is written (openspec calm-streaming-text). */
@RunWith(AndroidJUnit4::class)
class FlowingTextTest {
    @get:Rule val rule = createComposeRule()
    private val reply = "It’s an illusion. The Moon is **the same size** all night, and a photo proves it: take one at moonrise and one at midnight.\n\n" +
        "What changes is how your brain judges distance:\n\n- **Near the horizon** you see it beside trees, roofs and `hills`, so it seems far away.\n" +
        "- **High in the sky** there is nothing to compare it with, says [this long report](https://example.com/a/long/address/of/a/report).\n\n" +
        "```kotlin\nval moon = \"the same size\"\n```\n\nIt costs \$5 and the angle is \$\\alpha\$. The last words."
    private var text by mutableStateOf(""); private var writing by mutableStateOf(true)

    private fun show() = rule.setContent {
        PiTheme(dark = false) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("page")) {
                AssistantTextBlock(AssistantText("a", 1, text, streaming = writing), Modifier.padding(16.dp).testTag("reply"))
            }
        }
    }
    private fun picture(name: String): Bitmap {
        val map = rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "flowing").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return map
    }
    /** How much is written on the page. */
    private fun ink(map: Bitmap): Long {
        val px = IntArray(map.width * map.height); map.getPixels(px, 0, map.width, 0, 0, map.width, map.height); val paper = px[px.lastIndex]
        fun light(c: Int) = (c shr 16 and 255) + (c shr 8 and 255) + (c and 255)
        return px.sumOf { kotlin.math.abs(light(it) - light(paper)).toLong() }
    }

    @Test fun aReplyFlowsInAndEndsAsItWouldWithoutIt() {
        rule.mainClock.autoAdvance = false
        show(); rule.mainClock.advanceTimeBy(100)
        text = reply; rule.mainClock.advanceTimeBy(700)
        val amounts = ArrayList<Long>()
        repeat(6) { i -> rule.mainClock.advanceTimeBy(320); amounts += ink(picture("writing-$i")) }
        assertTrue("it grows: $amounts", amounts.zipWithNext().all { (a, b) -> b > a * 0.97 } && amounts.last() > amounts.first() * 1.3)
        writing = false; rule.mainClock.advanceTimeBy(4000)
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        rule.onNodeWithText("The last words.", substring = true, useUnmergedTree = true).assertExists()
        val flowed = ink(picture("finished"))
        text = "$reply "; rule.waitForIdle(); text = reply; rule.waitForIdle()
        assertEquals("nothing stays hidden", ink(picture("plain")).toDouble(), flowed.toDouble(), flowed * 0.001)
    }

    @Test fun aFinishedReplyIsThereAtOnce() {
        text = reply; writing = false; show(); rule.waitForIdle()
        rule.onNodeWithText("The last words.", substring = true, useUnmergedTree = true).assertExists()
    }
}

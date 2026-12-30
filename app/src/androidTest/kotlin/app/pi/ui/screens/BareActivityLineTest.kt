package app.pi.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.ThinkingBlock
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.ui.blocks.ThinkingBlockBlock
import app.pi.ui.chat.activity.ActivityGroupBlock
import app.pi.ui.chat.activity.ActivityGroupProjector
import app.pi.ui.chat.activity.ActivityWorkingCard
import app.pi.ui.chat.activity.ChatRow
import app.pi.ui.components.PiBeacon
import app.pi.ui.theme.PiTheme
import java.io.File
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The working, finished and thought lines as text on the page (openspec bare-working-line). */
@RunWith(AndroidJUnit4::class)
class BareActivityLineTest {
    @get:Rule val rule = createComposeRule()

    private fun tool(key: String, status: ToolStatus, command: String) =
        ToolCall(key, 2, key, "bash", args = buildJsonObject { put("command", command) }, status = status)

    private fun group(vararg items: TranscriptItem): ChatRow.ActivityGroup {
        val rows = ActivityGroupProjector.project(listOf(UserMessage("u", 1, "go")) + items)
        return ActivityGroupProjector.whileRunning(rows, true).last() as ChatRow.ActivityGroup
    }

    private fun page(width: Dp = 380.dp, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false // the pulse never ends
        rule.setContent {
            // The owner's phone.
            CompositionLocalProvider(LocalDensity provides Density(2.8125f, 1f)) {
                PiTheme(dark = false) {
                    Column(
                        Modifier.width(width).background(MaterialTheme.colorScheme.background).padding(vertical = 12.dp).testTag("page"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) { content() }
                }
            }
        }
        rule.mainClock.advanceTimeBy(600)
    }

    private fun picture(tag: String, name: String? = null): Bitmap {
        val map = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        if (name != null) {
            val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "bare").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return map
    }

    private fun bounds(text: String) = rule.onNodeWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    private fun chevron(open: Boolean = false) =
        rule.onNodeWithContentDescription(if (open) "Collapse activity" else "Expand activity", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /** Whether the right-hand end of the block is bare page. */
    private fun bareAtRight(tag: String): Boolean {
        val map = picture(tag)
        val page = picture("page").getPixel(2, 2)
        return (0 until map.height).all { y -> map.getPixel(map.width - 3, y) == page }
    }

    @Test fun workingStandsOnThePageWithTheChevronBehindTheWords() {
        page {
            ActivityWorkingCard({ 0 }, Modifier.testTag("sent"))
            ActivityGroupBlock(
                group(tool("a", ToolStatus.Success, "ls"), tool("b", ToolStatus.Success, "ls"), tool("c", ToolStatus.Pending, "git status")),
                emptyMap(), Modifier.testTag("line"),
            )
        }
        picture("page", "working")
        assertTrue("no bar", bareAtRight("line") && bareAtRight("sent"))
        val gap = (chevron().left - bounds("step 3").right) / 2.8125f
        assertEquals("the chevron follows the words", 4f, gap, 1f)
    }

    @Test fun aLongCommandKeepsItsStepNumberAndChevron() {
        page(240.dp) {
            ActivityGroupBlock(
                group(
                    tool("a", ToolStatus.Success, "ls"),
                    tool("b", ToolStatus.Pending, "node --test test/undo-from-the-card.test.ts test/card-package.test.ts test/more.test.ts"),
                ),
                emptyMap(), Modifier.testTag("line"),
            )
        }
        picture("page", "long")
        val line = rule.onNodeWithTag("line").fetchSemanticsNode().boundsInRoot
        val step = bounds("step 2")
        assertTrue("whole: $step", step.width > 30 * 2.8125f)
        assertTrue("inside: ${chevron()} in $line", chevron().right <= line.right && step.right < chevron().left)
    }

    @Test fun finishedAndThoughtAreBareAndOpenIntoACard() {
        page {
            ThinkingBlockBlock(ThinkingBlock("t", 1, "Look at the branch first.", streaming = false), Modifier.testTag("thought"))
            ActivityGroupBlock(
                ActivityGroupProjector.project(
                    listOf(UserMessage("u", 1, "go"), tool("a", ToolStatus.Success, "ls"), tool("b", ToolStatus.Success, "ls"), tool("c", ToolStatus.Success, "ls")),
                ).last() as ChatRow.ActivityGroup,
                emptyMap(), Modifier.testTag("line"),
            )
        }
        picture("page", "finished")
        assertTrue("no box", bareAtRight("line") && bareAtRight("thought"))
        rule.onNodeWithText("Completed 3 steps", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Thought", substring = true, useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(600)
        picture("page", "opened")
        assertTrue("opened, both are cards", !bareAtRight("line") && !bareAtRight("thought"))
        assertTrue("the chevron stays by the words", chevron(open = true).right < rule.onNodeWithTag("line").fetchSemanticsNode().boundsInRoot.center.x)
    }

    @Test fun unfoldAndFoldAnimateBothWays() {
        page {
            ThinkingBlockBlock(
                ThinkingBlock("t", 1, "First line of thought.\nSecond line of thought.\nThird line of thought.", streaming = false),
                Modifier.testTag("thought"),
            )
            ActivityGroupBlock(
                ActivityGroupProjector.project(
                    listOf(
                        UserMessage("u", 1, "go"),
                        tool("a", ToolStatus.Success, "ls"),
                        tool("b", ToolStatus.Success, "git status"),
                        tool("c", ToolStatus.Success, "pwd"),
                    ),
                ).last() as ChatRow.ActivityGroup,
                emptyMap(),
                Modifier.testTag("line"),
            )
        }
        fun height(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.height
        val lineFoldedH = height("line")
        val thoughtFoldedH = height("thought")

        // Unfold both and check an intermediate frame before settling.
        rule.onNodeWithText("Completed 3 steps", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Thought", substring = true, useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(80)
        val lineOpeningH = height("line")
        val thoughtOpeningH = height("thought")
        rule.mainClock.advanceTimeBy(600)
        val lineOpenedH = height("line")
        val thoughtOpenedH = height("thought")

        assertTrue("activity unfolds smoothly: $lineFoldedH < $lineOpeningH < $lineOpenedH", lineOpeningH > lineFoldedH && lineOpeningH < lineOpenedH)
        assertTrue("thought unfolds smoothly: $thoughtFoldedH < $thoughtOpeningH < $thoughtOpenedH", thoughtOpeningH > thoughtFoldedH && thoughtOpeningH < thoughtOpenedH)
        assertTrue("opened, both are cards", !bareAtRight("line") && !bareAtRight("thought"))

        // Fold both back and check an intermediate frame before returning to bare.
        rule.onNodeWithText("Completed 3 steps", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Thought", substring = true, useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(80)
        val lineClosingH = height("line")
        val thoughtClosingH = height("thought")
        rule.mainClock.advanceTimeBy(600)
        val lineRefoldedH = height("line")
        val thoughtRefoldedH = height("thought")

        assertTrue("activity folds smoothly: $lineOpenedH > $lineClosingH > $lineRefoldedH", lineClosingH < lineOpenedH && lineClosingH > lineRefoldedH)
        assertTrue("thought folds smoothly: $thoughtOpenedH > $thoughtClosingH > $thoughtRefoldedH", thoughtClosingH < thoughtOpenedH && thoughtClosingH > thoughtRefoldedH)
        assertTrue("folded back to bare", bareAtRight("line") && bareAtRight("thought"))
    }

    @Test fun dotAndCircleShareACentreAtEveryDensity() {
        val phase = mutableFloatStateOf(0f)
        val densities = listOf(2.625f, 2.8125f, 3f)
        rule.setContent {
            Column {
                densities.forEach { d ->
                    CompositionLocalProvider(LocalDensity provides Density(d, 1f)) {
                        Box(Modifier.background(Color.White).testTag("b$d")) { PiBeacon(Color.Black, phase) }
                    }
                }
            }
        }
        for (p in listOf(0f, 0.5f, 1f)) {
            phase.floatValue = p
            rule.waitForIdle()
            for (d in densities) {
                val map = picture("b$d")
                val circle = centre(map) { 255 - it }
                val dot = centre(map) { (150 - it).coerceAtLeast(0) }
                assertEquals("across at $d, $p", circle.first, dot.first, 0.1)
                assertEquals("down at $d, $p", circle.second, dot.second, 0.1)
                assertEquals("in the middle at $d, $p", (map.width - 1) / 2.0, dot.first, 0.1)
            }
        }
    }

    /** The centre of the ink, weighed by [ink] of each pixel's brightness. */
    private fun centre(map: Bitmap, ink: (Int) -> Int): Pair<Double, Double> {
        var sum = 0.0; var sx = 0.0; var sy = 0.0
        for (y in 0 until map.height) for (x in 0 until map.width) {
            val w = ink(map.getPixel(x, y) and 255)
            sum += w; sx += w * x.toDouble(); sy += w * y.toDouble()
        }
        return sx / sum to sy / sum
    }
}

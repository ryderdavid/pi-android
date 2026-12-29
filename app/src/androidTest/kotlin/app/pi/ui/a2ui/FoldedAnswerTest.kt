package app.pi.ui.a2ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.AssistantText
import app.pi.studio.agent.AgentText
import app.pi.ui.blocks.AssistantTextBlock
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** More and Less under a card, in both chats (openspec fold-text-under-cards). */
@RunWith(AndroidJUnit4::class)
class FoldedAnswerTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val list = LazyListState()
    private val card = "```pi-ui\n{\"type\":\"comparison\",\"title\":\"Trains to the lake\",\"columns\":[\"8:05\",\"10:15\",\"1:40\"],\"rows\":[[\"Price\",\"$74\",\"$83\",\"$79\"],[\"Changes\",\"2\",\"None\",\"1\"]],\"recommended\":1}\n```"
    private fun answer(lines: Int) = "$card\n**Take the 10:15.** It costs \$9 more and has no change.\n<!--more-->\nI compared three trains.\n\n" +
        (1..lines).joinToString("\n") { "- Train $it stops in many small places on its way up to the lake." } + "\n\nThe last words.\n<!--/more-->\nThe return is **not confirmed**."
    private var text by mutableStateOf(""); private var streaming by mutableStateOf(false)

    private fun show(agent: Boolean, dark: Boolean = false, scale: Float = 1f) = rule.setContent {
        PiTheme(dark = dark) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("chat"), list) {
                    items(3) { Text("Earlier $it", Modifier.padding(16.dp)) }
                    item {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (agent) AgentText(text, streaming) else AssistantTextBlock(AssistantText("a", 1, text, streaming = streaming))
                        }
                    }
                    items(20) { Text("Later $it", Modifier.padding(16.dp)) }
                }
            }
        }
    }
    private fun keep(name: String) {
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "folded").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onNodeWithTag("chat").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun thereAndBack(agent: Boolean) {
        text = answer(30); show(agent); rule.waitForIdle()
        rule.onNodeWithText("The last words.", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("The return is", substring = true).assertIsDisplayed()
        // One below the other: the summary, More, and what may never be folded.
        fun box(node: androidx.compose.ui.test.SemanticsNodeInteraction) = node.fetchSemanticsNode().boundsInRoot
        val summary = box(rule.onNodeWithText("Take the 10:15.", substring = true, useUnmergedTree = true)); val more = box(rule.onNodeWithTag("more-text")); val after = box(rule.onNodeWithText("The return is", substring = true, useUnmergedTree = true))
        assertTrue("in order: $summary $more $after", summary.bottom <= more.top + 1 && more.bottom <= after.top + 1)
        keep(if (agent) "his-folded" else "main-folded")
        val link = rule.onNodeWithTag("more-text").fetchSemanticsNode()
        assertTrue("${link.touchBoundsInRoot}", with(rule.density) { link.touchBoundsInRoot.height >= 47.dp.toPx() && link.touchBoundsInRoot.width >= 47.dp.toPx() })
        rule.onNodeWithTag("more-text").performClick()
        rule.onNodeWithText("I compared three trains.", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Take the 10:15.", substring = true, useUnmergedTree = true).assertIsDisplayed()
        // From its far end.
        rule.onNodeWithTag("chat").performScrollToIndex(4)
        rule.runOnIdle { list.dispatchRawDelta(-700f) }
        rule.waitForIdle()
        rule.onNodeWithTag("more-text").assertIsDisplayed()
        keep(if (agent) "his-open-end" else "main-open-end")
        rule.onNodeWithText("Take the 10:15.", substring = true, useUnmergedTree = true).assertIsNotSeen()
        rule.onNodeWithTag("more-text").performClick(); rule.waitForIdle()
        rule.onNodeWithText("The last words.", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("Take the 10:15.", substring = true, useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("more-text").assertIsDisplayed()
        // It is still open when its row comes back.
        rule.onNodeWithTag("more-text").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("chat").performScrollToIndex(22); rule.onNodeWithTag("full-text", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("chat").performScrollToIndex(3)
        rule.onNodeWithTag("full-text", useUnmergedTree = true).assertExists()
    }
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertIsNotSeen() {
        val seen = isDisplayed()
        assertTrue("the summary was still on the screen", !seen)
    }

    /** As the owner saw it on build 129: a card, a summary, More, a word that may not be folded, and a question. */
    @Test fun aQuestionStandsBelowEverythingElse() {
        text = answer(3) + "\n\n```pi-ui\n{\"type\":\"choice\",\"title\":\"Book the 10:15?\",\"options\":[{\"label\":\"Yes, both of us\"},{\"label\":\"Not yet\"}]}\n```"
        show(agent = false); rule.waitForIdle()
        val tops = listOf("Trains to the lake", "Take the 10:15.", "The return is", "Book the 10:15?", "Not yet").map { t -> rule.onNodeWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }
        assertTrue("$tops", tops.zipWithNext().all { (a, b) -> a.bottom <= b.top + 1 })
        keep("main-question")
    }
    @Test fun inTheMainChat() = thereAndBack(false)
    @Test fun inHisChat() = thereAndBack(true)

    @Test fun whileItIsWritten() {
        val whole = answer(3); show(false)
        for (n in card.length..whole.length step 7) {
            text = whole.take(n); streaming = true; rule.waitForIdle()
            rule.onNodeWithText("<!--", substring = true).assertDoesNotExist()
            rule.onNodeWithText("I compared", substring = true).assertDoesNotExist()
        }
        text = whole; streaming = false; rule.waitForIdle()
        rule.onNodeWithTag("more-text").assertIsDisplayed()
    }

    @Test fun withoutACardAllIsShown() {
        text = "Short.\n<!--more-->\nLong."; show(true); rule.waitForIdle()
        rule.onNodeWithText("Long.", substring = true).assertIsDisplayed(); rule.onNodeWithTag("more-text").assertDoesNotExist()
    }
    @Test fun darkAndLarge() { text = answer(3); show(true, dark = true, scale = 1.6f); rule.waitForIdle(); rule.onNodeWithTag("more-text").performClick(); rule.waitForIdle(); keep("his-dark-large") }
}

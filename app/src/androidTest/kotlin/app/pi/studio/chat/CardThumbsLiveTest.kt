package app.pi.studio.chat

import android.os.SystemClock
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.AssistantText
import app.pi.ui.PiSessionViewModel
import app.pi.ui.a2ui.GraphicVerdicts
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec graphics-library D19, board thumbs-elsewhere (a): his thumbs in the title line of the cards in a coding chat, with the practice Mac of scripts/idea-lab.ts. */
@RunWith(AndroidJUnit4::class)
class CardThumbsLiveTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var vm: PiSessionViewModel
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun until(what: String, seconds: Int = 30, test: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + seconds * 1000L
        while (!test()) { if (SystemClock.elapsedRealtime() > end) { shot("failed"); error("timed out: $what; notices ${vm.state.value.notices.map { it.message }}") }; rule.mainClock.advanceTimeBy(50); Thread.sleep(30) }
    }
    private fun nodes(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true)
    private fun count(tag: String) = nodes(tag).fetchSemanticsNodes().size
    private fun shot(name: String) { rule.waitForIdle(); Thread.sleep(300); instrumentation.uiAutomation.takeScreenshot()?.let { b -> File(instrumentation.targetContext.filesDir, "research-$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }
    private fun settle(ms: Long = 700) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle(); Thread.sleep(200) }
    private fun show(text: String) { rule.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToNode(hasText(text, substring = true)); settle() }
    private fun thumb(title: String, tag: String) = rule.onAllNodes(hasTestTag(tag) and hasAnyAncestor(androidx.compose.ui.test.hasAnyDescendant(hasText(title))), useUnmergedTree = true).onLast()

    @Test fun thumbsInTheTitleLine() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached", 60) { vm.state.value.engineLive() && vm.state.value.meta.sessionId != null }
            rule.runOnUiThread { vm.openFreshStudioSession("repo:reader"); vm.send("who draws the pages?") }
            until("answered", 60) { vm.state.value.fresh == null && !vm.state.value.streaming && vm.state.value.transcript.any { it is AssistantText && "Switch fast mode" in it.text } }
            val text = vm.state.value.transcript.filterIsInstance<AssistantText>().last().text
            val cards = Regex("```pi-ui\n(.*)\n```").findAll(text).map { it.groupValues[1] }.toList(); assertEquals(4, cards.size)
            fun mark(i: Int) = vm.a2ui.verdicts.of(GraphicVerdicts.key(cards[i]))
            scenario.onActivity { a -> a.window.decorView.let { v -> v.clearFocus(); (a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0) } }
            settle(3000); until("the Mac keeps verdicts here too") { (0..2).all { mark(it).known } || run { show("How the page reaches you"); show("Seconds to the finished page"); false } }
            assertTrue("the card that asks has none", !mark(3).known)
            show("How the page reaches you"); rule.onAllNodes(hasScrollToIndexAction()).onLast().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .5f, height * .6f), androidx.compose.ui.geometry.Offset(width * .5f, height * .45f), 250) }; settle(); shot("cards-chat")
            show("Seconds to the finished page"); assertTrue(count("thumb-up") in 1..3)
            nodes("thumb-up").onLast().performClick(); settle(); until("kept") { mark(2).liked == true }; until("the line is open") { count("why-text") == 1 }; shot("cards-liked")
            rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("why-text")), useUnmergedTree = true).also { it.performClick() }.performTextInput("One look and I know"); settle(1200); Thread.sleep(900); settle(1200); shot("cards-words")
            fun box(tag: String) = nodes(tag).onLast().fetchSemanticsNode().boundsInWindow
            assertEquals("the message box makes room", 1, count("composer-folded-bar"))
            assertTrue("he sees what he writes, above the message box: ${box("why-text")} ${box("composer-folded-bar")}", box("why-text").height > 0 && box("why-text").bottom <= box("composer-folded-bar").top)
            nodes("why-go").onFirst().performClick(); until("his words are kept") { mark(2).words == "One look and I know" }; settle(); assertEquals(0, count("why-text"))
            assertTrue("it is said above the message box", vm.state.value.notices.any { it.message.contains("noted", true) || it.message.contains("已记下") })
            settle(1500); Thread.sleep(900); settle(1500); assertEquals("the message box is small again, as before", 1, count("composer-folded-bar")); shot("cards-after")
            show("Seconds to the finished page"); nodes("thumb-up").onLast().performClick(); until("the same thumb takes it back") { mark(2).liked == null }; settle(900); nodes("thumb-down").onLast().performClick(); until("the other one") { mark(2).liked == false }
            // A new chat, and back: the Mac still knows.
            val chat = vm.state.value.meta.sessionId; rule.runOnUiThread { mark(2).liked = null; mark(2).known = false }
            settle(7000); scenario.recreate(); scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("the same chat", 40) { vm.state.value.meta.sessionId == chat && vm.state.value.transcript.any { it is AssistantText } }; settle(1500); show("Seconds to the finished page")
            until("still known") { mark(2).known && mark(2).liked == false }; shot("cards-again")
        }
    }
}

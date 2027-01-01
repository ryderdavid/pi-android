package app.pi.studio.research

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.AssistantText
import app.pi.protocol.UserMessage
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.studioTransport
import app.pi.ui.PiSessionViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Research tab in the whole app (openspec add-research-tab), against `scripts/idea-lab.ts`. Opt-in (`-e ideaLab yes`),
 * paired as for `FreshChatLiveTest`. Pictures are left as research-*.png, to compare with the board research-tab.
 */
@RunWith(AndroidJUnit4::class)
class ResearchLiveTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var coding: PiSessionViewModel
    private lateinit var research: PiSessionViewModel

    // Under a test the app draws only when its clock is moved.
    private fun frames(ms: Long) { rule.mainClock.advanceTimeBy(ms); Thread.sleep(ms) }
    private fun shot(name: String) {
        repeat(12) { frames(100) }
        File(instrumentation.targetContext.filesDir, "research-$name.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun there(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun until(what: String, seconds: Int = 40, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; frames(100) }
        shot("failed"); throw AssertionError("timed out: $what; offered ${app.pi.ui.navigation.AppTabs.offered}, services ${ResearchStore.services.size}, choice ${ResearchStore.choice}, state ${if (::research.isInitialized) research.state.value.boot else null}")
    }
    private fun tap(tag: String) { rule.onAllNodesWithTag(tag).onFirst().performClick(); repeat(4) { frames(100) } }
    /** A long answer is shown from its beginning; what can be done with it stands below. */
    private fun atEnd() { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Jump to latest")).run { if (fetchSemanticsNodes().isNotEmpty()) { onFirst().performClick(); repeat(6) { frames(100) } } } }
    private fun PiSessionViewModel.said() = state.value.transcript.filterIsInstance<UserMessage>().map { it.text }
    private fun ask(text: String) {
        rule.onNodeWithTag("research-field").performTextInput(text); repeat(3) { frames(100) }
        tap("research-send")
        until("answered: $text") { research.state.value.let { s -> s.fresh == null && !s.streaming && s.transcript.lastOrNull { it is AssistantText || it is UserMessage } is AssistantText } }
    }

    @Test fun askReadAndComeBack() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        instrumentation.targetContext.filesDir.listFiles { f -> f.name.startsWith("research-") }?.forEach { it.delete() }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { coding = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("coding is attached", 60) { coding.state.value.engineLive() }
            until("the Mac has Research") { there("tab:research") }
            tap("tab:research")
            scenario.onActivity { a -> research = ViewModelProvider(a)["research", PiSessionViewModel::class.java] }
            until("research is attached", 60) { research.state.value.engineLive() }
            until("the levels") { ResearchStore.services.size == 3 }
            // The app keeps what was chosen last, also from an earlier run of this test.
            fun choose(service: String, level: Int) = rule.runOnUiThread { ResearchStore.services.first { it.id == service }.let { ResearchStore.choose(it, it.levels[level]) } }
            choose("claude", 1)
            until("the earlier questions and their conclusions") { rule.onAllNodesWithTag("slim-row").fetchSemanticsNodes().size >= 5 && ResearchStore.conclusions.size >= 5 }
            shot("1-home")
            tap("research-level"); until("the levels are open") { there("research-levels") }; shot("3-level")
            instrumentation.uiAutomation.executeShellCommand("input keyevent BACK").close(); until("closed") { !there("research-levels") }

            ask("Do heat pump water heaters work in a garage that gets cold?")
            until("in the chat") { there("chat-title") }; shot("5-answer")
            fun shows(text: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            assertTrue("who answered, and what was read", shows("Read a note · Claude, Standard"))
            assertTrue("from its beginning", shows("Yes, as long as the garage"))
            atEnd(); repeat(5) { frames(100) }; assertTrue("the arrow leads to the end, and it stays there", there("research-deeper"))
            // The numbers in the answer are buttons that lead to the sources.
            assertTrue("the numbers are buttons", tapSource())
            repeat(8) { frames(100) }; shot("4-sources")
            instrumentation.uiAutomation.executeShellCommand("input keyevent BACK").close(); repeat(8) { frames(100) }
            val first = research.state.value.meta.sessionId
            // One level deeper, then another service, each in the same conversation and at its own level.
            fun level() = levelNow(ResearchStore.services, research.state.value.meta.model?.provider, research.state.value.meta.model?.id, research.state.value.meta.thinkingLevel, null)?.let { (s, l) -> s.id + " " + l.id }
            fun answers() = research.state.value.transcript.count { it is AssistantText && !it.streaming }
            assertEquals("claude standard", level())
            var had = answers(); until("what can be done with the answer") { atEnd(); there("research-deeper") }; tap("research-deeper"); until("a deeper answer") { answers() > had && !research.state.value.streaming }
            assertEquals("claude deep", level())
            had = answers(); until("again") { atEnd(); there("research-second") }; tap("research-second"); until("the others") { there("research-ask-gemini") }; shot("6-second")
            tap("research-ask-gemini"); until("another answer") { answers() > had && !research.state.value.streaming }
            assertEquals("gemini deep", level())
            until("it can be asked again") { atEnd(); there("research-after") }; shot("6-after")
            assertEquals(first, research.state.value.meta.sessionId)
            assertEquals(SCRATCH_WORKSPACE, research.studioTransport()?.workspace)
            assertNotEquals("coding is where it was", SCRATCH_WORKSPACE, coding.studioTransport()?.workspace)
            ask("And in the fridge?")
            assertEquals("a follow-up stays in the conversation", first, research.state.value.meta.sessionId)
            assertEquals(4, research.said().size)

            tap("chat-more"); until("its menu") { there("chat-more-menu") }; shot("7-menu")
            instrumentation.uiAutomation.executeShellCommand("input keyevent BACK").close(); until("closed") { !there("chat-more-menu") }
            tap("tab:research"); until("the list, tapped again") { !there("chat-title") }
            until("its conclusion") { ResearchStore.conclusions.isNotEmpty() && rule.onAllNodesWithTag("research-conclusion", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            ask("Sync or backup?")
            assertNotEquals("a question of its own", first, research.state.value.meta.sessionId)
            assertEquals(listOf("Sync or backup?"), research.said())
            // Claude has nothing left: the question goes to another one without being typed again.
            tap("tab:research"); until("the list again") { !there("chat-title") }
            choose("claude", 1)
            rule.onNodeWithTag("research-field").performTextInput("What is left of my allowance?"); repeat(3) { frames(100) }; tap("research-send")
            until("the limit") { there("research-limit") }; shot("6-limit")
            tap("research-limit-ask-chatgpt"); until("ChatGPT answers") { research.state.value.let { s -> !s.streaming && s.transcript.lastOrNull() is AssistantText } }
            assertEquals("chatgpt standard", level()); assertEquals("allowance once or twice, never typed", "What is left of my allowance?", research.said().last()); shot("6-elsewhere")
            tap("chat-more"); until("its menu") { there("research-note") }; tap("research-note"); until("it is saved") { shows("Saved to your notes: Resources/Research") }; shot("7-saved")
            // It goes on in a project, and the question stays.
            tap("chat-more"); until("its menu") { there("research-to-coding") }; tap("research-to-coding"); until("the projects") { shows("Continue in Coding") && shows("reader") }; shot("7-to-coding")
            rule.onAllNodes(androidx.compose.ui.test.hasText("reader")).onFirst().performClick()
            until("in the project", 60) { selected("coding") && coding.studioTransport()?.workspace == "repo:reader" && coding.said().lastOrNull() == "What is left of my allowance?" }
            assertEquals(SCRATCH_WORKSPACE, research.studioTransport()?.workspace); shot("7-in-coding")
            tap("tab:research"); until("the same question") { there("chat-title") }
            assertEquals("What is left of my allowance?", research.said().last())
            tap("tab:research"); until("the list") { !there("chat-title") }; shot("1-home-after")
            tap("research-search-open"); rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("research-search")) or (hasSetTextAction() and hasTestTag("research-search"))).performTextInput("router"); until("found") { rule.onAllNodesWithTag("slim-row").fetchSemanticsNodes().size == 1 }; shot("8-search")
            repeat(2) { instrumentation.uiAutomation.executeShellCommand("input keyevent BACK").close(); repeat(4) { frames(100) } }; until("the whole list") { rule.onAllNodesWithTag("slim-row").fetchSemanticsNodes().size >= 5 }
            tap("slim-row-more"); until("what can be done with it") { there("research-row-actions") }; shot("9-row")
            instrumentation.uiAutomation.executeShellCommand("input keyevent BACK").close(); until("closed") { !there("research-row-actions") }
            tap("tab:research"); frames(800); shot("2-asking")
            assertTrue(rule.onAllNodesWithTag("slim-row").fetchSemanticsNodes().size >= 2)
        }
    }

    /** openspec research-pages: the short answer that the Mac puts in, the page, its picture from the Mac, and the same when the chat is opened again. */
    @Test fun pageFromTheMac() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { coding = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("coding is attached", 60) { coding.state.value.engineLive() }; until("the Mac has Research") { there("tab:research") }
            tap("tab:research"); scenario.onActivity { a -> research = ViewModelProvider(a)["research", PiSessionViewModel::class.java] }
            until("research is attached", 60) { research.state.value.engineLive() && ResearchStore.services.size == 3 }
            fun texts() = research.state.value.transcript.filterIsInstance<AssistantText>().map { it.text }
            fun shown() {
                until("the page runs", 30) { research.a2ui.spaceApps.all.values.any { it.ready && it.web?.isAttachedToWindow == true } }
                val web = research.a2ui.spaceApps.all.values.first { it.ready }.web!!; var wide = "0"
                until("its picture came from the Mac", 20) { rule.runOnUiThread { web.evaluateJavascript("document.querySelector('img').naturalWidth") { wide = it } }; wide.toIntOrNull()?.let { it > 100 } == true }
            }
            ask("How do geckos walk up glass?"); shown(); shot("page-live")
            assertEquals("the short answer, then the page: " + texts().map { it.take(60) }, listOf(true, false), texts().map { it.startsWith("Geckos walk up glass on toe pads covered in millions") && "```page" !in it })
            assertTrue(texts()[1].trimStart().startsWith("```page"))
            val chat = research.state.value.meta.sessionId
            tap("tab:research"); until("the list") { !there("chat-title") }
            rule.runOnUiThread { research.a2ui.spaceApps.all.clear(); app.pi.ui.a2ui.A2uiSpacePictures.clear() }
            ask("Sync or backup?"); assertNotEquals(chat, research.state.value.meta.sessionId)
            tap("tab:research"); until("the list again") { !there("chat-title") }
            until("the first question stands in it") { rule.onAllNodes(androidx.compose.ui.test.hasText("geckos", substring = true, ignoreCase = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }; shot("page-list")
            rule.onAllNodes(androidx.compose.ui.test.hasText("geckos", substring = true, ignoreCase = true)).onFirst().performClick()
            until("the old chat") { research.state.value.meta.sessionId == chat && texts().size == 2 }; shown(); shot("page-again")
        }
    }

    /** openspec graphics-library D16, D17: he watches a page being drawn, two labels are moved apart in it, and the finished answer goes on with the same page. */
    @Test fun pageDrawnBeforeHisEyes() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { coding = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("coding is attached", 60) { coding.state.value.engineLive() }; until("the Mac has Research") { there("tab:research") }
            tap("tab:research"); scenario.onActivity { a -> research = ViewModelProvider(a)["research", PiSessionViewModel::class.java] }
            until("research is attached", 60) { research.state.value.engineLive() && ResearchStore.services.size == 3 }
            fun texts() = research.state.value.transcript.filterIsInstance<AssistantText>().map { it.text }
            fun strip(says: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(says), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            fun page() = research.a2ui.spaceApps.all.values.firstOrNull { it.ready && it.web?.isAttachedToWindow == true }
            fun js(code: String): String { var out: String? = null; rule.runOnUiThread { page()?.web?.evaluateJavascript(code) { out = it } ?: run { out = "gone" } }; until("the page answers", 10) { out != null }; return out!! }
            // Not ask(): that waits for the end.
            rule.onNodeWithTag("research-field").performTextInput("How does a jet engine work?"); repeat(3) { frames(100) }; tap("research-send")
            until("the short answer stands while it is drawn", 30) { texts().any { it.startsWith("A jet engine squeezes") } }
            until("something is drawn", 60) { page() != null }
            val view = page()!!.web!!; val parts = ArrayList<Int>(); val said = LinkedHashSet<String>(); var shots = 0
            rule.runOnUiThread { view.evaluateJavascript("window.first=document.querySelector('svg');1", null) }
            until("it is finished", 90) {
                listOf("Drawing it", "Checking it", "One more correction").filterTo(said) { strip(it) }
                js("document.querySelectorAll('svg path,svg rect,svg circle,svg text,svg line,svg ellipse').length").toIntOrNull()?.let { n -> if (parts.lastOrNull() != n) { parts += n; if (parts.size in listOf(3, 9)) shot("grow-${++shots}") } }
                strip("Made for this answer")
            }
            assertTrue("it grows: $parts", parts.size >= 5 && parts == parts.sorted()); assertTrue("he is told what is done: $said", "Drawing it" in said && "One more correction" in said)
            shot("grow-made")
            until("the answer has it", 30) { texts().lastOrNull()?.trimStart()?.startsWith("```page") == true && !research.state.value.streaming }; repeat(10) { frames(100) }
            until("the page runs in the answer", 20) { page() != null }
            assertTrue("the same page goes on, it was not loaded again", page()!!.web === view); assertEquals("true", js("window.first===document.querySelector('svg')&&window.first!=null"))
            assertEquals("the labels are apart", "true", js("(()=>{const p=[...document.querySelectorAll('svg text')].map(t=>t.getAttribute('x')+','+t.getAttribute('y'));return p.length>1&&new Set(p).size===p.length})()"))
            assertTrue("it fits on a screen: ${page()!!.height}", page()!!.height!! <= 400)
            val before = js("document.querySelector('h3').textContent"); js("[...document.querySelectorAll('.seg button')][2].click()"); assertNotEquals("its switch works", before, js("document.querySelector('h3').textContent"))
            atEnd(); shot("grow-end"); assertFalse("no mark is left", texts().any { "[[page" in it })
        }
    }

    /** openspec graphics-library D21: the short answer and the chart while the model writes them, a second look in the same place, and the answer goes on with the same page. */
    @Test fun chartWhileItIsWritten() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { coding = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("coding is attached", 60) { coding.state.value.engineLive() }; until("the Mac has Research") { there("tab:research") }
            tap("tab:research"); scenario.onActivity { a -> research = ViewModelProvider(a)["research", PiSessionViewModel::class.java] }
            until("research is attached", 60) { research.state.value.engineLive() && ResearchStore.services.size == 3 }
            fun texts() = research.state.value.transcript.filterIsInstance<AssistantText>().map { it.text }
            fun strip(says: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(says), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            fun page() = research.a2ui.spaceApps.all.values.firstOrNull { it.ready && it.web?.isAttachedToWindow == true }
            fun js(code: String): String { var out: String? = null; rule.runOnUiThread { page()?.web?.evaluateJavascript(code) { out = it } ?: run { out = "0" } }; until("the page answers", 10) { out != null }; return out!! }
            // The short answer stands once at every moment, from its first word on. The list behind the chat has it, too, for each time this was asked before.
            val twice = ArrayList<String>()
            fun look(at: String) {
                val seen = rule.onAllNodes(androidx.compose.ui.test.hasText("The heavy rain falls", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
                    .filter { n -> generateSequence(n.parent) { it.parent }.none { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) == "research-list" } }
                if (seen.size > 1) twice += "$at: ${seen.map { it.positionInRoot.y.toInt() to it.size.height }}"
            }
            rule.onNodeWithTag("research-field").performTextInput("When does it rain tonight?"); repeat(3) { frames(100) }; tap("research-send")
            until("the answer is read while it is written", 30) { rule.onAllNodes(androidx.compose.ui.test.hasText("The heavy rain falls", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            assertTrue("before the message is complete: ${texts()}", texts().isEmpty())
            until("the chart begins", 40) { page() != null }
            val view = page()!!.web!!; val sizes = ArrayList<Int>(); val said = LinkedHashSet<String>(); var early = 0
            assertFalse("no bars beside or below it", view.isVerticalScrollBarEnabled || view.isHorizontalScrollBarEnabled)
            // The page counts its own steps: this test looks far too seldom to see them.
            until("it is finished", 120) {
                look("growing")
                listOf("Drawing it", "Checking it", "One more correction", "Made for this answer").filterTo(said) { strip(it) }
                js("document.querySelectorAll('#c path').length+document.querySelectorAll('#c text').length+(document.querySelector('#c path[fill=none]')?.getAttribute('d').length||0)").toIntOrNull()?.takeIf { it > 0 }?.let { n -> if (sizes.lastOrNull() != n) { sizes += n; if (sizes.size == 6) shot("chart-1"); if (sizes.size == 20) shot("chart-2") } }
                if (texts().isEmpty()) early = maxOf(early, js("window.pi.steps||0").toIntOrNull() ?: 0)
                texts().lastOrNull()?.trimStart()?.startsWith("```page") == true && !research.state.value.streaming
            }
            assertTrue("it grew before the call was complete: $early steps, $sizes", early >= 10); assertTrue("he is told: $said", "Drawing it" in said && "One more correction" in said)
            repeat(10) { frames(100); look("just finished") }; until("the page runs in the answer", 20) { page() != null }
            assertTrue("the same page from the first value to the answer", page()!!.web === view); assertEquals("the second look is in it", "true", js("document.querySelector('#c').textContent.includes('9 AM')"))
            assertEquals("the short answer stands once", 1, texts().count { it.startsWith("The heavy rain falls") }); 
            look("at the end"); assertTrue("never twice on the screen: $twice", twice.isEmpty())
            atEnd(); shot("chart-end")
        }
    }

    /** openspec graphics-library: a chart that the Mac composed, his thumb on it with a few words, and both still there when the chat is opened again. */
    @Test fun thumbOnAChart() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { coding = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("coding is attached", 60) { coding.state.value.engineLive() }; until("the Mac has Research") { there("tab:research") }
            tap("tab:research"); scenario.onActivity { a -> research = ViewModelProvider(a)["research", PiSessionViewModel::class.java] }
            until("research is attached", 60) { research.state.value.engineLive() && ResearchStore.services.size == 3 }
            fun texts() = research.state.value.transcript.filterIsInstance<AssistantText>().map { it.text }
            fun page() = Regex("```page\\n([\\s\\S]*?)\\n```").find(texts().last())!!.groupValues[1]
            fun mark() = research.a2ui.verdicts.of(app.pi.ui.a2ui.GraphicVerdicts.key(page()))
            fun strip(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            ask("How is the night sky on Friday?")
            assertEquals("the short answer, then the chart: " + texts().map { it.take(60) }, listOf(false, true), texts().map { "```page" in it }); assertTrue(texts()[0].startsWith("Clear and dark"))
            until("the chart runs", 30) { research.a2ui.spaceApps.all.values.any { it.ready && it.web?.isAttachedToWindow == true } }
            atEnd(); until("the Mac keeps verdicts, so there are thumbs") { strip("thumb-up") }; shot("thumbs")
            fun press(tag: String) { rule.onAllNodesWithTag(tag, useUnmergedTree = true).onFirst().performClick(); repeat(5) { frames(100) } }
            press("thumb-down"); until("kept") { mark().liked == false }; press("thumb-up"); until("changed") { mark().liked == true }
            until("the line is open") { strip("why-text") }
            rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("why-text")), useUnmergedTree = true).performTextInput("One look and I know")
            fun box(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot
            // The keyboard comes in its own time, and then the line goes above the message box: soon, and it stays there.
            fun clear() = box("why-text").let { it.height > 0 && it.bottom <= box("research-box").top }
            val typed = android.os.SystemClock.elapsedRealtime(); repeat(5) { frames(100) }
            until("he sees what he writes, above the message box", 5) { clear() }; val took = android.os.SystemClock.elapsedRealtime() - typed
            android.util.Log.i("ResearchLive", "the line is clear after $took ms"); shot("thumb-words")
            repeat(12) { frames(100); assertTrue("it stays above the message box: ${box("why-text")} ${box("research-box")}", clear()) }
            press("why-go")
            until("his words are kept") { mark().words == "One look and I know" }; until("the line is gone") { !strip("why-text") }; shot("thumb-noted")
            val chat = research.state.value.meta.sessionId
            tap("tab:research"); until("the list") { !there("chat-title") }; ask("Sync or backup?"); assertNotEquals(chat, research.state.value.meta.sessionId)
            tap("tab:research"); until("the list again") { !there("chat-title") }
            rule.onAllNodes(androidx.compose.ui.test.hasText("night sky", substring = true, ignoreCase = true)).onFirst().performClick()
            until("the old chat") { research.state.value.meta.sessionId == chat && texts().size == 2 }
            rule.runOnUiThread { mark().liked = null; mark().words = ""; mark().known = false }
            tap("tab:research"); until("the list once more") { !there("chat-title") }; rule.onAllNodes(androidx.compose.ui.test.hasText("night sky", substring = true, ignoreCase = true)).onFirst().performClick()
            until("the Mac still knows it") { mark().known && mark().liked == true && mark().words == "One look and I know" }; atEnd(); shot("thumb-again")
        }
    }

    /** The numbers in an answer lead to its sources. */
    private fun tapSource(): Boolean {
        val cited = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("has a source number") { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.getLinkAnnotations(0, t.length).any { (it.item as? androidx.compose.ui.text.LinkAnnotation.Clickable)?.tag == "cite:2" } } == true }, useUnmergedTree = true)
        if (cited.fetchSemanticsNodes().isEmpty()) return false
        rule.runOnUiThread { cited.fetchSemanticsNodes().first().config[SemanticsProperties.Text].first().let { t -> (t.getLinkAnnotations(0, t.length).first { (it.item as? androidx.compose.ui.text.LinkAnnotation.Clickable)?.tag == "cite:2" }.item as androidx.compose.ui.text.LinkAnnotation.Clickable).let { it.linkInteractionListener!!.onClick(it) } } }
        return true
    }

    /** The Mac is cut off and comes back while both have a chat open. `lost.sh` stands between them and listens for what is said here. */
    @Test fun macLostAndBack() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("macLost") == "yes")
        fun link(vm: PiSessionViewModel) = vm.studioTransport()?.status?.value
        fun live(vm: PiSessionViewModel) = vm.state.value.engineLive() && link(vm) == app.pi.remote.Link.LIVE
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { coding = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("coding is attached", 60) { live(coding) }; until("the Mac has Research") { there("tab:research") }
            tap("tab:research"); scenario.onActivity { a -> research = ViewModelProvider(a)["research", PiSessionViewModel::class.java] }
            until("research is attached", 60) { live(research) && ResearchStore.services.size == 3 }
            rule.runOnUiThread { ResearchStore.services.first { it.id == "claude" }.let { ResearchStore.choose(it, it.levels[1]) } }
            val asked = android.os.SystemClock.elapsedRealtime(); ask("Sync or backup?")
            android.util.Log.i("ResearchLive", "TIME asked to answered ${android.os.SystemClock.elapsedRealtime() - asked} ms")
            val chat = research.state.value.meta.sessionId; val project = coding.state.value.meta.sessionId
            android.util.Log.i("ResearchLive", "LOSE")
            until("both notice", 60) { link(research) != app.pi.remote.Link.LIVE && link(coding) != app.pi.remote.Link.LIVE }
            frames(1500); shot("l1-lost"); frames(3500); shot("l2-lost-longer")
            android.util.Log.i("ResearchLive", "BACK"); val since = android.os.SystemClock.elapsedRealtime()
            until("both are back", 90) { live(research) && live(coding) }
            android.util.Log.i("ResearchLive", "TIME both back ${android.os.SystemClock.elapsedRealtime() - since} ms")
            assertEquals("the same question", chat, research.state.value.meta.sessionId); assertEquals(listOf("Sync or backup?"), research.said())
            assertEquals("the same project chat", project, coding.state.value.meta.sessionId); assertEquals("repo:pi-android", coding.studioTransport()?.workspace); assertEquals(SCRATCH_WORKSPACE, research.studioTransport()?.workspace)
            frames(1500); shot("l3-back"); ask("And both?")
            assertEquals(listOf("Sync or backup?", "And both?"), research.said()); shot("l4-asked-again")
        }
    }

    /** On the inner screen of a Fold, 870 by 657 dp: the tabs at the side, and below when it is held upright. */
    @Test fun unfolded() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        fun sh(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
        fun box(tag: String) = rule.onAllNodesWithTag(tag).onFirst().fetchSemanticsNode().boundsInRoot
        // The width is remembered, also from an earlier run.
        instrumentation.targetContext.getSharedPreferences("pi_panes.v1", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        instrumentation.targetContext.filesDir.listFiles { f -> f.name.startsWith("research-u") || f.name == "research-failed.png" }?.forEach { it.delete() }
        try {
            sh("wm density 320"); sh("wm size 1740x1314"); Thread.sleep(1500)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { coding = ViewModelProvider(it)[PiSessionViewModel::class.java] }
                until("coding is attached", 60) { coding.state.value.engineLive() }
                until("the tabs at the side") { there("pi-tab-rail") && there("tab:research") }
                assertTrue("one above the other", box("tab:research").bottom <= box("tab:coding").top)
                assertEquals(160f, box("pi-tab-rail").width, 1f); shot("u1-coding")
                tap("tab:research"); until("research", 60) { selected("research") && ResearchStore.services.size == 3 && rule.onAllNodesWithTag("slim-row").fetchSemanticsNodes().size >= 5 }
                assertTrue("beside the tabs", box("slim-row").left >= 160f)
                until("the start beside the list") { there("research-start") && there("research-field") }; shot("u2-research")
                rule.runOnUiThread { ResearchStore.services.first { it.id == "claude" }.let { ResearchStore.choose(it, it.levels[1]) } }
                scenario.onActivity { a -> research = ViewModelProvider(a)["research", PiSessionViewModel::class.java] }
                until("research is attached", 60) { research.state.value.engineLive() }
                ask("Do heat pump water heaters work in a cold garage?"); shot("u4-answer")
                assertTrue("the list stays", there("slim-row") && box("research-list").right <= box("chat-title").left)
                // The handle: wider, then let go too narrow, then back with the button.
                fun drag(dp: Int) { rule.onNodeWithTag("pane-handle").performTouchInput { down(center); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(dp * 2 / 10f, 0f)) }; up() }; repeat(8) { frames(100) } }
                val before = box("research-list").width; drag(60)
                assertEquals("it follows the finger", before + 120f, box("research-list").width, 40f); shot("u5-wider")
                drag(-330); until("the answer alone") { !there("slim-row") }; shot("u6-alone")
                tapSource(); repeat(8) { frames(100) }; shot("u7-sources")
                assertTrue("the answer stays beside its sources", there("chat-title") && box("chat-title").right < 1740 / 2)
                tap("research-list-button"); until("the list again") { there("slim-row") }; repeat(6) { frames(100) }; shot("u8-list")
                assertEquals("as wide as before", before + 120f, box("research-list").width, 40f)
                assertEquals("Do heat pump water heaters work in a cold garage?", research.said().last())
                sh("wm size 1314x1740"); until("the tabs below") { there("pi-tab-bar") && !there("pi-tab-rail") }
                val first = box("tab:research"); val last = box("tab:coding")
                assertTrue("no further apart than folded", last.right - first.left <= 891f)
                assertEquals("in the middle", 1314f / 2, (first.left + last.right) / 2, 3f); shot("u3-upright")
                sh("wm density 420"); sh("wm size 1080x2340"); until("one page, and still the answer") { there("chat-title") && !there("pane-handle") && !there("slim-row") }; shot("u9-folded")
            }
        } finally { sh("wm size reset"); sh("wm density reset") }
    }
    private fun selected(tab: String) = rule.onNodeWithTag("tab:$tab").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == true
}

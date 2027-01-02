package app.pi.studio.research

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.goldens.ResearchPractice
import app.pi.goldens.ResearchPractice.answer
import app.pi.goldens.ResearchPractice.page
import app.pi.goldens.ResearchPractice.question
import app.pi.goldens.ResearchPractice.read
import app.pi.goldens.ResearchPractice.short
import app.pi.di.SessionPlace
import app.pi.protocol.AssistantText
import app.pi.protocol.ErrorText
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.ui.screens.PinnedSessionsStore
import app.pi.session.SessionSummary
import app.pi.studio.OwnersTheme
import app.pi.studio.agent.AgentStore
import app.pi.studio.keepBoardPicture
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.Boot
import app.pi.ui.NavRequest
import app.pi.ui.PiSessionViewModel
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs
import app.pi.ui.theme.PiUiScale
import app.pi.ui.theme.applyPiSystemBars
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToIndex
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The screens of the board `research-tab` in the app itself, with its words, for `design_board` compare. The display is set to the board's size before. */
@RunWith(AndroidJUnit4::class)
class ResearchBoardTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private var was = 100
    private lateinit var vm: PiSessionViewModel
    private val now = System.currentTimeMillis()

    @Before fun ready() {
        was = PiUiScale.scalePercent
        on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, PiUiScale.NATIVE_PERCENT); AgentStore.resetForTest(on.targetContext) }
        on.targetContext.getSharedPreferences("pi_panes.v1", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        rule.runOnUiThread {
            @Suppress("DEPRECATION") rule.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            vm = PiSessionViewModel(rule.activity.application, SessionPlace.Research); AppTabs.place = AppTab.Research
            AgentStore.receive(Json.parseToJsonElement("""{"kind":"agent","engine":"pi","now":$now,"id":"assistant","name":"Cpt. Barnacles","link":"live","mood":"idle","version":null,"openUrl":"","activity":null,"writing":"","unread":false,"unprompted":false,"finishedLongAt":null,"stopping":false,
                "messages":[],"waiting":[],"olderCursor":null,"artwork":"t1","driving":null,"files":true,"model":{"here":"","now":{"id":"c/o","name":"Opus 5.6"},"choices":[]},"made":true}""").jsonObject)
            ResearchPractice.fill(vm, on.targetContext)
        }
    }
    @After fun back() = on.runOnMainSync {
        ResearchPractice.clear(on.targetContext)
        PiUiScale.setScalePercent(on.targetContext, was); AgentStore.resetForTest(null); AppTabs.place = AppTab.Agents
    }

    private fun put(chat: Int, working: Boolean, items: List<TranscriptItem>, open: Boolean = true) = rule.runOnUiThread { ResearchPractice.put(vm, chat, working, items, open) }
    private fun show(dark: Boolean = true) {
        rule.runOnUiThread { applyPiSystemBars(rule.activity.window, dark = dark) }
        rule.setContent { OwnersTheme(dark) { AppTabFrame(AppTab.Research, {}) { ResearchPage(vm, WindowInsets.statusBars.asPaddingValues(), false) } } }; rule.waitForIdle()
    }
    private val names = mapOf("slim-row" to (1..11).map { "row-$it" }) + listOf("space-page" to "page", "thumb-up" to "thumb-up", "graphic-strip" to "strip", "page-foot" to "says", "redraw-stop" to "stop", "version-badge" to "version", "page-expand" to "full", "research-field" to "text", "research-box" to "message-box", "research-attach" to "attach", "research-level" to "level", "research-send" to "send", "chat-title" to "title", "chat-more" to "menu",
        "pi-tab-bar" to "tabs", "pi-tab-rail" to "tabs", "pane-handle" to "handle", "research-list-button" to "toggle-list", "research-deeper" to "deeper", "research-second" to "second", "research-copy" to "copy", "research-limit" to "at-limit", "research-limit-ask-chatgpt" to "ask-chatgpt",
        "research-limit-ask-gemini" to "ask-gemini", "research-limit-again" to "try-again", "research-older" to "older", "research-reading" to "looked", "research-reads" to "read", "research-after" to "after", "research-other-models" to "other-models", "research-search-open" to "search", "research-levels" to "think-menu").associate { (a, b) -> a to listOf(b) } +
        listOf("agents", "artifacts", "research", "feed", "coding").associate { "tab:$it" to listOf("tab-$it") }
    private fun keep(name: String) = keepBoardPicture(rule, rule.activity.window.decorView, "research-$name", names)
    private fun tap(tag: String) { rule.onAllNodesWithTag(tag, useUnmergedTree = true).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

    /** Real answers, to look at: files/research-ask/<name>.json, a session's messages. Left out without them. */
    @Test fun realAnswers() {
        val files = File(on.targetContext.filesDir, "research-ask").listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }; org.junit.Assume.assumeTrue(files.isNotEmpty())
        fun JsonObject.of(name: String) = (this[name] as? JsonPrimitive)?.content
        put(4, false, emptyList(), open = false); show()
        for (file in files) {
            val said = Json.parseToJsonElement(file.readText()).jsonObject; val messages = said["messages"]!!.jsonArray.map { it.jsonObject }
            val results = messages.filter { it.of("role") == "toolResult" }.associateBy { it.of("toolCallId") }
            val items = messages.flatMapIndexed { i, m -> ((m["content"] as? JsonArray)?.map { it.jsonObject } ?: listOf(buildJsonObject { put("type", "text"); put("text", m.of("content").orEmpty()) })).mapIndexedNotNull { j, c -> when {
                m.of("role") == "user" && c.of("type") == "text" -> UserMessage("u$i-$j", now, said.of("question")!!)
                m.of("role") == "assistant" && c.of("type") == "text" && !c.of("text").isNullOrBlank() -> AssistantText("a$i-$j", now, c.of("text")!!)
                m.of("role") == "assistant" && c.of("type") == "toolCall" -> ToolCall("t$i-$j", now, c.of("id")!!, c.of("name")!!, c["arguments"] as? JsonObject, ToolStatus.Success, details = results[c.of("id")]?.get("details"),
                    output = (results[c.of("id")]?.get("content") as? JsonArray).orEmpty().joinToString("") { it.jsonObject.of("text").orEmpty() })
                else -> null } } }
            put(4, false, items); Thread.sleep(6000); rule.waitForIdle()
            val name = file.nameWithoutExtension; val list = rule.onAllNodes(hasScrollToIndexAction()).onLast()
            // Without pulling the list past its end: a test's clock stands still, and the stretch would never end.
            keep("real-$name-end"); list.performScrollToIndex(1); keep("real-$name-top"); tap("research-reading"); keep("real-$name-read")
        }
    }

    private fun home() = ResearchPractice.home().let { put(2, true, it, open = false) }
    @Test fun home445() { home(); show(); keep("home") }
    @Test fun typing445() { home(); show(); rule.onNodeWithTag("research-field").performClick(); rule.onNodeWithTag("research-field").performTextInput(question.text); keep("typing") }
    @Test fun level445() { home(); show(); tap("research-level"); keep("level") }
    @Test fun working445() { put(3, true, listOf(question) + read.take(2) + page(3, "other-maker.example", false)); show(); tap("research-reading"); keep("working") }
    @Test fun answer445() { put(3, false, listOf(short) + read + answer); show(); keep("answer") }
    @Test fun light445() { put(3, false, listOf(short) + read + answer); show(dark = false); keep("light") }
    @Test fun limit445() { put(3, false, listOf(question, ErrorText("e1", now, "You have hit your Claude usage limit. Try again in ~240 min."))); show(); keep("limit") }
    @Test fun narrow360() { home(); show(); tap("research-level"); keep("narrow") }
    @Test fun unfolded870() { put(3, false, listOf(short) + read + answer); show(); keep("unfolded") }
    @Test fun wide870() { put(3, false, listOf(short) + read + answer); show(); tap("research-list-button"); keep("wide") }
    // The board research-etched: the page is dot paper (openspec dot-paper-research).
    @Test fun lighthome445() { home(); show(dark = false); keep("lighthome") }
    @Test fun before870() { home(); show(); keep("before") }
    @Test fun read360() { put(3, false, listOf(short) + read + answer); show(); keep("read") }
    @Test fun upright657() { put(3, false, listOf(short) + read + answer); show(); keep("upright") }

    // The board research-pages: a page in the answer, with the board's own page and pictures.
    private val seal = listOf(UserMessage("s0", now, "How do seals hold their breath underwater for so long?")) + (1..5).map { page(it, "seals$it.example") }
    private val sealShort = AssistantText("s1", now, "Seals don’t rely on a lungful of air: they store oxygen in their blood and muscles, then spend it very slowly.")
    private fun asset(name: String) = on.context.assets.open("page/$name").use { it.readBytes() }
    private fun plate(done: Boolean, step: String, more: String = "") = Json.parseToJsonElement("""{"plate":"seal","step":"$step","shape":"4:3"$more}""").let { said ->
        ToolCall("s2", now, "s2", "plate", null, if (done) ToolStatus.Success else ToolStatus.Pending, details = said.takeIf { done }, liveDetails = said.takeIf { !done }) }
    private val sealReady = plate(true, "ready", ""","picture":{"file":"seal-diving.jpg","width":1200,"height":675}""")
    private val sealRest = """
        |<!--more-->
        |
        |**The blood.** Seals have a very large blood volume, about a fifth of body weight at the highest estimate for Weddell seals[5]. A human has roughly 7% (from memory). Much of the red cell supply waits in the spleen. In a study of five Weddell seals, the spleen shrank to about 71% of its resting length and thickness around dives, and the share of red cells in the blood rose from 44% to 55%[4]. The 44% was measured under anaesthesia, so it is not a perfect resting value.
        |
        |**Past 20 minutes.** Some tissues switch to working without oxygen and build up lactic acid, which the seal has to clear afterwards. Most natural dives stay short enough to avoid this[3].
        |
        |**Saving effort.** Seals also glide much of the way down instead of swimming, as their lungs collapse and they become less buoyant. This is from memory.
        |
        |**About the picture.** It is a painted, simplified cutaway: the spine is barely shown and the liver is too small. The lung and spleen changes show the direction of the effect, not exact sizes.
        """.trimMargin()
    private fun sealPage() = AssistantText("s3", now, "```page\n" + asset("seal.html").decodeToString() + "\n```\n" + sealRest)
    private fun pages(working: Boolean, vararg more: TranscriptItem, dark: Boolean = false) {
        for (f in listOf("seal-diving.jpg", "seal-diving-deep-dive.jpg")) app.pi.ui.a2ui.A2uiSpacePictures.put(f, asset(f))
        rule.runOnUiThread { ResearchStore.services.first { it.id == "claude" }.let { c -> ResearchStore.choose(c, c.levels.first { it.id == "standard" }) } }
        put(3, working, seal + sealShort + more); titled(); show(dark); Thread.sleep(2500); rule.waitForIdle()
    }
    private fun titled() = rule.runOnUiThread { vm._state.value = vm._state.value.let { it.copy(meta = it.meta.copy(sessionName = "Seals\u2019 breath-holding")) } }
    /** Where the answer ends, as he finds it, and where it begins, as the board shows it. */
    private fun both(name: String) { keep("$name-end"); val list = rule.onAllNodes(hasScrollToIndexAction()).onLast(); repeat(4) { list.performTouchInput { swipe(Offset(width * .5f, height * .35f), Offset(width * .5f, height * .7f), 250) }; rule.waitForIdle() }; Thread.sleep(1500); keep(name) }
    @Test fun pagePainting444() { pages(true, plate(false, "checking")); both("page-painting") }
    @Test fun pagePlate444() { pages(true, sealReady); both("page-plate") }
    @Test fun pageDone444() { pages(false, sealReady, sealPage()); both("page-done") }
    @Test fun pageDark444() { pages(false, sealReady, sealPage(), dark = true); both("page-dark") }
    @Test fun pageNone444() { pages(false, plate(true, "none", ""","reason":"refused"""")); rule.runOnUiThread { ResearchPractice.put(vm, 3, false, seal + sealShort + plate(true, "none", ""","reason":"refused"""") + AssistantText("s3", now, sealRest)) }; titled(); both("page-none") }
    /** The board graphics-thumbs: the strip under a graphic, with a Mac that keeps what he taps. */
    private fun thumbs(dark: Boolean = false, tap: String? = null, name: String) {
        rule.runOnUiThread { vm.a2ui.verdicts.answerForTest { _, args -> app.pi.ui.a2ui.A2uiSessionStore.CallOutcome.Value(JsonObject(mapOf("verdict" to (args["verdict"] ?: JsonPrimitive("none")), "words" to JsonPrimitive(""))))
            }
            // Without a Mac nothing is asked, so it is told that verdicts are kept.
            vm.a2ui.verdicts.of(app.pi.ui.a2ui.GraphicVerdicts.key(asset("seal.html").decodeToString())).known = true
        }
        pages(false, sealReady, sealPage(), dark = dark)
        rule.onNodeWithTag("thumb-up", useUnmergedTree = true).assertExists()
        if (tap != null) { rule.onNodeWithTag(tap, useUnmergedTree = true).performClick(); rule.mainClock.advanceTimeBy(700); rule.waitForIdle() }
        keep("thumbs-$name")
    }
    @Test fun thumbsRest() = thumbs(name = "rest")
    @Test fun thumbsLiked() = thumbs(tap = "thumb-up", name = "liked")
    @Test fun thumbsDisliked() = thumbs(tap = "thumb-down", name = "disliked")
    @Test fun thumbsDark() = thumbs(dark = true, name = "dark")
    /** A chart that Research composed by itself. */
    private fun chart(dark: Boolean, name: String) {
        put(3, false, listOf(UserMessage("s0", now, "What\u2019s the astronomy weather like tomorrow in Rodeo NM?"), AssistantText("s1", now, "Friday night in Rodeo looks clear and dark from about 7 pm to midnight, but windy."), AssistantText("s3", now, "```page\n" + asset("chart.html").decodeToString() + "\n```"))); titled(); show(dark)
        Thread.sleep(2500); rule.waitForIdle(); keep("chart-$name")
    }
    @Test fun chartLight() = chart(false, "light")
    @Test fun chartDark() = chart(true, "dark")
    /** The board research-live: a page while it is drawn, and when it is finished. */
    private fun live(name: String, working: Boolean, last: TranscriptItem) {
        rule.runOnUiThread { ResearchStore.services.first { it.id == "claude" }.let { c -> ResearchStore.choose(c, c.levels.first { it.id == "standard" }) }; vm.a2ui.verdicts.of(app.pi.ui.a2ui.GraphicVerdicts.key(asset("jet.html").decodeToString())).known = true }
        put(3, working, listOf(UserMessage("j0", now, "How do airplane jet engines work?")) + (1..4).map { page(it, "jets$it.example") } + AssistantText("j1", now, "A jet engine pulls in air, squeezes it, burns fuel in it and lets the hot gas spin turbines, which drive the compressor and the big fan at the front. On an airliner, most of the push (up to about 80%) comes from that fan blowing air around the hot core, not through it.") + last)
        rule.runOnUiThread { vm._state.value = vm._state.value.let { it.copy(meta = it.meta.copy(sessionName = "How do airplane jet engines work?")) } }
        show(false); Thread.sleep(2500); rule.waitForIdle(); rule.mainClock.advanceTimeBy(600); Thread.sleep(600); rule.waitForIdle(); keep("live-$name")
    }
    @Test fun liveHalf() = live("half", true, ToolCall("j2", now, "j2", "page", null, ToolStatus.Pending, liveDetails = JsonObject(mapOf("page" to JsonPrimitive("jet"), "step" to JsonPrimitive("drawing"), "html" to JsonPrimitive(asset("jet-half.html").decodeToString())))))
    @Test fun liveDone() = live("done", false, AssistantText("j3", now, "```page\n" + asset("jet.html").decodeToString().trim() + "\n```\n<!--more-->\nThe numbers are those of the LEAP-1A."))
    @Test fun pageFull() { pages(false, sealReady, sealPage()); rule.onNodeWithTag("page-expand", useUnmergedTree = true).performClick(); Thread.sleep(2500); keep("page-full") }

    /** The board redraw-with-feedback: a chart drawn again with his note, with a Mac that has the second one ready when [done] says so. */
    private val note = "Too many rows. I only need to know when it’s clear and how windy it gets."
    @Volatile private var done = false; @Volatile private var fails = false; @Volatile private var busy = false
    private val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    private fun redrawn(dark: Boolean = true, before: Boolean = false) {
        done = before; fails = false; busy = false; asked.clear()
        val first = asset("chart.html").decodeToString().trim(); val second = asset("chart-2.html").decodeToString().trim()
        val key = app.pi.ui.a2ui.GraphicVerdicts.key(first); val next = app.pi.ui.a2ui.GraphicVerdicts.key(second)
        fun value(json: String) = app.pi.ui.a2ui.A2uiSessionStore.CallOutcome.Value(Json.parseToJsonElement(json))
        rule.runOnUiThread {
            vm.a2ui.verdicts.answerForTest { _, args -> value("""{"verdict":${args["verdict"] ?: "\"none\""},"words":${args["words"] ?: "\"\""}}""") }
            for (k in listOf(key, next)) vm.a2ui.verdicts.of(k).known = true
            vm.a2ui.graphicCall = { name, args ->
                asked += name + (args["words"]?.let { " $it" } ?: ""); if (name == "graphicRedraw") busy = "stop" !in args
                val state = if (!busy) "idle" else if (fails) "failed" else if (done) "idle" else "busy"
                if (name == "graphicPage") value(JsonObject(mapOf("html" to JsonPrimitive(second))).toString()) else value("""{"state":"$state","versions":${if (done) """[{"key":"$next","words":"$note"}]""" else "[]"}}""")
            }
        }
        put(3, false, listOf(UserMessage("s0", now, "What\u2019s the astronomy weather like tomorrow in Rodeo NM?")) + (1..4).map { page(it, "sky$it.example") } + AssistantText("s1", now, "Friday night in Rodeo looks clear and dark from about 7 pm to midnight, but windy, with gusts near 30 mph. Clouds move in after that.") +
            AssistantText("s3", now, "```page\n$first\n```\n<!--more-->\nThe jet stream stays near 100 mph all night, so expect soft planets even while the sky is clear."))
        rule.runOnUiThread { vm._state.value = vm._state.value.let { it.copy(meta = it.meta.copy(sessionName = "Rodeo astronomy weather")) } }
        // Without a Mac nothing asks by itself.
        rule.runOnUiThread { kotlinx.coroutines.runBlocking { vm.a2ui.history(key, first).load() } }
        show(dark); Thread.sleep(2500); end()
    }
    private fun end() { rule.onAllNodes(hasScrollToIndexAction()).onLast().let { l -> repeat(3) { l.performTouchInput { swipe(Offset(width * .5f, height * .6f), Offset(width * .5f, height * .25f), 250) }; rule.waitForIdle() } } }
    private fun until(ms: Long = 15_000, ok: () -> Boolean) = rule.waitUntil(ms) { ok() }
    private fun there(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun noted() {
        rule.onNodeWithTag("thumb-down", useUnmergedTree = true).performClick(); until { there("why-text") }
        rule.onNode(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("why-text")), useUnmergedTree = true).performTextInput(note); rule.waitForIdle(); rule.onNodeWithTag("why-go", useUnmergedTree = true).performClick()
        until { there("redraw") }; Thread.sleep(600); rule.waitForIdle()
    }
    @Test fun redraw() {
        redrawn(); noted(); keep("redraw-offer"); check(asked.none { it.startsWith("graphicRedraw") }) { "nothing is redrawn without his tap" }
        tap("redraw"); until { there("redraw-stop") }; Thread.sleep(500); keep("redraw-drawing"); check(asked.any { it.startsWith("graphicRedraw") && "Too many rows" in it })
        fails = true; until { there("redraw") }; keep("redraw-failed")
        fails = false; tap("redraw"); until { there("redraw-stop") }; done = true; until { there("version-badge") && there("thumb-up") }; Thread.sleep(3200); keep("redraw-second")
        tap("version-badge"); until { there("versions") }; keep("redraw-versions")
        tap("version-1"); until { !there("versions") }; Thread.sleep(1500); keep("redraw-older")
        rule.onNodeWithTag("page-expand", useUnmergedTree = true).performClick(); Thread.sleep(2000); keep("redraw-full")
    }
    @Test fun redrawNarrow() { redrawn(dark = false, before = true); until { there("version-badge") }; Thread.sleep(1000); keep("redraw-narrow") }
    /** What he asks for on the full screen is the next version, and nothing goes to the chat. */
    @Test fun redrawFull() {
        redrawn(); rule.onNodeWithTag("page-expand", useUnmergedTree = true).performClick(); until { there("space-screen") }; Thread.sleep(1500)
        if (there("space-ask")) { rule.onNodeWithTag("space-ask", useUnmergedTree = true).performClick(); rule.waitForIdle() }
        rule.onNodeWithTag("space-box").performClick(); rule.onNodeWithTag("space-box").performTextInput(note); rule.waitForIdle()
        rule.onNodeWithTag("space-send", useUnmergedTree = true).performClick(); until { asked.any { it.startsWith("graphicRedraw") && "Too many rows" in it } }; until { there("space-note") }; keep("redraw-full-drawing")
        done = true; until { there("version-badge") }; Thread.sleep(2000); keep("redraw-full-second")
        rule.onNodeWithTag("space-back").performClick(); until { !there("space-screen") }; Thread.sleep(1500); keep("redraw-full-back")
    }
}

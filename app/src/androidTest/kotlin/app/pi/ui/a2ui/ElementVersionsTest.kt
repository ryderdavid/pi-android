package app.pi.ui.a2ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.AssistantText
import app.pi.protocol.TranscriptItem
import app.pi.studio.agent.AgentCard
import app.pi.studio.agent.AgentHistory
import app.pi.studio.agent.AgentTalk
import app.pi.studio.agent.LocalAgentTalk
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.theme.PiTheme
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Undo under a changed card, its sheet, and the picture for the assistant (openspec assistant-made-elements D9, D10, D13). */
@RunWith(AndroidJUnit4::class)
class ElementVersionsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val messages = MutableStateFlow<List<TranscriptItem>>(emptyList())
    private val asked = CopyOnWriteArrayList<String>()
    // The stand-in for the Mac.
    private var current = 2; private var rev = 1; private var line: String? = "The next thing large"; private var undone: String? = null

    private fun about() = """{"name":"WeekAgenda","purpose":"A week at a glance.","current":$current,"versions":[{"version":1,"from":0},{"version":2,"from":1,"words":"make the days smaller"}],""" +
        """"style":{"rev":$rev,"undo":${undone != null},"lines":[${line?.let { """{"id":"s1","line":"$it","words":"the next one can be bigger"}""" }.orEmpty()}]}}"""
    private fun answer(name: String, args: JsonObject): String {
        asked += "$name $args"
        when (name) {
            "elementUse" -> { if (args.str("base") != "$current") throw app.pi.host.HostException("rejected", "It was changed meanwhile"); current = args.str("version")!!.toInt() }
            "elementStyle" -> { check(args.str("rev") == "$rev"); rev++; when (args.str("act")) { "change" -> { undone = line; line = args.str("line") }; "remove" -> { undone = line; line = null }; else -> { line = undone; undone = null } } }
        }
        return if (name == "elementClient") "{}" else about()
    }
    private val made by lazy {
        A2uiSessionStore(scope, messages, MutableStateFlow(true), { A2uiLink { _, args, _ -> JsonObject(mapOf("agentFunctionResponse" to JsonObject(mapOf("value" to Json.parseToJsonElement(answer(args.str("name")!!, args["args"]!!.jsonObject)))))) } }, waiting = null)
    }
    private val talk = object : AgentTalk {
        override val name = "Alex"; override val history = AgentHistory(); override val live = true; override val busy = false
        override val surfaces get() = made; override val surfacesStarted = true
        override fun say(text: String) { asked += "said" }
    }
    @After fun end() { scope.cancel() }

    private fun fence(name: String): String { val all = JSONArray(instrumentation.context.assets.open("a2ui-golden/gallery.json").bufferedReader().readText()); return (0 until all.length()).map(all::getJSONObject).first { it.getString("name") == name }.getString("fence") }
    private fun card(id: String, version: Int) = fence("element-agenda").replace("element-cccccccc-1", "element-$id").replace(Regex("\"version\":3\\b"), "\"version\":$version")
    private fun show(vararg cards: String) {
        messages.value = cards.mapIndexed { i, c -> AssistantText("m$i", i.toLong(), "```a2ui\n$c\n```") }
        rule.setContent {
            PiTheme(dark = true) {
                CompositionLocalProvider(LocalAgentTalk provides talk, LocalA2uiStore provides { made }) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).padding(12.dp)) {
                        cards.forEachIndexed { i, c -> CompositionLocalProvider(LocalA2uiItemKey provides "m$i") { AgentCard("```a2ui\n$c\n```") { PiMarkdownText("```a2ui\n$c\n```") } } }
                    }
                }
            }
        }
        until { rule.onAllNodesWithTag("card-menu").fetchSemanticsNodes().size == cards.size && asked.any { it.startsWith("elementAbout") } }
        rule.waitForIdle()
    }
    private fun until(what: () -> Boolean) = rule.waitUntil(8000) { what() }
    private fun words(text: String) = rule.onNodeWithText(text, substring = true)
    private fun has(text: String) = until { runCatching { words(text).assertExists() }.isSuccess }
    private val out get() = File(instrumentation.targetContext.getExternalFilesDir(null), "versions").apply { mkdirs() }
    private fun shot(name: String) { rule.waitForIdle(); File(out, "$name.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun undoAndBackAgain() {
        show(card("aaaaaaaa-1", 1), card("bbbbbbbb-2", 2))
        has("Week agenda, version 2")
        assertEquals(1, rule.onAllNodesWithTag("element-version").fetchSemanticsNodes().size)
        rule.onNodeWithTag("element-undo").performScrollTo(); shot("line")
        rule.onNodeWithTag("element-undo").performClick(); has("Week agenda uses version 1 now"); assertEquals(1, current)
        rule.onNodeWithTag("element-undo").performClick(); has("Week agenda, version 2"); assertEquals(2, current)
        // Changed on the Mac meanwhile.
        current = 1
        rule.onNodeWithTag("element-undo").performClick(); has("changed meanwhile")
        assertTrue("nothing was said to him", asked.none { it == "said" })
    }

    @Test fun oneVersionHasNoLine() { show(card("aaaaaaaa-1", 2)); assertEquals(0, rule.onAllNodesWithTag("element-version").fetchSemanticsNodes().size) }

    @Test fun theSheet() {
        show(card("aaaaaaaa-1", 2))
        rule.onNodeWithTag("card-menu").performScrollTo().performClick(); words("About this card").performClick()
        has("make the days smaller"); words("the next one can be bigger").assertExists(); shot("sheet")
        rule.onNodeWithTag("use-1").performClick(); until { current == 1 }; until { rule.onAllNodesWithTag("use-2").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("style-edit-s1").performScrollTo().performClick(); rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextReplacement("Only the next thing large"); rule.onNodeWithTag("style-save").performClick()
        has("Only the next thing large"); assertEquals("Only the next thing large", line)
        rule.onNodeWithTag("style-undo").performScrollTo().performClick(); until { line == "The next thing large" }
        until { rule.onAllNodesWithTag("style-remove-s1").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("style-remove-s1").performScrollTo().performClick(); until { line == null }; has("Nothing yet")
    }

    private var draws: (suspend (JsonObject, JsonObject?) -> JsonObject)? = null
    private fun studio() { rule.setContent { PiTheme(dark = true) { Column(Modifier.fillMaxSize()) { ElementDrawing { draws = it }; androidx.compose.material3.Text("The chat") } } }; rule.waitForIdle() }
    /** Off the test's clock, as in the app: it waits for real frames. */
    private fun draw(surface: JsonObject, asked: JsonObject? = null): JsonObject { var answer: JsonObject? = null; val t = kotlin.concurrent.thread { answer = runBlocking { withContext(Dispatchers.Main) { draws!!(surface, asked) } } }; until2 { !t.isAlive }; return answer!! }
    private fun until2(what: () -> Boolean) = rule.waitUntil(30_000) { what() }
    private fun surface(fence: String) = Json.parseToJsonElement(fence).jsonObject["createSurface"]!!.jsonObject

    @Test fun aPictureInFourLooks() {
        studio()
        val answer = draw(surface(fence("element-agenda")))
        val pictures = answer["pictures"]!!.jsonArray
        assertEquals(listOf("narrow", "other", "large", "wide"), pictures.map { it.str("look") })
        for (p in pictures) {
            val bytes = Base64.decode(p.str("base64"), Base64.DEFAULT); File(out, "draw-${p.str("look")}.jpg").writeBytes(bytes)
            val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertEquals(p.str("width"), "${b.width}"); assertTrue("${b.height}", b.height > 900)
            assertTrue("${p.str("look")} is ${bytes.size}", bytes.size < 900_000)
            val colours = HashSet<Int>(); for (y in 0 until b.height step 9) for (x in 0 until b.width step 9) colours += b.getPixel(x, y) and 0xF0F0F0
            assertTrue("it is not empty", colours.size > 8)
        }
        assertEquals("[]", answer["faults"].toString())
        rule.onNodeWithText("The chat").assertIsDisplayed(); assertEquals(0, rule.onAllNodesWithTag("space-card").fetchSemanticsNodes().size)
    }

    /** openspec draw-cards-without-the-phone D3: what is behind a tab and inside a Fold is seen too. */
    @Test fun aStateIsDrawnAndSaidBack() {
        studio()
        val parts = """[{"id":"root","component":"Element","name":"Person","version":1,"title":"Person","child":"c"},{"id":"c","component":"Column","children":["t"]},""" +
            """{"id":"t","component":"Tabs","tabs":[{"title":"Facts","child":"a"},{"title":"Doubts","child":"f"}]},{"id":"a","component":"Words","text":"FIRSTTAB"},""" +
            """{"id":"f","component":"Fold","head":"h","label":"Why","body":"b"},{"id":"h","component":"Words","text":"Why"},{"id":"b","component":"Words","text":"${"Because two people have this name. ".repeat(30)}"}]"""
        val card = surface("""{"createSurface":{"surfaceId":"element-person-1","catalogId":"pi.chat/v1","components":$parts}}""")
        fun one(a: JsonObject) = a["pictures"]!!.jsonArray.single()
        fun tall(a: JsonObject) = one(a).str("height")!!.toInt()
        fun asked(tab: Int, folds: Boolean) = Json.parseToJsonElement("""{"state":{"tab":$tab,"folds":$folds},"looks":["narrow"]}""").jsonObject
        val front = draw(card); assertEquals(4, front["pictures"]!!.jsonArray.size); assertEquals(null, front["state"])
        val shut = draw(card, asked(1, false)); val opened = draw(card, asked(1, true)); val past = draw(card, asked(7, true))
        assertEquals("""{"tab":1,"folds":true}""", opened["state"].toString()); assertEquals("narrow", one(opened).str("look"))
        File(out, "state-open.jpg").writeBytes(Base64.decode(one(opened).str("base64"), Base64.DEFAULT))
        assertTrue("the Fold is open: ${tall(shut)} then ${tall(opened)}", tall(opened) > tall(shut) + 200)
        assertEquals("a tab it does not have is its last", tall(opened), tall(past))
        assertEquals("the app's own switch between tabs is not the card's fault", "[]", front["faults"].toString())
    }

    @Test fun faultsAreNamed() {
        studio()
        val parts = """[{"id":"root","component":"Element","name":"Poor","version":1,"title":"Poor","child":"c"},{"id":"c","component":"Column","children":["w","g"]},{"id":"w","component":"Words","text":"${"Far too many words for one line ".repeat(4)}","lines":1},""" +
            """{"id":"g","component":"Grid","columns":7,"least":40,"children":[${(1..7).joinToString { "\"p$it\"" }}]},${(1..7).joinToString { """{"id":"p$it","component":"Press","child":"t$it","set":"/ui/day","to":$it,"label":"Day $it"},{"id":"t$it","component":"Words","text":"$it"}""" }}]"""
        val faults = draw(surface("""{"createSurface":{"surfaceId":"element-poor-1","catalogId":"pi.chat/v1","components":$parts}}"""))["faults"]!!.jsonArray
        assertTrue("$faults", faults.any { it.str("what") == "cut_words" && it.str("look") == "narrow" })
        assertTrue("$faults", faults.any { it.str("what") == "small_target" && it.str("where") == "Day 1" && it.str("look") == "narrow" })
        assertTrue("$faults", faults.none { it.str("what") == "small_target" && it.str("look") == "wide" })
    }

    @Test fun whatTheChatWouldRefuseIsNotDrawn() {
        studio()
        val confirm = """{"createSurface":{"surfaceId":"x","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Confirm","title":"Pay?"}]}}"""
        assertEquals("refused", draw(surface(confirm)).str("error"))
        val pays = fence("element-agenda").replaceFirst("\"components\":[", "\"components\":[{\"id\":\"zz\",\"component\":\"Confirm\",\"title\":\"Pay?\"},")
        assertEquals("refused", draw(surface(pays)).str("error"))
    }
}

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
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.goldens.Engine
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
    private val now = System.currentTimeMillis(); private val minute = 60_000L; private val hour = 60 * minute; private val day = 24 * hour

    private class Row(val title: String, val ago: Long, val said: String?)
    private val rows = listOf(
        Row("Which eyepiece for the small telescope?", 9 * day, "The 10 mm gives 80 times. The 6 mm only on steady nights."), Row("Flying with spare batteries", 10 * day, "In the cabin, under 100 Wh each, with the contacts covered."),
        Row("A quiet dishwasher for an open kitchen", 0, null), Row("Heat pump water heater in a cold garage", 12 * minute, "Yes, above about 40 °F. Below that it heats like a plain electric one."), Row("What did we decide about the fence?", 3 * hour, "Cedar, six feet high, after the last frost. From your notes."),
        Row("How long does opened olive oil keep?", day, "Best within about three months, dark and cool."), Row("Why does the sky turn green before some storms?", 2 * day, "Not settled. Low red sunlight through a deep, wet cloud fits best."),
        Row("A paper on screens and sleep in plain words, with what the authors say it does not show", 3 * day, "A small study. It shows a delay in falling asleep, not worse sleep."), Row("Sync or backup?", 4 * day, "Sync copies your mistakes too. A backup still has yesterday."),
        Row("Can the old router do Wi-Fi 6?", 5 * day, "No. It is a Wi-Fi 5 router, and an update can’t change that."), Row("What is a curate’s egg?", 6 * day, "Something bad that is politely called good in parts."),
    ) + (1..23).map { Row("Older $it", (10 + it) * day, "Older.") }
    private fun file(i: Int) = File("/x/knowledge-sessions/2026-12-01T00-00-00_%08d-0000-7000-8000-000000000000.jsonl".format(i))
    private fun service(id: String, name: String, provider: String, levels: List<Pair<String, String>>) = ResearchService(id, name, provider, levels.mapIndexed { i, (model, effort) ->
        ResearchLevel(listOf("quick", "standard", "deep", "deepest")[i], listOf("Quick", "Standard", "Deep", "Deepest")[i], listOf("Straight answer", "Looks it up", "Compares several sources", "Keeps digging, tells you when done")[i], model, effort, ResearchModel(provider, model.lowercase(), model)) })
    private val services = listOf(
        service("chatgpt", "ChatGPT", "openai-codex", listOf("Sol" to "low", "Sol" to "medium", "Astra" to "medium", "Astra" to "high")), service("claude", "Claude", "anthropic", listOf("Sonnet" to "low", "Sonnet" to "medium", "Opus" to "medium", "Opus" to "high")),
        service("gemini", "Gemini", "google", listOf("Hydrogen" to "low", "Neon" to "medium", "Carbon" to "medium", "Carbon" to "high")))

    @Before fun ready() {
        was = PiUiScale.scalePercent
        on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, PiUiScale.NATIVE_PERCENT); AgentStore.resetForTest(on.targetContext) }
        on.targetContext.getSharedPreferences("pi_panes.v1", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        rule.runOnUiThread {
            @Suppress("DEPRECATION") rule.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            vm = PiSessionViewModel(rule.activity.application, SessionPlace.Research); AppTabs.place = AppTab.Research
            AgentStore.receive(Json.parseToJsonElement("""{"kind":"agent","engine":"pi","now":$now,"id":"assistant","name":"Cpt. Barnacles","link":"live","mood":"idle","version":null,"openUrl":"","activity":null,"writing":"","unread":false,"unprompted":false,"finishedLongAt":null,"stopping":false,
                "messages":[],"waiting":[],"olderCursor":null,"artwork":"t1","driving":null,"files":true,"model":{"here":"","now":{"id":"c/o","name":"Opus 5.6"},"choices":[]},"made":true}""").jsonObject)
            ResearchStore.showForTest(services, ResearchChoice("claude", "deep"), rows.mapIndexedNotNull { i, r -> r.said?.let { sessionRecordKey(file(i).path) to it } }.toMap())
            val list = rows.mapIndexed { i, r -> SessionSummary(file = file(i), id = file(i).name.substringAfter('_').removeSuffix(".jsonl"), cwd = "/root/knowledge", cwdShort = "~/knowledge", pathShort = "~/$i", startedAt = now - r.ago - hour, lastActivityAt = now - r.ago, name = r.title, firstMessage = r.title, messageCount = 2, parentSession = null) }
            vm._sessionList.value = vm._sessionList.value.copy(rows = list, total = list.size, loading = false)
            for (i in 1 downTo 0) if (PinnedSessionsStore.keys.none { sessionRecordKey(it) == sessionRecordKey(file(i).path) }) PinnedSessionsStore.toggle(on.targetContext, file(i).path)
        }
    }
    @After fun back() = on.runOnMainSync {
        for (i in 0..1) PinnedSessionsStore.keys.filter { sessionRecordKey(it) == sessionRecordKey(file(i).path) }.forEach { PinnedSessionsStore.toggle(on.targetContext, it) }
        PiUiScale.setScalePercent(on.targetContext, was); AgentStore.resetForTest(null); AppTabs.place = AppTab.Agents
    }

    private fun page(n: Int, host: String, done: Boolean = true) = ToolCall("p$n", 0, "p$n", "fetch_content", Json.parseToJsonElement("""{"url":"https://$host/$n"}""").jsonObject, if (done) ToolStatus.Success else ToolStatus.Pending,
        details = Json.parseToJsonElement("""{"title":"${listOf("Heat pump water heaters", "Installation manual, 50 gallon", "Lowest air temperatures", "Two winters in an unheated garage").getOrElse(n - 1) { "A page" }}"}"""))
    private fun note(n: Int) = ToolCall("n$n", 0, "n$n", "knowledge_open", Json.parseToJsonElement("""{"ref":"House/Garage.md"}""").jsonObject, ToolStatus.Success)
    private fun put(chat: Int, working: Boolean, items: List<TranscriptItem>, open: Boolean = true) = rule.runOnUiThread {
        val opus = Engine.models[0].copy(id = "opus", name = "Opus", provider = "anthropic")
        vm._state.value = vm._state.value.let { it.copy(boot = Boot.Ready, transcript = items, models = Engine.models, revision = it.revision + 1, streaming = working, meta = it.meta.copy(sessionFile = file(chat).path, sessionName = rows[chat].title, model = opus, thinkingLevel = "medium", messageCount = items.size)) }
        if (open) vm.requestNav(NavRequest.Chat)
    }
    private fun show(dark: Boolean = true) {
        rule.runOnUiThread { applyPiSystemBars(rule.activity.window, dark = dark) }
        rule.setContent { OwnersTheme(dark) { AppTabFrame(AppTab.Research, {}) { ResearchPage(vm, WindowInsets.statusBars.asPaddingValues(), false) } } }; rule.waitForIdle()
    }
    private val names = mapOf("slim-row" to (1..11).map { "row-$it" }) + listOf("research-field" to "text", "research-box" to "message-box", "research-attach" to "attach", "research-level" to "level", "research-send" to "send", "chat-title" to "title", "chat-more" to "menu",
        "pi-tab-bar" to "tabs", "pi-tab-rail" to "tabs", "pane-handle" to "handle", "research-list-button" to "toggle-list", "research-deeper" to "deeper", "research-second" to "second", "research-copy" to "copy", "research-limit" to "at-limit", "research-limit-ask-chatgpt" to "ask-chatgpt",
        "research-limit-ask-gemini" to "ask-gemini", "research-limit-again" to "try-again", "research-older" to "older", "research-reading" to "looked", "research-reads" to "read", "research-after" to "after", "research-other-models" to "other-models", "research-search-open" to "search", "research-levels" to "think-menu").associate { (a, b) -> a to listOf(b) } +
        listOf("agents", "artifacts", "research", "feed", "coding").associate { "tab:$it" to listOf("tab-$it") }
    private fun keep(name: String) = keepBoardPicture(rule, rule.activity.window.decorView, "research-$name", names)
    private fun tap(tag: String) { rule.onAllNodesWithTag(tag, useUnmergedTree = true).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

    private val question = UserMessage("u1", now, "Do heat pump water heaters work in a garage that gets cold in January? Check my notes too.")
    private val short = UserMessage("u1", now, "Do heat pump water heaters work in a garage that gets cold?")
    private val read = listOf(page(1, "energy.example"), page(2, "maker.example"), page(3, "other-maker.example"), page(4, "forum.example"), note(5))
    private val answer = AssistantText("a1", now, """**Yes, as long as the garage stays above about 40 °F.** Below that you still have hot water, but it is made by plain electric heating, and the saving is gone for as long as the cold lasts. [1] [2]

| Garage | What heats the water | Power it takes |
|---|---|---|
| Above 40 °F | Heat pump | A half to a third |
| Below 40 °F | Electric element | As much as a plain electric one |

Three things to look at in yours:

1. **Air.** It needs about 1,000 cubic feet around it. [1] A one-car garage has more than that.
2. **Cold.** It blows out cool, dry air, so the garage gets a little colder in winter.
3. **Water.** It takes moisture out of the air, which needs a drain or a small pump. [2]

Your own note says that the garage was down to 34 °F one morning in January. [3] Expect some days on the electric element, and a normal saving for the rest of the year.

```pi-ui
{"type":"sources","items":[{"n":1,"title":"Heat pump water heaters","kind":"web","ref":"https://energy.example/water/heat-pump","excerpt":"Works between 40 and 90 °F, with 1,000 cubic feet of air around it."},{"n":2,"title":"Installation manual, 50 gallon","kind":"web","ref":"https://maker.example/50g/manual.pdf","excerpt":"Below its lowest air temperature it changes to the electric elements."},{"n":3,"title":"Garage","kind":"notes","ref":"House/Garage.md","excerpt":"Your note from March: 34 °F on the coldest morning in January."}]}
```""")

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

    private fun home() = put(2, true, listOf(UserMessage("u0", now, rows[2].title)) + (1..14).map { page(it, "shop$it.example") }, open = false)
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
    @Test fun upright657() { put(3, false, listOf(short) + read + answer); show(); keep("upright") }
}

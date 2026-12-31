package app.pi.goldens

import android.content.Context
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import app.pi.protocol.AssistantText
import app.pi.protocol.ErrorText
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.session.SessionSummary
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.belowPage
import app.pi.studio.library.sessionRecordKey
import app.pi.studio.research.ResearchChoice
import app.pi.studio.research.ResearchLevel
import app.pi.studio.research.ResearchModel
import app.pi.studio.research.ResearchPage
import app.pi.studio.research.ResearchService
import app.pi.studio.research.ResearchStore
import app.pi.ui.Boot
import app.pi.ui.NavRequest
import app.pi.ui.PiSessionViewModel
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs
import app.pi.ui.screens.PinnedSessionsStore
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToIndex
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** The earlier questions, the levels and the answer of the board research-tab, for its comparison and for the goldens. */
internal object ResearchPractice {
    private val now get() = System.currentTimeMillis(); private const val minute = 60_000L; private const val hour = 60 * minute; private const val day = 24 * hour

    class Row(val title: String, val ago: Long, val said: String?)
    val rows = listOf(
        Row("Which eyepiece for the small telescope?", 9 * day, "The 10 mm gives 80 times. The 6 mm only on steady nights."), Row("Flying with spare batteries", 10 * day, "In the cabin, under 100 Wh each, with the contacts covered."),
        Row("A quiet dishwasher for an open kitchen", 0, null), Row("Heat pump water heater in a cold garage", 12 * minute, "Yes, above about 40 °F. Below that it heats like a plain electric one."), Row("What did we decide about the fence?", 3 * hour, "Cedar, six feet high, after the last frost. From your notes."),
        Row("How long does opened olive oil keep?", day, "Best within about three months, dark and cool."), Row("Why does the sky turn green before some storms?", 2 * day, "Not settled. Low red sunlight through a deep, wet cloud fits best."),
        Row("A paper on screens and sleep in plain words, with what the authors say it does not show", 3 * day, "A small study. It shows a delay in falling asleep, not worse sleep."), Row("Sync or backup?", 4 * day, "Sync copies your mistakes too. A backup still has yesterday."),
        Row("Can the old router do Wi-Fi 6?", 5 * day, "No. It is a Wi-Fi 5 router, and an update can’t change that."), Row("What is a curate’s egg?", 6 * day, "Something bad that is politely called good in parts."),
    ) + (1..23).map { Row("Older $it", (10 + it) * day, "Older.") }
    fun file(i: Int) = File("/x/knowledge-sessions/2026-12-01T00-00-00_%08d-0000-7000-8000-000000000000.jsonl".format(i))
    private fun service(id: String, name: String, provider: String, levels: List<Pair<String, String>>) = ResearchService(id, name, provider, levels.mapIndexed { i, (model, effort) ->
        ResearchLevel(listOf("quick", "standard", "deep", "deepest")[i], listOf("Quick", "Standard", "Deep", "Deepest")[i], listOf("Straight answer", "Looks it up", "Compares several sources", "Keeps digging, tells you when done")[i], model, effort, ResearchModel(provider, model.lowercase(), model)) })
    private val services = listOf(
        service("chatgpt", "ChatGPT", "openai-codex", listOf("Sol" to "low", "Sol" to "medium", "Astra" to "medium", "Astra" to "high")), service("claude", "Claude", "anthropic", listOf("Sonnet" to "low", "Sonnet" to "medium", "Opus" to "medium", "Opus" to "high")),
        service("gemini", "Gemini", "google", listOf("Hydrogen" to "low", "Neon" to "medium", "Carbon" to "medium", "Carbon" to "high")))

    fun fill(vm: PiSessionViewModel, context: Context) {
        ResearchStore.showForTest(services, ResearchChoice("claude", "deep"), rows.mapIndexedNotNull { i, r -> r.said?.let { sessionRecordKey(file(i).path) to it } }.toMap())
        val list = rows.mapIndexed { i, r -> SessionSummary(file = file(i), id = file(i).name.substringAfter('_').removeSuffix(".jsonl"), cwd = "/root/knowledge", cwdShort = "~/knowledge", pathShort = "~/$i", startedAt = now - r.ago - hour, lastActivityAt = now - r.ago, name = r.title, firstMessage = r.title, messageCount = 2, parentSession = null) }
        vm._sessionList.value = vm._sessionList.value.copy(rows = list, total = list.size, loading = false)
        for (i in 1 downTo 0) if (PinnedSessionsStore.keys.none { sessionRecordKey(it) == sessionRecordKey(file(i).path) }) PinnedSessionsStore.toggle(context, file(i).path)
    }
    fun clear(context: Context) = (0..1).forEach { i -> PinnedSessionsStore.keys.filter { sessionRecordKey(it) == sessionRecordKey(file(i).path) }.forEach { PinnedSessionsStore.toggle(context, it) } }
    fun put(vm: PiSessionViewModel, chat: Int, working: Boolean, items: List<TranscriptItem>, open: Boolean = true) {
        val opus = Engine.models[0].copy(id = "opus", name = "Opus", provider = "anthropic")
        vm._state.value = vm._state.value.let { it.copy(boot = Boot.Ready, transcript = items, models = Engine.models, revision = it.revision + 1, streaming = working, meta = it.meta.copy(sessionFile = file(chat).path, sessionName = rows[chat].title, model = opus, thinkingLevel = "medium", messageCount = items.size)) }
        if (open) vm.requestNav(NavRequest.Chat)
    }
    fun home() = listOf(UserMessage("u0", now, rows[2].title)) + (1..14).map { page(it, "shop$it.example") }

    fun page(n: Int, host: String, done: Boolean = true) = ToolCall("p$n", 0, "p$n", "fetch_content", Json.parseToJsonElement("""{"url":"https://$host/$n"}""").jsonObject, if (done) ToolStatus.Success else ToolStatus.Pending,
        details = Json.parseToJsonElement("""{"title":"${listOf("Heat pump water heaters", "Installation manual, 50 gallon", "Lowest air temperatures", "Two winters in an unheated garage").getOrElse(n - 1) { "A page" }}"}"""))
    private fun note(n: Int) = ToolCall("n$n", 0, "n$n", "knowledge_open", Json.parseToJsonElement("""{"ref":"House/Garage.md"}""").jsonObject, ToolStatus.Success)
    val question = UserMessage("u1", now, "Do heat pump water heaters work in a garage that gets cold in January? Check my notes too.")
    val short = UserMessage("u1", now, "Do heat pump water heaters work in a garage that gets cold?")
    val read = listOf(page(1, "energy.example"), page(2, "maker.example"), page(3, "other-maker.example"), page(4, "forum.example"), note(5))
    val answer = AssistantText("a1", now, """**Yes, as long as the garage stays above about 40 °F.** Below that you still have hot water, but it is made by plain electric heating, and the saving is gone for as long as the cold lasts. [1] [2]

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

}

private fun shown(id: String, title: String, items: List<TranscriptItem>, chat: Int = 3, working: Boolean = false, open: Boolean = true, then: Stage.() -> Unit = {}) = Golden("research/$id", title, false, {
    onMain {
        AgentStore.resetForTest(context); assistant(); AppTabs.place = AppTab.Research; newResearch()
        context.getSharedPreferences("pi_panes.v1", Context.MODE_PRIVATE).edit().clear().commit()
        ResearchPractice.fill(vm, context); ResearchPractice.put(vm, chat, working, items, open)
    }
}, then) { AppTabFrame(AppTab.Research, {}) { ResearchPage(vm, belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), false) } }

internal fun research() = with(ResearchPractice) {
    val done = listOf(short) + read + answer
    listOf(
        shown("home", "Research", home(), 2, working = true, open = false), shown("level", "How hard to think", home(), 2, working = true, open = false) { press("research-level") },
        shown("answer", "An answer", done), shown("read", "What it read", done) { rule.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(0); settle(); press("research-reading") },
        shown("limit", "A service at its limit", listOf(question, ErrorText("e1", now(), "You have hit your Claude usage limit. Try again in ~240 min."))),
    )
}

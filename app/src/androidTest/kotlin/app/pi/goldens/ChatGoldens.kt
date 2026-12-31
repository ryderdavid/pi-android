package app.pi.goldens

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.host.ExtPanel
import app.pi.protocol.AssistantText
import app.pi.protocol.CompactionMarker
import app.pi.protocol.ErrorText
import app.pi.protocol.ModelChange
import app.pi.protocol.Notice
import app.pi.protocol.PiResponses
import app.pi.protocol.SkillInvocation
import app.pi.protocol.ThinkingBlock
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.studio.DraftProjectSheet
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.belowPage
import app.pi.studio.chat.StudioSourcesSheet
import app.pi.studio.goal.Goal
import app.pi.studio.goal.GoalMessage
import app.pi.studio.goal.GoalNews
import app.pi.studio.goal.GoalRecord
import app.pi.studio.goal.GoalStore
import app.pi.studio.goal.GoalView
import app.pi.studio.jobs.JobEnd
import app.pi.studio.jobs.JobInfo
import app.pi.studio.jobs.JobLine
import app.pi.studio.jobs.JobsPlace
import app.pi.studio.jobs.JobsRules
import app.pi.studio.jobs.JobStep
import app.pi.studio.jobs.JobsAnswer
import app.pi.studio.jobs.JobsSheet
import app.pi.studio.side.PinnedIdea
import app.pi.studio.side.SideChatStore
import app.pi.studio.side.SideItem
import app.pi.studio.side.SidePins
import app.pi.studio.side.SideView
import app.pi.remote.Workspace
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.chat.ActiveSystemPromptSheet
import app.pi.ui.chat.ChatAction
import app.pi.ui.chat.PiCommandSource
import app.pi.ui.chat.PiSlashCommand
import app.pi.ui.chat.ChangelogSheet
import app.pi.ui.chat.CommandPickerSheet
import app.pi.ui.chat.ContextSheet
import app.pi.ui.chat.ForkPickerSheet
import app.pi.ui.chat.LogoutPickerSheet
import app.pi.ui.chat.MessageRole
import app.pi.ui.chat.MessageTextSelectDialog
import app.pi.ui.chat.ModelPickerSheet
import app.pi.ui.chat.RenameSessionDialog
import app.pi.ui.chat.SessionStatsSheet
import app.pi.ui.chat.SessionToolsSheet
import app.pi.ui.chat.ThinkingPickerSheet
import app.pi.ui.extension.ExtensionDialog
import app.pi.ui.extension.ExtensionDialogHost
import app.pi.ui.extension.ExtensionDialogMethod
import app.pi.ui.genui.GenSource
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabs
import app.pi.ui.screens.AttachmentPickerSheet
import app.pi.ui.screens.ChatScreen
import app.pi.ui.screens.IdeaModeSheet
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private fun user(n: Int, text: String) = UserMessage("u$n", now() - 20 * MINUTE + n * 1000, text)
private fun reply(n: Int, text: String, writing: Boolean = false) = AssistantText("a$n", now() - 20 * MINUTE + n * 1000, text, writing)
private fun tool(n: Int, name: String, args: Map<String, String>, output: String, status: ToolStatus = ToolStatus.Success, diff: String? = null) =
    ToolCall("t$n", now() - 20 * MINUTE + n * 1000, "call$n", name, JsonObject(args.mapValues { JsonPrimitive(it.value) }), status, output, status == ToolStatus.Error, details = diff?.let { JsonObject(mapOf("diff" to JsonPrimitive(it))) }, durationMs = if (status == ToolStatus.Pending) null else 1_400, exitCode = if (name == "bash" && status != ToolStatus.Pending) (if (status == ToolStatus.Error) 1 else 0) else null)

private val RICH = """
## How the search works offline

The index is **on the phone**, so nothing waits for a connection. Three things are in it:

1. Articles, with their titles
2. Your highlights
3. Notes, also the long ones

| What | Entries | Time |
|---|---:|---:|
| Articles | 1,204 | 80 ms |
| Highlights | 10,310 | 240 ms |

> A highlight is found by its own words and by those around it.

```kotlin
fun search(words: String): List<Hit> =
    index.find(words).sortedByDescending { it.score }
```

The rest is in `SearchIndex.kt`. See [the plan](https://reader.example/plan) for what comes next.
""".trim()

private val PLAN = listOf<TranscriptItem>(user(1, "Write that down as a plan"), reply(2, """
This is what we agreed.

```pi-ui
{"type":"brief","title":"Search without a connection","repo":"reader","change":"offline-search","summary":"Articles, highlights and notes are found on the phone.","decisions":["The index is on the phone","Highlights are added when they are saved"],"tasks":["Build the index","Add highlights","Test without a connection"],"why":"The search needs a connection.","impact":"Reader only.","requirements":[{"capability":"search","name":"Offline search","behavior":"The search SHALL work offline","when":"there is no connection","then":"results appear"}]}
```
""".trim()))
internal val TALK = listOf<TranscriptItem>(user(1, "Make the search in the reader work without a connection"), reply(2, RICH))
private val WORK = listOf<TranscriptItem>(
    user(1, "Highlights are missing from the results. Can you fix that?"),
    ThinkingBlock("k2", now() - 19 * MINUTE, "The index is built from articles only. Highlights are stored apart, so they have to be added when they are saved.", streaming = false, level = "medium", elapsedMs = 4_200),
    tool(3, "read", mapOf("path" to "app/src/main/kotlin/reader/SearchIndex.kt"), "class SearchIndex(private val articles: ArticleStore) {\n    fun rebuild() = articles.all().forEach(::add)\n}"),
    tool(4, "edit", mapOf("path" to "app/src/main/kotlin/reader/SearchIndex.kt"), "Edited 1 block", diff = " 11 class SearchIndex(\n-12     private val articles: ArticleStore,\n+12     private val articles: ArticleStore,\n+13     private val highlights: HighlightStore,\n 14 ) {"),
    tool(5, "bash", mapOf("command" to "./gradlew :app:testDebugUnitTest --tests '*SearchIndexTest*'"), "SearchIndexTest > finds a highlight PASSED\nSearchIndexTest > finds a note PASSED\n\nBUILD SUCCESSFUL in 14s"),
    reply(6, "Highlights are in the index now, and both tests pass. New ones are added the moment you save them."),
)

internal fun PiSessionViewModel.put(items: List<TranscriptItem>, more: (PiSessionViewModel.UiState) -> PiSessionViewModel.UiState = { it }) {
    _state.value = more(_state.value.let { it.copy(boot = Boot.Ready, transcript = items, revision = it.revision + 1, models = Engine.models, meta = it.meta.copy(model = Engine.models[0], thinkingLevel = "medium", thinkingLevels = listOf("off", "low", "medium", "high", "xhigh"), sessionName = "Offline search finds highlights", sessionId = "s1", messageCount = items.size), stats = STATS) })
}
private val STATS = PiResponses.SessionStats("/root/.pi/agent/sessions/s1.jsonl", "s1", 6, 9, 14, 14, 43, PiResponses.TokenTotals(48_200, 9_640, 212_000, 18_400, 288_240), 0.84, PiResponses.ContextUsage(68_000, 200_000, 34.0))

private fun talk(id: String, title: String, items: List<TranscriptItem>, pages: Boolean = false, more: (PiSessionViewModel.UiState) -> PiSessionViewModel.UiState = { it }, then: Stage.() -> Unit = {}) = Golden("chat/$id", title, pages, {
    onMain { AgentStore.resetForTest(context); assistant(); AppTabs.place = AppTab.Coding; newChat(); vm.put(items, more); if (id != "phone") { PracticeMac.connect(context); vm._state.value = vm._state.value.copy(workspace = READER_ON_MAC) } }
}, then) { InCoding { ChatScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, {}) } }

internal fun chat() = listOf(
    talk("empty", "A new coding chat", emptyList()),
    talk("phone", "A chat on the phone itself", TALK),
    talk("conversation", "A coding chat", TALK, pages = true),
    talk("brief", "A plan to build from", PLAN, pages = true),
    talk("work", "Pi's work in a chat", WORK, pages = true),
    talk("running", "Pi at work", WORK.dropLast(1) + tool(7, "bash", mapOf("command" to "./gradlew :app:assembleDebug"), "> Task :app:compileDebugKotlin", ToolStatus.Pending), more = { it.copy(streaming = true) }),
    talk("job-line", "A background job above the message box", WORK, more = { it.copy(ext = it.ext.copy(widgets = listOf(ExtPanel(JobsRules.KEY, listOf("▸ Testing the offline search · 2:20", "   2/4 building the test app"))))) }),
    talk("writing", "Pi writes", listOf(user(1, "What is left to do?"), reply(2, "Two things are left. The index has to survive an update, and", true)), more = { it.copy(streaming = true) }).moving(),
    talk("notes", "Notes, errors and marks in a chat", listOf(
        user(1, "Go on"), ModelChange("m2", now(), "studio", "orion-large"), SkillInvocation("s3", now(), "release-notes", "One line for each change."), CompactionMarker("c4", now(), "The search works offline. Highlights are in the index.", 52_000),
        Notice("n5", now(), "The reader has a plan with two open tasks."), Notice("n6", now(), "The connection was away for a moment.", Notice.Tone.Warning), tool(7, "bash", mapOf("command" to "npm test"), "1 failing\n  highlights survive an update", ToolStatus.Error), ErrorText("e8", now(), "The model did not answer.", "503 from the provider"),
    )),
    talk("menu", "The menu of a chat", TALK, pages = true) { press("More actions") },
    talk("message-actions", "What can be done with a message", TALK) { hold("Make the search in the reader work without a connection") },
    sheet("question", "An extension asks: choose") { ExtensionDialogHost(ExtensionDialog("d", ExtensionDialogMethod.Select, "Which index should it use?", options = listOf("The one on the phone", "The one on the Mac", "Both")), 0) { _, _ -> } },
    talk("confirm", "An extension asks: yes or no", TALK) { onMain { vm._state.value = vm._state.value.copy(extensionDialog = ExtensionDialog("d", ExtensionDialogMethod.Confirm, "Build the index again?", "It takes about a minute. The old one stays until it is done.")) }; settle(900) },
    sheet("input", "An extension asks: words") { ExtensionDialogHost(ExtensionDialog("d", ExtensionDialogMethod.Input, "Name of the new list", placeholder = "Winter reading"), 0) { _, _ -> } },
)

private fun sheet(id: String, title: String, pages: Boolean = false, items: List<TranscriptItem> = TALK, before: Stage.() -> Unit = {}, then: Stage.() -> Unit = {}, content: @androidx.compose.runtime.Composable Stage.() -> Unit) =
    Golden("chat/$id", title, pages, { onMain { AgentStore.resetForTest(context); AppTabs.place = AppTab.Coding; newChat(); vm.put(items) { it.copy(workspace = READER_ON_MAC) }; PracticeMac.connect(context); if (id in ENGINE) vm.session = Engine.session() }; before() }, then) { InCoding { ChatScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, {}) }; content() }

private val ENGINE = setOf("system-prompt", "changelog", "logout")
private val JOB_LINES = listOf(JobLine("Testing the offline search", "2:20", "building the test app", 2, 4))
private fun jobs(): JobsAnswer {
    val began = now() - 140_000
    return JobsAnswer(now(), listOf(
        JobInfo("j-0", "Building the reader", began - 900_000, began, listOf(JobStep(1, 1, "Building", began - 900_000)), listOf("BUILD SUCCESSFUL"), end = JobEnd(at = began - 500_000, code = 0)),
        JobInfo("j-1", "Testing the offline search", began, began + 1_200_000, listOf(JobStep(1, 4, "Tests on the Mac", began), JobStep(2, 4, "building the test app", began + 41_000)), (1..12).map { "line $it of what the job wrote" }),
    ))
}
private const val GOAL = "Finish offline search in the reader: articles, highlights and notes are found without a connection, the two failing import tests are fixed, and nothing already saved is lost."
private fun goal(paused: Boolean) = GoalView(Goal(GOAL, turns = 1, cost = 4.12, since = now() - 29 * MINUTE), GoalRecord.Said(now(), if (paused) GoalMessage(GoalNews.Paused, "The owner needs to open the app.") else GoalMessage(GoalNews.Unmet, "The last test run only searched articles and notes.")), 0.86, paused = paused)

internal fun chatSheets(): List<Golden> = listOf(
    sheet("models", "Choose a model") { ModelPickerSheet(Engine.models, Engine.models[0], false, { _, _ -> }, {}, {}, onManageProviders = {}, scopedModelCount = 2, onManageScopedModels = {}) },
    sheet("thinking", "Choose how much it thinks") { ThinkingPickerSheet(listOf("off", "low", "medium", "high", "xhigh"), "medium", { _, _ -> }, {}) },
    sheet("stats", "Numbers of a session", pages = true) { SessionStatsSheet(vm._state.value) {} },
    sheet("context", "How full the context is", pages = true) { ContextSheet(vm._state.value, {}, {}, {}) },
    sheet("tools", "Session and queue", pages = true) { SessionToolsSheet(vm._state.value, {}, {}, {}, {}, {}, {}, {}, {}) },
    sheet("fork", "Fork from a message") { ForkPickerSheet(listOf(PiResponses.ForkMessage("1", "Make the search in the reader work without a connection"), PiResponses.ForkMessage("2", "Keep it under a second")), {}, {}) },
    sheet("rename", "Rename a session") { RenameSessionDialog("Offline search finds highlights", {}, {}) },
    sheet("system-prompt", "The system prompt") { ActiveSystemPromptSheet(vm, {}, {}) },
    sheet("changelog", "What is new in Pi") { ChangelogSheet(vm) {} },
    sheet("logout", "Sign out of a provider") { LogoutPickerSheet(vm, {}, {}) },
    sheet("commands", "Commands", pages = true) { CommandPickerSheet(commands(), {}, {}) },
    sheet("attach", "Attach") { AttachmentPickerSheet(true, 0, 8, {}, {}, {}, {}, {}) },
    sheet("idea-mode", "Idea mode") { IdeaModeSheet(true, {}, {}) },
    sheet("history", "Earlier messages to pick from") { Hidden("app.pi.ui.screens.ChatScreenKt", "PromptHistorySheet", listOf("Make the search in the reader work without a connection", "Keep it under a second", "What is left to do?"), { _: String -> }, {}) },
    sheet("select-text", "Select text") { MessageTextSelectDialog(MessageRole.Assistant, RICH, null) {} },
    sheet("sources", "Sources") { StudioSourcesSheet(listOf(GenSource(1, "Plan for the search", "notes", "Reader/Plan.md", "The index is on the phone."), GenSource(2, "Full text search", "web", "https://search.example/fts", "How an index ranks its hits.")), null, {}, {}, {}) },
    sheet("project", "Folder of a new chat", items = emptyList()) { DraftProjectSheet("repo:reader", listOf("repo:reader", "repo:notes"), { listOf(Workspace("repo:reader", "reader", "/Users/you/Code/reader"), Workspace("repo:notes", "notes", "/Users/you/Code/notes"), Workspace("repo:observatory", "observatory", "/Users/you/Code/observatory")) }, {}, {}) },
    sheet("jobs", "One background job") { JobsSheet(JobsPlace.One("Testing the offline search"), JOB_LINES, { _, _ -> jobs() }) {} },
    sheet("jobs-recent", "Recent background jobs") { JobsSheet(JobsPlace.Recent, JOB_LINES, { _, _ -> jobs() }) {} },
    sheet("goal", "The goal of a chat", pages = true, then = { onMain { poke(vm.goals, "view", goal(false)); poke(vm.goals, "page", GoalStore.Page.Goal) } }) {},
    sheet("goal-paused", "A goal that waits for you", pages = true, then = { onMain { poke(vm.goals, "view", goal(true)); poke(vm.goals, "page", GoalStore.Page.Goal) } }) {},
    sheet("goal-new", "Set a goal", then = { onMain { poke(vm.goals, "page", GoalStore.Page.Form) } }) {},
    sheet("side", "Side chat", before = { side(SideChatStore.Page.Thread) }) {},
    sheet("side-pins", "Side chat: pinned for later", before = { side(SideChatStore.Page.Pins) }) {},
)

private fun commands() = listOf("model" to "Choose the model", "thinking" to "Choose how much it thinks", "compact" to "Make room in the context", "tree" to "Go back to an earlier message", "goal" to "Work until something is true", "review" to "Look at the last change with fresh eyes").map { (n, d) -> PiSlashCommand(n, d, if (n == "review") PiCommandSource.Prompt else PiCommandSource.Builtin, if (n == "review") "u" else null, ChatAction.Prompt) }

private fun Stage.side(page: SideChatStore.Page) = onMain {
    val s = vm.sideChat
    poke(s, "view", SideView("s", listOf(SideItem("1", "owner", "What does the index weigh?", now() - 5 * MINUTE), SideItem("2", "side", "About 6 MB for your library. It grows by roughly 5 KB for each article.", now() - 4 * MINUTE)), pins = SidePins(true, "reader")))
    poke(s, "open", true); poke(s, "page", page); poke(s, "pins", listOf(PinnedIdea(id = "rdr-21", title = "Search inside pictures", at = now() - 2 * DAY)))
}

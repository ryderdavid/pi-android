package app.pi.goldens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pi.protocol.EntryMeta
import app.pi.protocol.PiResponses
import app.pi.protocol.SessionTreeNode
import app.pi.protocol.parseSessionEntry
import app.pi.remote.StudioApi
import app.pi.remote.Workspace
import app.pi.ui.screens.ArchiveReason
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.belowPage
import app.pi.studio.builds.BuildChat
import app.pi.studio.builds.ReadyWork
import app.pi.studio.builds.StudioBuilds
import app.pi.studio.changes.Change
import app.pi.studio.changes.ChangePage
import app.pi.studio.changes.ChangeRules
import app.pi.ui.PiSessionViewModel
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs
import app.pi.ui.navigation.ChatListPlace
import app.pi.ui.navigation.LocalChatListPlace
import app.pi.ui.screens.ArchivedSessionGroup
import app.pi.ui.screens.ArchivedSessionRow
import app.pi.ui.screens.ArchivedSessionsSheet
import app.pi.ui.screens.ArchivedSessionsStore
import app.pi.ui.screens.DrawerViewMode
import app.pi.ui.screens.MacProjectPicker
import app.pi.ui.screens.SessionGroup
import app.pi.ui.screens.SessionGroupCollapse
import app.pi.ui.screens.SessionsScreen
import app.pi.ui.screens.SessionsView

private fun rows(root: String) = listOf(
    session("a", "reader", "Offline search finds highlights", 2, root), session("b", "keyboard", "Keyboard lags on the first letter", 6, root), session("c", "reader", "Pictures open at full size", 90, root),
    session("d", "observatory", "Fewer stories, better ones", 200, root), session("e", "notes", "Notes open without the ending", 2000, root), session("f", "reader", "An old one", 20_000, root),
)
@Composable internal fun InCoding(content: @Composable () -> Unit) = AppTabFrame(AppTab.Coding, {}) { CompositionLocalProvider(LocalChatListPlace provides ChatListPlace.Page, content = content) }

private fun list(id: String, title: String, view: SessionsView = SessionsView.List, data: (PiSessionViewModel) -> Unit = {}, then: Stage.() -> Unit = {}) = Golden("coding/$id", title, false, {
    onMain {
        AgentStore.resetForTest(context); assistant(); AppTabs.place = AppTab.Coding; newChat()
        SessionGroupCollapse.project = null; SessionGroupCollapse.olderShown = false; ArchivedSessionsStore.setDrawerViewMode(context, if ("project" in id && id != "sessions-project") DrawerViewMode.ByProject else DrawerViewMode.Recent)
        vm._sessionList.value = vm._sessionList.value.copy(rows = rows(if (id == "sessions-phone") "/root" else "/Users/you/Code"), total = 6, loading = false); data(vm)
        if (id != "sessions-phone") { PracticeMac.connect(context); vm._state.value = vm._state.value.copy(workspace = READER_ON_MAC) }
    }
}, then) { InCoding { SessionsScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, view) } }

private fun change(id: String, title: String, project: String, stage: String, at: Long, version: String? = null, needs: Int = 0, request: String? = null, ready: String? = null, done: Int = 0, total: Int = 0, folded: String? = null) =
    Change(id, id, title, project, stage, at = now() - at, version = version, needs = needs, request = request, ready = ready, done = done, total = total, folded = folded)
private fun changes() = listOf(
    change("one", "Search works offline", "reader", "installed", 36 * MINUTE, "149", 1, "Switch the network off and look for a highlight"), change("two", "Dictation uses less of the processor", "keyboard", "installed", 2 * DAY, "1.10", 1, "Dictate for a minute"),
) + (3..6).map { change("i$it", "One more, number $it", "reader", "installed", 3 * DAY, "14$it") } + listOf(
    change("m1", "Pictures open at full size", "reader", "main", 5 * HOUR, ready = "r1"), change("m2", "Quieter lock screen", "reader", "main", 7 * HOUR, ready = "r2"),
    change("w1", "Notes keep their ending", "notes", "work", 0, done = 4, total = 15), change("w2", "Ask questions about a chart", "observatory", "work", 3 * HOUR, done = 14, total = 16),
    change("p1", "Hand work to several helpers at once", "observatory", "planned", 5 * DAY), change("q1", "Export a chat as a page", "reader", "planned", 16 * DAY, folded = "quiet"),
)
private fun changesPage(id: String, title: String, pages: Boolean, page: ChangePage, then: Stage.() -> Unit = {}) = Golden("coding/$id", title, pages, {
    fun ready(id: String) = ReadyWork(id, "reader", id, 0, BuildChat("c-$id", "/s/2026_c-$id.jsonl", "repo:reader"))
    onMain { AgentStore.resetForTest(context); assistant(); AppTabs.place = AppTab.Coding; newChat(); vm._state.value = vm._state.value.copy(workspace = READER_ON_MAC); PracticeMac.connect(context); StudioBuilds.showForTest(listOf(ready("r1"), ready("r2"))) }
    PracticeMac.answers["/api/v1/changes"] = ChangeRules.json.encodeToString(ChangePage.serializer(), page.copy(board = true, counts = emptyMap(), items = page.items.map { row ->
        row.copy(lane = when (row.stage) { "installed" -> "delivered"; "main" -> "pending"; else -> "work" }, tests = if (row.stage == "work") "unknown" else "passed",
            installed = row.stage == "installed", checks = row.needs, required = listOf("phone"), verified = if (row.stage == "installed") listOf("phone") else emptyList(), left = listOf("check"))
    })); PracticeMac.answers["/api/v1/changes/one"] = DETAIL
}, { settle(1_200); then() }) { InCoding { SessionsScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, SessionsView.Changes) } }

private val DETAIL get() = """{"id":"one","name":"offline-search","title":"Search works offline","project":"reader","stage":"installed","lane":"delivered","tests":"passed","checks":1,"at":${now() - 36 * MINUTE},"version":"149","branch":"feat/offline-search","commit":"3f9c21ab77","needs":1,"done":9,"total":9,"open":1,
    "planned":${now() - 4 * DAY},"landed":${now() - 5 * HOUR},"built":true,"installed":true,"docs":["proposal.md","design.md","tasks.md"],"issues":[{"id":"rdr-12","title":"Find highlights without a connection","status":"closed"},{"id":"rdr-14","title":"The index survives an update","status":"open"}],
    "events":[],"requests":[{"text":"Switch the network off and look for a highlight","file":"/s/a.jsonl","key":"signoff:1"}],"chatCount":1,"chats":[]}"""

private fun node(id: String, parent: String?, role: String, text: String, children: List<SessionTreeNode> = emptyList(), label: String? = null) =
    SessionTreeNode(parseSessionEntry(json("""{"type":"message","id":"$id","parentId":${parent?.let { "\"$it\"" }},"timestamp":"${ago(HOUR)}","message":{"role":"$role","content":[{"type":"text","text":"$text"}],"timestamp":${now() - HOUR}}}""")), children, label, null)
private fun tree() = PiResponses.TreePage(listOf(node("1", null, "user", "Make the search work without a connection", listOf(node("2", "1", "assistant", "I'll start with the index of the highlights.", listOf(
    node("3", "2", "user", "Keep it under a second", listOf(node("4", "3", "assistant", "It takes 240 ms for 10,000 highlights."))), node("5", "2", "user", "Try it with the notes as well", listOf(node("6", "5", "assistant", "Notes are in the same index now.")), "The better way"),
))))), "6")

private fun picker(id: String, title: String, vararg into: String, then: Stage.() -> Unit = {}) = Golden("coding/$id", title, false, {}, { for (name in into) press("folder-row:$name"); then() }) {
    val root = "/Users/you/Code"; val src = "reader/app/src"
    val folders = mapOf("" to listOf("keyboard", "notes", "observatory", "reader"), "reader" to listOf("app", "docs"), "reader/app" to listOf("src"), src to listOf("androidTest", "main", "test"), "$src/main" to listOf("assets", "kotlin", "res"))
    MacProjectPicker(read = { _, path, _ -> StudioApi.FolderLevel(root, path, true, folders[path].orEmpty().map { StudioApi.MacFolder(it, folders["$path/$it".trimStart('/')].orEmpty().size) }) },
        select = { _, path -> val w = Workspace("repo:$path", path, "$root/$path"); StudioApi.FolderSelection(w, listOf(w)) }, onDismiss = {}) { _, _ -> }
}

internal fun coding() = listOf(
    Golden("coding/recent", "Recent sessions from the Coding tab", false, {
        onMain {
            AgentStore.resetForTest(context); assistant(); AppTabs.place = AppTab.Coding
            newChat(); vm.put(TALK)
            val chats = rows("/Users/you/Code").map { if (it.id == "a") it.copy(id = "s1", isCurrent = true) else it }
            vm._sessionList.value = vm._sessionList.value.copy(rows = chats, total = chats.size, loading = false)
        }
    }, { holdLabel("Recent sessions") }) {
        AppTabFrame(AppTab.Coding, {}, codingMenu = { dismiss ->
            app.pi.ui.screens.RecentCodingMenu(vm, true, dismiss) {}
        }) { app.pi.ui.screens.ChatScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, {}) }
    },
    list("sessions", "Sessions"),
    list("sessions-search", "Sessions: search") { press("sessions-search-open") },
    list("sessions-older", "Sessions: older than a week") { press("sessions-older") },
    list("sessions-project", "Sessions of one project") { press("project-filter"); press("project-filter:reader") },
    list("session-menu", "The menu of a session") { press("slim-row-more") },
    list("sessions-by-project", "Sessions, project by project"),
    list("project-menu", "What can be done with a project's sessions") { holdLabel("Project actions", 1) },
    list("sessions-phone", "Sessions, without a Mac"),
    list("tree", "Session tree", SessionsView.Tree, { vm -> vm._state.value = vm._state.value.copy(tree = tree()) }),
    list("tree-entry", "One message in the session tree", SessionsView.Tree, { vm -> vm._state.value = vm._state.value.copy(tree = tree()) }) { press("Try it with the notes as well") },
    Golden("coding/sessions-archived", "Archived sessions", false) {
        val old = listOf(session("x", "reader", "Import from the old reader", 60_000), session("y", "reader", "First sketch of the search", 80_000))
        ArchivedSessionsSheet(listOf(ArchivedSessionGroup(SessionGroup("/Users/you/Code/reader", "reader", old, false), old.map { ArchivedSessionRow(it, ArchiveReason.ManualSession) }, projectArchived = false, rolledUp = false)), {}, { _, _ -> }, {}, { _, _ -> }, {})
    },
    changesPage("changes", "Changes", true, ChangePage(needs = 2, total = 12, items = changes(), closedToday = 2, counts = mapOf("installed" to 6), projects = listOf("reader", "notes"))),
    changesPage("changes-none", "Changes: nothing to show", false, ChangePage()),
    changesPage("change", "One change", true, ChangePage(needs = 2, total = 12, items = changes(), projects = listOf("reader", "notes"))) { press("Search works offline"); settle(1_200) },
    picker("mac-folder", "Mac folder", "reader", "app", "src"),
    picker("mac-folder-new", "Mac folder: a new one", "reader") { press("folder-new") },
)

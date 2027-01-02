package app.pi.ui.screens

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.goldens.*
import app.pi.protocol.AssistantText
import app.pi.protocol.UserMessage
import app.pi.studio.OwnersTheme
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.CodingRow
import app.pi.studio.agent.StudioCoding
import app.pi.studio.agent.belowPage
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.studio.attention.StudioAttention
import app.pi.studio.builds.BuildChat
import app.pi.studio.builds.ReadyWork
import app.pi.studio.builds.StudioBuilds
import app.pi.studio.changes.*
import app.pi.studio.keepBoardPicture
import app.pi.ui.PiSessionViewModel
import app.pi.ui.a2ui.SignOffDrafts
import app.pi.ui.a2ui.SignOffMarks
import app.pi.ui.navigation.*
import app.pi.ui.theme.*
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** The app's actual Sessions screen and HTTP client. Only the remote records are examples. */
class ChangesPaneTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext
    private val scale = PiUiScale.scalePercent
    private val wide get() = context.resources.configuration.screenWidthDp >= 760
    private val small get() = context.resources.configuration.screenWidthDp < 380
    private val ids = listOf("daemon", "web", "search")
    private lateinit var vm: PiSessionViewModel
    /** Folded, the page is the Sessions drawer, which a swipe to the left pushes out. */
    private lateinit var drawer: SessionDrawerMotion
    private var drawerOpen = true
    private var guarded = true
    private var dark by mutableStateOf(false)
    private val data by lazy {
        val text = inst.context.assets.open("kanban-11.json").bufferedReader().use { it.readText() }
        Json.parseToJsonElement(text).jsonArray.map { it.jsonObject }
    }
    private val rows by lazy { data.map { ChangeRules.json.decodeFromJsonElement<Change>(it) } }
    private fun serve(items: List<Change>, new: Set<String> = emptySet()) {
        val page = ChangePage(board = true, items = items, total = items.size, projects = rows.map { it.project }.distinct(),
            counts = items.groupingBy { it.lane }.eachCount(), needs = items.count { it.needsReview }, requests = new)
        PracticeMac.answers["/api/v1/changes"] = ChangeRules.json.encodeToString(ChangePage.serializer(), page)
    }
    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)
    private fun await(tag: String) {
        rule.waitUntil(6_000) { rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }
    private fun press(tag: String) {
        await(tag); node(tag).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
    }
    private fun there(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    /** A real touch next to an open menu, which closes it. */
    private fun beside() { inst.uiAutomation.executeShellCommand("input tap 8 ${context.resources.displayMetrics.heightPixels * 2 / 3}").close(); Thread.sleep(700); rule.waitForIdle() }
    /** One menu, which stays open. */
    private fun choose(word: String) { rule.onNode(hasText(word) and hasAnyAncestor(hasTestTag("place-filter-menu"))).performClick(); rule.waitForIdle() }
    private fun status(word: String) { press("place-filter"); choose(word); beside() }
    private fun keep(name: String) {
        val keys = listOf("fold-0", "compare-0", "quote-0", "daemon-0", "export-0", "sync-1", "mic-0", "rename-0", "web-0", "fold-1", "draft-0", "recent-0", "backup-0", "search-0", "clean-0", "paths-0", "voice-0", "retry-0", "sync-0")
        keepBoardPicture(rule, rule.activity.window.decorView, "kanban-$name", mapOf(
            "slim-row" to keys.map { "row-$it" }, "slim-row-more" to keys.map { "more-$it" },
            "sessions-list" to listOf("session-list"), "sessions-entry" to listOf("start-bar"),
            "sessions-entry-project" to listOf("start-place"), "sessions-entry-send" to listOf("new-send"),
            "sessions-entry-field" to listOf("begin"), "signoff:c0" to listOf(if (small) "check-search-0" else "check-daemon-0"),
            "signoff:c1" to listOf(if (small) "check-search-1" else "check-daemon-1"),
            "signoff:c2" to listOf("check-search-2"),
            "signoff-note:c1" to listOf("note-search-1"),
            "sessions-part:working" to listOf("working-heading"), "sessions-part:recent" to listOf("recent-heading"),
            "place-pill" to listOf("pill"), "view-list" to listOf("view-sessions"), "project-filter" to listOf("filter"), "place-filter" to listOf("filter"), "changes-needs" to listOf("needs-line"), "place-filter-menu" to listOf("filter-menu"), "pi-tab-bar" to listOf("tabs"), "changes-search" to listOf("search"), "sessions-search-open" to listOf("search"),
            "signoff-send" to listOf(if (small) "submit-search" else "submit-daemon"),
        ))
    }
    private fun setup(sessions: Boolean = false) {
        dark = small
        val all = listOf("fold" to 0, "compare" to 2, "quote" to 3, "daemon" to 5, "export" to 8, "sync" to 12,
            "mic" to 17, "rename" to 23, "web" to 38, "fold" to 52, "draft" to 74, "recent" to 135,
            "backup" to 183, "search" to 240, "clean" to 370, "paths" to 450, "voice" to 960, "retry" to 1500,
            "sync" to 3600, "audit" to 11520, "map" to 18800)
        val chats = all.map { (id, age) ->
            val i = rows.indexOfFirst { it.id == id }
            val index = if (age == 12 || age == 52) 1 else 0
            val name = data[i].getValue("chats").jsonArray[index].jsonObject.getValue("name").jsonPrimitive.content
            session("$id-$index", rows[i].project, name, age.toLong()).copy(isCurrent = wide && id == "quote")
        }
        rows.forEachIndexed { i, c -> PracticeMac.answers["/api/v1/changes/${c.id}"] = data[i].toString() }
        val workspaces = rows.map { it.project }.distinct().joinToString { """{"id":"repo:$it","name":"$it","path":"/Users/you/Code/$it"}""" }
        PracticeMac.answers["/api/v1/workspaces"] = """{"workspaces":[$workspaces]}"""
        serve(rows)
        rule.runOnUiThread {
            PiUiScale.setScalePercent(context, PiUiScale.NATIVE_PERCENT)
            applyPiSystemBars(rule.activity.window, dark)
            AgentStore.resetForTest(context); assistant(); AppTabs.place = AppTab.Coding
            app.pi.studio.research.ResearchStore.showForTest(emptyList(), null, emptyMap())
            SessionGroupCollapse.project = null; SessionGroupCollapse.olderShown = false
            ArchivedSessionsStore.setDrawerViewMode(context, DrawerViewMode.Recent)
            vm = PiSessionViewModel(rule.activity.application)
            PracticeMac.connect(context)
            val now = System.currentTimeMillis()
            vm.put(listOf(
                UserMessage("u", now - 10000, "Can I quote just one line from a long answer?"),
                AssistantText("a", now - 9000, "Select the line you want to reply to, then choose Quote. The selected words go into the message box.", false),
                UserMessage("v", now - 8000, "What happens if I already started a reply?"),
                AssistantText("b", now - 7000, "**Your draft stays in place.** The quote goes above it, separated by a blank line. You can edit both before sending.", false),
                UserMessage("w", now - 6000, "And it doesn’t send anything when I tap Quote?"),
                AssistantText("c", now - 5000, "Right. It only fills in the message box. You still choose when to send.", false),
            )) { it.copy(workspace = READER_ON_MAC, meta = it.meta.copy(sessionName = "Reply to a selection")) }
            vm._sessionList.value = vm._sessionList.value.copy(rows = chats, total = chats.size, loading = false)
            poke(StudioCoding, "rows", chats.take(2).map { CodingRow(id = it.id, status = "working", chat = it.file.path) })
            poke(StudioAttention, "shown", chats.filter { it.id.substringBefore('-') in ids + "rename" }.map {
                ChatAttention(it.file.path, AttentionKind.Answer, it.lastActivityAt, it.name, "", "repo:${it.cwdShort.substringAfterLast('/')}", it.file.path,
                    left = if (it.id.startsWith("rename")) null else 2)
            })
            StudioBuilds.showForTest(listOf(ReadyWork("kanban-ready", "pi-android", "model", 0, BuildChat("model", "/s/model.jsonl", "repo:pi-android"))))
            StudioBuilds.tick("kanban-ready")
            ids.forEach { SignOffDrafts.write(context, "test-kanban-$it", SignOffMarks()) }
        }
        rule.setContent {
            OwnersTheme(dark) {
                AppTabFrame(AppTab.Coding, {}) {
                    val config = LocalConfiguration.current
                    val beside = config.screenWidthDp >= 760
                    val width = piListPaneWidth()
                    var board by remember { mutableStateOf(!sessions) }
                    val padding = belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                    val split = beside && !board
                    val scope = rememberCoroutineScope()
                    drawer = remember { SessionDrawerMotion(true, scope).apply { isOpen = { drawerOpen }; onRelease = { drawerOpen = it } } }
                    Row(Modifier.fillMaxSize().then(if (beside) Modifier else Modifier.sessionDrawerSwipe(drawer, opening = false, enabled = { !guarded || !board }))) {
                        CompositionLocalProvider(LocalChatListPlace provides if (beside) ChatListPlace.Beside else ChatListPlace.Page) {
                            Box(if (split) Modifier.width(width).fillMaxHeight() else Modifier.fillMaxSize()) {
                                CompositionLocalProvider(LocalConfiguration provides if (!split) config else Configuration(config).apply { screenWidthDp = width.value.toInt() }) {
                                    SessionsScreen(padding, vm, {}, {}, if (sessions) SessionsView.List else SessionsView.Changes) { board = it }
                                }
                            }
                            if (split) { PiPaneDivider(); ChatScreen(padding, vm, {}, {}, {}) }
                        }
                    }
                }
            }
        }
    }
    @After fun release() = inst.runOnMainSync {
        PiUiScale.setScalePercent(context, scale)
        poke(StudioAttention, "shown", emptyList<ChatAttention>())
        StudioCoding.connect(null); StudioBuilds.showForTest(emptyList())
        app.pi.studio.research.ResearchStore.showForTest(emptyList(), null, emptyMap(), offered = false)
        PracticeMac.leave(context); AgentStore.resetForTest(null); AppTabs.place = AppTab.Agents
    }

    @Test fun recent() {
        setup(sessions = true)
        await("sessions-part:working"); await("sessions-part:recent")
        node("coding-card").assertDoesNotExist(); node("attention-section").assertDoesNotExist()
        rule.onNodeWithText("Keep answers short").assertIsDisplayed()
        rule.onNode(hasText("Reply to a selection") and hasAnyAncestor(hasTestTag("sessions-list")), useUnmergedTree = true).assertIsDisplayed()
        rule.onAllNodesWithText("Resume jobs after reconnecting").assertCountEquals(1)
        keep(when { wide -> "recent-fold"; small -> "recent-small"; else -> "recent" })
    }

    @Test fun board() {
        setup(); await("card-export")
        node("signoff-export").assertDoesNotExist()
        if (wide) {
            await("fold-closed"); keep("fold")
            val before = node("card-export").fetchSemanticsNode().size.width
            press("fold-pending")
            assertTrue(node("card-export").fetchSemanticsNode().size.width > before)
            press("signoff-daemon"); await("signoff:c0")
            rule.onNodeWithContentDescription("The job is still running: works").performClick()
            rule.runOnUiThread { dark = true; applyPiSystemBars(rule.activity.window, true) }
            keep("focus")
            press("fold-delivered"); node("fold-work").assertDoesNotExist()
            press("fold-delivered"); await("signoff:c0")
            assertEquals(setOf("c0"), SignOffDrafts.read(context, "test-kanban-daemon").works)
            press("fold-pending"); press("fold-closed"); await("card-clean")
            return
        }
        keep("progress")
        press("next-work"); await("card-sync"); keep("pending")
        node("signoff-sync").assertDoesNotExist()
        press("pending-sync"); await("change-detail"); keep("proof"); press("close-sheet")
        node("list-pending").performTouchInput { swipeLeft() }
        await("card-daemon")
        assertEquals(14f, node("lane-delivered").getUnclippedBoundsInRoot().left.value, 1f)
        keep("cover")
        press("sessions-daemon"); await("linked-/s/daemon-0.jsonl")
        rule.runOnUiThread { dark = true; applyPiSystemBars(rule.activity.window, true) }; keep("sessions"); press("close-sheet")
        rule.runOnUiThread { dark = false; applyPiSystemBars(rule.activity.window, false) }
        press("beads-daemon"); await("change-detail"); rule.onNodeWithText("Restore the job").assertExists(); press("close-sheet")
        press("spec-daemon"); await("change-detail"); rule.onNodeWithText("proposal.md").assertExists(); press("close-sheet")
        press("change-daemon"); await("change-detail"); press("close-sheet")
        serve(rows.filter { it.lane == "closed" }); status("Closed"); await("card-clean")
        press("proof-clean"); await("change-detail"); keep("script"); press("close-sheet")
    }

    private fun left(lane: String, down: Float) {
        node("list-$lane").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(width * .85f, height * .4f))
            repeat(14) { moveBy(androidx.compose.ui.geometry.Offset(-width * .045f, height * down / 14), 16) }
            up()
        }
        rule.waitForIdle()
    }
    /** What was wrong in build 163: without being told, the drawer takes the swipe and the page goes away. */
    @Test fun theDrawerAloneTakesTheSwipe() {
        if (wide) return
        guarded = false; setup(); await("card-export")
        repeat(4) { if (drawerOpen) left(listOf("work", "pending", "delivered", "closed")[it], .12f) }
        assertFalse(drawerOpen)
    }
    @Test fun theBoardSwipesInsideTheDrawer() {
        if (wide) return
        setup(); await("card-export")
        for ((from, to) in listOf("work" to "pending", "pending" to "delivered", "delivered" to "closed")) {
            left(from, .12f)
            assertTrue("drawer after $from", drawerOpen); assertEquals(1f, drawer.position, 0f)
            assertTrue("$to is in view at ${node("lane-$to").getUnclippedBoundsInRoot().left}", node("lane-$to").getUnclippedBoundsInRoot().left.value in 0f..61f)
        }
        // Nothing further to the right: the page stays all the same.
        left("closed", 0f)
        assertTrue(drawerOpen); assertEquals(1f, drawer.position, 0f)
    }

    @Test fun review() {
        setup(); await("card-export")
        val deployed = rows.filter { it.lane == "delivered" }.sortedByDescending { small && it.id == "search" }
        serve(deployed); press("changes-needs")
        val id = if (small) "search" else "daemon"
        press("signoff-$id"); await("signoff:c0")
        node("signoff-send").assertIsNotEnabled()
        val label = deployed.first().requests.first().text
        rule.onNodeWithContentDescription("$label: works").performClick()
        if (small) {
            rule.onNodeWithContentDescription("Open the right page: problem").performClick()
            rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("signoff-note:c1"))).performTextInput("It opens one page too early.")
            rule.runOnUiThread { androidx.core.view.WindowCompat.getInsetsController(rule.activity.window, rule.activity.window.decorView).hide(androidx.core.view.WindowInsetsCompat.Type.ime()) }
        }
        val marks = SignOffDrafts.read(context, "test-kanban-$id")
        assertEquals(setOf("c0"), marks.works)
        if (small) assertEquals("It opens one page too early.", marks.notes["c1"])
        val lastCheck = node(if (small) "signoff:c2" else "signoff:c1").getUnclippedBoundsInRoot()
        val send = node("signoff-send").getUnclippedBoundsInRoot()
        assertTrue("48 dp touch target and 5 dp above and below, but for whole pixels", (lastCheck.bottom - lastCheck.top).value >= 57.9f)
        assertEquals("Row to submit gap", 9f, (send.top - lastCheck.bottom).value, 0.6f)
        keep(if (small) "narrow" else "approve")
        press("signoff-$id"); press("signoff-$id"); await("signoff:c0")
        node("signoff-send").assertIsEnabled()
        serve(emptyList()); status("All"); await("empty"); status("Needs you"); await("empty"); keep("empty")
        press("reset"); assertTrue(there("place-filter"))
    }

    /** Board coding-pill-bolder, revision 6. Pictures: files/boards. */
    @Test fun theScreensOfThePill() {
        context.getSharedPreferences("change-requests", 0).edit().clear().commit()
        setup(sessions = true); serve(rows, setOf("new")); dark = false; await("sessions-part:working")
        fun both(name: String) {
            for (d in listOf(false, true)) { rule.runOnUiThread { dark = d; applyPiSystemBars(rule.activity.window, d) }; rule.waitForIdle(); keep("pill-$name${if (d) "-dark" else ""}") }
            rule.runOnUiThread { dark = false; applyPiSystemBars(rule.activity.window, false) }; rule.waitForIdle()
        }
        both("sessions")
        press("project-filter"); await("project-filter:pi-android"); keep("pill-menu"); press("project-filter:pi-android")
        rule.onNodeWithText("Resume jobs after reconnecting").assertDoesNotExist()
        both("project")
        // The same project in Changes, which asks the Mac for it.
        serve(rows.filter { it.project == "pi-android" }); press("view-changes"); await("card-fold")
        rule.waitUntil(6_000) { PracticeMac.asked.any { "changes" in it && "project=pi-android" in it } }
        fun says(words: String) = node("place-filter").assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(words)))
        both("changes-project"); says("Filter: pi-android")
        serve(rows); press("place-filter"); press("project-filter:all"); await("card-export"); both("filter"); choose("Closed"); says("Filter: Closed"); node("changes-needs").assertDoesNotExist()
        press("project-filter:pi-android"); says("Filter: Closed: pi-android"); keep("pill-both"); press("project-filter:all"); choose("All"); beside(); await("card-export"); says("Filter")
        both("changes")
        // One tap shows only what needs him, one more all. The number stays while the Mac is asked.
        val needs = rows.count { it.needsReview }
        rule.onNodeWithText("$needs need you").assertIsDisplayed()
        serve(rows.filter { it.needsReview }); press("changes-needs"); rule.onNodeWithText("$needs need you").assertIsDisplayed(); await("card-search")
        rule.waitUntil(6_000) { PracticeMac.asked.any { "scope=needs" in it } }; node("card-export").assertDoesNotExist(); says("Filter"); both("needs")
        serve(rows); press("changes-needs"); await("card-export")
        // Nothing waits: no button.
        val before = PracticeMac.asked.size
        serve(rows.filter { !it.needsReview }); rule.mainClock.advanceTimeBy(9_000); rule.waitUntil(6_000) { PracticeMac.asked.drop(before).any { "/changes?" in it } }; Thread.sleep(500); rule.waitForIdle()
        node("changes-needs").assertDoesNotExist()
        serve(rows); rule.mainClock.advanceTimeBy(9_000); rule.waitForIdle()
        press("view-list"); await("sessions-list")
        node("sessions-list").performTouchInput { swipeUp(startY = centerY + 200f, endY = centerY - 200f, durationMillis = 1200) }
        both("scrolled")
        press("sessions-search-open"); await("sessions-search"); await("sessions-part:working"); keep("pill-search"); press("project-filter"); press("project-filter:pi-android")
        rule.onNodeWithText("Resume jobs after reconnecting").assertDoesNotExist(); keep("pill-search-project")
    }
}

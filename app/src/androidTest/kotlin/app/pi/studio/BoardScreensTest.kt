package app.pi.studio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.StudioApi
import app.pi.remote.Workspace
import app.pi.session.SessionSummary
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.InTabs
import app.pi.studio.builds.BuildChat
import app.pi.studio.builds.ReadyWork
import app.pi.studio.builds.StudioBuilds
import app.pi.studio.changes.Change
import app.pi.studio.changes.ChangePage
import app.pi.studio.changes.ChangesState
import app.pi.studio.feed.FeedItem
import app.pi.studio.feed.FeedState
import app.pi.studio.feed.FeedStore
import app.pi.studio.icon.AppIcons
import app.pi.studio.made.MadeStore
import app.pi.studio.made.MadeThing
import app.pi.studio.team.TeamMember
import app.pi.studio.team.TeamNote
import app.pi.studio.team.TeamState
import app.pi.studio.team.TeamStore
import app.pi.ui.PiSessionViewModel
import app.pi.ui.a2ui.A2uiStandaloneFence
import app.pi.ui.components.PiFloatingPage
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs
import app.pi.ui.navigation.ChatListPlace
import app.pi.ui.navigation.LocalChatListPlace
import app.pi.ui.screens.ChangeLine
import app.pi.ui.components.PiSwitchPill
import app.pi.ui.screens.changesStatus
import app.pi.ui.screens.ChatEmptyWelcome
import app.pi.ui.screens.MacProjectPicker
import app.pi.ui.screens.SessionsScreen
import app.pi.ui.settings.AppearanceScreen
import app.pi.ui.settings.InMemoryPiSettingsStore
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiUiScale
import app.pi.ui.theme.applyPiSystemBars
import java.io.File
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app's main pages with the words of their signed-off boards, on whatever phone this runs (openspec mocks-are-specs 3.2). Each
 * picture is left with the places of everything that has a tag, for `design_board` compare.
 */
@RunWith(AndroidJUnit4::class)
class BoardScreensTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private var dark by mutableStateOf(true); private var was = 100
    private val density get() = on.targetContext.resources.displayMetrics.density
    private fun ago(minutes: Long) = Instant.now().minusSeconds(minutes * 60).toString()

    @Before fun ready() {
        was = PiUiScale.scalePercent
        on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, PiUiScale.NATIVE_PERCENT); AgentStore.resetForTest(on.targetContext) }
        val now = System.currentTimeMillis()
        val members = listOf("silverbrook" to "Silverbrook", "pavo" to "Pavo", "tilly" to "Tilly", "iverlyn" to "Professor Iverlyn", "fableton" to "Della").joinToString { (id, n) -> """{"id":"$id","name":"$n","role":"Work","artwork":"t1"}""" }
        val view = """{"kind":"agent","engine":"pi","now":$now,"id":"assistant","name":"Cpt. Barnacles","link":"live","mood":"idle","version":null,"openUrl":"","activity":null,"writing":"","unread":false,"unprompted":false,"finishedLongAt":null,"stopping":false,
            "messages":[],"waiting":[],"olderCursor":null,"artwork":"t1","driving":null,"model":{"now":{"id":"opus","name":"Opus 5.6","by":"Anthropic"}},"made":true,"crew":{"team":true,"members":[$members],"threads":[{"id":"cr-tilly","who":"tilly","title":"Open remodel items","state":"running","activity":"Looking at mail","at":$now},{"id":"cr-pavo","who":"pavo","title":"a free morning in January","state":"finished","at":${now - 3_600_000}}]}}"""
        on.runOnMainSync { AgentStore.receive(Json.parseToJsonElement(view).jsonObject) }
        // As the app's own window does it: the screens make room for the keyboard themselves.
        rule.runOnUiThread { @Suppress("DEPRECATION") rule.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
        rule.runOnUiThread { applyPiSystemBars(rule.activity.window, dark = true); rule.activity.window.decorView.setBackgroundColor(0xFF002B36.toInt()) }
    }
    @After fun back() = on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, was); FeedStore.showForTest(null); TeamStore.showForTest(null); MadeStore.showForTest(null); AgentStore.resetForTest(null); AppTabs.place = AppTab.Agents }

    @Composable private fun Solarized(content: @Composable () -> Unit) = OwnersTheme(dark, content)
    private fun keep(name: String) = keepBoardPicture(rule, rule.activity.window.decorView, name)
    private fun press(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

    @Test fun theFeed() {
        dark = false
        val state = FeedState(confirmed = true, brief = "Clear and direct.", filled = ago(5), items = listOf(
                FeedItem("n1", "read", "Compose gets blur and backdrop tools", "The last alpha of the year adds them, along with 2D particles.", "You draw glass controls in Pi Android.", "https://jetc.dev/issues/1", added = ago(5)),
                FeedItem("w1", "idea", "Your telescope has passed about 15% less light since August", "Stars got dimmer in every filter at once, which would fit dust. I can plot it by filter and night. I stop before suggesting any cleaning.", "Found while comparing your images.", added = ago(42), go = "Plot it"),
                FeedItem("n2", "read", "Quadrantid meteors peak Sunday evening", "The peak is at 8:25 PM Phoenix time on January 3.", null, "https://timeanddate.com/x", added = ago(120)),
            ))
        on.runOnMainSync { AppTabs.place = AppTab.Feed }
        // The page asks the Mac first, which is not there.
        rule.setContent { Solarized { InTabs() } }; rule.waitForIdle(); Thread.sleep(800); on.runOnMainSync { FeedStore.showForTest(state) }; keep("feed")
    }
    @Test fun theTeam() {
        val text = "Gentle, careful and well prepared, the one who thinks of the water bottle. One plan and not a list, with one way out if it goes wrong."
        fun m(id: String, name: String, role: String) = TeamMember(id, name, role, "School, camps and activities, childcare, days out and trips, restaurants, dinners for two.", text, "b", artwork = "t1", pronouns = "he", notes = List(6) { TeamNote("", "Note $it") })
        val state = TeamState(listOf(m("silverbrook", "Silverbrook", "Astronomy and science"), m("pavo", "Pavo", "Family and outings"), m("tilly", "Tilly", "House and workshop"), m("iverlyn", "Professor Iverlyn", "Research"), m("fableton", "Della", "Finances")))
        on.runOnMainSync { TeamStore.showForTest(state); AppTabs.place = AppTab.Agents }
        rule.setContent { Solarized { InTabs() } }; rule.waitForIdle()
        press("agent-team"); runCatching { press("team-menu:team") }; on.runOnMainSync { TeamStore.showForTest(state) }; keep("team")
        press("team-member:pavo"); keep("member")
    }
    @Test fun theSessions() {
        lateinit var vm: PiSessionViewModel; val now = System.currentTimeMillis()
        fun s(id: String, cwd: String, name: String, minutes: Long) = SessionSummary(file = File("/x/$id.jsonl"), id = id, cwd = "/root/$cwd", cwdShort = "~/$cwd", pathShort = "~/$id", startedAt = now - minutes * 60_000 - 60_000, lastActivityAt = now - minutes * 60_000, name = name, firstMessage = name, messageCount = 12, parentSession = null)
        rule.runOnUiThread {
            vm = PiSessionViewModel(rule.activity.application); AppTabs.place = AppTab.Coding
            val rows = listOf(s("a", "pi-android", "Even gaps in change details", 2), s("b", "BubbleKeyboard", "Keyboard lags on the first letter", 6), s("c", "pi-android", "Hand-off chats open the right chat", 90), s("d", "pi-studio-extensions", "Fewer stories, better ones", 200), s("e", "thought-catalog", "Notes open without the ending", 2000), s("f", "pi-android", "An old one", 20_000))
            vm._sessionList.value = vm._sessionList.value.copy(rows = rows, total = rows.size, loading = false)
        }
        rule.setContent { Solarized { AppTabFrame(AppTab.Coding, {}) { CompositionLocalProvider(LocalChatListPlace provides ChatListPlace.Page) { SessionsScreen(androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues(), vm, {}, {}) } } } }; keep("sessions")
    }
    @Test fun theGallery() {
        val now = System.currentTimeMillis(); val hour = 3_600_000L
        fun t(type: String, name: String, title: String, by: String, hours: Long, pinned: Boolean = false) = MadeThing("$type:$name", type, name, title, by, now - hours * hour - hour, now - hours * hour, "1", pinned)
        val things = listOf(t("space", "cabin", "Cabin weekend, what to pack", "assistant", 1, true), t("card", "week", "Your week", "assistant", 3), t("report", "dehumidifier", "Quiet dehumidifiers under the stairs", "tilly", 5),
            t("space", "sky", "What to see tonight", "silverbrook", 30), t("report", "lake", "Saturday at the lake", "pavo", 50), t("card", "bills", "Subscriptions that renew in January", "fableton", 80))
        on.runOnMainSync { AppTabs.place = AppTab.Artifacts }
        rule.setContent { Solarized { InTabs() } }; rule.waitForIdle(); Thread.sleep(800); on.runOnMainSync { MadeStore.showForTest(things) }; keep("gallery")
    }
    /** A coding chat without a word in it yet (pia-s5bt), and the page where the look of the app is chosen (pia-ak1v). */
    @Test fun theEmptyChatAndTheIcon() {
        var page by mutableStateOf(0); val settings = InMemoryPiSettingsStore(); var fresh by mutableStateOf(0)
        rule.setContent { Solarized { Surface(color = MaterialTheme.colorScheme.background) {
            if (page == 0) Box(Modifier.fillMaxSize()) { ChatEmptyWelcome(Modifier.fillMaxSize()) }
            else AppearanceScreen(settings, File(on.targetContext.filesDir, "none"), fresh, WindowInsets.systemBars.asPaddingValues(), emptyList(), null, { fresh++ }, {})
        } } }
        keep("emptydark"); rule.runOnIdle { dark = false }; keep("empty"); rule.runOnIdle { page = 1 }; rule.waitForIdle()
        rule.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(2)
        rule.onNodeWithTag("app-icon-octo").performClick(); rule.onNodeWithTag("app-icon-octo").assertIsSelected(); rule.onNodeWithTag("app-icon-pi").assertIsNotSelected()
        assertEquals("octo", (settings.read(AppIcons.SETTING) as JsonPrimitive).content)
        keep("icon"); rule.runOnIdle { dark = true }; keep("icondark")
    }
    /** What a change has gone through, with two that were closed today. */
    @Test fun theChanges() {
        dark = false; val hour = 3_600_000L; val now = System.currentTimeMillis(); val state = ChangesState("board")
        fun c(id: String, title: String, project: String, stage: String, at: Long, version: String? = null, needs: Int = 0, request: String? = null, ready: String? = null, done: Int = 0, total: Int = 0, folded: String? = null) =
            Change(id, id, title, project, stage, at = now - at, version = version, needs = needs, request = request, ready = ready, done = done, total = total, folded = folded)
        val items = listOf(
            c("one", "Only one agent at the top", "pi-android", "installed", hour * 36 / 60, "149", 1, "Try the Team icon while two of them work"), c("two", "Dictation uses less of the processor", "VoiceBar", "installed", 48 * hour, "1.10.160", 1, "Dictate for a minute"),
        ) + (3..8).map { c("i$it", "One more, number $it", "pi-android", "installed", 72 * hour, "14$it") } + listOf(
            c("team", "Team icon fits on narrow phones", "pi-android", "main", 5 * hour, ready = "r1"), c("copy", "Follow the other copy of a chat", "pi-android", "main", 7 * hour, ready = "r2"),
            c("elements", "Elements the assistant makes for itself", "pi-android", "work", 0, done = 4, total = 15), c("flats", "Ask questions about an analysis", "flats-evaluator", "work", 3 * hour, done = 14, total = 16),
            c("hand", "Hand work to several helpers at once", "pi-studio-extensions", "planned", 120 * hour), c("old", "Export a chat as a page", "pi-android", "planned", 380 * hour, folded = "quiet"),
        )
        fun ready(id: String) = ReadyWork(id, "pi-android", id, 0, BuildChat("c-$id", "/s/2026_c-$id.jsonl", "repo:pi-android"))
        on.runOnMainSync { StudioBuilds.showForTest(listOf(ready("r1"), ready("r2"))) }
        state.page = ChangePage(needs = 8, total = items.size, board = true, items = items.map {
            it.copy(lane = when (it.stage) { "installed" -> "delivered"; "main" -> "pending"; else -> "work" })
        })
        rule.setContent { Solarized { AppTabFrame(AppTab.Coding, {}) { PiFloatingPage(top = { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(PiSpacing.topBarHeight)); PiSwitchPill(emptyList(), null, false, few = changesStatus(state)) }) { space -> ChangeLine(state, space, Modifier, {}, app.pi.ui.screens.BoardActions({ error("No network") }, {}, { _, _, _, _ -> })) } } } }
        keep("changes"); on.runOnMainSync { StudioBuilds.showForTest(emptyList()) }
        rule.onNodeWithTag("place-filter").performClick(); rule.onNodeWithText("Closed").performClick(); rule.runOnIdle { assertEquals("closed", state.filter.scope) }
    }
    @Test fun theChecklist() {
        dark = false
        on.targetContext.getSharedPreferences("sign-off-drafts", 0).edit().clear().commit()
        val items = """[{"id":"mic","label":"Round mic button","try":"Open the keyboard. It’s round, and there as soon as the keys are."},{"id":"solarized","label":"Solarized Light and Dark","try":"Settings, Theme. Try both, on letters and symbols."},{"id":"comma","label":"Comma key: hold for the menu, swipe left for emoji","try":"Do each one twice while typing quickly."},{"id":"period","label":"AI apps keep the final period","try":"Dictate a sentence into ChatGPT or Pi."}]"""
        val fence = """{"version":"1.0","createSurface":{"surfaceId":"board","catalogId":"pi.chat/v1","components":[{"id":"root","component":"SignOff","items":{"@path":"/items"},"closing":"When all four work, I’ll also archive the spec and push the last changes.","rest":"The spec stays open until everything works.","submit":{"event":{"name":"signoff.submit","context":{}}}}],"dataModel":{"items":$items}}}"""
        rule.setContent { Solarized { Surface(color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = PiSpacing.pageHorizontal)) { A2uiStandaloneFence(fence, closed = true, modifier = Modifier.testTag("checklist"), interactive = true) { _, _ -> } } } } }
        fun says(words: String) = rule.onNodeWithTag("signoff-closing", useUnmergedTree = true).assertTextEquals(words)
        says("When all four work, I’ll also archive the spec and push the last changes.")
        for (works in listOf("Round mic button", "Solarized Light and Dark", "AI apps keep the final period")) rule.onNodeWithContentDescription("$works: works").performClick()
        says("Closes 3 tasks. The spec stays open until everything works.")
        rule.onNodeWithContentDescription("Comma key: hold for the menu, swipe left for emoji: problem").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("Swiping left opens emoji, but holding it for the menu feels too slow."); rule.runOnUiThread { rule.activity.currentFocus?.clearFocus() }; on.uiAutomation.executeShellCommand("cmd input_method hide").close()
        keep("checklist")
    }
    @Test fun theMacFolder() {
        dark = false; val root = "/Users/ryder/Code"; val src = "pi-android/app/src"
        val folders = mapOf("" to listOf("pi-android"), "pi-android" to listOf("app"), "pi-android/app" to listOf("src"), src to listOf("androidTest", "main", "test"), "$src/main" to listOf("assets", "kotlin", "res"))
        rule.setContent { Solarized { MacProjectPicker(read = { _, path, _ -> StudioApi.FolderLevel(root, path, true, folders[path].orEmpty().map { StudioApi.MacFolder(it, folders["$path/$it".trimStart('/')].orEmpty().size) }) }, select = { _, path -> val w = Workspace("repo:$path", path, "$root/$path"); StudioApi.FolderSelection(w, listOf(w)) }, onDismiss = {}) { _, _ -> } } }
        fun there(tag: String) = rule.waitUntil(5000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        for (name in listOf("pi-android", "app", "src")) { there("folder-row:$name"); rule.onNodeWithTag("folder-row:$name").performClick(); there("folder-crumb:$name") }
        rule.waitForIdle()
        // The same space beside every arrow, and room for a finger on the shortest name.
        val at = listOf("Code", "pi-android", "app", "src").map { rule.onNodeWithTag("folder-crumb:$it").fetchSemanticsNode() }
        val gaps = at.zipWithNext { a, b -> b.boundsInRoot.left - a.boundsInRoot.right }
        assertTrue("$gaps", gaps.max() - gaps.min() <= 1.5f)
        assertTrue(at.dropLast(1).all { it.touchBoundsInRoot.width >= 47 * density && it.touchBoundsInRoot.height >= 47 * density })
        keep("folder")
    }
}

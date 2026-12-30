package app.pi.studio

import android.graphics.Bitmap
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsNode
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.session.SessionSummary
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.InTabs
import app.pi.studio.feed.FeedItem
import app.pi.studio.feed.FeedState
import app.pi.studio.feed.FeedStore
import app.pi.studio.made.MadeStore
import app.pi.studio.made.MadeThing
import app.pi.studio.team.TeamMember
import app.pi.studio.team.TeamNote
import app.pi.studio.team.TeamState
import app.pi.studio.team.TeamStore
import app.pi.ui.PiSessionViewModel
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs
import app.pi.ui.navigation.ChatListPlace
import app.pi.ui.navigation.LocalChatListPlace
import app.pi.ui.screens.SessionsScreen
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import app.pi.ui.theme.PiTypographyProfile
import app.pi.ui.theme.PiUiScale
import app.pi.ui.theme.applyPiSystemBars
import java.io.File
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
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
        val members = listOf("shellington" to "Shellington", "peso" to "Peso", "tweak" to "Tweak", "inkling" to "Professor Inkling", "finances" to "Dashi").joinToString { (id, n) -> """{"id":"$id","name":"$n","role":"Work","artwork":"t1"}""" }
        val view = """{"kind":"agent","engine":"pi","now":$now,"id":"assistant","name":"Cpt. Barnacles","link":"live","mood":"idle","version":null,"openUrl":"","activity":null,"writing":"","unread":false,"unprompted":false,"finishedLongAt":null,"stopping":false,
            "messages":[],"waiting":[],"olderCursor":null,"artwork":"t1","driving":null,"model":null,"made":true,"crew":{"team":true,"members":[$members],"threads":[{"id":"cr-tweak","who":"tweak","title":"Open remodel items","state":"running","activity":"Looking at mail","at":$now},{"id":"cr-peso","who":"peso","title":"a free morning in January","state":"finished","at":${now - 3_600_000}}]}}"""
        on.runOnMainSync { AgentStore.receive(Json.parseToJsonElement(view).jsonObject) }
        // As the app's own window does it: the screens make room for the keyboard themselves.
        rule.runOnUiThread { @Suppress("DEPRECATION") rule.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
        rule.runOnUiThread { applyPiSystemBars(rule.activity.window, dark = true); rule.activity.window.decorView.setBackgroundColor(0xFF002B36.toInt()) }
    }
    @After fun back() = on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, was); FeedStore.showForTest(null); TeamStore.showForTest(null); MadeStore.showForTest(null); AgentStore.resetForTest(null); AppTabs.place = AppTab.Agents }

    @Composable private fun Solarized(content: @Composable () -> Unit) {
        val s = PiThemeStudio.masterPresets.first { it.id == "solarized" }
        PiTheme(dark = dark, palette = PiThemeStudio.synthesize(s.canvasFor(dark), s.accentHue), typographyProfile = PiTypographyProfile.build(proseFont = PiTypographyProfile.FONT_SYSTEM), content = content)
    }
    private fun keep(name: String) {
        rule.waitForIdle(); Thread.sleep(1200); rule.waitForIdle()
        val wide = on.targetContext.resources.configuration.screenWidthDp; val dir = File(on.targetContext.filesDir, "boards").apply { mkdirs() }
        val shot = on.uiAutomation.takeScreenshot(); File(dir, "$name-$wide.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val bars = ViewCompat.getRootWindowInsets(rule.activity.window.decorView)!!.getInsets(WindowInsetsCompat.Type.systemBars())
        val parts = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            val tag = n.config.getOrNull(SemanticsProperties.TestTag); val at = n.positionOnScreen
            if (tag != null && n.size.height > 0) parts += """{"id":"${tag.replace("\"", "")}","x":${at.x / density},"y":${at.y / density},"w":${n.size.width / density},"h":${n.size.height / density}}"""
            n.children.forEach(::walk)
        }
        walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        File(dir, "$name-$wide.json").writeText("""{"width":${shot.width / density},"height":${shot.height / density},"top":${bars.top / density},"bottom":${bars.bottom / density},"parts":[${parts.joinToString(",")}]}""")
    }
    private fun press(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

    @Test fun theFeed() {
        dark = false
        val state = FeedState(confirmed = true, brief = "Clear and direct.", filled = ago(5), next = Instant.now().plusSeconds(7200).toString(), items = listOf(
                FeedItem("n1", "read", "Compose gets blur and backdrop tools", "The last alpha of the year adds them, along with 2D particles.", "You draw glass controls in Pi Android.", "https://jetc.dev/issues/1", added = ago(5)),
                FeedItem("w1", "idea", "Your telescope has passed about 15% less light since August", "Stars got dimmer in every filter at once, which would fit dust. I can plot it by filter and night. I stop before suggesting any cleaning.", "Found while comparing your images.", added = ago(42)),
                FeedItem("n2", "read", "Quadrantid meteors peak Sunday evening", "The peak is at 8:25 PM Phoenix time on January 3.", null, "https://timeanddate.com/x", added = ago(120)),
            ))
        on.runOnMainSync { AppTabs.place = AppTab.Feed }
        // The page asks the Mac first, which is not there.
        rule.setContent { Solarized { InTabs() } }; rule.waitForIdle(); Thread.sleep(800); on.runOnMainSync { FeedStore.showForTest(state) }; keep("feed")
    }
    @Test fun theTeam() {
        val text = "Gentle, careful and well prepared, the one who thinks of the water bottle. One plan and not a list, with one way out if it goes wrong."
        fun m(id: String, name: String, role: String) = TeamMember(id, name, role, "School, camps and activities, childcare, days out and trips, restaurants, dinners for two.", text, "b", artwork = "t1", pronouns = "he", notes = List(6) { TeamNote("", "Note $it") })
        val state = TeamState(listOf(m("shellington", "Shellington", "Astronomy and science"), m("peso", "Peso", "Family and outings"), m("tweak", "Tweak", "House and workshop"), m("inkling", "Professor Inkling", "Research"), m("finances", "Dashi", "Finances")))
        on.runOnMainSync { TeamStore.showForTest(state); AppTabs.place = AppTab.Agents }
        rule.setContent { Solarized { InTabs() } }; rule.waitForIdle()
        press("agent-team"); runCatching { press("team-menu:team") }; on.runOnMainSync { TeamStore.showForTest(state) }; keep("team")
        press("team-member:peso"); keep("member")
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
        val things = listOf(t("space", "cabin", "Cabin weekend, what to pack", "assistant", 1, true), t("card", "week", "Your week", "assistant", 3), t("report", "dehumidifier", "Quiet dehumidifiers under the stairs", "tweak", 5),
            t("space", "sky", "What to see tonight", "shellington", 30), t("report", "lake", "Saturday at the lake", "peso", 50), t("card", "bills", "Subscriptions that renew in January", "finances", 80))
        on.runOnMainSync { AppTabs.place = AppTab.Artifacts }
        rule.setContent { Solarized { InTabs() } }; rule.waitForIdle(); Thread.sleep(800); on.runOnMainSync { MadeStore.showForTest(things) }; keep("gallery")
    }
    /** A coding chat without a word in it yet (pia-s5bt), and the page where the look of the app is chosen (pia-ak1v). */
    @Test fun theEmptyChat() {
        var page by mutableStateOf(0)
        rule.setContent { Solarized { androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
            if (page == 0) androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { app.pi.ui.screens.ChatEmptyWelcome(androidx.compose.ui.Modifier.fillMaxSize()) }
            else app.pi.ui.settings.AppearanceScreen(app.pi.ui.settings.InMemoryPiSettingsStore(), File(on.targetContext.filesDir, "none"), 0, WindowInsets.systemBars.asPaddingValues(), emptyList(), null, {}, {})
        } } }
        keep("empty-dark"); rule.runOnIdle { dark = false }; keep("empty-light"); rule.runOnIdle { page = 1 }; keep("appearance-1")
        for (n in 2..4) { on.uiAutomation.executeShellCommand("input swipe 300 1500 300 700 600").close(); Thread.sleep(1200); keep("appearance-$n") }
    }
}

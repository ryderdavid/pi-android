package app.pi.studio.feed

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.goldens.assistant
import app.pi.studio.OwnersTheme
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.InTabs
import app.pi.studio.keepBoardPicture
import app.pi.studio.made.MadeStore
import app.pi.studio.made.MadeThing
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabs
import app.pi.ui.theme.applyPiSystemBars
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The floating header of Feed and Artifacts (openspec floating-page-headers, board `floating-page-headers` d). Pictures: files/boards. */
@RunWith(AndroidJUnit4::class)
class PlacePillTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private val context get() = on.targetContext
    private fun ago(hours: Long) = Instant.now().minusSeconds(hours * 3600 + 20).toString()
    /** The words of the board. */
    private val state get() = FeedState(confirmed = true, filled = ago(1), items = listOf(
        FeedItem("0", "read", "Twenty hours on M49 and its background galaxies", "Mac Observatory shares a 20-hour integration of M49 in Virgo and the thousands of faint galaxies around it. It comes with a short story about an apprentice cataloger and is listed as a two-minute read.", "It is a quick look at what long integration on a single target reveals, which matches your preference for very deep data.", "https://macobservatory.com/a", added = ago(1)),
        FeedItem("1", "read", "Seti Astro Suite Pro 2.3.9 protects galaxies during star removal", "The release adds a script repository and keeps small galaxies when stars are taken out.", "You process deep-sky images yourself.", "https://scopetrader.com/a", added = ago(1)),
        FeedItem("2", "update", "Pi Android build 171: your check is missing", "Still to try: The search bar on Feed and Artifacts looks like the message box on the other pages; Things disappear behind it as on the other pages; Search on Feed finds what you look for; Send is found in a new chat; Search on Artifacts finds names and what is inside.", "The checklist is in the chat that released it.", key = "signoff:x", added = ago(3)),
        FeedItem("3", "read", "Keychron Valkey Orb: a 49-key split running ZMK", "The crowdfunding in Japan begins on January 27.", "You build split keyboards with ZMK.", "https://green-keys.info/a", state = "saved", added = ago(4)),
        FeedItem("4", "idea", "Your telescope has passed about 15% less light since August", "Stars got dimmer in every filter at once, which would fit dust. I can plot it by filter and night. I stop before suggesting any cleaning.", "Found while comparing your images.", go = "Plot it", added = ago(5)),
        FeedItem("5", "read", "indi-allsky adds rain and wind sensor drivers", "Version 2027.01.01 also changes how dark frames are made.", "Astrophotography open-source software", "https://newreleases.io/a", added = ago(6)),
        FeedItem("6", "read", "OISK, a fully open-source metal 3D printer, is featured on Hackaday", "It melts metal powder with a laser, and all of its plans are public.", "3D printing", "https://hackaday.com/a", added = ago(48)),
    ))
    private fun thing(type: String, title: String, by: String, days: Long, pinned: Boolean = false, archived: Boolean = false) = System.currentTimeMillis().let { MadeThing("$type:$title", type, title, title, by, it - days * 86_400_000, it - days * 86_400_000, "1", pinned, archived) }
    private val things get() = listOf(
        thing("space", "Cabin weekend, what to pack", "Dashi", 0, pinned = true), thing("space", "Observing log", "Captain", 2, pinned = true), thing("card", "Your week", "Captain", 0), thing("report", "Quiet dehumidifiers under $250", "Dashi", 0),
        thing("space", "Quadrantids on Sunday", "Captain", 0), thing("space", "Split keyboard parts", "Dashi", 1), thing("card", "Weather for the weekend", "Captain", 1), thing("report", "Light lost since August, by filter", "Dashi", 1),
        thing("space", "Tornado gallery", "Captain", 30), thing("report", "Train to the canyon", "Dashi", 40), thing("card", "Monthly payments", "Captain", 50), thing("space", "Flats to check", "Dashi", 60), thing("card", "Last summer", "Dashi", 200, archived = true),
    )
    private val names = mapOf("place-pill" to listOf("pill"), "place-mark" to listOf("mark"), "place-title" to listOf("title"), "place-line" to listOf("line"), "feed-filter-All" to listOf("filter-all"), "feed-filter-ForYou" to listOf("filter-for-you"),
        "feed-filter-News" to listOf("filter-news"), "feed-filter-Saved" to listOf("filter-saved"), "feed-filter" to listOf("pick-filter"), "made-type" to listOf("pick-type"), "made-time" to listOf("pick-time"), "made-by" to listOf("pick-who"),
        "agent-round-button" to listOf("settings"), "feed-search-box" to listOf("search"), "made-search-box" to listOf("search"), "feed-item-0" to listOf("item-0"), "feed-item-1" to listOf("item-1"), "pi-tab-bar" to listOf("tabs"), "feed-list" to listOf("feed-list"), "made-wall" to listOf("feed-list"))

    @After fun clean() {
        context.getSharedPreferences("pi_studio_feed.v1", 0).edit().clear().commit(); context.getSharedPreferences("made-things", 0).edit().clear().commit()
        on.runOnMainSync { FeedStore.showForTest(null); MadeStore.showForTest(null); app.pi.studio.research.ResearchStore.showForTest(emptyList(), null, emptyMap(), offered = false); AgentStore.resetForTest(null) }
    }
    private fun open(tab: AppTab, dark: Boolean = false) {
        on.runOnMainSync { AgentStore.resetForTest(context); assistant(); app.pi.studio.research.ResearchStore.showForTest(emptyList(), null, emptyMap()); AppTabs.place = tab; applyPiSystemBars(rule.activity.window, dark) }
        rule.activity.runOnUiThread { rule.activity.setContent { OwnersTheme(dark) { InTabs() } } }
        rule.waitForIdle(); Thread.sleep(700)
        on.runOnMainSync { if (tab == AppTab.Feed) FeedStore.showForTest(state) else MadeStore.showForTest(things) }; rule.waitForIdle()
    }
    private fun keep(name: String) = keepBoardPicture(rule, rule.activity.window.decorView, name, names)
    private fun swipe(tag: String, dp: Float) = rule.onNodeWithTag(tag).performTouchInput { swipeUp(startY = centerY + 100.dp.toPx(), endY = centerY + 100.dp.toPx() - dp.dp.toPx(), durationMillis = 1200) }
    private val single get() = rule.onAllNodes(hasTestTag("feed-filter")).fetchSemanticsNodes().isNotEmpty()

    @Test fun theScreensOfTheBoard() {
        for (dark in listOf(false, true)) {
            val end = if (dark) "-dark" else ""
            open(AppTab.Feed, dark); keep("feed$end"); swipe("feed-list", 200f); keep("feed-scrolled$end")
            open(AppTab.Artifacts, dark); keep("made$end"); swipe("made-wall", 110f); keep("made-scrolled$end")
        }
    }
    @Test fun inChinese() {
        on.runOnMainSync { app.pi.i18n.PiLocale.setLanguage(context, app.pi.i18n.AppLanguage.ZhCn) }
        try { open(AppTab.Feed); keep("feed-zh"); open(AppTab.Artifacts); keep("made-zh") }
        finally { on.runOnMainSync { app.pi.i18n.PiLocale.setLanguage(context, app.pi.i18n.AppLanguage.System) } }
    }
    @Test fun whatIsReadIsCountedOnce() {
        open(AppTab.Feed)
        assertEquals("six are open", 6, FeedStore.unread)
        rule.waitUntil(6_000) { FeedStore.unread < 6 }; Thread.sleep(1500); rule.waitForIdle()
        val rest = FeedStore.unread; assertTrue("only what he sees: $rest", rest in 1..5)
        repeat(9) { swipe("feed-list", 220f); Thread.sleep(1500); rule.waitForIdle() }
        assertEquals("all were on the screen", 0, FeedStore.unread)
        assertEquals("nothing is left to remember", emptySet<String>(), context.getSharedPreferences("pi_studio_feed.v1", 0).getStringSet("read", emptySet()))
        on.runOnMainSync { FeedStore.showForTest(state.copy(items = state.items.map { if (it.id == "1") it.copy(state = "doing") else it })) }
        assertEquals("what is at work does not count", 5, FeedStore.unread)
    }
    @Test fun theFiltersWork() {
        open(AppTab.Feed)
        if (single) { rule.onNodeWithTag("feed-filter").performClick(); rule.onNodeWithTag("feed-filter-Saved").performClick() } else rule.onNodeWithTag("feed-filter-Saved").performClick()
        rule.onNodeWithTag("feed-item-3").assertIsDisplayed(); rule.onNodeWithTag("feed-item-0").assertDoesNotExist()
        val before = single
        // A line of another length does not change the form of the header.
        on.runOnMainSync { FeedStore.showForTest(state.copy(error = "The search did not answer")) }; rule.waitForIdle()
        rule.onNodeWithText("Update didn’t work").assertIsDisplayed(); assertEquals(before, single)
        open(AppTab.Artifacts)
        rule.onNodeWithTag("made-type").performClick(); rule.onNodeWithTag("made-archived").performClick(); rule.waitForIdle()
        assertEquals("only what is archived", 1, rule.onAllNodes(hasTestTag("made-thing")).fetchSemanticsNodes().size)
        rule.onNodeWithTag("made-type").performClick(); keep("made-menu"); rule.onNodeWithTag("made-type-report").performClick(); rule.waitForIdle()
        assertEquals(3, rule.onAllNodes(hasTestTag("made-thing")).fetchSemanticsNodes().size)
    }
}

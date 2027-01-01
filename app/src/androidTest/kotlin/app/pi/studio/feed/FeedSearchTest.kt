package app.pi.studio.feed

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.goldens.assistant
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.InTabs
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabs
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.applyPiSystemBars
import java.io.File
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The search bar of Feed stands where the assistant's message box stands (openspec feed-search-bar). Pictures go to the cache, folder `feed-search`. */
@RunWith(AndroidJUnit4::class)
class FeedSearchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private val state = FeedState(confirmed = true, filled = Instant.now().toString(), items = (1..8).map {
        FeedItem("i$it", if (it % 2 == 0) "read" else "idea", if (it == 7) "Your telescope needs cleaning" else "Item number $it", "Some words about it, long enough for two lines on the phone that shows them.", added = Instant.now().minusSeconds(it * 600L).toString())
    })
    @After fun clean() { on.targetContext.getSharedPreferences("pi_studio_feed.v1", 0).edit().clear().commit(); FeedStore.showForTest(null); AgentStore.resetForTest(null) }

    private fun place(tag: String): Rect { rule.waitForIdle(); return rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow }
    private fun shot(name: String) {
        rule.waitForIdle(); Thread.sleep(400)
        File(on.targetContext.cacheDir, "feed-search/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { on.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun keyboard(): Int? {
        val view = rule.activity.window.decorView
        val ime = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
        return if (ime > 0) view.height - ime else null
    }
    private fun gone(tag: String) = rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isEmpty() }

    private fun run(dark: Boolean, name: String) {
        on.runOnMainSync { AgentStore.resetForTest(on.targetContext); assistant(); AppTabs.place = AppTab.Agents; @Suppress("DEPRECATION") rule.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); applyPiSystemBars(rule.activity.window, dark) }
        rule.activity.runOnUiThread { rule.activity.setContent { PiTheme(dark = dark) { InTabs() } } }
        val his = place("agent-box"); shot("$name-agents")
        on.runOnMainSync { AppTabs.place = AppTab.Feed }; rule.waitForIdle(); Thread.sleep(600)
        on.runOnMainSync { FeedStore.showForTest(state) }
        assertEquals("the same place and size", his, place("feed-search-box"))
        rule.onNodeWithTag("feed-list").performTouchInput { swipeUp(startY = centerY, endY = centerY - 130.dp.toPx(), durationMillis = 900) }
        shot("$name-scrolled")

        rule.onNodeWithTag("feed-search").performClick()
        rule.waitUntil(5_000) { keyboard() != null }; Thread.sleep(500)
        rule.onNodeWithTag("feed-search").performTextInput("telescope"); gone("feed-item-i1")
        rule.onNodeWithTag("feed-item-i7").assertIsDisplayed()
        assertEquals("one line keeps its height", his.height, place("feed-search-box").height, 1f)
        assertTrue("above the keyboard", place("feed-search-box").bottom <= keyboard()!!)
        shot("$name-found")
        rule.onNodeWithTag("feed-search").performTextInput(" nowhere"); rule.onNodeWithText("Nothing found").assertIsDisplayed()
        rule.onNodeWithTag("feed-search-clear").performClick()
        rule.onNodeWithTag("feed-item-i1").assertIsDisplayed()

        // Back clears the words before it leaves the page.
        rule.onNodeWithTag("feed-search").performTextInput("telescope"); gone("feed-item-i1")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithTag("feed-item-i1").assertIsDisplayed()
        assertEquals(AppTab.Feed, AppTabs.place)
    }
    @Test fun light() = run(false, "light")
    @Test fun dark() = run(true, "dark")
}

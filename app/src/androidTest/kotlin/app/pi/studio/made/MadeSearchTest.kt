package app.pi.studio.made

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The search of Artifacts stands where the assistant's message box stands (openspec artifacts-search-bar). Pictures go to the cache, folder `made-search`. */
@RunWith(AndroidJUnit4::class)
class MadeSearchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private val things = (1..24).map { MadeThing("card:$it", "card", if (it == 20) "Telescope" else "Thing $it", "Title of $it", "assistant", 1L, System.currentTimeMillis() - it * 60_000L, "1") }
    @After fun clean() { on.runOnMainSync { MadeStore.showForTest(null); AgentStore.resetForTest(null) } }

    private fun place(tag: String): Rect { rule.waitForIdle(); return rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow }
    private fun shot(name: String) {
        rule.waitForIdle(); Thread.sleep(400)
        File(on.targetContext.cacheDir, "made-search/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { on.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun keyboard(): Int? {
        val view = rule.activity.window.decorView
        val ime = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
        return if (ime > 0) view.height - ime else null
    }
    private fun there(text: String) = rule.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun until(what: String, now: () -> Boolean) = rule.waitUntil(what, 5_000) { now() }

    private fun run(dark: Boolean, name: String) {
        on.runOnMainSync { AgentStore.resetForTest(on.targetContext); assistant(); AppTabs.place = AppTab.Agents; @Suppress("DEPRECATION") rule.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); applyPiSystemBars(rule.activity.window, dark) }
        rule.activity.runOnUiThread { rule.activity.setContent { PiTheme(dark = dark) { InTabs() } } }
        val his = place("agent-box"); shot("$name-agents")
        on.runOnMainSync { AppTabs.place = AppTab.Artifacts }; rule.waitForIdle(); Thread.sleep(600)
        on.runOnMainSync { MadeStore.showForTest(things) }
        assertEquals("the same place and size", his, place("made-search-box"))
        rule.onNodeWithTag("made-wall").performTouchInput { swipeUp(startY = centerY, endY = centerY - 130.dp.toPx(), durationMillis = 900) }
        shot("$name-scrolled")

        rule.onNodeWithTag("made-search").performClick()
        rule.waitUntil(5_000) { keyboard() != null }; Thread.sleep(500)
        rule.onNodeWithTag("made-search").performTextInput("telescope"); until("only it") { there("Telescope") && !there("Thing 1") }
        assertEquals("one line keeps its height", his.height, place("made-search-box").height, 1f)
        assertTrue("above the keyboard", place("made-search-box").bottom <= keyboard()!!)
        shot("$name-found")
        rule.onNodeWithTag("made-search").performTextInput(" nowhere"); until("nothing") { there("Nothing found") }
        rule.onNodeWithTag("made-search-clear").performClick(); until("all again") { there("Thing 1") }

        // Back clears the words before it leaves the page.
        rule.onNodeWithTag("made-search").performTextInput("telescope"); until("only it") { !there("Thing 1") }
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; until("all again") { there("Thing 1") }
        rule.onNodeWithTag("made-search").performImeAction(); until("no keyboard") { keyboard() == null }; Thread.sleep(500)

        // The way back after archiving stands above the bar.
        rule.onAllNodesWithTag("made-thing")[0].performTouchInput { longClick() }; until("its menu") { there("Archive") }
        rule.onNodeWithText("Archive").performClick(); until("the notice") { there("is archived") }
        assertTrue("Undo above the bar", place("made-undo").bottom <= place("made-search-box").top); shot("$name-undo")
        assertEquals(AppTab.Artifacts, AppTabs.place)
    }
    @Test fun light() = run(false, "light")
    @Test fun dark() = run(true, "dark")
}

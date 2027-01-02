package app.pi.studio.research

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.di.SessionPlace
import app.pi.goldens.ResearchPractice
import app.pi.goldens.assistant
import app.pi.i18n.AppLanguage
import app.pi.i18n.PiLocale
import app.pi.studio.OwnersTheme
import app.pi.studio.agent.AgentStore
import app.pi.studio.keepBoardPicture
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.PiSessionViewModel
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs
import app.pi.ui.theme.applyPiSystemBars
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The list of Research with its floating header (openspec research-floating-header, board `research-floating-header` a). Pictures: files/boards. */
@RunWith(AndroidJUnit4::class)
class ResearchHeaderTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private lateinit var vm: PiSessionViewModel
    private var dark by mutableStateOf(false)
    private fun key(i: Int) = sessionRecordKey(ResearchPractice.file(i).path)
    private val names = mapOf("place-pill" to listOf("pill"), "place-mark" to listOf("mark"), "place-title" to listOf("title"), "place-line" to listOf("line"), "research-search-open" to listOf("search"), "research-box" to listOf("message-box"), "pi-tab-bar" to listOf("tabs"),
        "slim-row" to (0..10).map { "row-$it" })

    @Before fun ready() {
        on.targetContext.getSharedPreferences("pi_panes.v1", 0).edit().clear().commit()
        rule.runOnUiThread {
            AgentStore.resetForTest(on.targetContext); assistant()
            vm = PiSessionViewModel(rule.activity.application, SessionPlace.Research); AppTabs.place = AppTab.Research
            ResearchPractice.fill(vm, on.targetContext)
            // As on the board: the third is being looked up, two of the others are new.
            ResearchStore.countForTest(setOf(key(3), key(5)))
            ResearchPractice.put(vm, 2, true, ResearchPractice.home(), open = false)
        }
    }
    @After fun back() = on.runOnMainSync {
        PiLocale.setLanguage(on.targetContext, AppLanguage.System)
        ResearchPractice.clear(on.targetContext); ResearchStore.showForTest(emptyList(), null, emptyMap(), offered = false); ResearchStore.countForTest(null); AgentStore.resetForTest(null); AppTabs.place = AppTab.Agents
    }
    private fun show() {
        rule.runOnUiThread { applyPiSystemBars(rule.activity.window, dark) }
        rule.setContent { OwnersTheme(dark) { AppTabFrame(AppTab.Research, {}) { ResearchPage(vm, WindowInsets.statusBars.asPaddingValues(), false) } } }; rule.waitForIdle()
    }
    private fun keep(name: String) = keepBoardPicture(rule, rule.activity.window.decorView, "research-$name", names)
    private fun count(words: String) = rule.onAllNodes(hasContentDescription(words), useUnmergedTree = true).fetchSemanticsNodes().size
    private val dots get() = rule.onAllNodes(hasTestTag("research-new"), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun theScreensOfTheBoard() {
        show(); keep("list")
        rule.onNodeWithTag("research-list").performTouchInput { swipeUp(startY = centerY + 80.dp.toPx(), endY = centerY - 70.dp.toPx(), durationMillis = 1200) }; keep("list-scrolled")
        dark = true; rule.runOnUiThread { applyPiSystemBars(rule.activity.window, true) }; keep("list-dark")
    }
    @Test fun inChinese() { rule.runOnUiThread { PiLocale.setLanguage(on.targetContext, AppLanguage.ZhCn) }; show(); keep("list-zh") }

    @Test fun whatHeOpensIsNotNewAnyMore() {
        show()
        assertEquals(1, count("2 new answers")); assertEquals(2, dots); rule.onNodeWithText("1 still looking").assertIsDisplayed()
        // He watches the third: it does not count when it ends, also when its words come after he has left.
        rule.runOnUiThread { ResearchPractice.put(vm, 2, true, ResearchPractice.home()) }; rule.waitForIdle(); Thread.sleep(600)
        rule.runOnUiThread { ResearchPractice.put(vm, 2, false, ResearchPractice.home(), open = false) }; rule.waitForIdle(); Thread.sleep(600)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle(); Thread.sleep(600)
        on.runOnMainSync { ResearchStore.saidForTest(key(2), "Three are worth a look.") }; rule.waitForIdle()
        assertEquals("still the two", 1, count("2 new answers"))
        // He opens one of them.
        rule.runOnUiThread { ResearchPractice.put(vm, 3, false, ResearchPractice.home()) }; rule.waitForIdle(); Thread.sleep(600)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle(); Thread.sleep(600)
        assertEquals(1, count("1 new answer")); assertEquals(1, dots)
        // The search stands where it stood, without the pill.
        rule.onNodeWithTag("research-search-open").performClick(); rule.onNode(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("research-search"))).performTextInput("olive"); keep("list-search")
        assertEquals(0, rule.onAllNodes(hasTestTag("place-pill")).fetchSemanticsNodes().size)
    }
}

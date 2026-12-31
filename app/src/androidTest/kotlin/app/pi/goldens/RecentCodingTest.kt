package app.pi.goldens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.studio.OwnersTheme
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.belowPage
import app.pi.studio.keepBoardPicture
import app.pi.ui.PiSessionViewModel
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs
import app.pi.ui.screens.ChatScreen
import app.pi.ui.screens.RecentCodingMenu
import app.pi.ui.theme.PiUiScale
import app.pi.ui.theme.applyPiSystemBars
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RecentCodingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private val context = on.targetContext
    private val scale = PiUiScale.scalePercent
    private val place = AppTabs.place
    private lateinit var vm: PiSessionViewModel
    private var taps = 0
    private var opened = 0

    @After fun restore() = on.runOnMainSync {
        PiUiScale.setScalePercent(context, scale)
        AgentStore.resetForTest(null)
        AppTabs.place = place
    }

    private fun show(inChat: Boolean, empty: Boolean = false) {
        val small = context.resources.configuration.screenWidthDp <= 360
        val chats = if (empty) emptyList() else listOf(
            session("s1", "reader", "Offline search finds highlights", 2).copy(isCurrent = true),
            session("b", "keyboard", "Keyboard lags on the first letter", 6),
            session("c", "reader", if (small) "Pictures open at full size when I tap a thumbnail in the article" else "Pictures open at full size", 90),
            session("d", "observatory", "Fewer stories, better ones", 200),
            session("e", "notes", "Notes open without the ending", 2000),
            session("f", "reader", "An old one", 20000),
        )
        on.runOnMainSync {
            PiUiScale.setScalePercent(context, 100)
            applyPiSystemBars(rule.activity.window, inChat)
            AgentStore.resetForTest(context)
            assistant()
            AppTabs.place = if (inChat) AppTab.Coding else AppTab.Artifacts
            vm = PiSessionViewModel(rule.activity.application)
            if (!empty) vm.put(TALK)
            vm._sessionList.value = vm._sessionList.value.copy(rows = chats, total = chats.size, loading = false)
        }
        rule.setContent {
            OwnersTheme(inChat) {
                AppTabFrame(AppTabs.place, { taps++ }, codingMenu = { dismiss ->
                    RecentCodingMenu(vm, inChat, dismiss) { opened++ }
                }) {
                    if (!inChat) app.pi.studio.agent.AgentScreen(belowPage(), covered = false)
                    else ChatScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, {})
                }
            }
        }
        if (!inChat) {
            rule.waitForIdle()
            rule.runOnIdle { app.pi.studio.made.MadeStore.showForTest(galleryThings()) }
        }
        rule.onNodeWithTag("tab:coding").performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals(0, taps)
    }

    @Test fun activeChat() {
        show(true)
        rule.onNodeWithTag("session-0").assertIsSelected()
        rule.onNodeWithTag("session-4").assertIsDisplayed()
        if (context.resources.configuration.screenWidthDp >= 840) assertTrue("beside the tabs", rule.onNodeWithTag("recent-menu").fetchSemanticsNode().positionOnScreen.x > rule.onNodeWithTag("tab:coding").fetchSemanticsNode().let { it.positionOnScreen.x + it.size.width })
        rule.onNodeWithText("An old one").assertDoesNotExist()
        keepBoardPicture(rule, rule.activity.window.decorView, "coding-recent", mapOf("tab:coding" to listOf("coding"), "pi-tab-bar" to listOf("tabs")))
        rule.onNodeWithTag("session-0").performClick()
        rule.onNodeWithTag("recent-menu").assertDoesNotExist()
        assertEquals(0, opened)
        rule.onNodeWithTag("tab:coding").performTouchInput { click() }
        rule.runOnIdle { assertEquals(1, taps) }
    }

    @Test fun fromElsewhere() {
        show(false)
        keepBoardPicture(rule, rule.activity.window.decorView, "coding-away", mapOf("tab:coding" to listOf("coding"), "pi-tab-bar" to listOf("tabs")))
        rule.onNodeWithTag("session-0").assertIsNotSelected().performClick()
        rule.runOnIdle { assertEquals(1, opened) }
    }

    @Test fun emptyMenu() {
        show(false, empty = true)
        rule.onNodeWithTag("empty").assertIsDisplayed()
        keepBoardPicture(rule, rule.activity.window.decorView, "coding-empty", mapOf("tab:coding" to listOf("coding"), "pi-tab-bar" to listOf("tabs")))
        rule.onNodeWithTag("session-0").assertDoesNotExist()
    }
}

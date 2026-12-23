package app.pi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Which touches pull the Sessions drawer (openspec chat-gestures-and-pin). */
@RunWith(AndroidJUnit4::class)
class SessionDrawerSwipeTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var drawer: SessionDrawerMotion
    private lateinit var code: ScrollState
    private val list = LazyListState()
    private var open = false
    private var taps = 0
    private var pans = 0

    private fun chat(startOpen: Boolean = false) {
        open = startOpen
        rule.setContent {
            val scope = rememberCoroutineScope()
            drawer = remember { SessionDrawerMotion(startOpen, scope) }
            drawer.isOpen = { open }
            drawer.onRelease = { open = it }
            code = rememberScrollState()
            Box(Modifier.fillMaxSize().testTag("chat").sessionDrawerSwipe(drawer, opening = !startOpen)) {
                LazyColumn(Modifier.fillMaxSize(), state = list) {
                    item {
                        Box(Modifier.fillMaxWidth().height(120.dp).testTag("code").horizontalScroll(code)) {
                            Box(Modifier.width(2000.dp).height(120.dp).background(Color.Gray))
                        }
                    }
                    item {
                        Box(Modifier.fillMaxWidth().height(120.dp).testTag("diagram").pointerInput(Unit) {
                            detectDragGestures { change, _ -> change.consume(); pans++ }
                        })
                    }
                    items(200) { Box(Modifier.fillMaxWidth().height(80.dp).testTag("card$it").clickable { taps++ }) }
                }
            }
        }
    }

    private fun swipe(tag: String, gesture: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag(tag).performTouchInput(gesture)
        rule.waitForIdle()
    }

    private fun TouchInjectionScope.drag(from: Offset, by: Offset, ms: Long = 200, steps: Int = 12, hold: Boolean = false) {
        down(from)
        repeat(steps) { moveBy(by / steps.toFloat(), ms / steps) }
        if (hold) repeat(10) { move(30) }
        up()
    }

    private fun assertOpen(expected: Boolean) = rule.runOnIdle {
        assertEquals(expected, open)
        assertEquals(if (expected) 1f else 0f, drawer.position, 0f)
        assertFalse(drawer.dragging)
    }

    @Test fun shortFlickOnACardOpensWithoutTappingIt() {
        chat()
        swipe("card1") { drag(center, Offset(40.dp.toPx(), 12.dp.toPx()), ms = 80, steps = 5) }
        assertOpen(true)
        assertEquals(0, taps)
    }

    @Test fun startsInTheRightHalfToo() {
        chat()
        swipe("card1") { drag(Offset(width * 0.7f, centerY), Offset(width * 0.2f, 0f), ms = 80) }
        assertOpen(true)
    }

    @Test fun followsTheFingerAndGoesBackWhenPulledBack() {
        chat()
        rule.onNodeWithTag("card1").performTouchInput {
            down(Offset(width * 0.2f, centerY))
            repeat(10) { moveBy(Offset(width * 0.05f, 0f), 16) }
        }
        rule.runOnIdle {
            assertTrue("position ${drawer.position}", drawer.position in 0.4f..0.51f)
            assertFalse("raised before release", open)
        }
        rule.onNodeWithTag("card1").performTouchInput {
            repeat(10) { moveBy(Offset(-width * 0.045f, 0f), 16) }
            up()
        }
        rule.waitForIdle()
        assertOpen(false)
    }

    @Test fun fastDiagonalTheListTookFirstStillOpens() {
        chat()
        swipe("card1") { drag(center, Offset(120.dp.toPx(), 45.dp.toPx()), ms = 64, steps = 4) }
        assertOpen(true)
    }

    @Test fun worksWhileTheListIsStillMoving() {
        chat()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("chat").performTouchInput { drag(center, Offset(0f, -300.dp.toPx()), ms = 60, steps = 4) }
        rule.mainClock.advanceTimeBy(48)
        assertTrue("list should be coasting", list.isScrollInProgress)
        rule.onNodeWithTag("chat").performTouchInput { drag(center, Offset(120.dp.toPx(), 6.dp.toPx()), ms = 100) }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertOpen(true)
    }

    @Test fun scrollingNeverShowsTheDrawer() {
        chat()
        swipe("chat") { drag(center, Offset(50.dp.toPx(), -200.dp.toPx())) }
        assertOpen(false)
        assertTrue(list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0)
    }

    @Test fun codeKeepsItsSwipeUntilItIsAtTheStart() {
        chat()
        rule.runOnIdle { runBlocking { code.scrollTo(600) } }
        swipe("code") { drag(center, Offset(100.dp.toPx(), 0f), hold = true) }
        assertOpen(false)
        assertTrue("code should have scrolled, at ${code.value}", code.value < 600)

        rule.runOnIdle { runBlocking { code.scrollTo(0) } }
        swipe("code") { drag(center, Offset(120.dp.toPx(), 0f), ms = 120) }
        assertOpen(true)
    }

    @Test fun contentThatPansItselfKeepsItsSwipe() {
        chat()
        swipe("diagram") { drag(center, Offset(120.dp.toPx(), 0f)) }
        assertOpen(false)
        assertTrue(pans > 0)
    }

    @Test fun leftSwipeClosesAndRightDoesNothing() {
        chat(startOpen = true)
        swipe("card1") { drag(center, Offset(120.dp.toPx(), 0f)) }
        assertOpen(true)
        swipe("card1") { drag(center, Offset(-60.dp.toPx(), 5.dp.toPx()), ms = 80) }
        assertOpen(false)
    }
}

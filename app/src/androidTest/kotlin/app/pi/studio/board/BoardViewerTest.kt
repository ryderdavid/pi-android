package app.pi.studio.board

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import app.pi.ui.components.PiGlassPace
import app.pi.ui.genui.GenBlock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.transport.WorkspaceFileProvider
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiTheme
import java.io.File
import java.io.FileNotFoundException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The board viewer on a device, over a real board rendered by pi-design-boards (openspec
 * add-design-board-viewer 4.2). Screenshots go to the app's external files, folder `design-board/<width>`.
 */
@RunWith(AndroidJUnit4::class)
class BoardViewerTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val path = "design/boards/tide-app"
    private var sent: String? = null
    private var closed = false
    private var online by mutableStateOf(true)
    private lateinit var state: BoardViewerState

    private var manifest: (String) -> String = { it }

    private val provider = object : WorkspaceFileProvider {
        override suspend fun listFiles(path: String) = error("unused")
        override suspend fun changes() = error("unused")
        override suspend fun readFile(path: String, offset: Long, length: Int): ByteArray {
            val bytes = try {
                instrumentation.context.assets.open("design-board/" + path.substringAfter(".renders/")).use { it.readBytes() }
            } catch (e: FileNotFoundException) { throw BoardException(BoardProblem.NotRendered) }
                .let { if (path.endsWith("manifest.json")) manifest(it.decodeToString()).encodeToByteArray() else it }
            return bytes.copyOfRange(offset.toInt().coerceAtMost(bytes.size), (offset.toInt() + length).coerceAtMost(bytes.size))
        }
    }

    @Before fun clean() {
        instrumentation.targetContext.getSharedPreferences("design-board-feedback", 0).edit().clear().commit()
        BoardImages.clear()
    }

    private fun open(dark: Boolean = false, direction: String = "", palette: PiPalette = if (dark) PiPalette.Dark else PiPalette.Light) {
        val files = BoardFiles(provider, "repo:test", path)
        state = BoardViewerState(files, BoardDrafts(instrumentation.targetContext, files.key)).also { it.direction = direction }
        rule.setContent { PiTheme(dark = dark, palette = palette) { BoardViewerDialog(state, files, online, { sent = it }, { closed = true }) } }
        rule.waitUntil(10_000) { state.board != null }
        settle()
    }

    private fun settle() { rule.waitForIdle(); Thread.sleep(700); rule.waitForIdle() }

    private fun shot(name: String) {
        settle()
        val width = instrumentation.targetContext.resources.configuration.screenWidthDp
        val out = File(instrumentation.targetContext.getExternalFilesDir(null), "design-board/$width").apply { mkdirs() }
        instrumentation.uiAutomation.takeScreenshot().let { b -> File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private val wide get() = instrumentation.targetContext.resources.configuration.screenWidthDp >= 600

    /** Where a part of a screen is on the glass now. */
    private fun part(screen: String, id: String): Offset {
        val s = state.board!!.screens.first { it.key == screen }
        val e = state.elements.getValue(screen).first { it.id == id }
        val f = state.frames.getValue(screen)
        return Offset(f.left + e.x + e.w / 2, f.top + e.y + e.h / 2) * state.camera.scale + state.camera.offset
    }

    @Test fun commentTextAndSend() {
        open()
        shot("1-board")
        rule.onNodeWithText("Harbour wall").performClick()
        settle()
        assertEquals("harbour", state.direction)
        val whole = state.camera.scale
        rule.onNodeWithText("Comment").performClick()
        rule.waitUntil(5_000) { state.elements.size == 4 }
        rule.onNodeWithTag(BOARD_TAG).performTouchInput { click(part("harbour/today", "until")) }
        settle()
        assertEquals("until", state.target?.element?.id)
        rule.onNode(hasSetTextAction()).performTextInput("Say how long that is as well")
        shot("2-comment")
        val near = state.camera.scale
        rule.onNodeWithText("Add").performClick()
        settle()
        assertTrue("commenting goes closer and comes back", near > whole && kotlin.math.abs(state.camera.scale - whole) < 0.01f)
        assertEquals("harbour/today", state.notes.single().let { it.direction + "/" + it.screen })

        rule.onNodeWithTag(BOARD_TAG).performTouchInput { click(part("harbour/week", "alarm")) }
        settle()
        rule.onNodeWithText("Change text").performClick()
        rule.onNodeWithText("Add").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("Please ")
        rule.onNodeWithText("Add").performClick()
        settle()
        if (!wide) rule.onNodeWithText("Feedback 2").performClick()
        shot("3-feedback")

        online = false
        rule.onNodeWithText("Send 2 notes").assertIsNotEnabled()
        online = true
        rule.onNodeWithText("Send 2 notes").assertIsEnabled().performClick()
        rule.waitForIdle()
        assertTrue(sent!!, sent!!.startsWith("Design board feedback\nBoard: $path, revision 1\n1. harbour/today #until (\"14:25\"): Say how long that is as well\n2. harbour/week #alarm: change the text \"Warn me at 13:55\" to "))
        assertTrue(closed)
        assertTrue(state.notes.isEmpty())
    }

    @Test fun zoomPanAndBack() {
        open(dark = true)
        val whole = state.camera.scale
        rule.onNodeWithTag(BOARD_TAG).performTouchInput { click(part2(rect("almanac/today-fold"))) }
        settle()
        assertEquals("today-fold", state.focus)
        assertTrue(state.camera.scale > whole)
        shot("4-focus-dark")
        rule.onNodeWithText("Harbour wall").performClick()
        settle()
        assertEquals("the same screen stays in view across directions", "today-fold", state.focus)
        val before = state.camera
        rule.onNodeWithTag(BOARD_TAG).performTouchInput { pinch(center + Offset(-60f, 0f), center + Offset(-200f, 0f), center + Offset(60f, 0f), center + Offset(200f, 0f), 300) }
        settle()
        assertTrue(state.camera.scale > before.scale * 1.5f)
        repeat(4) { rule.onNodeWithTag(BOARD_TAG).performTouchInput { swipe(center + Offset(-300f, -500f), center + Offset(300f, 500f), 60) } }
        settle()
        val view = state.camera.toView(rect("harbour/today"))
        assertTrue("the board cannot be thrown off the screen: $view", view.left < rule.onNodeWithTag(BOARD_TAG).fetchSemanticsNode().size.width)
        rule.runOnIdle { assertTrue(state.back()) }
        settle()
        assertNull(state.focus)
        assertEquals(whole, state.camera.scale, 0.01f)
    }

    @Test fun cardKeepsItsHeightAndOpensTheBoard() {
        val files = BoardFiles(provider, "repo:test", path)
        var opened: String? = null
        var height = 0
        val heights = mutableSetOf<Int>()
        rule.setContent {
            PiTheme(dark = false) {
                Box(Modifier.width(360.dp).padding(12.dp).onSizeChanged { height = it.height; heights += it.height }) {
                    BoardCardContent(GenBlock.Board(null, path), files, onOpen = { opened = it })
                }
            }
        }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Tide app").fetchSemanticsNodes().isNotEmpty() }
        shot("8-card")
        assertEquals("the card never changes height while it loads: $heights", 1, heights.size)
        rule.onNodeWithText("8 screens, 2 directions").assertIsDisplayed()
        rule.onNodeWithText("Open board").performClick()
        assertEquals(path, opened)
    }

    private fun rect(key: String) = state.frames.getValue(key)
    private fun part2(r: androidx.compose.ui.geometry.Rect) = r.center * state.camera.scale + state.camera.offset

    /** The board of 28 December 2026: the second name ended exactly at the edge, and the third was the current one. */
    @Test fun directionsOutOfSightAreAnnounced() {
        manifest = { it.replace("\"Almanac\"", "\"Down the line, first out on top\"").replace("\"Harbour wall\"", "\"Down the line, first out at the bottom\"")
            .replace("\"directions\": [", "\"directions\": [{\"id\": \"right\", \"name\": \"First out on the right\", \"idea\": \"\"},") }
        open(direction = "harbour", palette = PiPalette.Light.copy(pageBg = Color(0xFFFDF6E3), cardBg = Color(0xFFF5EED8), borderMuted = Color(0xFFDCD3B5), text = Color(0xFF073642), muted = Color(0xFF657B83)))
        shot("9-directions-last")
        val room = rule.onNodeWithTag(BOARD_TAG).fetchSemanticsNode().size.width
        val last = rule.onNodeWithText("Down the line, first out at the bottom")
        last.assertIsSelected()
        last.fetchSemanticsNode().boundsInWindow.let { assertTrue("the current one is whole: $it of $room", it.left > 0 && it.right < room && it.width >= last.fetchSemanticsNode().size.width - 1f) }
        rule.onNodeWithContentDescription("More after").assertDoesNotExist()
        repeat(3) { if (rule.onAllNodesWithContentDescription("More before").fetchSemanticsNodes().isNotEmpty()) { rule.onNodeWithContentDescription("More before").performClick(); settle() } }
        rule.onNodeWithContentDescription("More before").assertDoesNotExist()
        rule.onNodeWithText("First out on the right").assertIsDisplayed()
        rule.onNodeWithContentDescription("More after").assertIsDisplayed()
        shot("10-directions-first")
        rule.runOnIdle { assertEquals("looking along the row chooses nothing", "harbour", state.direction) }
    }

    @Test fun noArrowWhenAllDirectionsFit() {
        open()
        rule.onNodeWithContentDescription("More after").assertDoesNotExist()
        rule.onNodeWithContentDescription("More before").assertDoesNotExist()
    }

    /** What lies under the controls shows through, in both themes. For the eye: pictures 11 and 12. */
    private fun screensUnderTheGlass(dark: Boolean, name: String) {
        PiGlassPace.watched = false
        try {
            open(dark)
            rule.onNodeWithTag(BOARD_TAG).performTouchInput { pinch(center + Offset(-60f, 0f), center + Offset(-300f, 0f), center + Offset(60f, 0f), center + Offset(300f, 0f), 300) }
            shot(name)
        } finally { PiGlassPace.watched = true }
    }
    @Test fun glassInTheLight() = screensUnderTheGlass(false, "11-glass-light")
    @Test fun glassInTheDark() = screensUnderTheGlass(true, "12-glass-dark")

    @Test fun livePageAndSliders() {
        open()
        rule.onNodeWithTag(BOARD_TAG).performTouchInput { click(part2(rect("almanac/today"))) }
        settle()
        rule.onNodeWithText("Try it").performClick()
        Thread.sleep(2500)
        shot("5-live")
        rule.onNodeWithText("Add to feedback").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Main figure").performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
        settle()
        shot("6-live-moved")
        rule.onNodeWithText("Add to feedback").performClick()
        settle()
        val note = state.notes.single()
        assertEquals(listOf("--figure", "100px", "76px"), listOf(note.target, note.value, note.before))
        assertNull(state.live)
    }

    @Test fun feedbackSurvivesClosingAndRevisionsAreNamed() {
        open()
        rule.runOnIdle { state.keep(listOf(BoardNote(BoardNote.Kind.Comment, "almanac", "week", value = "Too much"))) }
        val again = BoardViewerState(state.files, BoardDrafts(instrumentation.targetContext, state.files.key)).also { it.show(state.board!!) }
        assertEquals("Too much", again.notes.single().value)
        rule.onNodeWithContentDescription("Revision 1").performClick()
        settle()
        rule.onNodeWithText("Latest").assertIsDisplayed()
        shot("7-revisions")
        rule.runOnIdle { state.back() }
        assertEquals(1, rule.onAllNodesWithText("Tide app").fetchSemanticsNodes().size)
    }
}

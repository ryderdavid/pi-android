package app.pi.studio.agent

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.studio.builds.BuildChat
import app.pi.studio.builds.ReadyWork
import app.pi.ui.screens.BuildTags
import app.pi.ui.screens.BuildsCard
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The card of the coding sessions (openspec coding-updates-in-coding). Run it at both widths of the phone. */
@RunWith(AndroidJUnit4::class)
class CodingCardTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val opened = ArrayList<String>()
    private val approval = CodingRow("cs-1", "Night reading", "ok", true, "approval", "Install build 12 on your phone? The app restarts once.", tests = "212 unit tests and 9 emulator tests passed", untested = "Reading for more than an hour", left = "The checklist of build 11", title = "Night mode for reading", project = "reader", branch = "night-mode")
    private val step = CodingRow("cs-2", "Sync", "ok", true, "approval", "It replaces what is on GitHub.", command = "git push --force origin HEAD:main", title = "Sync", project = "reader")
    private val attempt = CodingRow("cs-3", "Reading aloud", "try", true, "checklist", "Books can be read aloud now.", attempt = "Open any book and hold the page. It starts to read from there.", title = "Read pages aloud", project = "reader")
    private val drawings = CodingRow("cs-4", "Shelf covers", "drawings", true, "drawings", "Two ways to show books without a cover. Pick the one you like.", title = "Covers on the shelf", project = "reader")
    private val bare = CodingRow("cs-5", "A title that nobody has made short and that goes on for a while", "answer", true, title = "x", project = "reader")
    private val stuck = CodingRow("cs-6", "Import", "stopped", true, title = "Import", project = "reader")
    private val working = CodingRow("cs-7", "Search", "working", title = "Find words in all books", project = "reader")
    private val done = CodingRow("cs-8", "Bookmarks", "done", text = "They keep their order now.", tests = "12 passed", title = "Bookmarks lose their order", project = "reader")
    private var rows by mutableStateOf(listOf<CodingRow>())

    @Before fun folded() { StudioCoding.unfolded = false; StudioCoding.doneShown = false }
    private fun show(dark: Boolean = false, scale: Float = 1f) = rule.setContent {
        PiTheme(dark = dark) { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).testTag("page").verticalScroll(rememberScrollState()).padding(14.dp)) { CodingCard(rows, onActions = { opened += it.id + "/actions" }) { row, kind -> opened += row.id + "/" + kind } }
        } }
    }
    private fun keep(name: String) {
        rule.waitForIdle()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "coding").apply { mkdirs() }
        val image = rule.onNodeWithTag("page").captureToImage().asAndroidBitmap()
        File(dir, "$name-${if (instrumentation.targetContext.resources.configuration.screenWidthDp >= 600) "wide" else "narrow"}.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** Each is brought into view first: what is scrolled away has no touch area. */
    private fun targets() {
        val all = rule.onAllNodes(hasClickAction())
        val last = all.fetchSemanticsNodes().lastIndex
        for (i in 0..last) {
            // The one after it too, so that the edge of the screen does not cut it.
            all[minOf(i + 1, last)].performScrollTo()
            val touch = all[i].fetchSemanticsNode().touchBoundsInRoot
            assertTrue("$i $touch", with(rule.density) { touch.height >= 47.5.dp.toPx() && touch.width >= 40.dp.toPx() })
        }
        all.onFirst().performScrollTo()
    }

    @Test fun whatWaitsSaysSoAndLeadsThere() {
        rows = listOf(approval, attempt, drawings, working, done); show(); keep("light"); targets()
        rule.onNodeWithText("3 need you").assertIsDisplayed(); rule.onNodeWithText("Needs your OK").assertIsDisplayed(); rule.onNodeWithText("Done: Bookmarks").assertExists()
        rule.onNodeWithText("212 unit tests", substring = true).assertDoesNotExist(); rule.onNodeWithText("night-mode", substring = true).assertDoesNotExist(); rule.onNodeWithText("hold the page", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Review and approve").performScrollTo().performClick(); rule.onNodeWithText("Open checklist").performScrollTo().performClick(); rule.onNodeWithText("See the drawings").performScrollTo().performClick()
        assertEquals(listOf("cs-1/approval", "cs-3/checklist", "cs-4/drawings"), opened)
        rule.onNodeWithText("What to try").performScrollTo().performClick(); rule.onNodeWithText("hold the page", substring = true).assertExists()
        rule.onNodeWithText("Night reading").performScrollTo().performClick(); rule.onNodeWithText("212 unit tests", substring = true).assertExists(); rule.onNodeWithText("Reading for more than an hour").assertExists(); rule.onNodeWithText("The checklist of build 11").assertExists()
        keep("light-open"); targets()
        rule.onAllNodesWithTag("coding-session").onFirst().performScrollTo().performClick(); assertEquals("cs-1/session", opened.last())
        // What was unfolded stays so while the card changes where it stands.
        rows = listOf(approval, attempt.copy(waits = false, status = "working", text = "", attempt = "", place = "session"), working, done); rule.waitForIdle()
        rule.onNodeWithText("1 needs you").assertIsDisplayed(); rule.onNodeWithText("Reading for more than an hour").assertExists()
    }

    /** Drawn as small as in Feed; a finger that lands just above still presses it. */
    @Test fun aSmallButtonTakesATapBesideIt() {
        rows = listOf(attempt); show()
        val button = rule.onNodeWithTag("coding-open")
        assertEquals(34f, with(rule.density) { button.fetchSemanticsNode().size.height.toDp().value }, 0.5f)
        button.performTouchInput { click(Offset(centerX, -5.dp.toPx())) }; assertEquals(listOf("cs-3/checklist"), opened)
    }

    /** Beside the card it has to match, in the theme and at the widths of the owner's phone. */
    @Test fun itsButtonsAndFrameMatchTheBuildsCard() {
        rows = listOf(attempt, approval, working, done)
        val theme = PiThemeStudio.masterPresets.first { it.id == "solarized" }
        val work = ReadyWork("w", "reader", "Night reading", 0, BuildChat("c", "/s/2026_c.jsonl", "repo:reader"))
        rule.setContent { PiTheme(dark = true, palette = PiThemeStudio.synthesize(theme.darkCanvas, theme.accentHue, theme.monochrome, theme.mood)) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).testTag("page").padding(vertical = 14.dp)) {
                BuildsCard(emptyList(), emptySet(), false, {}, { _, _ -> }, {}, listOf(work), setOf("w"))
                CodingCard(rows, Modifier.padding(14.dp)) { _, _ -> }
            }
        } }
        keep("beside-builds")
        fun height(tag: String) = rule.onAllNodesWithTag(tag).onFirst().fetchSemanticsNode().size.height
        assertEquals(height(BuildTags.SEND), height("coding-open"))
        // The corner of the frame: its radius, its line, its ground, and no shadow or shading.
        fun corner(tag: String) = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap().let { b -> List(30 * 30) { b.getPixel(it % 30, it / 30) } }
        assertEquals(corner(BuildTags.CARD), corner("coding-card"))
        // Nothing is drawn around the buttons: below them, up to the divider, is the ground of the card.
        val page = rule.onNodeWithTag("page"); val image = page.captureToImage().asAndroidBitmap(); val origin = page.fetchSemanticsNode().boundsInRoot
        for (tag in listOf(BuildTags.SEND, "coding-open")) {
            val b = rule.onAllNodesWithTag(tag).onFirst().fetchSemanticsNode().boundsInRoot.translate(-origin.left, -origin.top)
            val gap = with(rule.density) { 5.dp.roundToPx() }
            val below = (1..gap).map { image.getPixel(b.center.x.toInt(), b.bottom.toInt() + it) }.toSet()
            assertEquals("$tag $below", 1, below.size)
        }
    }

    @Test fun withNothingWaitingItIsALine() {
        rows = listOf(working, working.copy(id = "cs-9", name = "Voice"), done); show(); keep("quiet"); targets()
        rule.onNodeWithText("2 working").assertIsDisplayed(); rule.onNodeWithText("Voice").assertDoesNotExist()
        rule.onNodeWithTag("coding-head").performScrollTo().performClick(); rule.onNodeWithText("Voice").assertIsDisplayed(); keep("quiet-open"); targets()
        rule.onNodeWithTag("coding-done").performScrollTo().performClick(); rule.onNodeWithText("Bookmarks").performScrollTo().performClick(); rule.onNodeWithText("12 passed").assertIsDisplayed(); rule.onNodeWithText("They keep their order now.").assertIsDisplayed()
        rule.onNodeWithText("Open session").performScrollTo().performClick(); assertEquals("cs-8/session", opened.last())
        rule.onNodeWithText("Voice").performTouchInput { longClick() }; assertEquals("cs-9/actions", opened.last())
    }

    @Test fun withoutWordsForHimThereIsAStatusOnly() {
        rows = listOf(step, bare, stuck, attempt.copy(id = "cs-10", status = "later", waits = true, attempt = "")); show(); keep("bare"); targets()
        rule.onNodeWithText("Needs your answer").assertExists(); rule.onNodeWithText("git push --force origin HEAD:main").assertExists(); rule.onNodeWithText("It stopped before", substring = true).assertExists(); rule.onNodeWithText("Needs you").assertExists()
    }

    @Test fun dark() { rows = listOf(approval, attempt, drawings, stuck, working, done); show(dark = true); rule.onNodeWithText("Night reading").performScrollTo().performClick(); keep("dark") }
    @Test fun large() { rows = listOf(approval, attempt, working, done); show(scale = 2f); keep("large"); targets() }
}

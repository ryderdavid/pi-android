package app.pi.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiUiScale
import app.pi.ui.theme.ProvidePiBaseScaleSource
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** One menu for the whole app (openspec shared-menu). */
@RunWith(AndroidJUnit4::class)
class PiMenuTest {
    @get:Rule val rule = createComposeRule()

    private val light = PiPalette.Light.copy(pageBg = Color(0xFFFDF6E3), cardBg = Color(0xFFF5EED8), borderMuted = Color(0xFFDCD3B5), accent = Color(0xFF356C86), text = Color(0xFF1E3238), muted = Color(0xFF52686F))
    private var dark by mutableStateOf(false)
    private var scale by mutableStateOf(1f)
    private var picked = ""

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val usual = PiUiScale.scalePercent
    // Its own scale makes everything in the app smaller or larger; here a dp is a dp.
    @Before fun plainScale() = PiUiScale.setScalePercent(context, 100)
    @After fun usualScale() = PiUiScale.setScalePercent(context, usual)

    private fun show(items: List<PiMenuItem>, placement: PiMenuPlacement, at: Alignment, alignEnd: Boolean = false) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) { ProvidePiBaseScaleSource {
                PiTheme(dark = dark, palette = if (dark) PiPalette.Dark else light) {
                    Box(Modifier.fillMaxSize().background(PiTheme.palette.pageBg)) {
                        // Clear of the system bars, and with room on one side only.
                        Box(Modifier.align(at).padding(horizontal = 12.dp, vertical = 90.dp)) {
                            Box((if (alignEnd) Modifier.size(48.dp) else Modifier.fillMaxWidth().height(54.dp)).testTag("anchor").background(PiTheme.palette.cardBg))
                            PiMenu(true, {}, items, placement, Modifier.testTag("menu"), alignEnd = alignEnd)
                        }
                    }
                }
            } }
        }
        rule.waitForIdle()
    }

    private fun picture(name: String) {
        rule.waitForIdle()
        Thread.sleep(400) // The menu is a window of its own and reaches the screen a little later.
        val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
        File(dir, "menu-$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** On the screen, as the menu is a window of its own. */
    private fun box(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().let { it.positionOnScreen.y to it.positionOnScreen.y + it.size.height }
    private fun gap() = 8 * rule.density.density

    private fun projects(chosen: String, more: Int = 0) =
        listOf(PiMenuItem("New project…", icon = PiIcons.Add) { picked = "new" }) +
            (listOf("pi-android", "pi-studio-extensions", "thought-catalog", "HomeAgentic/omalauncher-custom", "Scratch", "flats-evaluator") + List(more) { "project-$it" })
                .mapIndexed { i, name -> PiMenuItem(name, selected = name == chosen, dividerBefore = i == 0) { picked = name } }

    @Test fun standsAboveItsWholeAnchor() {
        show(projects("Scratch"), PiMenuPlacement.Above, Alignment.BottomCenter)
        assertEquals(gap(), box("anchor").first - box("menu").second, 2f)
        rule.onNodeWithText("Scratch").assertIsSelected()
        val row = rule.onNodeWithText("Scratch").fetchSemanticsNode().size.height
        assertTrue("row $row", row >= 48 * rule.density.density - 1)
        picture("projects-light")
        dark = true; picture("projects-dark")
        dark = false; scale = 1.3f; picture("projects-large")
        val long = rule.onNodeWithText("HomeAgentic/omalauncher-custom").fetchSemanticsNode().size.height
        assertTrue("a long name takes a second line: $long", long > row)
        assertEquals(gap(), box("anchor").first - box("menu").second, 2f)
        rule.onNodeWithText("thought-catalog").performClick()
        rule.runOnIdle { assertEquals("thought-catalog", picked) }
    }

    @Test fun aLongOneStaysOnScreenAndOpensAtTheChoice() {
        show(projects("project-28", more = 30), PiMenuPlacement.Above, Alignment.BottomCenter)
        rule.onNodeWithText("project-28").assertIsDisplayed().assertIsSelected()
        val top = box("menu").first / rule.density.density
        assertTrue("uses the height there is, clear of the status bar: $top", top in 20f..100f)
        assertEquals(gap(), box("anchor").first - box("menu").second, 2f)
        picture("long")
    }

    @Test fun standsBelowItsButtonAndMarksDeleting() {
        show(
            listOf(PiMenuItem("Restore session", icon = PiIcons.ArchiveRestore) {}, PiMenuItem("Delete session", icon = PiIcons.Delete, dividerBefore = true, destructive = true) { picked = "delete" }),
            PiMenuPlacement.Below, Alignment.TopEnd, alignEnd = true,
        )
        assertEquals(gap(), box("menu").first - box("anchor").second, 2f)
        picture("delete")
        rule.onNodeWithText("Delete session").performClick()
        rule.runOnIdle { assertEquals("delete", picked) }
    }

    @Test fun turnsToTheSideWithRoom() {
        show(projects("Scratch"), PiMenuPlacement.Below, Alignment.BottomCenter)
        assertEquals(gap(), box("anchor").first - box("menu").second, 2f)
    }
}

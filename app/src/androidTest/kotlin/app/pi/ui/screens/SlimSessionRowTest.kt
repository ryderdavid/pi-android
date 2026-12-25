package app.pi.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The slim 2-line session row on a device (openspec sessions-archive-and-chat-pin task 5.3):
 * project chip in flat views and not under a project folder, `…` versus `×`, and a long title
 * kept to one ellipsized line without cropping glyphs.
 */
@RunWith(AndroidJUnit4::class)
class SlimSessionRowTest {
    @get:Rule val rule = createComposeRule()

    private val project = SlimRowProject("pi-android")

    @Composable
    private fun Row(
        context: SlimRowContext,
        title: String = "Session archiving",
        active: Boolean = false,
        running: Boolean = false,
        position: PiCardGroupPosition = PiCardGroupPosition.Single,
        projectChip: SlimRowProject = project,
        archiveLabel: String? = null,
        work: app.pi.studio.ChatWork? = null,
        onOpen: () -> Unit = {},
        onTrailing: () -> Unit = {},
    ) {
        SlimSessionRow(
            title = title,
            ageText = slimAgeLabel(3 * 60 * 60_000L, zh = false),
            countText = slimMessageCountLabel(12, zh = false),
            chips = slimRowChips(context, projectChip, active, running, archiveLabel, slimForkLabel("plan", zh = false)),
            trailing = slimRowTrailing(context),
            onOpen = onOpen,
            onLongPress = {},
            onTrailing = onTrailing,
            position = position,
            active = active,
            pinned = context == SlimRowContext.Recent,
            named = true,
            work = work,
        )
    }

    private fun titleLayout(): TextLayoutResult {
        val node = rule.onNodeWithTag(SlimRowTags.TITLE, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.single()
    }

    @Test fun flatRowShowsProjectChipAndMoreButton() {
        var opened = 0
        var more = 0
        rule.setContent {
            PiTheme(dark = true) {
                Column(Modifier.width(360.dp)) {
                    Row(SlimRowContext.Recent, onOpen = { opened++ }, onTrailing = { more++ })
                }
            }
        }
        rule.onNodeWithTag(SlimRowTags.PROJECT, useUnmergedTree = true).assertExists()
        rule.onNodeWithTag(SlimRowTags.MORE, useUnmergedTree = true).assertExists()
        rule.onAllNodesWithTag(SlimRowTags.UNPIN, useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag(SlimRowTags.MORE, useUnmergedTree = true).performClick()
        rule.onNodeWithTag(SlimRowTags.TITLE, useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals("… opens the actions", 1, more)
        assertEquals("tapping the row opens it", 1, opened)
    }

    /** openspec show-session-work: the id keeps its width however long the name is. */
    @Test fun workLineNamesTheSpecAndKeepsTheIdWhole() {
        rule.setContent {
            PiTheme(dark = false) {
                Column(Modifier.width(360.dp).testTag("work-rows")) {
                    Row(SlimRowContext.Recent, position = PiCardGroupPosition.Top, work = app.pi.studio.ChatWork("establish-container-first-agent-infrastructure-everywhere", "msi-lpc.18", "Set up"))
                    Row(SlimRowContext.Recent, position = PiCardGroupPosition.Middle, work = app.pi.studio.ChatWork(null, "pia-08b", "Archive takes the System Prompt tile"))
                    Row(SlimRowContext.Recent, position = PiCardGroupPosition.Bottom)
                }
            }
        }
        rule.onAllNodesWithTag(SlimRowTags.WORK, useUnmergedTree = true).assertCountEquals(2)
        val line = rule.onAllNodesWithTag(SlimRowTags.WORK, useUnmergedTree = true)[0].getBoundsInRoot()
        val id = rule.onNodeWithContentDescription("msi-lpc.18", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("the id ends inside the line", id.right <= line.right)
        assertTrue("the id is whole, was ${id.right - id.left}", id.right - id.left >= 60.dp)
        val plain = rule.onAllNodesWithTag(SlimRowTags.ROW, useUnmergedTree = true)[2].getBoundsInRoot()
        assertTrue("a row without work keeps its height", plain.bottom - plain.top <= 72.dp)
        val bitmap = rule.onNodeWithTag("work-rows").captureToImage().asAndroidBitmap()
        InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)?.let { dir ->
            File(dir, "slim-work-line.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Under a project's folder there are no chips, so the work fills their line instead of adding one. */
    @Test fun workTakesTheEmptyLineUnderAProjectFolder() {
        rule.setContent {
            PiTheme(dark = false) {
                Column(Modifier.width(360.dp)) {
                    SlimSessionRow("Search", "now", "4 msgs", emptyList(), SlimRowTrailing.More, {}, {}, {}, work = app.pi.studio.ChatWork("offline-search", "demo-2", "Find"))
                }
            }
        }
        val row = rule.onNodeWithTag(SlimRowTags.ROW, useUnmergedTree = true).getBoundsInRoot()
        assertTrue("two lines, was ${row.bottom - row.top}", row.bottom - row.top <= 72.dp)
        val work = rule.onNodeWithTag(SlimRowTags.WORK, useUnmergedTree = true).getBoundsInRoot()
        val count = rule.onNodeWithTag(SlimRowTags.COUNT, useUnmergedTree = true).getBoundsInRoot()
        assertTrue("on one line with the count", work.top < count.bottom && count.top < work.bottom)
    }

    @Test fun searchAndArchivedRowsShowTheProjectChip() {
        rule.setContent {
            PiTheme(dark = false) {
                Column(Modifier.width(360.dp)) {
                    Row(SlimRowContext.Search, position = PiCardGroupPosition.Top)
                    Row(SlimRowContext.Archived, position = PiCardGroupPosition.Bottom, archiveLabel = "Auto > 30d")
                }
            }
        }
        rule.onAllNodesWithTag(SlimRowTags.PROJECT, useUnmergedTree = true).assertCountEquals(2)
        rule.onAllNodesWithTag(SlimRowTags.MORE, useUnmergedTree = true).assertCountEquals(2)
    }

    @Test fun groupedRowOmitsProjectChipButKeepsTheSlimHeight() {
        rule.setContent {
            PiTheme(dark = true) {
                Column(Modifier.width(360.dp)) {
                    Row(SlimRowContext.ByProject, active = true)
                }
            }
        }
        rule.onAllNodesWithTag(SlimRowTags.PROJECT, useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag(SlimRowTags.MORE, useUnmergedTree = true).assertExists()
        val row = rule.onNodeWithTag(SlimRowTags.ROW, useUnmergedTree = true).getBoundsInRoot()
        val height = row.bottom - row.top
        assertTrue("at least the 56 dp target, was $height", height >= SLIM_ROW_MIN_HEIGHT)
        assertTrue("still a slim 2-line row, was $height", height <= 72.dp)
    }

    @Test fun pinnedRowHasUnpinInsteadOfMore() {
        var unpinned = 0
        rule.setContent {
            PiTheme(dark = true) {
                Column(Modifier.width(360.dp)) {
                    Row(SlimRowContext.Pinned, projectChip = SlimRowProject("Scratch", scratch = true), onTrailing = { unpinned++ })
                }
            }
        }
        rule.onNodeWithTag(SlimRowTags.PROJECT, useUnmergedTree = true).assertExists()
        rule.onAllNodesWithTag(SlimRowTags.MORE, useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag(SlimRowTags.UNPIN, useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals("× unpins", 1, unpinned)
    }

    @Test fun longTitleStaysOnOneEllipsizedLine() {
        rule.setContent {
            PiTheme(dark = true) {
                Column(Modifier.width(320.dp)) {
                    Row(
                        SlimRowContext.Recent,
                        title = "Session archiving and a very long title that keeps going well past the edge of the row",
                    )
                }
            }
        }
        val layout = titleLayout()
        assertEquals(1, layout.lineCount)
        assertTrue("the title is ellipsized", layout.isLineEllipsized(0))
    }

    @Test fun enlargedTextGrowsTheRowInsteadOfCroppingGlyphs() {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.6f)) {
                PiTheme(dark = true) {
                    Column(Modifier.width(360.dp)) {
                        Row(SlimRowContext.Recent, title = "Égjpqy 中文 archiving thing", archiveLabel = "Égjpqy 中文")
                    }
                }
            }
        }
        val layout = titleLayout()
        val title = rule.onNodeWithTag(SlimRowTags.TITLE, useUnmergedTree = true).getBoundsInRoot()
        val row = rule.onNodeWithTag(SlimRowTags.ROW, useUnmergedTree = true).getBoundsInRoot()
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val titleHeightPx = (title.bottom - title.top).value * density
        assertEquals(1, layout.lineCount)
        assertTrue("title box holds its whole line", titleHeightPx + 1f >= layout.size.height)
        assertTrue("title sits inside the row", title.top >= row.top && title.bottom <= row.bottom)
        assertTrue("the row grew past 56 dp", row.bottom - row.top > SLIM_ROW_MIN_HEIGHT)
    }

    /** Renders a small gallery and saves it for a visual check (pulled from the app's external files dir). */
    @Test fun galleryCapture() {
        rule.setContent {
            PiTheme(dark = true) {
                Column(Modifier.width(380.dp).padding(8.dp).testTag("gallery")) {
                    Row(SlimRowContext.Pinned, position = PiCardGroupPosition.Top, projectChip = SlimRowProject("Scratch", scratch = true))
                    Row(SlimRowContext.Pinned, position = PiCardGroupPosition.Bottom, active = true, running = true)
                    Row(SlimRowContext.Recent, position = PiCardGroupPosition.Top, title = "Égjpqy 中文 a long recent title that will be ellipsized")
                    Row(SlimRowContext.Recent, position = PiCardGroupPosition.Middle, active = true)
                    Row(SlimRowContext.Search, position = PiCardGroupPosition.Bottom, archiveLabel = "Archived")
                    Row(SlimRowContext.ByProject, position = PiCardGroupPosition.Single)
                }
            }
        }
        val bitmap = rule.onNodeWithTag("gallery").captureToImage().asAndroidBitmap()
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
        if (dir != null) {
            File(dir, "slim-session-rows.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue(bitmap.width > 0 && bitmap.height > 0)
    }
}

package app.pi.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.StateTone
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Notices wear the header pills' surface, not the cards' (openspec shared-notice-surface). */
@RunWith(AndroidJUnit4::class)
class SharedNoticeTest {
    @get:Rule val rule = createComposeRule()

    private val solarized = PiPalette.Light.copy(
        pageBg = Color(0xFFFDF6E3), cardBg = Color(0xFFF5EED8), borderMuted = Color(0xFFDCD3B5), accent = Color(0xFF2F6F8F),
    )

    @Test fun undoBarCountsDownAndCloses() {
        var undo by mutableStateOf<ArchiveUndo?>(null)
        rule.setContent {
            PiTheme(dark = false, palette = solarized) {
                Box(Modifier.testTag("bar").background(PiTheme.palette.cardBg).padding(vertical = 20.dp)) {
                    undo?.let { ArchiveUndoBar(it, onDone = { undo = null }) }
                }
            }
        }
        rule.runOnIdle { undo = ArchiveUndo("Archiving \"Fix open spec brief handling\"") {} }
        fun shows(label: String) = rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        rule.waitUntil(3_000) { shows("Undo · 9s") }
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
        File(dir, "undo-countdown.png").outputStream().use {
            rule.onNodeWithTag("bar").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        rule.waitUntil(4_000) { shows("Undo · 7s") }
        rule.waitUntil(10_000) { undo == null }
    }

    @Test fun archiveNoticeMatchesHeaderPillAndUndoWorks() {
        var dark by mutableStateOf(false)
        var undone = 0
        rule.setContent {
            val palette = if (dark) PiPalette.Dark else solarized
            PiTheme(dark = dark, palette = palette) {
                Column(
                    Modifier.testTag("root").background(PiTheme.palette.cardBg).padding(vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Box(Modifier.testTag("header").padding(horizontal = 12.dp)) {
                        FloatingTopCapsule(scrolled = true) { Box(Modifier.fillMaxWidth().height(42.dp)) }
                    }
                    Box(Modifier.testTag("notice")) {
                        WorkspaceSnackBar(
                            WorkspaceSnack("Archiving \"Fix open spec brief handling\"", StateTone.Muted),
                            action = WorkspaceSnackAction("Undo") { undone++ },
                        )
                    }
                    WorkspaceSnackBar(WorkspaceSnack("Could not read the folder", StateTone.Warning))
                    WorkspaceSnackBar(WorkspaceSnack("Delete failed", StateTone.Error))
                }
            }
        }
        for (d in listOf(false, true)) {
            dark = d
            rule.waitForIdle()
            val name = if (d) "dark" else "light"
            val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
            File(dir, "notice-$name.png").outputStream().use {
                rule.onNodeWithTag("root").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            val density = rule.density.density
            val x = (18 * density).toInt() // inside the 12 dp inset and the rim, left of the icon
            val header = rule.onNodeWithTag("header").captureToImage().asAndroidBitmap()
            val notice = rule.onNodeWithTag("notice").captureToImage().asAndroidBitmap()
            val noticeBody = ((notice.height - 12 * density) * 0.46f).toInt()
            val want = header.getPixel(x, (header.height * 0.46f).toInt())
            val got = notice.getPixel(x, noticeBody)
            val apart = listOf(0, 8, 16).maxOf { abs((want shr it and 0xFF) - (got shr it and 0xFF)) }
            assertTrue("$name header=${Integer.toHexString(want)} notice=${Integer.toHexString(got)}", apart <= 2)
        }
        rule.onNodeWithText("Undo").performClick()
        rule.runOnIdle { assertEquals(1, undone) }
    }
}

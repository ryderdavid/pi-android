package app.pi.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.session.SessionSummary
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Pinned card on a device (openspec sessions-drawer-pinned-card). Pictures go to the app's `files/pinned`. */
@RunWith(AndroidJUnit4::class)
class PinnedSessionsCardTest {
    @get:Rule val rule = createComposeRule()

    private fun entry(id: String, title: String, project: String, count: Int, ageMs: Long, current: Boolean = false): PinnedSessionEntry {
        val row = SessionSummary(
            file = File("/refs/$project/$id.jsonl"), id = id, cwd = "/c/$project", cwdShort = project, pathShort = id,
            startedAt = 0, lastActivityAt = System.currentTimeMillis() - ageMs, name = title, firstMessage = title, messageCount = count,
            parentSession = null, depth = 0, isLast = true, ancestorContinues = emptyList(), isCurrent = current,
        )
        return PinnedSessionEntry(row, SessionGroup("/c/$project", project, listOf(row), current))
    }

    @Test fun foldsIntoItsHeaderAndKeepsTheQuestionInSight() {
        val hour = 3_600_000L
        val entries = listOf(
            entry("a", "add agent chat", "pi-android / add-agent-chat", 457, 0, current = true),
            entry("b", "Add a connection page planning", "pi-launcher", 1165, 10 * hour),
            entry("c", "Move Mac Studio storage to external drives", "mac-studio-infrastructure / manage-storage-tiers", 2712, 19 * hour),
        )
        val asks = ChatAttention(sessionRecordKey(entries[1].summary.file.path), AttentionKind.Question, 1, null, "Should the page list offline Macs too?", "w", "f")
        var folded by mutableStateOf(false)
        var unpinned = ""
        rule.setContent {
            PiTheme {
                Column(Modifier.width(400.dp).background(MaterialTheme.colorScheme.surface).padding(vertical = 12.dp).testTag("page")) {
                    PinnedSessionsCard(
                        entries = entries, activeFile = null, activeTurnRunning = true, runningSessionKeys = emptySet(), attention = listOf(asks),
                        showPath = false, collapsed = folded, onToggle = { folded = !folded }, onOpen = { _, _ -> }, onLongPress = { },
                        onUnpin = { unpinned = it.summary.id },
                    )
                }
            }
        }
        val card = rule.onNodeWithTag(PinnedCardTags.CARD).getBoundsInRoot()
        val header = rule.onNodeWithTag(PinnedCardTags.HEADER, useUnmergedTree = true).getBoundsInRoot()
        assertTrue("header is a full touch target", header.bottom - header.top >= 48.dp)
        val rows = rule.onAllNodesWithTag(SlimRowTags.ROW, useUnmergedTree = true)
        rows.assertCountEquals(3)
        for (i in 0..2) rows[i].getBoundsInRoot().let {
            assertEquals("no indent", header.left.value, it.left.value, 0.5f)
            assertEquals(header.right.value, it.right.value, 0.5f)
        }
        rule.onAllNodesWithTag(SlimRowTags.NOTE, useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithTag(SlimRowTags.UNPIN, useUnmergedTree = true)[2].performClick()
        assertEquals("c", unpinned)
        picture("open")

        rule.onNodeWithTag(PinnedCardTags.HEADER, useUnmergedTree = true).performClick()
        rule.waitForIdle()
        rows.assertCountEquals(0)
        rule.onAllNodesWithTag(SlimRowTags.ATTENTION, useUnmergedTree = true).assertCountEquals(1)
        val shut = rule.onNodeWithTag(PinnedCardTags.CARD).getBoundsInRoot()
        assertEquals(card.right.value, shut.right.value, 0.5f)
        assertEquals(PiSettingsMetrics.pageHorizontal.value, header.left.value, 0.5f)
        picture("folded")
    }

    private fun picture(name: String) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "pinned").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

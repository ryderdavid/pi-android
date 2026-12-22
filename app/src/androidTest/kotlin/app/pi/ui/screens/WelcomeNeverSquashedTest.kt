package app.pi.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec welcome-never-squashed: each welcome piece is whole or absent, at any height. */
@RunWith(AndroidJUnit4::class)
class WelcomeNeverSquashedTest {
    @get:Rule val rule = createComposeRule()

    private val sizes = mapOf(
        WelcomePiece.Emblem to 124.dp, WelcomePiece.Greeting to 28.dp,
        WelcomePiece.Folder to 64.dp, WelcomePiece.Quick to 72.dp,
    )

    private fun shown(tag: String) = runCatching { rule.onNodeWithTag(tag).assertIsDisplayed() }.isSuccess

    @Test fun piecesAreWholeOrAbsentInDropOrder() {
        var available by mutableStateOf(400.dp)
        rule.setContent {
            Box(Modifier.width(320.dp).height(available)) {
                WelcomePieces(Modifier.fillMaxSize()) {
                    WelcomePiece.entries.forEach { Box(Modifier.welcomePiece(it).testTag(it.name).size(200.dp, sizes.getValue(it))) }
                }
            }
        }
        // 338 = all four with their gaps; 254 without the quick row; 110 greeting and folder; 64 folder.
        val expected = listOf(
            400 to setOf("Emblem", "Greeting", "Folder", "Quick"), 339 to setOf("Emblem", "Greeting", "Folder", "Quick"),
            330 to setOf("Emblem", "Greeting", "Folder"), 255 to setOf("Emblem", "Greeting", "Folder"),
            250 to setOf("Greeting", "Folder"), 111 to setOf("Greeting", "Folder"),
            105 to setOf("Folder"), 65 to setOf("Folder"), 60 to emptySet(), 20 to emptySet(),
        )
        for ((height, pieces) in expected + expected.reversed()) {
            available = height.dp
            rule.waitForIdle()
            assertEquals("at $height dp", pieces, WelcomePiece.entries.map { it.name }.filter { shown(it) }.toSet())
            for (piece in pieces) {
                val b = rule.onNodeWithTag(piece).getUnclippedBoundsInRoot()
                assertEquals("$piece at $height dp", sizes.getValue(WelcomePiece.valueOf(piece)).value, b.height.value, 1f)
                assertTrue("$piece inside $height dp", b.top.value >= -1f && b.bottom.value <= height + 1f)
            }
        }
    }

    @Test fun realEmblemStaysSquare() {
        var available by mutableStateOf(500.dp)
        rule.setContent { PiTheme { Box(Modifier.width(360.dp).height(available)) { ChatEmptyWelcome(Modifier.fillMaxSize()) } } }
        for (height in listOf(500, 300, 180, 120, 60, 25, 500)) {
            available = height.dp
            rule.waitForIdle()
            val node = listOf("Pi emblem", "Pi 形象图标").map { rule.onNodeWithContentDescription(it) }
                .firstOrNull { runCatching { it.assertIsDisplayed() }.isSuccess }
            if (height == 500) assertTrue("emblem shown when there is room", node != null)
            node?.getUnclippedBoundsInRoot()?.let { assertEquals("square at $height dp", it.width.value, it.height.value, 1f) }
        }
    }
}

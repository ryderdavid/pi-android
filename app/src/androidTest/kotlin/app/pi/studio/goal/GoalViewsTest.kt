package app.pi.studio.goal

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.HookMessage
import app.pi.ui.theme.PiTheme
import java.io.File
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The states of the board `goal-card`, drawn by the app (openspec goal-card). */
@RunWith(AndroidJUnit4::class)
class GoalViewsTest {
    @get:Rule val rule = createComposeRule()

    private val text = "Finish offline search in reader: articles, highlights and notes are found without a connection, the two failing " +
        "import tests are fixed, and nothing already saved is lost.\n\nWork in this order: the import tests first, then the highlight index, then the search screen."
    private val reason = "The goal asks for highlights to be found offline, but the last test run only searched articles and notes."
    private val now = System.currentTimeMillis()
    private val goal = Goal(text, turns = 1, cost = 4.12, since = now - 29 * GoalRules.MINUTE)
    private val unmet = GoalRecord.Said(now, GoalMessage(GoalNews.Unmet, reason))
    private val working = GoalView(goal, unmet, 0.86)
    private val paused = GoalView(goal, GoalRecord.Said(now, GoalMessage(GoalNews.Paused, "The user needs to open the app.")), paused = true)
    private var dark by mutableStateOf(false)
    private var scale by mutableStateOf(1f)

    private fun show(content: @Composable ColumnScope.() -> Unit) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
            PiTheme(dark = dark) {
                Column(Modifier.testTag("all").background(MaterialTheme.colorScheme.background).width(384.dp).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) { content() }
            }
        }
    }
    private fun shoot(name: String) {
        for (d in listOf(false, true)) for (s in listOf(1f, 1.3f)) {
            dark = d; scale = s
            rule.waitForIdle()
            File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "goal-$name-${if (d) "dark" else "light"}-$s.png").outputStream()
                .use { rule.onNodeWithTag("all").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    private fun said(kind: String, text: String) = HookMessage(kind + text.length, now, "goal", text, JsonObject(mapOf("kind" to JsonPrimitive(kind))))

    @Test fun theLineInEveryPhase() {
        var opened = 0
        show {
            GoalLine(working, GoalLive(), streaming = true, onOpen = { opened++ })
            GoalLine(GoalView(goal.copy(turns = 0)), GoalLive(checking = true), streaming = false, onOpen = {})
            GoalLine(paused, GoalLive(), streaming = false, onOpen = {})
            GoalLine(working, GoalLive(), streaming = false, onOpen = {})
        }
        rule.onNodeWithText("29 min, checked once, not met yet").performClick()
        assertEquals(1, opened)
        rule.onNodeWithText("Goal paused, needs you").assertExists()
        rule.onNodeWithText("29 min, checking it now").assertExists()
        shoot("line")
    }

    @Test fun thePageOffersWhatFits() {
        var view by mutableStateOf(working)
        var streaming by mutableStateOf(true)
        val done = mutableListOf<String>()
        show { GoalPage(view, GoalLive(5.2), streaming, {}, { done += "edit" }, { done += "stop" }, { done += "on" }) }
        rule.onNodeWithText("\$5.20, last check \$0.86").assertExists()
        rule.onNodeWithText("1 of 20").assertExists()
        rule.onAllNodesWithTag("goal-carry-on").assertCountEquals(0)
        shoot("page")
        rule.onNodeWithTag("goal-whole").performClick()
        rule.onNodeWithText("Show less").assertExists()
        view = paused; streaming = false
        rule.waitForIdle()
        rule.onNodeWithTag("goal-carry-on").performClick()
        rule.onNodeWithTag("goal-edit").performClick()
        rule.onNodeWithTag("goal-stop").performClick()
        assertEquals(listOf("on", "edit", "stop"), done)
        rule.onNodeWithTag("goal-whole").performClick()
        shoot("page-paused")
    }

    @Test fun theCards() {
        show {
            for (item in listOf(
                said("set", "Goal: $text"),
                said("continue", "Goal not met yet: $reason\nKeep working toward the goal: $text"),
                said("continue", "Goal near its cost limit (\$9.12/\$10 · 1h5m): wrap up. Commit the work."),
                said("stopped", "Goal paused: The user needs to open the app. Reply to carry on, or /goal clear to drop it."),
                said("met", "Goal met: With the network off, the test found an article, a note and a highlight."),
            )) GoalCard(item, GoalRules.message(item)!!, Modifier.padding(horizontal = 12.dp))
        }
        rule.onNodeWithText(reason).assertExists()
        rule.onAllNodesWithTag("goal-card", useUnmergedTree = true).assertCountEquals(5)
        // Without the chat's store nothing can be done from a card.
        rule.onAllNodesWithTag("goal-card-stop", useUnmergedTree = true).assertCountEquals(0)
        shoot("cards")
    }
}

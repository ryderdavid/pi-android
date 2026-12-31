package app.pi.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.pi.protocol.CompactionMarker
import app.pi.protocol.CompactionMarker.Status
import app.pi.protocol.UserMessage
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.theme.PiTheme
import org.junit.Rule
import org.junit.Test

class CompactionProgressTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun onlyDockShowsProgressThenHistoryShowsOutcome() {
        val vm = rule.runOnUiThread { PiSessionViewModel(rule.activity.application) }
        fun show(reason: String, status: Status) = rule.runOnUiThread {
            val state = vm._state.value
            vm._state.value = state.copy(
                boot = Boot.Ready,
                meta = state.meta.copy(compacting = status == Status.Running),
                revision = state.revision + 1,
                transcript = listOf(
                    UserMessage("u", 1, "Hello"),
                    CompactionMarker("c", 2, reason = reason, status = status),
                ),
            )
        }
        show("manual", Status.Running)
        rule.setContent { PiTheme(dark = false) { ChatScreen(PaddingValues(), vm, {}, {}, {}) } }
        for ((reason, outcome, label) in listOf(
            Triple("manual", Status.Done, "Context compacted"),
            Triple("threshold", Status.Failed, "Compaction failed"),
            Triple("manual", Status.Aborted, "Compaction aborted"),
        )) {
            show(reason, Status.Running)
            rule.onAllNodesWithText("Compacting context…", useUnmergedTree = true).assertCountEquals(1)
            rule.onNodeWithText("Abort").assertIsDisplayed().assertHasClickAction()
            show(reason, outcome)
            rule.onAllNodesWithText("Compacting context…", useUnmergedTree = true).assertCountEquals(0)
            rule.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
        }
    }
}

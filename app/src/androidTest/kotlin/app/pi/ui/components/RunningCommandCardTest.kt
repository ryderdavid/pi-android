package app.pi.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.ToolCall
import app.pi.ui.blocks.ShellBlock
import app.pi.ui.theme.PiTheme
import java.io.File
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A command can be looked into while it runs (openspec open-running-commands). */
@RunWith(AndroidJUnit4::class)
class RunningCommandCardTest {
    @get:Rule val rule = createComposeRule()

    private fun running(command: String, output: String = "") = ToolCall(
        key = "k", ts = 0, toolCallId = "k", toolName = "bash", output = output,
        args = JsonObject(mapOf("command" to JsonPrimitive(command))),
    )

    private fun shoot(name: String) =
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "running-command-$name.png").outputStream()
            .use { rule.onNodeWithTag("card").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test fun aSilentCommandOpensToItsWholeTextThenShowsOutput() {
        val command = "cd /tmp\n" + (1..20).joinToString("\n") { "echo step-$it" }
        var item by mutableStateOf(running(command))
        rule.setContent {
            PiTheme(dark = true) {
                Box(Modifier.testTag("card").background(MaterialTheme.colorScheme.background).width(360.dp)) {
                    ShellBlock(item, nowMs = 681_000)
                }
            }
        }
        rule.onAllNodesWithText("No output yet").assertCountEquals(0)
        rule.onNodeWithText("$").performClick()
        rule.onNodeWithText("No output yet").assertIsDisplayed()
        rule.onNodeWithText(command).assertIsDisplayed()
        shoot("silent")
        rule.onNodeWithText("Show whole command").performClick()
        rule.onAllNodesWithText("Show whole command").assertCountEquals(0)

        item = running(command, "pushed to main")
        rule.onNodeWithText("pushed to main").assertExists()
        rule.onAllNodesWithText("No output yet").assertCountEquals(0)
        shoot("output")
    }
}

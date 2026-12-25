package app.pi.ui.genui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec yes-no-card on a device. */
@RunWith(AndroidJUnit4::class)
class YesNoCardTest {
    @get:Rule val rule = createComposeRule()

    private class Host : GenUiHost {
        val said = mutableListOf<String>()
        override var answers by mutableStateOf<Map<GenBlock.Choice, String>?>(emptyMap())
        override val canReply = true
        override fun reply(text: String) { said += text }
    }

    private fun ask(title: String) =
        GenBlock.Choice(title, false, listOf(GenBlock.Choice.Option("Yes", null), GenBlock.Choice.Option("No", null)))

    private fun show(host: Host, dark: Boolean, vararg blocks: GenBlock) = rule.setContent {
        PiTheme(dark = dark) {
            CompositionLocalProvider(LocalGenUiHost provides host) {
                Column(Modifier.background(PiTheme.palette.pageBg).width(360.dp).padding(12.dp), Arrangement.spacedBy(12.dp)) {
                    blocks.forEach { GenBlockView(it) }
                }
            }
        }
    }

    @Test fun oneTapSendsOnceAndBothButtonsShareALine() {
        val host = Host()
        show(host, false, ask("Push this to main?"))
        val yes = rule.onNodeWithText("Yes").getUnclippedBoundsInRoot()
        val no = rule.onNodeWithText("No").getUnclippedBoundsInRoot()
        assertEquals(yes.top.value, no.top.value, 1f)
        assertTrue(yes.right < no.left)
        rule.onNodeWithText("Yes").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Yes"), host.said)
        rule.onNodeWithText("You answered: Yes").assertIsDisplayed()
        rule.onAllNodesWithText("No").assertCountEquals(0)
    }

    @Test fun theConversationLocksIt() {
        val host = Host().apply { answers = null }
        val block = ask("Push this to main?")
        show(host, false, block)
        rule.onNodeWithText("Yes").assertIsNotEnabled()
        host.answers = mapOf(block to "what would change?")
        rule.onNodeWithText("Answered in the chat").assertIsDisplayed()
        host.answers = mapOf(block to "no.")
        rule.onNodeWithText("You answered: No").assertIsDisplayed()
        assertEquals(emptyList<String>(), host.said)
    }

    @Test fun looksLight() = look(false)
    @Test fun looksDark() = look(true)

    private fun look(dark: Boolean) {
        val answered = ask("Install it on the test phone?")
        val host = Host().apply { answers = mapOf(answered to "Yes") }
        show(
            host, dark, answered,
            ask("Push this to main? The checks pass, but the phone build has not been tried on the Fold8 yet."),
            GenBlock.Choice("Where should drafts live?", false, listOf(GenBlock.Choice.Option("On this phone", null), GenBlock.Choice.Option("In the cloud", null))),
        )
        rule.waitForIdle()
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
        File(dir, "yes-no-${if (dark) "dark" else "light"}.png").outputStream().use {
            rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}

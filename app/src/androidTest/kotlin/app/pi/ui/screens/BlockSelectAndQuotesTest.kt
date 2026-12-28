package app.pi.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.chat.LocalMessageActions
import app.pi.ui.chat.MessageActionTarget
import app.pi.ui.chat.MessageActions
import app.pi.ui.chat.MessageRole
import app.pi.ui.chat.quoted
import app.pi.ui.models.ModelPill
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec block-select-and-composer-quotes (task 1.3). */
@RunWith(AndroidJUnit4::class)
class BlockSelectAndQuotesTest {
    @get:Rule val rule = createComposeRule()

    private var draft by mutableStateOf("")
    private var cursor by mutableStateOf(TextRange.Zero)
    private var revision by mutableIntStateOf(0)

    @Composable
    private fun MessageBox() = Composer(
        draft = draft, onDraftChange = { draft = it }, thinkingLevel = "off", streaming = false,
        selection = cursor, onSelectionChange = { cursor = it }, selectionRevision = revision,
        canFollowUp = false, canSteer = false, model = ModelPill("m", "m", "p"),
        onOpenModel = {}, onCycleModel = {}, onCycleThinking = {}, onPickThinking = {}, onOpenPalette = {},
        onOpenBash = {}, onOpenBashExcluded = {}, onOpenMention = {}, onPickAttachment = {}, contextUsage = null,
        onOpenContext = {}, canClear = true, onClear = {}, onSteer = {}, onFollowUp = {}, onSend = {}, onStop = {},
    )

    private fun fill(text: String) {
        rule.runOnIdle { draft = text; cursor = TextRange(text.length); revision++ }
        rule.waitForIdle()
    }

    private fun layout(): TextLayoutResult {
        val out = ArrayList<TextLayoutResult>()
        rule.onNodeWithTag("composer-input").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(out) }
        return out.single()
    }

    private fun keep(name: String) {
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
        File(dir, "$name.png").outputStream().use {
            rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun page(dark: Boolean) = rule.setContent {
        PiTheme(dark = dark) { Box(Modifier.fillMaxWidth().testTag("page").padding(16.dp)) { MessageBox() } }
    }

    @Test fun holdingAMessageOffersItsBlocks() {
        var quote = ""
        val reply = "First thought.\n\nSecond thought.\n\n- a list"
        rule.setContent {
            PiTheme(dark = false) {
                CompositionLocalProvider(LocalMessageActions provides MessageActions({ quote = it }, {}, { _, _ -> }, {}, false)) {
                    Column(Modifier.fillMaxSize()) {
                        MessageActionTarget(null, MessageRole.Assistant, reply) { Text("the reply") }
                    }
                }
            }
        }
        rule.onNodeWithText("the reply").performTouchInput { longClick() }
        rule.onNodeWithText("Pick blocks").performClick()
        rule.onNodeWithText("3 blocks").assertIsDisplayed()
        rule.onNodeWithText("Second thought.").performClick()
        rule.onNodeWithText("Quote selected").performClick()
        rule.runOnIdle { assertEquals("> Second thought.\n\n", quote) }
    }

    @Test fun quotesAreDrawnAndTheDraftIsKept() {
        page(dark = false)
        val text = quoted("A quoted block that is long enough to wrap over more than one line of the message box on a phone.\n\nAnd its second part.")
        fill(text)
        rule.onNodeWithTag("composer-input").performClick()
        rule.onNodeWithTag("composer-input").performTextInputSelection(TextRange(text.length))
        rule.onNodeWithTag("composer-input").performTextInput("My answer")
        rule.runOnIdle { assertEquals(text + "My answer", draft) }
        assertFalse('>' in layout().layoutInput.text.text)
        keep("quote-light")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun aPastedQuoteIsDrawnAndBackspaceLeavesIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        page(dark = false)
        rule.onNodeWithTag("composer-input").performClick()
        rule.runOnUiThread {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("q", "> one\n> two"))
        }
        rule.onNodeWithTag("composer-input").performSemanticsAction(SemanticsActions.PasteText)
        rule.waitUntil(5_000) { draft.isNotEmpty() }
        rule.runOnIdle { assertEquals("> one\n> two", draft) }
        assertEquals("one\ntwo", layout().layoutInput.text.text)
        rule.runOnIdle { cursor = TextRange(8); revision++ }
        rule.onNodeWithTag("composer-input").performKeyInput { pressKey(Key.Backspace) }
        rule.runOnIdle { assertEquals("> one\ntwo", draft) }
        rule.onNodeWithTag("composer-input").performTextInput("x")
        rule.runOnIdle { assertEquals("> one\nxtwo", draft) }
    }

    @Test fun darkQuote() {
        page(dark = true)
        fill(quoted("One point.\n\nAnother point, which is long enough to wrap over more than one line of the box.") + "And me")
        keep("quote-dark")
    }

    @Test fun aRedirectInABashDraftStaysAsTyped() {
        page(dark = false)
        fill("!cat <<E\n> a\nE")
        assertTrue("> a" in layout().layoutInput.text.text)
    }

    @Test fun aLongDraftStaysSevenLinesHighWithItsEndInView() {
        page(dark = false)
        rule.onNodeWithTag("composer-input").performClick()
        val text = quoted((1..12).joinToString("\n") { "Line $it" })
        fill(text)
        val height = { rule.onNodeWithTag("composer-input").getUnclippedBoundsInRoot().let { it.bottom - it.top } }
        val full = height()
        rule.onNodeWithTag("composer-input").performTextInput("the end")
        rule.waitForIdle()
        assertEquals(full.value, height().value, 1f)
        keep("quote-long")
    }
}

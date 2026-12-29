package app.pi.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.i18n.AppLanguage
import app.pi.i18n.PiLocale
import app.pi.studio.changes.Checks
import app.pi.studio.changes.Need
import app.pi.ui.a2ui.SignOffDrafts
import app.pi.ui.a2ui.SignOffMarks
import app.pi.ui.theme.PiTheme
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The checklist of a change, answered in Changes (openspec answer-checks-in-changes). Pictures go to files/checks. */
class SignOffHereTest {
    @get:Rule val rule = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val surface = "card-" + UUID.randomUUID()
    private fun need(id: String, text: String, advice: String) = Need("/s/x_c1.jsonl", text, "k-$id", surface, id, advice, "Build 9")
    private val list = Checks.of(listOf(need("a", "A file opens", "Tap a file in the chat"), need("b", "A picture shows", "Send a photo"), need("c", "Sending is quick", "Watch the bar"))).single()
    private val sent = mutableListOf<Pair<SignOffMarks, String>>()
    private var sending by mutableStateOf(false)
    private var note by mutableStateOf<String?>(null)

    private fun show(dark: Boolean = false, width: Int = 390, scale: Float = 1f, reachable: Boolean = true) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
            PiTheme(dark = dark) {
                Column(Modifier.width(width.dp).background(MaterialTheme.colorScheme.background).padding(14.dp).testTag("page")) {
                    SignOffHere(list, reachable, online = true, sending, note, { marks, summary -> sent += marks to summary }, {})
                }
            }
        }
    }
    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = File(context.filesDir, "checks").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun checksBelongToDeliveryAndQuestionsStayAtTheirStop() {
        val early = app.pi.studio.changes.Change("x", "theme", "Theme", "demo", "main", required = listOf("direct"))
        var row by mutableStateOf(early)
        rule.setContent {
            PiTheme(dark = false) {
                Column(Modifier.width(390.dp).background(MaterialTheme.colorScheme.background).testTag("page")) {
                    ChangePath(row, release = {
                        SignOffHere(list, true, true, false, null, { _, _ -> }, {})
                    }) { androidx.compose.material3.Text("Choose a colour") }
                }
            }
        }
        rule.onNodeWithText("Choose a colour").assertIsDisplayed()
        rule.onNodeWithTag("signoff-open").assertDoesNotExist()
        rule.runOnIdle { row = early.copy(stage = "built", required = listOf("phone"), built = true) }
        rule.onNodeWithTag("signoff-open").assertDoesNotExist()
        rule.runOnIdle { row = early.copy(stage = "installed", installed = true, verified = listOf("direct"),
            events = listOf(app.pi.studio.changes.Event("abc123", "direct", 1000)), left = listOf("check")) }
        rule.onNodeWithText("Built").assertDoesNotExist()
        rule.onNodeWithTag("signoff-open").assertIsDisplayed()
        shot("direct")
        rule.runOnIdle { row = row.copy(stage = "work", fixing = true) }
        val stop = rule.onNodeWithText("Installed").getUnclippedBoundsInRoot()
        assertTrue(rule.onNodeWithText("Choose a colour").getUnclippedBoundsInRoot().bottom <= stop.top)
        assertTrue(rule.onNodeWithTag("signoff-open").getUnclippedBoundsInRoot().top >= stop.bottom)
        rule.runOnIdle { row = early }
        rule.onNodeWithTag("signoff-open").assertDoesNotExist()
    }

    @Test fun unfoldsMarksAndSendsOnlyWithTheButton() {
        show()
        rule.onNodeWithTag("signoff:a").assertDoesNotExist()
        shot("here-folded")
        rule.onNodeWithText("Sign off").performClick()
        rule.onNodeWithTag("signoff-send").assertIsNotEnabled()
        rule.onNodeWithContentDescription("A file opens: works").performClick()
        rule.onNodeWithTag("signoff-note:b").assertDoesNotExist()
        rule.onNodeWithContentDescription("A picture shows: problem").performClick()
        rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("signoff-note:b"))).performTextInput("It stays grey")
        rule.onNodeWithText("Close 1, fix 1, leave 1").assertIsDisplayed()
        shot("here-marked")
        rule.runOnIdle { assertEquals("a mark alone sends nothing", 0, sent.size) }
        // The card in the chat reads the same marks.
        assertEquals(setOf("a"), SignOffDrafts.read(context, surface).works)
        rule.onNodeWithTag("signoff-send").performClick()
        rule.runOnIdle {
            val (marks, summary) = sent.single()
            assertEquals("1 works, 1 problem, 1 later", summary)
            assertEquals("""{"file":"/s/x_c1.jsonl","surface":"$surface","works":["a"],"problems":[{"id":"b","note":"It stays grey"}],"summary":"1 works, 1 problem, 1 later"}""", list.answer(marks, summary).toString())
            sending = true
        }
        rule.onNodeWithTag("signoff-send").assertIsNotEnabled()
        rule.runOnIdle { sending = false; note = "Couldn't send it. Your answers are kept." }
        rule.onNodeWithTag("signoff-send").assertIsEnabled()
        rule.onNodeWithText("It stays grey").assertIsDisplayed()
    }

    @Test fun begunAnswersAreOpenAndAnAbsentChatCannotBeSentTo() {
        SignOffDrafts.write(context, surface, SignOffMarks(works = setOf("a", "b", "c")))
        show(dark = true, reachable = false)
        rule.onNodeWithText("Everything works, close it out").assertIsDisplayed()
        rule.onNodeWithTag("signoff-send").assertIsNotEnabled()
        shot("here-dark")
    }

    @Test fun chineseLargeTextNarrow() {
        val before = PiLocale.language
        try {
            rule.runOnIdle { PiLocale.setLanguage(context, AppLanguage.ZhCn) }
            show(width = 330, scale = 1.4f)
            rule.onNodeWithText("验收").performClick()
            rule.onNodeWithContentDescription("A file opens：正常").performClick()
            rule.onNodeWithTag("signoff-send").assertIsEnabled()
            shot("here-large")
        } finally { rule.runOnIdle { PiLocale.setLanguage(context, before) } }
        assertTrue(sent.isEmpty())
    }
}

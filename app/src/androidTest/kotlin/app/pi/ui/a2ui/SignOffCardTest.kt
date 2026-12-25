package app.pi.ui.a2ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** openspec add-sign-off-card. Pictures for the comparison with the board go to files/sign-off. */
@RunWith(AndroidJUnit4::class)
class SignOffCardTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val sent = mutableListOf<Pair<String, String>>()
    private var run by mutableStateOf(0)
    private var dark by mutableStateOf(false)
    private var scale by mutableStateOf(1f)

    @Before fun clean() { instrumentation.targetContext.getSharedPreferences("sign-off-drafts", Context.MODE_PRIVATE).edit().clear().commit() }

    private fun show() {
        val gallery = JSONArray(instrumentation.context.assets.open("a2ui-golden/gallery.json").bufferedReader().readText())
        val fence = (0 until gallery.length()).map { gallery.getJSONObject(it) }.first { it.getString("name") == "sign-off" }.getString("fence")
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                PiTheme(dark = dark) {
                    Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(14.dp).testTag("page")) {
                            // A new key throws away everything the composition remembers, as a killed app does.
                            key(run) { A2uiStandaloneFence(fence, closed = true, modifier = Modifier, interactive = true) { action, summary -> sent += action.context.toString() to summary } }
                        }
                    }
                }
            }
        }
    }
    private fun tap(what: String) = rule.onNodeWithContentDescription(what).performScrollTo().performClick()
    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = File(instrumentation.targetContext.filesDir, "sign-off").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private val comma = "Comma key: hold for the menu, swipe left for emoji"

    @Test fun marksAndNotesAreSentAndOutliveTheApp() {
        show()
        rule.onNodeWithTag("signoff-send").assertIsNotEnabled()
        shot("ready")
        tap("Round mic button: works"); tap("Solarized Light and Dark: works"); tap("AI apps keep the final period: works"); tap("$comma: problem")
        rule.onNode(hasSetTextAction()).performTextInput("Holding it feels too slow.")
        rule.onNodeWithText("Close 3, fix 1").assertExists()
        shot("partial")
        run++
        rule.waitForIdle()
        rule.onNodeWithContentDescription("$comma: problem").assertIsSelected()
        rule.onNodeWithText("Holding it feels too slow.").assertExists()
        rule.onNodeWithTag("signoff-send").performScrollTo().performClick()
        rule.waitForIdle()
        val (context, summary) = sent.single()
        assertEquals("3 work, 1 problem", summary)
        assertEquals("""{"signOff":"voicebar","works":["mic","solarized","period"],"problems":[{"id":"comma","note":"Holding it feels too slow."}],"waiting":[]}""", context)
    }

    @Test fun whatIsNotMarkedIsWaiting() {
        show()
        tap("Round mic button: works"); tap("Round mic button: works")
        rule.onNodeWithTag("signoff-send").assertIsNotEnabled()
        tap("Round mic button: works")
        rule.onNodeWithTag("signoff-send").performScrollTo().performClick()
        rule.waitForIdle()
        assertFalse(sent.single().first.contains("\"problems\":[{"))
        assertEquals("""["solarized","comma","period"]""", sent.single().first.substringAfter("\"waiting\":").removeSuffix("}"))
    }

    @Test fun pictures() {
        show()
        tap("Round mic button: works"); tap("$comma: problem")
        dark = true; shot("dark")
        dark = false; scale = 2f; shot("largest")
    }
}

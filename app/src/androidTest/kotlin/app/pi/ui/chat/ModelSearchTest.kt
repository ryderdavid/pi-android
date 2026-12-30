package app.pi.ui.chat

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.PiResponses
import app.pi.ui.models.PinnedModelsStore
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import app.pi.ui.theme.PiTypographyProfile
import app.pi.ui.theme.PiUiScale
import java.io.File
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Search in the chat's model picker (openspec model-search-to-top), with the models of the board model-search-to-top. */
@RunWith(AndroidJUnit4::class)
class ModelSearchTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun model(provider: String, id: String, name: String, window: Long, vision: Boolean) = PiResponses.ModelInfo(
        id = id, name = name, provider = provider, api = null, baseUrl = null, reasoning = true, acceptsImages = vision,
        contextWindow = window, maxTokens = null, inputCost = null, outputCost = null, cacheReadCost = null, cacheWriteCost = null,
    )
    private val models = listOf(
        model("anthropic", "claude-opus-5-6", "Claude Opus 5.6", 1_000_000, true),
        model("anthropic", "claude-sonnet-5-6", "Claude Sonnet 5.6", 1_000_000, true),
        model("anthropic", "claude-haiku-5", "Claude Haiku 5", 200_000, true),
        model("openai-codex", "gpt-6.3-astra", "GPT-6.3 Astra", 400_000, true),
        model("openai-codex", "gpt-6.2-sol", "GPT-6.2 Sol", 400_000, true),
        model("google", "gemini-neon", "Gemini Neon", 1_000_000, true),
        model("openrouter", "deepseek/deepseek-v4-flash-latest", "DeepSeek V4 Flash Latest", 1_000_000, false),
        model("openrouter", "z-ai/glm-5.4", "GLM 5.4", 200_000, false),
        model("openrouter", "z-ai/glm-5.3", "GLM 5.3", 200_000, false),
        model("openrouter", "z-ai/glm-5.2", "GLM 5.2", 200_000, false),
        model("openrouter", "z-ai/glm-5v-turbo", "GLM 5V Turbo", 200_000, true),
        model("openrouter", "mistralai/mistral-5-flash", "Mistral 5 Flash", 256_000, false),
        model("openrouter", "qwen/qwen3.6-27b", "Qwen 3.6 27B", 256_000, false),
        // So that the other one keeps its "Latest", as on the owner's phone.
        model("openrouter", "deepseek/deepseek-v4-flash", "DeepSeek V4 Flash", 1_000_000, false),
    )
    private val tileNames = listOf("dsflash", "glm54", "glm52", "glm53", "neon", "opus", "sonnet", "sol", "astra", "haiku")
    private val tiles = listOf(6, 7, 9, 8, 5, 0, 1, 4, 3, 2)
    private var before = emptyList<String>()
    private val scale = PiUiScale.scalePercent
    private var dismissed = 0
    private var picked: String? = null
    private var managed = 0

    @Before fun pin() {
        // As under a finger. Otherwise Android gives a cleared focus straight back.
        instrumentation.setInTouchMode(true)
        instrumentation.runOnMainSync { PiUiScale.setScalePercent(context, PiUiScale.NATIVE_PERCENT) }
        PinnedModelsStore.ensureLoaded(context)
        before = PinnedModelsStore.keys.toList()
        before.forEach { PinnedModelsStore.unpin(context, it.substringBefore('/'), it.substringAfter('/')) }
        tiles.reversed().forEach { PinnedModelsStore.toggle(context, models[it].provider, models[it].id) }
    }

    @After fun unpin() {
        tiles.forEach { PinnedModelsStore.unpin(context, models[it].provider, models[it].id) }
        instrumentation.runOnMainSync { PiUiScale.setScalePercent(context, scale) }
        instrumentation.resetInTouchMode()
    }

    @Composable private fun Picker(dark: Boolean) {
        val canvas = if (dark) PiThemeStudio.allDarkCanvases.first { it.id == "solarized-dark" } else PiThemeStudio.allLightCanvases.first { it.id == "solarized-light" }
        // The board's type: Roboto and Geist Mono, text size 14.
        val type = PiTypographyProfile.build(14, proseFont = PiTypographyProfile.FONT_SYSTEM, codeFont = PiTypographyProfile.CODE_GEIST_MONO)
        PiTheme(palette = PiThemeStudio.synthesize(canvas, 224.0), typographyProfile = type) {
            ModelPickerSheet(models, models.first(), false, { m, _ -> picked = m.id }, {}, { dismissed++ }, onManageProviders = { managed++ }, onManageScopedModels = { managed++ })
        }
    }

    private val search get() = rule.onNode(hasSetTextAction())
    private fun box(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().boundsInWindow
    private fun top(node: SemanticsNodeInteraction) = box(node).top
    private fun back() { instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); settle() }
    /** The keyboard and the screen's picture are a few frames behind the app, and a pause in the app counts only on the test's clock. */
    private fun settle() {
        rule.waitForIdle()
        Thread.sleep(700)
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        Thread.sleep(200)
    }
    private fun keyboard() = instrumentation.uiAutomation.executeShellCommand("dumpsys input_method").let { fd ->
        android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).bufferedReader().readText().contains("mInputShown=true")
    }

    /** Picture and boxes for `design_board compare`, under the board's names. */
    private fun shot(name: String, parts: Map<String, SemanticsNodeInteraction>) {
        val dir = context.getExternalFilesDir("model-search")!!
        val picture = instrumentation.uiAutomation.takeScreenshot()
        File(dir, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val d = context.resources.displayMetrics.density
        val list = JSONArray()
        parts.forEach { (id, node) ->
            val b = box(node)
            list.put(JSONObject().put("id", id).put("x", b.left / d).put("y", b.top / d).put("w", b.width / d).put("h", b.height / d))
        }
        fun bar(id: String) = context.resources.getDimensionPixelSize(context.resources.getIdentifier(id, "dimen", "android")) / d
        File(dir, "$name.json").writeText(
            JSONObject().put("width", picture.width / d).put("height", picture.height / d).put("top", bar("status_bar_height")).put("bottom", bar("navigation_bar_height")).put("parts", list).toString(),
        )
    }

    private fun walk(dark: Boolean) {
        val name = if (dark) "dark" else "light"
        rule.setContent { Picker(dark) }
        settle()
        val note = rule.onNodeWithText("Current session only", substring = true)
        val atRest = top(search)
        assertTrue("Search stands above the note", box(search).bottom <= top(note))
        val shown = rule.onAllNodesWithTag("pinned-tile")
        shot("$name-open", mapOf("search" to search) + (0..8).associate { "tile-${tileNames[it]}" to shown[it] })

        // Tapped: only search and models; what is covered is neither read nor pressed.
        search.performClick()
        settle()
        assertTrue("The keyboard is up", keyboard())
        search.assertIsFocused()
        rule.onAllNodesWithTag("pinned-tile").assertCountEquals(0)
        rule.onAllNodesWithText("Select Model").assertCountEquals(0)
        rule.onAllNodesWithText("Providers").assertCountEquals(0)
        val up = top(search)
        assertTrue("Search is at the top: $up, was $atRest", up < atRest / 3)
        val found = { n: Int -> rule.onNodeWithText(models[n].name!!.removePrefix("Claude ")) }
        shot("$name-tapped", mapOf("search" to search, "found-opus" to found(0), "found-sonnet" to found(1)))

        // Nothing typed: the favorites are back with the keyboard gone.
        back()
        assertTrue("The keyboard is away", !keyboard())
        assertTrue("Search is back in its place: ${top(search)}, was $atRest", abs(top(search) - atRest) < 2)
        rule.onAllNodesWithTag("pinned-tile").onFirst().assertIsDisplayed()
        assertEquals(0, dismissed)

        // With a text the results stay; the next Back empties it.
        search.performClick()
        settle()
        search.performTextInput("glm")
        settle()
        rule.onAllNodesWithText("Opus 5.6").assertCountEquals(0)
        found(7).assertIsDisplayed()
        shot("$name-typed", mapOf("search" to search, "found-glm54" to found(7)))
        back()
        assertTrue("The keyboard is away", !keyboard())
        assertTrue("Results stay", abs(top(search) - up) < 2)
        search.assertIsNotFocused()
        found(7).assertIsDisplayed()

        // Cleared with the keyboard away: ready for the next word.
        rule.onNodeWithContentDescription("Clear search").performClick()
        settle()
        search.assertIsFocused()
        assertTrue("The keyboard is back", keyboard())
        found(0).assertIsDisplayed()
        search.performTextInput("openrouter")
        settle()
        back()
        shot("$name-results", mapOf("search" to search, "found-dsflash" to found(6), "found-glm54" to found(7), "found-glm53" to found(8), "found-glm52" to found(9)))
        back()
        assertEquals("The sheet is still open", 0, dismissed)
        assertTrue("Search is back in its place", abs(top(search) - atRest) < 2)
        assertEquals("", search.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text)
        rule.onAllNodesWithTag("pinned-tile").onFirst().assertIsDisplayed()

        // Nothing matches, then the text goes: everything again. Choosing works.
        search.performClick()
        search.performTextInput("gml 5")
        settle()
        rule.onNodeWithText("No models matching \"gml 5\".").assertIsDisplayed()
        back()
        back()
        search.performClick()
        settle()
        found(1).performClick()
        assertEquals("claude-sonnet-5-6", picked)
        assertEquals("Nothing under search was pressed", 0, managed)
    }

    @Test fun searchCoversThePicker() = walk(dark = false)

    @Test fun searchCoversThePickerDark() = walk(dark = true)

    /** Halfway: the surface is over the tiles it has reached and the others still stand. */
    @Test fun theSlide() {
        rule.setContent { Picker(false) }
        settle()
        val atRest = top(search)
        rule.mainClock.autoAdvance = false
        search.performClick()
        rule.mainClock.advanceTimeBy(96)
        Thread.sleep(500)
        assertTrue("On its way: ${top(search)} of $atRest", top(search) in atRest * 0.2f..atRest * 0.95f)
        shot("light-halfway", emptyMap())
        rule.mainClock.autoAdvance = true
        settle()
    }

    /** The rows go up with the field; they do not start over. */
    @Test fun fromFurtherDownTheListGoesOn() {
        rule.setContent { Picker(false) }
        settle()
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(9)
        settle()
        val name = "DeepSeek V4 Flash Latest"
        val gapBefore = top(rule.onNodeWithText(name)) - top(search)
        search.performClick()
        settle()
        rule.onNodeWithTag("search-found").assertIsDisplayed()
        assertEquals(gapBefore, top(rule.onNodeWithText(name)) - top(search), 3f)
    }
}

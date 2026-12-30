package app.pi.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.PiResponses
import app.pi.ui.chat.ModelPickerSheet
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiProviderIcons
import app.pi.ui.models.ModelPill
import app.pi.ui.models.PinnedModelsStore
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The model pill and the chat's picker on a device (openspec short-model-names). */
@RunWith(AndroidJUnit4::class)
class ModelPillTest {
    @get:Rule val rule = createComposeRule()

    private fun shot(name: String, bitmap: Bitmap) {
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir("model-pill")!!
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun pillShowsShortNamesAndSpeaksFullOnes() {
        var models = 0
        var thinking = 0
        val pills = listOf(
            Triple(ModelPill("Opus 5.6", "Claude Opus 5.6", "anthropic"), "medium", true),
            Triple(ModelPill("6.2 Astra", "GPT-6.2 Astra", "openai-codex"), "xhigh", true),
            Triple(ModelPill("Carbon", "Gemini Carbon", "google-ai-ultra"), "minimal", true),
            Triple(ModelPill("Opus 5.5", "Claude Opus 5.5", "openrouter"), "off", true),
            Triple(ModelPill("Qwen3.6 35B", "Qwen3.6 35B A3B NVFP4 MTP (local)", "lmstudio"), "off", false),
            Triple(ModelPill("Laguna XS 2.1", "Laguna XS 2.1 (tailnet)", "laguna-local"), "off", false),
        )
        rule.setContent {
            PiTheme(dark = false) {
                Column(
                    Modifier.fillMaxSize().background(PiTheme.palette.pageBg).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    pills.forEach { (pill, level, supported) ->
                        UnifiedModelThinkingCapsule(pill, level, supported, { models++ }, {}, { thinking++ }, {})
                    }
                }
            }
        }
        rule.onAllNodesWithTag("composer-model").assertCountEquals(pills.size)
        rule.onNodeWithText("Opus 5.6").assertIsDisplayed().performClick()
        rule.onNodeWithText("med").assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertEquals(1, models)
        assertEquals(1, thinking)
        rule.onNodeWithContentDescription("Claude Opus 5.6, anthropic").assertIsDisplayed()
        rule.onNodeWithContentDescription("medium").assertIsDisplayed()
        shot("pills", rule.onRoot().captureToImage().asAndroidBitmap())
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test fun everyProviderIconDraws() {
        rule.setContent {
            PiTheme(dark = false) {
                FlowRow(Modifier.background(PiTheme.palette.pageBg).padding(20.dp), Arrangement.spacedBy(20.dp), Arrangement.spacedBy(20.dp)) {
                    PiProviderIcons.byPrefix.forEach { (id, _) -> PiIcon(PiProviderIcons.of(id), size = PiIconSize.Hero, contentDescription = id) }
                }
            }
        }
        PiProviderIcons.byPrefix.forEach { (id, _) -> rule.onNodeWithContentDescription(id).assertIsDisplayed() }
        shot("icons", rule.onRoot().captureToImage().asAndroidBitmap())
    }

    @Test fun pickerShowsTheSameNamesAndStillFindsFullOnes() {
        fun model(provider: String, id: String, name: String) = PiResponses.ModelInfo(
            id = id, name = name, provider = provider, api = null, baseUrl = null, reasoning = true, acceptsImages = true,
            contextWindow = 1_000_000, maxTokens = null, inputCost = null, outputCost = null, cacheReadCost = null, cacheWriteCost = null,
        )
        val list = listOf(
            model("anthropic", "claude-opus-5-6", "Claude Opus 5.6"),
            model("openai-codex", "gpt-6.2-astra", "GPT-6.2 Astra"),
            model("lmstudio", "neko/qwen3.6-35b-a3b-nvfp4-mtp.gguf", "Qwen3.6 35B A3B NVFP4 MTP (local)"),
        )
        rule.setContent {
            PiTheme(dark = false) {
                ModelPickerSheet(list, list.first(), false, { _, _ -> }, {}, {}, initialFilter = "a3b")
            }
        }
        rule.onNodeWithText("Qwen3.6 35B").assertIsDisplayed()
        rule.onNodeWithText("lmstudio/neko/qwen3.6-35b-a3b-nvfp4-mtp.gguf").assertIsDisplayed()
        rule.waitForIdle()
        shot("picker", InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
    }

    /** The board pinned-model-tiles, drawn by the app: opened, and with a tile held. */
    @Test fun pinnedTilesLookLikeTheBoard() {
        fun model(provider: String, id: String, name: String) = PiResponses.ModelInfo(
            id = id, name = name, provider = provider, api = null, baseUrl = null, reasoning = true, acceptsImages = true,
            contextWindow = 1_000_000, maxTokens = null, inputCost = null, outputCost = null, cacheReadCost = null, cacheWriteCost = null,
        )
        val list = listOf(
            model("anthropic", "claude-opus-5-6", "Claude Opus 5.6"), model("openai-codex", "gpt-6.2-astra", "GPT-6.2 Astra"),
            model("openrouter", "mistralai/mistral-5-flash", "Mistral 5 Flash"), model("lmstudio", "qwen/qwen3.6-27b", "Qwen 3.6 27B (local)"),
            model("ollama", "gemma4:26b", "Gemma 4 26B"), model("omlx", "nemotron-3-nano", "Nemotron 3 Nano"),
            model("laguna-local", "laguna", "Laguna XS 2.1 (tailnet)"), model("lmstudio", "ornith-35b", "Ornith 35B (local)"),
            model("lmstudio", "neko/qwen3.6-35b-a3b-unsloth-nvfp4-mtp.gguf", "Qwen3.6 35B A3B Unsloth Dynamic NVFP4 MTP (local)"),
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PinnedModelsStore.ensureLoaded(context)
        val pinned = { PinnedModelsStore.keys.toSet() }
        list.reversed().filterNot { "${it.provider}/${it.id}" in pinned() }.forEach { PinnedModelsStore.toggle(context, it.provider, it.id) }
        val canvas = PiThemeStudio.allDarkCanvases.first { it.id == "solarized-dark" }
        try {
            rule.setContent { PiTheme(palette = PiThemeStudio.synthesize(canvas, 224.0)) { ModelPickerSheet(list, list.first(), false, { _, _ -> }, {}, {}, onManageProviders = {}, onManageScopedModels = {}) } }
            rule.waitForIdle()
            // Every logo has one size and one place in its tile, with a badge or a long name or without.
            val tiles = rule.onAllNodesWithTag("pinned-tile", useUnmergedTree = true)
            val places = list.indices.map { i ->
                val tile = tiles[i].getUnclippedBoundsInRoot()
                val mark = tiles[i].onChildren().filterToOne(hasContentDescription(list[i].provider!!)).getUnclippedBoundsInRoot()
                listOf(mark.top - tile.top, mark.bottom - mark.top, mark.right - mark.left, (mark.left + mark.right - tile.left - tile.right) / 2).map { Math.round(it.value * 2) }
            }
            assertEquals(places.toString(), 1, places.toSet().size)
            shot("tiles", InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            rule.onAllNodesWithTag("pinned-tile").assertCountEquals(9)[3].performTouchInput { longClick() }
            rule.waitForIdle()
            shot("held", InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            rule.onNodeWithText("Unpin").assertIsDisplayed()
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            rule.waitForIdle()
            // Search stops at the top when the tiles scroll away.
            rule.onNode(hasScrollToIndexAction()).performScrollToIndex(6)
            rule.waitForIdle()
            rule.onNode(hasSetTextAction()).assertIsDisplayed()
            rule.onAllNodesWithTag("pinned-tile").assertCountEquals(0)
            // The picture is of the screen, which is a few frames behind.
            Thread.sleep(500)
            shot("scrolled", InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            rule.onNode(hasSetTextAction()).performTextInput("qwen")
            rule.waitForIdle()
            rule.onAllNodesWithTag("pinned-tile").assertCountEquals(0)
            shot("typing", InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        } finally {
            list.forEach { PinnedModelsStore.unpin(context, it.provider, it.id) }
        }
    }
}

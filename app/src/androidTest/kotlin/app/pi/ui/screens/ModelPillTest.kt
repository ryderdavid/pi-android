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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.PiResponses
import app.pi.ui.chat.ModelPickerSheet
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiProviderIcons
import app.pi.ui.models.ModelPill
import app.pi.ui.theme.PiTheme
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
}

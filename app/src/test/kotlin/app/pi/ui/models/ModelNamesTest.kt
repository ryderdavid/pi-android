package app.pi.ui.models

import app.pi.R
import app.pi.protocol.PiResponses
import app.pi.ui.components.PiProviderIcons
import app.pi.ui.chat.thinkingShortLabelOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Short model names (openspec short-model-names). */
class ModelNamesTest {
    private fun model(provider: String, id: String, name: String = id) = PiResponses.ModelInfo(
        id = id, name = name, provider = provider, api = null, baseUrl = null, reasoning = false, acceptsImages = false,
        contextWindow = null, maxTokens = null, inputCost = null, outputCost = null, cacheReadCost = null, cacheWriteCost = null,
    )

    private fun pill(provider: String?, id: String, name: String? = null, models: List<PiResponses.ModelInfo> = emptyList()) =
        ModelNames.pill(provider, id, name, models).name

    private fun short(vararg names: String) = ModelNames.short(names.mapIndexed { i, n -> model("p", "id$i", n) })

    @Test fun claudeLosesItsBrand() {
        assertEquals("Opus 5.6", pill("anthropic", "claude-opus-5-6", "Claude Opus 5.6"))
        assertEquals("Haiku 4.5", pill("anthropic", "claude-haiku-4-5", "Claude Haiku 4.5 (latest)"))
        assertEquals("Opus 5.5", pill("openrouter", "anthropic/claude-opus-5.5", "Anthropic: Claude Opus 5.5"))
    }

    @Test fun theMakersIconStandsForTheFamily() {
        assertEquals("6.2 Astra", pill("openai-codex", "gpt-6.2-astra", "GPT-6.2 Astra"))
        assertEquals("GPT-6.2 Astra", pill("openrouter", "openai/gpt-6.2-astra", "OpenAI: GPT-6.2 Astra"))
        assertEquals("Carbon", pill("google-ai-ultra", "gemini-4-carbon", "Gemini Carbon"))
        assertEquals("GPT-5", pill("openai", "gpt-5", "GPT-5"))
        assertEquals("4o", pill("openai", "gpt-4o", "GPT-4o"))
    }

    @Test fun aModelWithoutANameIsNamedFromItsId() {
        assertEquals("Opus 5.6", pill("anthropic", "claude-opus-5-6"))
        assertEquals("Opus 4.5", pill("anthropic", "claude-opus-4-5-20251101", "claude-opus-4-5-20251101"))
        assertEquals("GPT-6.2 Astra", pill("custom", "gpt-6.2-astra"))
        assertEquals("Qwen3.6 27B", pill("lmstudio", "qwen/qwen3.6-27b"))
        assertEquals("Qwen3.6 35B", pill("lmstudio", "neko/x/qwen3.6-35b-a3b-nvfp4-mtp.gguf"))
        assertEquals("GLM free", pill("openrouter", "~z-ai/glm-latest:free"))
        // The list knows the name that the session does not.
        assertEquals("Laguna XS 2.1", pill("own", "laguna", null, listOf(model("own", "laguna", "Laguna XS 2.1 (tailnet)"))))
    }

    @Test fun variantsStayAndOtherBracketsGo() {
        assertEquals(
            listOf("GPT-6 Sol", "GPT-6 Sol batch", "Nano Banana 2 batch"),
            short("OpenAI: GPT-6 Sol", "OpenAI: GPT-6 Sol (batch)", "Google: Nano Banana 2 (Gemini 3.1 Flash Image) (batch)"),
        )
    }

    @Test fun similarModelsAreToldApart() {
        assertEquals(
            listOf("Laguna XS 2.1 MLX", "Laguna XS 2.1 GGUF"),
            short("Laguna XS 2.1 MLX (local)", "Laguna XS 2.1 GGUF (local)"),
        )
        assertEquals(
            listOf("Qwen 3.6 35B", "Qwen3.6 35B NVFP4", "Qwen3.6 35B Unsloth"),
            short("Qwen 3.6 35B A3B (local)", "Qwen3.6 35B A3B NVFP4 MTP (local)", "Qwen3.6 35B A3B Unsloth NVFP4 MTP (local)"),
        )
        val list = listOf(model("l", "a", "Laguna XS 2.1 MLX (local)"), model("l", "b", "Laguna XS 2.1 GGUF (local)"))
        assertEquals("Laguna XS 2.1 GGUF", pill("l", "b", "Laguna XS 2.1 GGUF (local)", list))
        // The same name at another provider is told apart by the icon.
        assertEquals("Laguna XS 2.1", pill("m", "c", "Laguna XS 2.1 GGUF (local)", list))
    }

    @Test fun neverEmpty() {
        assertEquals("Claude", pill("anthropic", "claude", "Claude"))
        assertEquals("Latest", pill("x", "latest"))
    }

    @Test fun thinkingLevelsAreShortButDistinct() {
        val levels = listOf("off", "minimal", "low", "medium", "high", "xhigh", "max")
        assertEquals(listOf("off", "min", "low", "med", "high", "xhigh", "max"), levels.map(::thinkingShortLabelOf))
    }

    @Test fun providersHaveTheirIcon() {
        assertEquals(R.drawable.provider_openai, PiProviderIcons.drawableOf("openai-codex"))
        assertEquals(R.drawable.provider_gemini, PiProviderIcons.drawableOf("google-ai-ultra"))
        assertEquals(R.drawable.provider_vertexai, PiProviderIcons.drawableOf("google-vertex"))
        assertNull(PiProviderIcons.drawableOf("laguna-local"))
        assertNull(PiProviderIcons.drawableOf(null))
    }
}

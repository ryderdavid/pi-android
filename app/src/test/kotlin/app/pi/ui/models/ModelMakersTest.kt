package app.pi.ui.models

import app.pi.R
import app.pi.ui.components.PiProviderIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Whose icon a model shows (openspec pinned-model-tiles D3). */
class ModelMakersTest {
    private fun of(provider: String?, id: String, name: String? = null) = ModelMakers.of(provider, id, name).let { it.maker to it.service }

    @Test fun aMakerThatServesItsOwnModelsStandsAlone() {
        assertEquals("anthropic" to null, of("anthropic", "claude-opus-5-6"))
        assertEquals("openai-codex" to null, of("openai-codex", "gpt-6.2-astra"))
        assertEquals("google-ai-ultra" to null, of("google-ai-ultra", "gemini-helium"))
    }

    @Test fun throughARouterOrCloudThePublisherDecides() {
        assertEquals("mistral" to "openrouter", of("openrouter", "mistralai/mistral-5-flash"))
        assertEquals("anthropic" to "openrouter", of("openrouter", "~anthropic/claude-opus-latest"))
        assertEquals("zai" to "openrouter", of("openrouter", "z-ai/glm-5"))
        assertEquals("nvidia" to "openrouter", of("openrouter", "nvidia/llama-3.1-nemotron-70b"))
        assertEquals("anthropic" to "amazon-bedrock", of("amazon-bedrock", "us.anthropic.claude-opus-5-6-v1:0"))
        assertEquals("anthropic" to "google-vertex", of("google-vertex", "claude-opus-5-6"))
        assertEquals("openai" to "github-copilot", of("github-copilot", "o3-mini"))
    }

    @Test fun aLocalModelIsKnownByItsName() {
        assertEquals("qwen" to "lmstudio", of("lmstudio", "neko-legends/qwen3.6-35b-a3b-nvfp4-mtp-gguf/qwen3.6-35b-a3b-nvfp4-mtp.gguf"))
        assertEquals("qwen" to "lmstudio", of("lmstudio", "orcarouter_qwen3.8-27b-uncensored"))
        assertEquals("google" to "ollama", of("ollama", "gemma4:26b"))
        assertEquals("nvidia" to "omlx", of("omlx", "nemotron-3-nano"))
        assertEquals("liquid" to "lmstudio", of("lmstudio", "lfm2.5-vl-3b"))
        assertEquals("poolside" to "laguna-local", of("laguna-local", "laguna", "Laguna XS 2.1 (tailnet)"))
        assertEquals("qwen" to "my-server", of("my-server", "model-1", "Qwen 3.6 27B"))
    }

    @Test fun anUnknownMakerLeavesTheServiceAlone() {
        assertEquals("lmstudio" to null, of("lmstudio", "ornith-35b", "Ornith 35B (local)"))
        assertEquals("openrouter" to null, of("openrouter", "openrouter/auto"))
        assertEquals("nvidia" to null, of("nvidia", "nemotron-3-nano"))
        assertEquals(null to null, of(null, "something"))
        // Words that only begin like a family.
        assertEquals("lmstudio" to null, of("lmstudio", "philosopher-novella-lingua"))
    }

    @Test fun theNewServicesHaveAnIcon() {
        assertEquals(R.drawable.provider_omlx, PiProviderIcons.drawableOf("omlx"))
        assertEquals(R.drawable.provider_bedrock, PiProviderIcons.drawableOf("amazon-bedrock"))
        listOf("liquid", "poolside", "microsoft", "cohere", "tencent").forEach { assertNotNull(it, PiProviderIcons.drawableOf(it)) }
    }
}

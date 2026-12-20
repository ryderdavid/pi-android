package app.pi.ui.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for PinnedModelsStore pure helpers (openspec pinned-picker-favorites). */
class PinnedModelsStoreTest {
    private data class FakeModel(val provider: String?, val id: String)

    @Test fun modelPinKeyCombinesProviderAndId() {
        assertEquals("anthropic/claude-sonnet-4", modelPinKey("anthropic", "claude-sonnet-4"))
        assertEquals("anthropic/claude-sonnet-4", modelPinKey(" anthropic ", " claude-sonnet-4 "))
        assertEquals("local-qwen", modelPinKey(null, "local-qwen"))
        assertEquals("local-qwen", modelPinKey("  ", "local-qwen"))
    }

    @Test fun toggleAddsToFrontRemovesExistingAndHonorsCap() {
        val step1 = togglePinnedModelKey(emptyList(), "anthropic/claude-sonnet-4")
        assertEquals(listOf("anthropic/claude-sonnet-4"), step1)
        val step2 = togglePinnedModelKey(step1, "openai/gpt-5")
        assertEquals(listOf("openai/gpt-5", "anthropic/claude-sonnet-4"), step2)
        val step3 = togglePinnedModelKey(step2, "anthropic/claude-sonnet-4")
        assertEquals(listOf("openai/gpt-5"), step3)
        val capped = togglePinnedModelKey(listOf("b/2", "a/1"), "c/3", maxPinned = 2)
        assertEquals(listOf("c/3", "b/2"), capped)
        assertEquals(step3, togglePinnedModelKey(step3, "   "))
    }

    @Test fun encodeDecodeRoundTripsAndDeduplicates() {
        val encoded = encodePinnedModelKeys(listOf("openai/gpt-5", " ", "anthropic/sonnet", "openai/gpt-5"))
        assertEquals(listOf("openai/gpt-5", "anthropic/sonnet"), decodePinnedModelKeys(encoded))
        assertTrue(decodePinnedModelKeys(null).isEmpty())
        assertTrue(decodePinnedModelKeys(" \n ").isEmpty())
    }

    @Test fun resolvePreservesPinOrderAndSkipsUnavailable() {
        val models = listOf(
            FakeModel("anthropic", "claude-sonnet-4"),
            FakeModel("openai", "gpt-5"),
            FakeModel("google", "gemini-2.5-pro"),
        )
        val keys = listOf("google/gemini-2.5-pro", "missing/model", "anthropic/claude-sonnet-4")
        val resolved = resolvePinnedModels(keys, models) { modelPinKey(it.provider, it.id) }
        assertEquals(
            listOf("google/gemini-2.5-pro", "anthropic/claude-sonnet-4"),
            resolved.map { modelPinKey(it.provider, it.id) },
        )
    }
}

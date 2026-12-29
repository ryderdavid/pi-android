package app.pi.ui.models

import app.pi.ui.components.PiProviderIcons

/** Whose icon a model shows, as names for [PiProviderIcons]. [service] is null when its maker serves it, or when the maker is unknown. */
internal data class ModelMark(val maker: String?, val service: String?)

/** Who made a model (openspec pinned-model-tiles D3): the provider itself, else the publisher in the id, else the first family name. */
internal object ModelMakers {
    /** Providers that serve what they make. Every other provider, also an unknown one, serves the models of others. */
    private val own = listOf("anthropic", "openai", "google", "gemini", "deepseek", "kimi", "minimax", "mistral", "moonshotai", "qwen", "xai", "xiaomi", "zai", "ant-ling")

    private val publishers = mapOf(
        "mistralai" to "mistral", "z-ai" to "zai", "zai-org" to "zai", "x-ai" to "xai", "rekaai" to "reka",
        "inclusionai" to "ant-ling", "liquidai" to "liquid", "deepseek-ai" to "deepseek", "xiaomimimo" to "xiaomi", "minimaxai" to "minimax",
    )

    private val families = mapOf(
        "claude" to "anthropic", "gpt" to "openai", "chatgpt" to "openai", "codex" to "openai", "gemini" to "google", "gemma" to "google",
        "qwen" to "qwen", "qwq" to "qwen", "deepseek" to "deepseek", "llama" to "meta", "mistral" to "mistral", "mixtral" to "mistral",
        "ministral" to "mistral", "codestral" to "mistral", "devstral" to "mistral", "magistral" to "mistral", "pixtral" to "mistral",
        "voxtral" to "mistral", "nemotron" to "nvidia", "kimi" to "kimi", "glm" to "zai", "grok" to "xai", "minimax" to "minimax",
        "mimo" to "xiaomi", "lfm" to "liquid", "laguna" to "poolside", "phi" to "microsoft", "command" to "cohere", "granite" to "ibm",
        "nova" to "amazon", "hunyuan" to "tencent", "seed" to "bytedance", "sonar" to "perplexity", "solar" to "upstage", "hermes" to "nousresearch",
        "ling" to "ant-ling",
    )
    private val notWord = Regex("[^a-z0-9]+")
    private val version = Regex("(v?\\d\\w*)?")
    private val openAiSeries = Regex("o[1-9]")

    fun of(provider: String?, id: String, name: String?): ModelMark {
        val service = provider?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (service != null && !service.startsWith("google-vertex") && own.any { service == it || service.startsWith("$it-") }) return ModelMark(service, null)
        val parts = id.trim().lowercase().split('/')
        val maker = parts.dropLast(1).firstNotNullOfOrNull(::publisher) ?: family(parts.last()) ?: family(name.orEmpty().lowercase())
        if (maker == null) return ModelMark(service, null)
        // Nemotron from NVIDIA, or a router's own model.
        val same = service == null || PiProviderIcons.drawableOf(maker) == PiProviderIcons.drawableOf(service)
        return ModelMark(maker, service.takeUnless { same })
    }

    private fun publisher(part: String): String? = part.removePrefix("~").let { publishers[it] ?: it.takeIf { p -> PiProviderIcons.drawableOf(p) != null } }

    private fun family(text: String): String? = text.split(notWord).firstNotNullOfOrNull { word ->
        families.entries.firstOrNull { (family, _) -> word.startsWith(family) && version.matches(word.removePrefix(family)) }?.value
            ?: "openai".takeIf { openAiSeries.matches(word) }
    }
}

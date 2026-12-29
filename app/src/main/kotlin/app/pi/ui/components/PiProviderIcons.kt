package app.pi.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import app.pi.R

/**
 * The icon of a service (openspec short-model-names) or of a model's maker (openspec pinned-model-tiles). One colour, tinted like the text beside it. A provider without one, such as the owner's own
 * server, gets the server icon. The drawables come from `tools/build-provider-icons.mjs`.
 */
object PiProviderIcons {
    @Composable
    fun of(provider: String?): ImageVector =
        drawableOf(provider)?.let { ImageVector.vectorResource(it) } ?: PiIcons.Server

    @DrawableRes
    internal fun drawableOf(provider: String?): Int? {
        val id = provider?.trim()?.lowercase().orEmpty()
        return byPrefix.firstOrNull { (prefix, _) -> id == prefix || id.startsWith("$prefix-") }?.second
    }

    /** `openai` also covers `openai-codex`. A longer prefix stands before the shorter one it begins with. */
    internal val byPrefix: List<Pair<String, Int>> = listOf(
        "anthropic" to R.drawable.provider_anthropic,
        "openai" to R.drawable.provider_openai,
        "openrouter" to R.drawable.provider_openrouter,
        "google-vertex" to R.drawable.provider_vertexai,
        "google" to R.drawable.provider_gemini,
        "gemini" to R.drawable.provider_gemini,
        "lmstudio" to R.drawable.provider_lmstudio,
        "lm-studio" to R.drawable.provider_lmstudio,
        "ollama" to R.drawable.provider_ollama,
        "amazon-bedrock" to R.drawable.provider_bedrock,
        "ant-ling" to R.drawable.provider_antgroup,
        "azure" to R.drawable.provider_azure,
        "baseten" to R.drawable.provider_baseten,
        "cerebras" to R.drawable.provider_cerebras,
        "cloudflare" to R.drawable.provider_cloudflare,
        "deepseek" to R.drawable.provider_deepseek,
        "fireworks" to R.drawable.provider_fireworks,
        "github-copilot" to R.drawable.provider_githubcopilot,
        "groq" to R.drawable.provider_groq,
        "huggingface" to R.drawable.provider_huggingface,
        "kimi" to R.drawable.provider_kimi,
        "meta" to R.drawable.provider_meta,
        "minimax" to R.drawable.provider_minimax,
        "mistral" to R.drawable.provider_mistral,
        "moonshotai" to R.drawable.provider_moonshot,
        "nvidia" to R.drawable.provider_nvidia,
        "opencode" to R.drawable.provider_opencode,
        "qwen" to R.drawable.provider_qwen,
        "together" to R.drawable.provider_together,
        "typesafe" to R.drawable.provider_typesafeai,
        "vercel" to R.drawable.provider_vercel,
        "xai" to R.drawable.provider_xai,
        "xiaomi" to R.drawable.provider_xiaomimimo,
        "zai" to R.drawable.provider_zai,
        "amazon" to R.drawable.provider_nova,
        "bytedance" to R.drawable.provider_bytedance,
        "cohere" to R.drawable.provider_cohere,
        "ibm" to R.drawable.provider_ibm,
        "liquid" to R.drawable.provider_liquid,
        "microsoft" to R.drawable.provider_microsoft,
        "nousresearch" to R.drawable.provider_nousresearch,
        "omlx" to R.drawable.provider_omlx,
        "perplexity" to R.drawable.provider_perplexity,
        "poolside" to R.drawable.provider_poolside,
        "reka" to R.drawable.provider_reka,
        "stepfun" to R.drawable.provider_stepfun,
        "tencent" to R.drawable.provider_tencent,
        "upstage" to R.drawable.provider_upstage,
    )
}

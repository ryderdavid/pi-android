package app.pi.ui.components

import app.pi.R

/**
 * What evens a logo out beside others (openspec pinned-model-tiles D4): how much larger to draw it, and how far to move it
 * first, in parts of its size. Its outline is then centred and halfway between equal width and equal area.
 */
internal class PiLogoFit(val scale: Float, val x: Float, val y: Float)

/** Written by tools/build-provider-icons.mjs from the outlines. */
internal val PiLogoFits: Map<Int, PiLogoFit> = mapOf(
    R.drawable.provider_anthropic to PiLogoFit(0.995f, 0.000f, 0.010f),
    R.drawable.provider_antgroup to PiLogoFit(1.057f, 0.021f, 0.042f),
    R.drawable.provider_azure to PiLogoFit(0.941f, -0.009f, 0.002f),
    R.drawable.provider_baseten to PiLogoFit(0.951f, 0.000f, 0.000f),
    R.drawable.provider_bedrock to PiLogoFit(1.004f, -0.021f, 0.000f),
    R.drawable.provider_bytedance to PiLogoFit(1.029f, 0.000f, -0.021f),
    R.drawable.provider_cerebras to PiLogoFit(1.089f, 0.017f, 0.000f),
    R.drawable.provider_cloudflare to PiLogoFit(1.000f, 0.000f, -0.021f),
    R.drawable.provider_cohere to PiLogoFit(0.993f, 0.000f, 0.000f),
    R.drawable.provider_deepseek to PiLogoFit(0.980f, 0.000f, 0.007f),
    R.drawable.provider_fireworks to PiLogoFit(1.000f, 0.000f, 0.042f),
    R.drawable.provider_gemini to PiLogoFit(0.993f, 0.000f, 0.000f),
    R.drawable.provider_githubcopilot to PiLogoFit(0.963f, 0.000f, 0.000f),
    R.drawable.provider_groq to PiLogoFit(1.189f, 0.000f, 0.000f),
    R.drawable.provider_huggingface to PiLogoFit(1.016f, 0.000f, 0.000f),
    R.drawable.provider_ibm to PiLogoFit(1.000f, 0.000f, 0.000f),
    R.drawable.provider_kimi to PiLogoFit(1.061f, -0.058f, 0.083f),
    R.drawable.provider_liquid to PiLogoFit(0.960f, 0.015f, 0.000f),
    R.drawable.provider_lmstudio to PiLogoFit(0.958f, 0.000f, 0.013f),
    R.drawable.provider_meta to PiLogoFit(1.000f, 0.000f, 0.000f),
    R.drawable.provider_microsoft to PiLogoFit(1.092f, 0.000f, 0.000f),
    R.drawable.provider_minimax to PiLogoFit(0.951f, 0.000f, 0.000f),
    R.drawable.provider_mistral to PiLogoFit(0.986f, 0.000f, 0.001f),
    R.drawable.provider_moonshot to PiLogoFit(0.910f, 0.000f, 0.000f),
    R.drawable.provider_nousresearch to PiLogoFit(0.920f, -0.021f, 0.000f),
    R.drawable.provider_nova to PiLogoFit(0.940f, 0.018f, 0.000f),
    R.drawable.provider_nvidia to PiLogoFit(1.087f, -0.042f, 0.000f),
    R.drawable.provider_ollama to PiLogoFit(1.057f, 0.000f, 0.000f),
    R.drawable.provider_omlx to PiLogoFit(0.940f, 0.000f, -0.007f),
    R.drawable.provider_openai to PiLogoFit(0.912f, 0.000f, 0.004f),
    R.drawable.provider_opencode to PiLogoFit(1.153f, 0.000f, 0.000f),
    R.drawable.provider_openrouter to PiLogoFit(0.989f, 0.000f, -0.014f),
    R.drawable.provider_perplexity to PiLogoFit(0.940f, 0.000f, 0.000f),
    R.drawable.provider_poolside to PiLogoFit(0.910f, 0.000f, 0.000f),
    R.drawable.provider_qwen to PiLogoFit(0.914f, 0.009f, 0.000f),
    R.drawable.provider_reka to PiLogoFit(0.911f, 0.002f, 0.000f),
    R.drawable.provider_stepfun to PiLogoFit(0.910f, 0.000f, 0.000f),
    R.drawable.provider_tencent to PiLogoFit(0.960f, -0.021f, 0.000f),
    R.drawable.provider_together to PiLogoFit(0.924f, -0.001f, -0.029f),
    R.drawable.provider_typesafeai to PiLogoFit(0.995f, 0.000f, 0.000f),
    R.drawable.provider_upstage to PiLogoFit(0.942f, 0.003f, 0.000f),
    R.drawable.provider_vercel to PiLogoFit(0.943f, 0.000f, 0.067f),
    R.drawable.provider_vertexai to PiLogoFit(0.941f, 0.000f, 0.000f),
    R.drawable.provider_xai to PiLogoFit(1.016f, 0.000f, 0.000f),
    R.drawable.provider_xiaomimimo to PiLogoFit(1.000f, 0.000f, -0.012f),
    R.drawable.provider_zai to PiLogoFit(0.951f, 0.000f, 0.000f),
)

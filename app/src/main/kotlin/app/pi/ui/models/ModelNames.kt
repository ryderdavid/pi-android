package app.pi.ui.models

import androidx.compose.runtime.Immutable
import app.pi.protocol.PiResponses

/** What the message box's pill shows. [fullName] is for screen readers. */
@Immutable
data class ModelPill(val name: String, val fullName: String, val provider: String?)

/**
 * Short model names by a fixed rule (openspec short-model-names): "Claude Opus 5.6" is "Opus 5.6". Vendor, place and
 * technical tags are hidden, and come back where two models of one provider would otherwise look the same.
 */
internal object ModelNames {
    private class Word(val text: String, var shown: Boolean)

    private class Name(val full: String, val words: List<Word>) {
        fun text(): String = words.filter { it.shown }.joinToString(" ") { it.text }

        /** "Qwen 3.6" and "Qwen3.6" read as the same name. */
        fun look(): String = text().filterNot(Char::isWhitespace).lowercase()
        fun has(word: Word): Boolean = words.any { it.text.equals(word.text, ignoreCase = true) }
    }

    private val vendorPrefix = Regex("^[^:]{2,24}:\\s+")
    private val word = Regex("\\([^()]*\\)|[^\\s()]+")
    private val brand = Regex("claude|nvidia|orcarouter", RegexOption.IGNORE_CASE)
    private val always = setOf("batch", "free", "tee")
    private val tag = Regex(
        "a\\d+(\\.\\d+)?b|gguf|mlx|nvfp4|mtp|qat|awq|fp8|fp16|int[48]|q\\d\\w*|instruct|latest|preview|exp|" +
            "\\d{4}|\\d{8}|\\d{2}-\\d{2}|\\d{4}-\\d{2}-\\d{2}",
        RegexOption.IGNORE_CASE,
    )
    private val splitVersion = Regex("(?<=\\D-\\d)-(?=\\d$|\\d-)")
    private val gpt = Regex("^gpt[- ](?=\\d)", RegexOption.IGNORE_CASE)
    private val size = Regex("\\d+(\\.\\d+)?[bt]")

    /** The short names of [models], in the same order. */
    fun short(models: List<PiResponses.ModelInfo>): List<String> {
        val names = models.map { parse(it.id, it.name) }
        names.indices.groupBy { models[it].provider }.values.forEach { own -> tellApart(own.map { names[it] }) }
        return names.map { it.text() }
    }

    /** The pill of the model in use. [models] is the whole list, so that a similar model can be told apart. */
    fun pill(provider: String?, id: String, name: String?, models: List<PiResponses.ModelInfo>): ModelPill {
        val full = name?.takeIf { it.isNotBlank() && it != id }
            ?: models.firstOrNull { it.provider == provider && it.id == id }?.name
        val own = parse(id, full)
        // Only names that begin alike can look alike; this keeps a list of hundreds cheap.
        val start = own.words.firstOrNull { it.shown }?.text?.takeWhile(Char::isLetter).orEmpty()
        val near = models.filter {
            it.provider == provider && it.id != id && (it.name.contains(start, true) || it.id.contains(start, true))
        }
        tellApart(listOf(own) + near.map { parse(it.id, it.name) })
        return ModelPill(withoutFamily(own.text(), provider), own.full, provider)
    }

    /** The icon of the maker itself already says "GPT" or "Gemini". A router's icon does not. */
    private fun withoutFamily(name: String, provider: String?): String {
        val maker = provider?.lowercase().orEmpty()
        val rest = when {
            maker.startsWith("openai") -> name.replace(gpt, "")
            maker.startsWith("google") || maker.startsWith("gemini") -> name.removePrefix("Gemini ")
            else -> name
        }
        // "GPT-5" stays: a bare number is not a name.
        return if (rest.any(Char::isLetter)) rest else name
    }

    private fun parse(id: String, name: String?): Name {
        val full = name?.trim()?.takeIf { it.isNotEmpty() && it != id && '/' !in it } ?: fromId(id)
        val words = word.findAll(full.replace(vendorPrefix, "")).map { match ->
            val inner = match.value.removeSurrounding("(", ")").trim()
            when {
                inner.lowercase() in always -> Word(inner.lowercase(), true)
                match.value.startsWith("(") -> Word(inner, false)
                else -> Word(inner, !tag.matches(inner) && !brand.matches(inner))
            }
        }.filter { it.text.isNotEmpty() }.toList()
        if (words.none { it.shown }) words.forEach { it.shown = true }
        return Name(full, words)
    }

    private fun fromId(id: String): String {
        val variant = id.substringAfterLast(':', "").takeIf { it.lowercase() in always }
        val base = id.substringAfterLast('/').let { if (variant != null) it.substringBeforeLast(':') else it }
            .removeSuffix(".gguf").replace(splitVersion, ".")
        val words = base.split('-', '_').filter { it.isNotEmpty() }.map { part ->
            when {
                part.equals("gpt", true) || part.equals("glm", true) || size.matches(part) -> part.uppercase()
                else -> part.replaceFirstChar(Char::uppercaseChar)
            }
        }
        val text = words.joinToString(" ").replace(gpt, "GPT-").ifEmpty { id }
        return if (variant != null) "$text ($variant)" else text
    }

    /** Shows one more hidden word, as often as needed, where names of different models look the same. */
    private fun tellApart(names: List<Name>) {
        repeat(6) {
            var changed = false
            names.groupBy { it.look() }.values.filter { it.size > 1 }.forEach { same ->
                val reveal = same.mapNotNull { one -> one.words.firstOrNull { w -> !w.shown && !same.all { it.has(w) } } }
                reveal.forEach { it.shown = true }
                changed = changed || reveal.isNotEmpty()
            }
            if (!changed) return
        }
    }
}

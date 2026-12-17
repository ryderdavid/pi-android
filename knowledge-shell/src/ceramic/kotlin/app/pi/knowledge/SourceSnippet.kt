package app.pi.knowledge

// Presentation only. Keep the actual excerpt and citation intact for inspection and drafting.
internal fun sourceSnippet(original: String): String {
    val plain = original.lineSequence()
        .map { it.trim() }
        .filterNot { it.startsWith("Published: ") || it.startsWith("```") }
        .map { it.removePrefix("> ").trimStart('#').trim() }
        .filter(String::isNotEmpty)
        .joinToString(" ")
        .ifBlank { original }
    if (plain.length <= 300) return plain
    val end = plain.lastIndexOf(' ', 300).takeIf { it > 200 } ?: 300
    return plain.take(if (plain[end - 1].isHighSurrogate()) end - 1 else end) + "…"
}

package app.pi.studio.chat

import app.pi.protocol.AssistantText
import app.pi.protocol.TranscriptItem
import app.pi.ui.genui.GEN_UI_FENCE_LANGUAGE
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenParse
import app.pi.ui.genui.GenSource
import app.pi.ui.genui.parseGenBlock

/** Collecting every cited source of a conversation for the Sources sheet. */
internal object StudioSourceScan {

    /**
     * Bodies of the closed `pi-ui` fences in one markdown answer, in order. An unterminated
     * fence (still streaming) is skipped: its JSON is not complete yet.
     */
    fun closedGenFences(markdown: String): List<String> {
        val out = ArrayList<String>()
        val lines = markdown.lines()
        var i = 0
        while (i < lines.size) {
            val open = FENCE.matchEntire(lines[i])
            if (open == null) { i++; continue }
            val marker = open.groupValues[1]
            val info = open.groupValues[2].trim().substringBefore(' ').lowercase()
            val body = StringBuilder()
            var j = i + 1
            var closed = false
            while (j < lines.size) {
                val close = FENCE_CLOSE.matchEntire(lines[j])
                if (close != null && close.groupValues[1][0] == marker[0] && close.groupValues[1].length >= marker.length) {
                    closed = true
                    break
                }
                if (body.isNotEmpty()) body.append('\n')
                body.append(lines[j])
                j++
            }
            if (closed && info == GEN_UI_FENCE_LANGUAGE) out += body.toString()
            i = j + 1
        }
        return out
    }

    /**
     * Every source cited by the assistant in [transcript], first citation wins. The model's
     * numbers are kept unless two answers reused the same number, in which case the merged
     * list is renumbered 1..N in order of first appearance.
     */
    fun conversationSources(transcript: List<TranscriptItem>): List<GenSource> {
        val blocks = transcript.asSequence()
            .filterIsInstance<AssistantText>()
            .flatMap { closedGenFences(it.text).asSequence() }
            .mapNotNull { body -> (parseGenBlock(body, closed = true) as? GenParse.Ok)?.block as? GenBlock.Sources }
            .toList()
        return renumberIfClashing(dedupe(blocks.flatMap { it.items }))
    }

    /**
     * Cheap check for the composer's Sources chip: some answer has a `pi-ui` sources block. A false
     * positive only shows a chip that opens an empty list; [conversationSources] does the real parse.
     */
    fun mayHaveSources(transcript: List<TranscriptItem>): Boolean = transcript.any {
        it is AssistantText && it.text.contains(GEN_UI_FENCE_LANGUAGE) && SOURCES_TYPE.containsMatchIn(it.text)
    }

    private val SOURCES_TYPE = Regex("\"type\"\\s*:\\s*\"sources\"")

    fun renumberIfClashing(sources: List<GenSource>): List<GenSource> =
        if (sources.map { it.n }.distinct().size == sources.size) sources
        else sources.mapIndexed { index, source -> source.copy(n = index + 1) }

    /** Drops repeated refs (trimmed) and keeps the first title and excerpt seen. */
    fun dedupe(sources: List<GenSource>): List<GenSource> {
        val seen = LinkedHashMap<String, GenSource>()
        for (source in sources) {
            val key = source.ref.trim().ifEmpty { source.title.trim() }
            if (key.isEmpty() || key in seen) continue
            seen[key] = source
        }
        return seen.values.toList()
    }

    private val FENCE = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")
    private val FENCE_CLOSE = Regex("^ {0,3}(`{3,}|~{3,})\\s*$")
}

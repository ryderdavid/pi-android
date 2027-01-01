package app.pi.ui.render

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.pi.ui.components.PiMoreAction
import app.pi.ui.theme.PiSpacing
import kotlinx.coroutines.launch

/** An answer whose card says it, with the full text folded behind More (openspec fold-text-under-cards). */
internal object FoldedText {
    /** [full]: what More opens under [text]. */
    data class Part(val text: String, val full: String? = null)

    private val MORE = Regex(""" {0,3}<!--\s*more\s*-->\s*""", RegexOption.IGNORE_CASE)
    private val END = Regex(""" {0,3}<!--\s*/more\s*-->\s*""", RegexOption.IGNORE_CASE)
    private val FENCE = Regex(""" {0,3}(`{3,}|~{3,})\s*(\S*).*""")
    private val CARDS = setOf("pi-ui", "a2ui", "mermaid", "page")

    /** Where a page will stand once the answer is complete (pi-remote-daemon/src/page-place.ts). Until then it stands above. */
    private val PLACE = Regex("""\s*\[\[page:[^\]]*]?]?\s*""")

    fun marked(text: String) = text.contains("<!--") && text.contains("more", ignoreCase = true) || text.contains("[[page:")

    /** Every line with what it is: a card's first line, a mark, or neither. Marks inside a fence are text. */
    private inline fun walk(lines: List<String>, visit: (index: Int, card: Boolean, more: Boolean, end: Boolean) -> Unit) {
        var open: String? = null
        lines.forEachIndexed { i, raw ->
            val line = raw.trimEnd('\r')
            val fence = FENCE.matchEntire(line)
            val inside = open
            when {
                inside != null -> { if (line.trim().let { l -> l.length >= inside.length && l.all { it == inside[0] } }) open = null; visit(i, false, false, false) }
                fence != null -> { open = fence.groupValues[1]; visit(i, fence.groupValues[2].lowercase() in CARDS, false, false) }
                else -> visit(i, false, MORE.matches(line), END.matches(line))
            }
        }
    }

    /**
     * [text] in stretches. Text is folded only under a card, unless [writing]: a package puts its card in at the end.
     * [card]: a card stands before this text.
     */
    fun parts(text: String, writing: Boolean = false, card: Boolean = false): List<Part> {
        if (!marked(text)) return listOf(Part(text))
        val out = ArrayList<Part>(); val shown = ArrayList<String>(); val full = ArrayList<String>()
        var seen = card; var folding = false
        fun flush() {
            val head = shown.joinToString("\n").trim('\n'); val rest = full.joinToString("\n").trim('\n')
            if (head.isNotBlank() || rest.isNotBlank()) out += Part(head, rest.takeIf { it.isNotBlank() })
            shown.clear(); full.clear(); folding = false
        }
        val lines = text.split('\n')
        walk(lines) { i, isCard, more, end ->
            when {
                !isCard && PLACE.matches(lines[i]) -> seen = true
                // With nothing before the mark, the words it follows stand in the message above.
                more -> if (seen || writing || out.isEmpty() && shown.all(String::isBlank)) folding = true
                end -> if (folding) flush()
                else -> {
                    if (isCard) { if (folding) flush(); seen = true }
                    (if (folding) full else shown) += lines[i]
                }
            }
        }
        flush()
        return out.ifEmpty { listOf(Part("")) }
    }

    /** [text] for copying: all of it, without the marks. */
    fun plain(text: String): String {
        if (!marked(text)) return text
        val lines = text.split('\n'); val kept = ArrayList<String>()
        walk(lines) { i, _, more, end -> if (!more && !end) kept += lines[i] }
        return kept.joinToString("\n").replace(Regex("\n{3,}"), "\n\n")
    }
}

/**
 * A summary, and the full text behind More. It is still open when its row comes back.
 * [text] draws each stretch; the summary keeps its place whether the other one is there or not.
 */
@Composable
internal fun PiFoldedText(part: FoldedText.Part, modifier: Modifier = Modifier, text: @Composable (String, full: Boolean) -> Unit) {
    val top = remember { BringIntoViewRequester() }
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().bringIntoViewRequester(top)) { if (part.text.isNotBlank()) text(part.text, false) }
        part.full?.let { full ->
            var open by rememberSaveable { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            if (open) Column(Modifier.fillMaxWidth().padding(top = PiSpacing.inner).testTag("full-text")) { text(full, true) }
            PiMoreAction(open, {
                // Seen first, folded then: the row gets shorter above the finger, and the chat would land elsewhere.
                if (open) scope.launch { runCatching { top.bringIntoView() }; open = false } else open = true
            }, Modifier.testTag("more-text"))
        }
    }
}

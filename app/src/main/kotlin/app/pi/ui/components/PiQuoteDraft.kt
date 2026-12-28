package app.pi.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.pi.ui.render.BLOCKQUOTE_CARD_SHAPE
import app.pi.ui.theme.PiTheme

// Quotes in an editable draft (openspec block-select-and-composer-quotes). The text stays Markdown;
// only its picture leaves the `> ` out and gets the bar of a quote in a reply.

private const val QUOTE_TAG = "draft-quote"

/** The markers to leave out, in order, and the runs of quoted lines as ranges of the original text. */
internal class DraftQuotes(val markers: List<TextRange>, val blocks: List<TextRange>)

/** A quoted line starts with `> `; a bare `>` counts only next to one, as the empty line inside a quote. */
internal fun findDraftQuotes(text: String): DraftQuotes {
    if ('>' !in text) return DraftQuotes(emptyList(), emptyList())
    val markers = ArrayList<TextRange>()
    val blocks = ArrayList<TextRange>()
    var run = ArrayList<TextRange>()
    var runHasText = false

    fun closeRun() {
        if (runHasText) {
            run.forEach { line -> markers += TextRange(line.start, minOf(line.start + 2, line.end)) }
            blocks += TextRange(run.first().start, run.last().end)
        }
        run = ArrayList()
        runHasText = false
    }

    var start = 0
    while (start <= text.length) {
        val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
        val marked = text.startsWith("> ", start)
        val bare = end - start == 1 && text[start] == '>'
        if (marked || bare) {
            run += TextRange(start, end)
            runHasText = runHasText || marked
        } else {
            closeRun()
        }
        start = end + 1
    }
    closeRun()
    return DraftQuotes(markers, blocks)
}

internal fun withoutQuoteMarkers(text: String): String = hide(text, findDraftQuotes(text).markers)

private fun hide(text: String, markers: List<TextRange>): String {
    if (markers.isEmpty()) return text
    return buildString(text.length) {
        var from = 0
        markers.forEach { append(text, from, it.start); from = it.end }
        append(text, from, text.length)
    }
}

/** Where a character of the draft is in its picture, and back. A tap at the start of a quoted line lands behind its marker. */
internal class QuoteOffsets(private val markers: List<TextRange>) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int {
        var hidden = 0
        for (m in markers) {
            if (m.start >= offset) break
            hidden += minOf(offset, m.end) - m.start
        }
        return offset - hidden
    }

    override fun transformedToOriginal(offset: Int): Int {
        var original = offset
        for (m in markers) {
            if (original < m.start) break
            original += m.length
        }
        return original
    }
}

internal class QuoteTransformation(private val color: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val quotes = findDraftQuotes(text.text)
        if (quotes.blocks.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val offsets = QuoteOffsets(quotes.markers)
        val shown = AnnotatedString.Builder(hide(text.text, quotes.markers)).apply {
            quotes.blocks.forEach {
                val start = offsets.originalToTransformed(it.start)
                val end = offsets.originalToTransformed(it.end)
                if (end > start) {
                    addStyle(SpanStyle(color = color), start, end)
                    addStringAnnotation(QUOTE_TAG, "", start, end)
                }
            }
        }.toAnnotatedString()
        return TransformedText(shown, offsets)
    }

    override fun equals(other: Any?) = other is QuoteTransformation && other.color == color
    override fun hashCode() = color.hashCode()
}

@Composable
internal fun rememberQuoteTransformation(enabled: Boolean): VisualTransformation {
    val color = PiTheme.palette.mdQuote
    return remember(enabled, color) { if (enabled) QuoteTransformation(color) else VisualTransformation.None }
}

/** Backspace at the start of a quoted line takes the whole marker, not only its space. */
internal fun leaveQuoteOnBackspace(before: TextFieldValue, after: TextFieldValue): TextFieldValue {
    val caret = before.selection.start
    if (!before.selection.collapsed || after.text.length != before.text.length - 1) return after
    if (!after.selection.collapsed || after.selection.start != caret - 1) return after
    val marker = findDraftQuotes(before.text).markers.firstOrNull { it.end == caret && it.length == 2 } ?: return after
    if (after.text != before.text.removeRange(caret - 1, caret)) return after
    return TextFieldValue(before.text.removeRange(marker.start, marker.end), TextRange(marker.start))
}

/** Draws the bar and tint behind the quotes of the text laid out inside. They reach into the margins beside it. */
internal fun Modifier.piDraftQuotes(layout: () -> TextLayoutResult?): Modifier = composed {
    val palette = PiTheme.palette
    val rail = palette.mdQuoteBorder.copy(alpha = 0.78f)
    val tint = lerp(palette.cardBg, palette.pageBg, 0.25f)
    drawBehind {
        val result = layout() ?: return@drawBehind
        val reach = 10.dp.toPx()
        val reachRight = 5.dp.toPx()
        val railWidth = 2.5.dp.toPx()
        val rise = 2.dp.toPx()
        result.layoutInput.text.getStringAnnotations(QUOTE_TAG, 0, result.layoutInput.text.length).forEach { quote ->
            val top = result.getLineTop(result.getLineForOffset(quote.start)) - rise
            val bottom = result.getLineBottom(result.getLineForOffset(quote.end)) + rise
            val area = Size(size.width + reach + reachRight, bottom - top)
            translate(left = -reach, top = top) {
                drawOutline(BLOCKQUOTE_CARD_SHAPE.createOutline(area, layoutDirection, this), tint)
                drawRoundRect(rail, Offset.Zero, Size(railWidth, area.height), CornerRadius(railWidth / 2f))
            }
        }
    }
}

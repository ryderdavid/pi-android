package app.pi.ui.genui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * `C-Visuals`' comparison: a label column, one column per option, the recommended
 * option on a `selectedBg` band, "n/3" as rating dots and yes/no as a check or a cross.
 *
 * The table is one custom [Layout] (no subcomposition, so it is safe in the transcript's
 * `LazyColumn`): every column is as wide as its widest cell within bounds, and when the
 * columns need more room than the card has, the table scrolls sideways instead of
 * squeezing. The viewport width arrives as the scroll container's *minimum* width
 * (`fillMaxWidth().horizontalScroll()` keeps `minWidth` and lifts only `maxWidth`), which
 * is what lets the columns fill the card when they fit.
 */
@Composable
internal fun GenComparisonBlock(block: GenBlock.Comparison, modifier: Modifier, expanded: Boolean) {
    val palette = PiTheme.palette
    val typeName = tr("对比", "Comparison")
    val meta = tr("${block.columns.size} 个选项", if (block.columns.size == 1) "1 option" else "${block.columns.size} options")
    val name = block.title?.takeIf { !it.equals(meta, ignoreCase = true) } ?: typeName
    val recommended = block.recommended
    val hasFooter = recommended != null || block.note != null || block.sources.isNotEmpty()
    val footer: (@Composable RowScope.() -> Unit)? = if (!hasFooter) null else ({
        val pickName = recommended?.let { block.columns.getOrNull(it) }
        val note = block.note
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.small),
        ) {
            if (pickName != null || block.sources.isNotEmpty()) {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
                    verticalArrangement = Arrangement.spacedBy(PiSpacing.tiny),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pickName != null) {
                        GenTag(
                            text = tr("推荐 · $pickName", "Recommended · $pickName"),
                            color = palette.accent,
                            background = palette.selectedBg,
                        )
                    }
                    GenCitations(block.sources)
                }
            }
            if (note != null) {
                GenFooterText(note, Modifier.fillMaxWidth())
            }
        }
    })
    GenBlockCard(
        glyph = GenGlyphs.Comparison,
        name = name,
        meta = meta,
        modifier = modifier,
        actions = genExpandAction(block, expanded),
        contentPadding = GenTablePadding,
        footer = footer,
    ) {
        GenComparisonTable(block)
    }
}

@Composable
private fun GenComparisonTable(block: GenBlock.Comparison) {
    val palette = PiTheme.palette
    val bandColor = palette.selectedBg
    val ruleColor = MaterialTheme.colorScheme.outlineVariant
    val geometry = remember(block) { TableGeometry() }
    val pick = block.recommended
    val cols = block.columns.size
    val density = androidx.compose.ui.platform.LocalDensity.current
    val labelMin = with(density) { GenLabelMinWidth.roundToPx() }
    val colMin = with(density) { GenColumnMinWidth.roundToPx() }
    val colMax = with(density) { GenColumnMaxWidth.roundToPx() }
    val ruleWidth = with(density) { PiSpacing.hairlineThin.toPx() }
    val bandRadius = with(density) { GenBandRadius.toPx() }
    val summary = remember(block) { comparisonSummary(block) }

    Layout(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .semantics { contentDescription = summary }
                .drawBehind {
                val g = geometry
                if (g.rowTops.isEmpty()) return@drawBehind
                if (pick != null && pick + 1 < g.colLefts.size) {
                    val left = g.colLefts[pick + 1].toFloat()
                    val width = g.colWidths[pick + 1].toFloat()
                    drawRoundRect(
                        color = bandColor,
                        topLeft = Offset(left, 0f),
                        size = Size(width, g.height.toFloat()),
                        cornerRadius = CornerRadius(bandRadius, bandRadius),
                    )
                }
                // A rule above every body row, across the band, as `.mx td` draws it.
                for (r in 1 until g.rowTops.size) {
                    val y = g.rowTops[r].toFloat()
                    drawLine(ruleColor, Offset(0f, y), Offset(g.width.toFloat(), y), ruleWidth)
                }
            },
            content = {
                // Header row: an empty corner, then the option names.
                Box(Modifier)
                block.columns.forEachIndexed { c, column ->
                    GenHeaderCell(column, picked = c == pick)
                }
                block.rows.forEach { row ->
                    GenCell { Text(row.label, style = PiType.caption, color = palette.muted) }
                    for (c in 0 until cols) {
                        GenCell { GenCellValue(row.cells.getOrElse(c) { "" }, picked = c == pick) }
                    }
                }
            },
        ) { measurables, constraints ->
            val stride = cols + 1
            val rowCount = measurables.size / stride
            // Column widths from the widest cell of each column, within bounds.
            val widths = IntArray(stride)
            for (c in 0 until stride) {
                var w = 0
                for (r in 0 until rowCount) {
                    val m = measurables[r * stride + c]
                    w = maxOf(w, m.maxIntrinsicWidth(Constraints.Infinity))
                }
                widths[c] = if (c == 0) w.coerceAtLeast(labelMin) else w.coerceIn(colMin, colMax)
            }
            val viewport = constraints.minWidth
            if (viewport > 0) {
                widths[0] = widths[0].coerceAtMost((viewport * GEN_LABEL_MAX_FRACTION).toInt().coerceAtLeast(labelMin))
                val total = widths.sum()
                if (total < viewport && cols > 0) {
                    val extra = viewport - total
                    for (c in 1 until stride) widths[c] += extra / cols
                    widths[stride - 1] += extra % cols
                }
            }
            val placeables = measurables.mapIndexed { i, m ->
                m.measure(Constraints.fixedWidth(widths[i % stride]))
            }
            val rowHeights = IntArray(rowCount) { r ->
                var h = 0
                for (c in 0 until stride) h = maxOf(h, placeables[r * stride + c].height)
                h
            }
            val width = widths.sum()
            val height = rowHeights.sum()
            geometry.colLefts = IntArray(stride).also { lefts ->
                var x = 0
                for (c in 0 until stride) { lefts[c] = x; x += widths[c] }
            }
            geometry.colWidths = widths
            geometry.rowTops = IntArray(rowCount).also { tops ->
                var y = 0
                for (r in 0 until rowCount) { tops[r] = y; y += rowHeights[r] }
            }
            geometry.width = width
            geometry.height = height
            layout(width.coerceAtLeast(constraints.minWidth), height) {
                for (r in 0 until rowCount) {
                    for (c in 0 until stride) {
                        val p = placeables[r * stride + c]
                        val y = geometry.rowTops[r] + (rowHeights[r] - p.height) / 2
                        p.place(geometry.colLefts[c], y)
                    }
                }
            }
        }
}

/** Written by the table's measure pass, read by its draw pass (same frame, after layout). */
private class TableGeometry {
    var colLefts: IntArray = IntArray(0)
    var colWidths: IntArray = IntArray(0)
    var rowTops: IntArray = IntArray(0)
    var width: Int = 0
    var height: Int = 0
}

@Composable
private fun GenHeaderCell(text: String, picked: Boolean) {
    val palette = PiTheme.palette
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = GenCellHorizontal, vertical = GenCellHeaderVertical),
        style = PiTheme.text.meta.copy(fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium),
        color = if (picked) palette.accent else palette.muted,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun GenCell(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.padding(horizontal = GenCellHorizontal, vertical = GenCellVertical),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}

/** The three readings a cell can have: rating dots, a yes/no mark, or text. */
@Composable
private fun GenCellValue(cell: String, picked: Boolean) {
    val palette = PiTheme.palette
    when (val reading = readCell(cell)) {
        is CellReading.Rating -> Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fill = if (picked) palette.accent else palette.text
            repeat(reading.outOf) { i ->
                Box(
                    Modifier
                        .size(GenDotSize)
                        .clip(CircleShape)
                        .background(if (i < reading.value) fill else palette.borderMuted),
                )
            }
        }
        is CellReading.YesNo -> Icon(
            imageVector = if (reading.yes) PiIcons.Check else GenGlyphs.No,
            contentDescription = null,
            tint = if (reading.yes) palette.success else palette.dim,
            modifier = Modifier.size(GenGlyphSize),
        )
        is CellReading.Plain -> Text(
            text = reading.text,
            style = PiType.caption,
            color = palette.text,
        )
    }
}

internal sealed interface CellReading {
    data class Rating(val value: Int, val outOf: Int) : CellReading
    data class YesNo(val yes: Boolean) : CellReading
    data class Plain(val text: String) : CellReading
}

private val RATING = Regex("""^\s*(\d)\s*/\s*(\d)\s*$""")

/** "2/3" (out of at most 5) draws dots; yes/no, true/false, ✓/✗ draw a mark. */
internal fun readCell(cell: String): CellReading {
    RATING.matchEntire(cell)?.let { m ->
        val v = m.groupValues[1].toInt()
        val of = m.groupValues[2].toInt()
        if (of in 1..5 && v in 0..of) return CellReading.Rating(v, of)
    }
    return when (cell.trim().lowercase()) {
        "yes", "true", "✓", "✔", "是" -> CellReading.YesNo(true)
        "no", "false", "✗", "✘", "否" -> CellReading.YesNo(false)
        else -> CellReading.Plain(cell)
    }
}

/** The table as a sentence for a screen reader: one clause per option. */
private fun comparisonSummary(block: GenBlock.Comparison): String = buildString {
    block.title?.let { append(it).append(". ") }
    block.columns.forEachIndexed { c, column ->
        append(column)
        if (c == block.recommended) append(" (").append(tr("推荐", "recommended")).append(")")
        append(": ")
        append(block.rows.joinToString(", ") { row -> "${row.label} ${row.cells.getOrElse(c) { "" }}" })
        append(". ")
    }
}

private const val GEN_LABEL_MAX_FRACTION = 0.4f
private val GenLabelMinWidth = 72.dp
private val GenColumnMinWidth = 72.dp
private val GenColumnMaxWidth = 168.dp
private val GenBandRadius = 8.dp
private val GenCellHorizontal = 6.dp
private val GenCellVertical = 8.dp
private val GenCellHeaderVertical = 6.dp
private val GenDotSize = 7.dp
private val GenTablePadding = androidx.compose.foundation.layout.PaddingValues(
    start = PiSpacing.cardPadding,
    end = PiSpacing.cardPadding,
    top = 0.dp,
    bottom = PiSpacing.cardPadding,
)

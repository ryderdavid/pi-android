package app.pi.ui.genui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * Charts, drawn natively (no chart library): bar as labelled horizontal bars
 * (`C-Brainstorm`'s index-size chart — the form that keeps its labels readable on a
 * phone), line and scatter on a [Canvas] with axis readings. The highlighted points take
 * the accent; every other point takes the thinking ramp's `thinkingLow`, the board's
 * "one accent series; the ramp for more".
 *
 * A short note (one word or two, like "estimate") becomes the header's meta, as on the
 * boards; a sentence goes to the footer.
 */
@Composable
internal fun GenChartBlock(block: GenBlock.Chart, modifier: Modifier, expanded: Boolean) {
    val note = block.note
    val shortNote = note != null && note.length <= GEN_SHORT_NOTE && '\n' !in note
    val summary = remember(block) { chartSummary(block) }
    val footer: (@Composable RowScope.() -> Unit)? =
        if (note != null && !shortNote) ({ GenFooterText(note, Modifier.weight(1f)) }) else null
    GenBlockCard(
        glyph = GenGlyphs.Chart,
        name = block.title ?: tr("图表", "Chart"),
        meta = if (shortNote) note else block.unit,
        modifier = modifier,
        actions = genExpandAction(block, expanded),
        footer = footer,
    ) {
        Column(
            modifier = Modifier.semantics { contentDescription = summary },
            verticalArrangement = Arrangement.spacedBy(PiSpacing.small),
        ) {
            when (block.kind) {
                GenBlock.Chart.Kind.Bar -> GenBarRows(block, expanded)
                GenBlock.Chart.Kind.Line, GenBlock.Chart.Kind.Scatter -> GenPlot(block, expanded)
            }
        }
    }
}

@Composable
private fun GenBarRows(block: GenBlock.Chart, expanded: Boolean) {
    val palette = PiTheme.palette
    val track = MaterialTheme.colorScheme.surfaceContainer
    val shown = if (expanded) block.points else block.points.take(GEN_INLINE_BARS)
    val maxAbs = remember(block) { block.points.maxOfOrNull { kotlin.math.abs(it.value) }?.takeIf { it > 0.0 } ?: 1.0 }
    Column(
        modifier = Modifier.padding(top = PiSpacing.tiny),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        shown.forEach { point ->
            val fraction = (kotlin.math.abs(point.value) / maxAbs).toFloat().coerceIn(0f, 1f)
            val fill = if (point.highlight) palette.accent else palette.thinkingLow
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
            ) {
                Text(
                    text = point.label,
                    modifier = Modifier.width(GenBarLabelWidth),
                    style = PiType.caption,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(GenBarHeight)
                        .drawBehind {
                            val r = CornerRadius(size.height / 2f, size.height / 2f)
                            drawRoundRect(color = track, cornerRadius = r)
                            // A non-zero value always shows at least a dot, so "2 MB of 40" is visible.
                            val w = if (fraction > 0f) maxOf(size.width * fraction, size.height) else 0f
                            if (w > 0f) drawRoundRect(color = fill, size = Size(w, size.height), cornerRadius = r)
                        },
                )
                Text(
                    text = valueText(point.value, block.unit),
                    modifier = Modifier.width(GenBarValueWidth),
                    style = PiTheme.text.monoSmall,
                    color = palette.text,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
        val hidden = block.points.size - shown.size
        if (hidden > 0) {
            Text(
                text = tr("还有 $hidden 项", "$hidden more"),
                style = PiTheme.text.meta,
                color = palette.muted,
            )
        }
    }
}

/** Line and scatter: one [Canvas], y readings on the left, x readings underneath. */
@Composable
private fun GenPlot(block: GenBlock.Chart, expanded: Boolean) {
    val palette = PiTheme.palette
    val measurer = rememberTextMeasurer()
    val labelStyle = PiTheme.text.monoSmall.copy(color = palette.muted)
    val valueStyle = PiTheme.text.monoSmall.copy(color = palette.text)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val accent = palette.accent
    val ramp = palette.thinkingLow
    val scatter = block.kind == GenBlock.Chart.Kind.Scatter
    val range = remember(block) { plotRange(block) }
    block.yLabel?.let { Text(it, style = PiTheme.text.meta, color = palette.muted) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (expanded) GenPlotHeightExpanded else GenPlotHeight),
    ) {
        val yTop = formatGenNumber(range.yMax)
        val yBottom = formatGenNumber(range.yMin)
        val gutter = maxOf(
            measurer.measure(yTop, labelStyle).size.width,
            measurer.measure(yBottom, labelStyle).size.width,
        ) + GenPlotGap.toPx()
        val xLabelHeight = measurer.measure("0", labelStyle).size.height + GenPlotGap.toPx()
        val pad = GenPointRadius.toPx() * 2f
        val left = gutter + pad
        val right = size.width - pad
        val top = pad
        val bottom = size.height - xLabelHeight - pad
        if (right <= left || bottom <= top) return@Canvas

        fun xOf(i: Int, p: GenBlock.Chart.Point): Float {
            val t = if (scatter) {
                ((p.x ?: 0.0) - range.xMin) / (range.xMax - range.xMin)
            } else if (block.points.size <= 1) {
                0.5
            } else {
                i.toDouble() / (block.points.size - 1)
            }
            return left + (right - left) * t.toFloat()
        }
        fun yOf(v: Double): Float = bottom - (bottom - top) * ((v - range.yMin) / (range.yMax - range.yMin)).toFloat()

        // Grid: three hairlines, and the two readings on the left.
        val hairline = PiSpacing.hairlineThin.toPx()
        for (k in 0..2) {
            val y = top + (bottom - top) * k / 2f
            drawLine(gridColor, Offset(left, y), Offset(right, y), hairline)
        }
        drawLabel(measurer, yTop, labelStyle, Offset(0f, top), alignEnd = false, centerY = true)
        drawLabel(measurer, yBottom, labelStyle, Offset(0f, bottom), alignEnd = false, centerY = true)

        val positions = block.points.mapIndexed { i, p -> Offset(xOf(i, p), yOf(p.value)) }
        if (!scatter && positions.size > 1) {
            val path = Path().apply {
                moveTo(positions[0].x, positions[0].y)
                for (i in 1 until positions.size) lineTo(positions[i].x, positions[i].y)
            }
            drawPath(
                path = path,
                color = ramp,
                style = Stroke(width = GenLineWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        val labelEach = scatter && block.points.size <= GEN_LABELLED_POINTS
        block.points.forEachIndexed { i, p ->
            val at = positions[i]
            val r = (if (p.highlight) GenPointRadiusHot else GenPointRadius).toPx() * (if (scatter) 1.2f else 1f)
            drawCircle(color = if (p.highlight) accent else ramp, radius = r, center = at)
            if (labelEach && p.label.isNotEmpty()) {
                drawLabel(measurer, p.label, labelStyle, Offset(at.x + r + GenPlotGap.toPx() / 2f, at.y), alignEnd = false, centerY = true)
            }
            if (p.highlight) {
                val text = valueText(p.value, block.unit)
                val laid = measurer.measure(text, valueStyle)
                val x = (at.x - laid.size.width / 2f).coerceIn(0f, size.width - laid.size.width)
                val y = (at.y - r - laid.size.height - 2f).coerceAtLeast(0f)
                drawText(laid, topLeft = Offset(x, y))
            }
        }

        // x readings: scatter shows its range, line its first and last labels.
        val xStart = if (scatter) formatGenNumber(range.xMin) else block.points.first().label
        val xEnd = if (scatter) formatGenNumber(range.xMax) else block.points.last().label
        val yText = size.height - xLabelHeight + GenPlotGap.toPx()
        drawLabel(measurer, xStart, labelStyle, Offset(left, yText), alignEnd = false, centerY = false)
        if (block.points.size > 1 || scatter) {
            drawLabel(measurer, xEnd, labelStyle, Offset(right, yText), alignEnd = true, centerY = false)
        }
    }
    block.xLabel?.let {
        Text(it, modifier = Modifier.fillMaxWidth(), style = PiTheme.text.meta, color = palette.muted, textAlign = TextAlign.End)
    }
}

/** Draws [text] at [at]; [alignEnd] right-aligns it, [centerY] centres it vertically. */
private fun DrawScope.drawLabel(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    at: Offset,
    alignEnd: Boolean,
    centerY: Boolean,
) {
    val laid = measurer.measure(text, style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val x = (if (alignEnd) at.x - laid.size.width else at.x).coerceIn(0f, (size.width - laid.size.width).coerceAtLeast(0f))
    val y = (if (centerY) at.y - laid.size.height / 2f else at.y).coerceIn(0f, (size.height - laid.size.height).coerceAtLeast(0f))
    drawText(laid, topLeft = Offset(x, y))
}

private data class PlotRange(val xMin: Double, val xMax: Double, val yMin: Double, val yMax: Double)

/** The data's extent, widened when flat, with zero included when it is close. */
private fun plotRange(block: GenBlock.Chart): PlotRange {
    val ys = block.points.map { it.value }
    var yMin = ys.minOrNull() ?: 0.0
    var yMax = ys.maxOrNull() ?: 1.0
    if (yMin > 0.0 && yMin < yMax * 0.5) yMin = 0.0
    if (yMax == yMin) { yMin -= 1.0; yMax += 1.0 }
    val xs = block.points.mapNotNull { it.x }
    var xMin = xs.minOrNull() ?: 0.0
    var xMax = xs.maxOrNull() ?: 1.0
    if (xMax == xMin) { xMin -= 1.0; xMax += 1.0 }
    return PlotRange(xMin, xMax, yMin, yMax)
}

private fun valueText(value: Double, unit: String?): String =
    if (unit.isNullOrBlank()) formatGenNumber(value) else "${formatGenNumber(value)} $unit"

/** What a screen reader hears instead of the drawing. */
internal fun chartSummary(block: GenBlock.Chart): String = buildString {
    append(block.title ?: tr("图表", "Chart"))
    append(". ")
    block.points.take(GEN_SPOKEN_POINTS).forEachIndexed { i, p ->
        if (i > 0) append(", ")
        if (p.label.isNotEmpty()) append(p.label).append(' ')
        if (p.x != null) append("x ").append(formatGenNumber(p.x)).append(", y ")
        append(valueText(p.value, block.unit))
        if (p.highlight) append(" (").append(tr("重点", "highlighted")).append(")")
    }
    val more = block.points.size - GEN_SPOKEN_POINTS
    if (more > 0) append(tr("，还有 $more 项", ", and $more more"))
    block.note?.let { append(". ").append(it) }
}

private const val GEN_SHORT_NOTE = 16
private const val GEN_INLINE_BARS = 24
private const val GEN_LABELLED_POINTS = 16
private const val GEN_SPOKEN_POINTS = 20
private val GenBarLabelWidth = 92.dp
private val GenBarValueWidth = 56.dp
private val GenBarHeight = 10.dp
private val GenPlotHeight = 150.dp
private val GenPlotHeightExpanded = 280.dp
private val GenPlotGap = 6.dp
private val GenPointRadius = 3.dp
private val GenPointRadiusHot = 4.5.dp
private val GenLineWidth = 2.dp

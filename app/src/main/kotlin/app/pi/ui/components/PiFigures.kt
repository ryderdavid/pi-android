package app.pi.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** The one number a card is about. */
@Composable
fun PiFigure(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = PiTheme.palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = piFigureStyle())

@Composable
fun piFigureStyle() = PiType.display.copy(fontSize = 42.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp, fontFeatureSettings = "tnum")

/** A few words on a picture. */
@Composable
fun PiPhotoTag(icon: ImageVector, text: String, modifier: Modifier = Modifier) = Row(
    modifier.clip(PiShapes.chip).background(Color.Black.copy(alpha = 0.66f)).padding(start = 10.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
) {
    Icon(icon, null, Modifier.size(15.dp), tint = Color.White)
    Text(text, style = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1)
}

/** Someone without a picture: the first letter of the name. */
@Composable
fun PiInitial(name: String, modifier: Modifier = Modifier) = Box(
    modifier.size(44.dp).clip(CircleShape).background(PiTheme.palette.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center,
) { Text(name.trim().take(1).uppercase(), style = PiType.sectionTitle, color = PiTheme.palette.accent) }

/**
 * A value at each look, as steps, with the looks that are left as dots. Its height is fixed, so a chat never moves.
 * [labels] are drawn where the value changes; [tone] marks the newest one.
 */
@Composable
fun PiStepHistory(values: List<Double>, left: Int, labels: (Double) -> String, start: String, now: String, end: String?, tone: Color, description: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(24)
    val bold = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold)
    val small = PiType.caption
    val palette = PiTheme.palette
    val line = remember { Path() }
    Canvas(modifier.fillMaxWidth().height(100.dp).semantics { contentDescription = description }) {
        val lo = values.min(); val hi = values.max(); val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        val inset = 7.dp.toPx(); val top = 22.dp.toPx(); val bottom = size.height - 30.dp.toPx()
        val slots = (values.size - 1 + left).coerceAtLeast(1)
        val step = (size.width - 2 * inset) / slots
        fun x(i: Int) = inset + i * step
        fun y(v: Double) = if (hi == lo) (top + bottom) / 2 else (bottom - ((v - lo) / span * (bottom - top)).toFloat())
        line.rewind()
        line.moveTo(inset, y(values[0]))
        for (i in 1 until values.size) if (values[i] != values[i - 1]) { line.lineTo(x(i) - step / 2, y(values[i - 1])); line.lineTo(x(i) - step / 2, y(values[i])) }
        val last = Offset(x(values.lastIndex), y(values.last()))
        line.lineTo(last.x, last.y)
        drawPath(line, palette.text, style = Stroke(2.4.dp.toPx()))
        if (left > 0) drawLine(palette.muted, Offset(last.x + 10.dp.toPx(), last.y), Offset(size.width - inset, last.y), 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(0.1f, 7.dp.toPx())))
        drawCircle(tone, 5.5.dp.toPx(), last)
        // A label that would touch the one before it is left out; the newest is always there.
        val newest = measurer.measure(labels(values.last()), bold)
        val newestX = (last.x - newest.size.width / 4f).coerceIn(0f, size.width - newest.size.width)
        var free = 0f
        for (i in 0 until values.lastIndex) {
            if (i > 0 && values[i] == values[i - 1] || values[i] == values.last() && values.subList(i, values.size).all { it == values[i] }) continue
            val t = measurer.measure(labels(values[i]), bold)
            val at = if (i == 0) 0f else x(i) - step / 2 + 6.dp.toPx()
            if (at < free || at + t.size.width > newestX && kotlin.math.abs(y(values[i]) - last.y) < t.size.height) continue
            drawText(t, palette.text, Offset(at, y(values[i]) - t.size.height - 3.dp.toPx()))
            free = at + t.size.width + 8.dp.toPx()
        }
        if (values.size > 1) drawText(newest, tone, Offset(newestX, last.y - newest.size.height - 7.dp.toPx()))
        val base = size.height - 18.dp.toPx()
        val a = measurer.measure(start, small); val b = measurer.measure(now, small); val c = end?.takeIf { left > 0 }?.let { measurer.measure(it, small) }
        val bx = (last.x - b.size.width / 2f).coerceIn(0f, size.width - b.size.width)
        val cx = c?.let { size.width - it.size.width } ?: size.width
        val gap = 8.dp.toPx()
        if (values.size > 1 && a.size.width + gap <= bx) drawText(a, palette.muted, Offset(0f, base))
        drawText(b, palette.muted, Offset(bx, base))
        if (c != null && bx + b.size.width + gap <= cx) drawText(c, palette.muted, Offset(cx, base))
    }
}

/** Something in a day, in hours after midnight. [strong]: the one the card is about. */
data class PiDayEvent(val title: String, val detail: String?, val from: Float, val to: Float, val strong: Boolean = false)

/** The hours of a day around [events]: at most eight, so that the strong one is always among them. */
@Composable
fun PiDayStrip(events: List<PiDayEvent>, hour: (Int) -> String, modifier: Modifier = Modifier) {
    val main = events.firstOrNull { it.strong } ?: return
    val palette = PiTheme.palette
    val (first, last) = remember(events) { piDayHours(events) }
    // An hour has room for its line of text at every text size.
    val unit = 36.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.8f)
    val names = 54.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Box(modifier.fillMaxWidth().height(unit * (last - first) + 10.dp)) {
        for (h in first..last) Row(Modifier.offset(y = unit * (h - first)).fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(Modifier.fillMaxWidth().height(PiSpacing.hairlineThin).background(MaterialTheme.colorScheme.outlineVariant))
        }
        for (h in first until last) Text(hour(h), Modifier.offset(y = unit * (h - first) + 2.dp), style = PiType.label, color = palette.muted, maxLines = 1)
        for (e in events) {
            val from = e.from.coerceIn(first.toFloat(), last.toFloat()); val to = e.to.coerceIn(first.toFloat(), last.toFloat())
            if (to <= from) continue
            val tall = unit * (to - from) - 3.dp
            Column(
                Modifier.padding(start = names).offset(y = unit * (from - first) + 2.dp).fillMaxWidth().height(maxOf(tall, 20.dp)).clip(PiShapes.cardInner)
                    .background(if (e === main) palette.accent else palette.pageBg)
                    .border(PiSpacing.hairlineThin, if (e === main) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, PiShapes.cardInner)
                    .padding(horizontal = 11.dp, vertical = if (tall < 28.dp) 1.dp else 5.dp),
            ) {
                val on = if (e === main) MaterialTheme.colorScheme.onPrimary else palette.text
                Text(e.title, style = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold), color = on, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (tall >= 44.dp && e.detail != null) Text(e.detail, style = PiType.label, color = on.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** An hour before the first and after the last event, but never more than eight hours and never without the main one. */
internal fun piDayHours(events: List<PiDayEvent>): Pair<Int, Int> {
    val main = events.first { it.strong }
    val lowMain = kotlin.math.floor(main.from).toInt(); val highMain = kotlin.math.ceil(main.to).toInt().coerceAtLeast(lowMain + 1)
    var first = kotlin.math.floor(events.minOf { it.from }).toInt() - 1
    var last = kotlin.math.ceil(events.maxOf { it.to }).toInt() + 1
    first = first.coerceAtLeast(lowMain - 3); last = last.coerceAtMost(highMain + 3)
    if (last - first > 8) { first = maxOf(first, lowMain - 1); last = minOf(last, maxOf(first + 8, lowMain + 1)) }
    return first.coerceIn(0, 23) to last.coerceIn(1, 24)
}

/** The quiet ground that a track or a share is drawn on. */
@Composable
fun piTrackColor(): Color = PiTheme.palette.muted.copy(alpha = 0.22f)

/** Something on a [PiTimeTrack], in hours after midnight of its day. Without [to] its end is not known. */
data class PiTrackBlock(val from: Float, val to: Float?, val sure: Boolean = true)

/** The hours from [first] to [last] as one line with [blocks] on it. [now]: the present hour. [unknown]: nobody has looked. */
@Composable
fun PiTimeTrack(first: Int, last: Int, blocks: List<PiTrackBlock>, now: Float?, unknown: Boolean, hour: ((Int) -> String)?, description: String, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val track = piTrackColor()
    val shape = remember { Path() }
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description }) {
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val top = 3.dp.toPx(); val tall = 10.dp.toPx(); val round = CornerRadius(tall / 2)
            val span = (last - first).coerceAtLeast(1)
            fun x(h: Float) = ((h - first) / span).coerceIn(0f, 1f) * size.width
            if (unknown) {
                shape.rewind(); shape.addRoundRect(RoundRect(Rect(Offset(0f, top), Size(size.width, tall)), round))
                clipPath(shape) {
                    var at = -tall
                    while (at < size.width) { drawLine(track, Offset(at, top + tall), Offset(at + tall, top), 3.dp.toPx()); at += 7.dp.toPx() }
                }
            } else drawRoundRect(track, Offset(0f, top), Size(size.width, tall), round)
            for (b in blocks) {
                val until = b.to ?: b.from
                if (until < first || b.from > last) continue
                val wide = maxOf(x(until) - x(b.from), tall)
                val at = Offset(x(b.from).coerceAtMost(size.width - wide), top)
                if (b.sure) drawRoundRect(palette.accent, at, Size(wide, tall), round)
                else {
                    val line = 2.dp.toPx()
                    drawRoundRect(palette.cardBg, at, Size(wide, tall), round)
                    drawRoundRect(palette.accent, at + Offset(line / 2, line / 2), Size(wide - line, tall - line), round, style = Stroke(line))
                }
            }
            if (now != null && now >= first && now <= last) drawLine(palette.text, Offset(x(now), 0f), Offset(x(now), size.height), 2.dp.toPx(), StrokeCap.Round)
        }
        if (hour != null) PiHourScale(first, last, hour)
    }
}

/** The hours under a track, each at its place. Those that would touch their neighbour are left out. */
@Composable
private fun PiHourScale(first: Int, last: Int, hour: (Int) -> String) {
    val measurer = rememberTextMeasurer(16)
    val style = PiType.label
    val color = PiTheme.palette.muted
    val tall = with(LocalDensity.current) { style.lineHeight.toDp() }
    Canvas(Modifier.fillMaxWidth().height(tall)) {
        val span = (last - first).coerceAtLeast(1)
        val step = listOf(1, 2, 3, 4, 6, 12, 24).first { span / it <= 4 }
        val end = measurer.measure(hour(last), style, maxLines = 1)
        val endX = size.width - end.size.width
        var free = 0f
        for (h in first until last step step) {
            val t = measurer.measure(hour(h), style, maxLines = 1)
            val at = ((h - first).toFloat() / span * size.width - if (h == first) 0f else t.size.width / 2f).coerceAtLeast(0f)
            if (at < free || at + t.size.width + 8.dp.toPx() > endX) continue
            drawText(t, color, Offset(at, 0f))
            free = at + t.size.width + 8.dp.toPx()
        }
        drawText(end, color, Offset(endX, 0f))
    }
}

/** How much of something, from 0 to 1, as a bar or a ring. */
@Composable
fun PiShare(share: Float, ring: Boolean, tone: Color, description: String, modifier: Modifier = Modifier, exact: Boolean = false) {
    val track = piTrackColor()
    val part = share.coerceIn(0f, 1f)
    val said = Modifier.semantics { contentDescription = description; progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f) }
    if (ring) Canvas(modifier.then(said).size(44.dp)) {
        val thick = 5.dp.toPx(); val box = Size(size.width - thick, size.height - thick); val at = Offset(thick / 2, thick / 2)
        drawArc(track, 0f, 360f, false, at, box, style = Stroke(thick))
        if (part > 0f) drawArc(tone, -90f, 360f * part, false, at, box, style = Stroke(thick, cap = StrokeCap.Round))
    } else Canvas(modifier.then(said).fillMaxWidth().height(8.dp)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = round)
        if (part > 0f) drawRoundRect(tone, size = Size(if (exact) size.width * part else maxOf(size.width * part, size.height), size.height), cornerRadius = round)
    }
}

/** Equal columns. There are fewer of them when each would get narrower than [least]. */
@Composable
fun PiEvenGrid(columns: Int, least: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { items, room ->
    val gap = 4.dp.roundToPx()
    val width = room.maxWidth
    var n = columns.coerceAtLeast(1)
    while (n > 1 && (width - gap * (n - 1)) / n < least.roundToPx()) n--
    val each = ((width - gap * (n - 1)) / n).coerceAtLeast(0)
    val rows = items.map { it.measure(androidx.compose.ui.unit.Constraints.fixedWidth(each)) }.chunked(n)
    val tall = rows.map { r -> r.maxOf { it.height } }
    layout(width, tall.sum() + gap * (rows.size - 1).coerceAtLeast(0)) {
        var y = 0
        rows.forEachIndexed { i, r -> r.forEachIndexed { k, p -> p.placeRelative(k * (each + gap), y) }; y += tall[i] + gap }
    }
}

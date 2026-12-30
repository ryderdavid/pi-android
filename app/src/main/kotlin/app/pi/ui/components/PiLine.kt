package app.pi.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn

/** A place in a line of things that go out one after another (openspec show-builds-in-line). */
enum class PiStopState { Complete, ActiveCount, Now, Waiting, Broken, /** On its way in: it is still taking in what is ahead. */ Joining }

private val STOP = 26.dp
private val START = 14.dp
private val SMALL = 11.dp
private val SMALL_GAP = 9.dp
private val STROKE = 1.5.dp

@Composable
private fun stopColor(state: PiStopState): Color = when (state) {
    PiStopState.Complete -> PiTheme.palette.muted
    PiStopState.ActiveCount, PiStopState.Now, PiStopState.Joining -> PiTheme.palette.accent
    PiStopState.Waiting -> PiTheme.palette.dim
    PiStopState.Broken -> PiTheme.palette.warning
}

/** A stop without a number: only where the line begins. It stands in the middle of the place of a [PiLineStop]. */
@Composable
fun PiLineStart(modifier: Modifier = Modifier) = Box(modifier.size(STOP), contentAlignment = Alignment.Center) { Box(Modifier.size(START).border(STROKE, stopColor(PiStopState.Waiting), CircleShape)) }

/** The circle at the start of a row: a dot for what is going on now, otherwise its [number]. */
@Composable
fun PiLineStop(state: PiStopState, number: Int, modifier: Modifier = Modifier) {
    val color = stopColor(state)
    val ring = when (state) {
        PiStopState.Joining -> Modifier.drawBehind {
            val stroke = STROKE.toPx()
            val r = size.minDimension / 2 - stroke / 2
            // Ten dashes, so that the last meets the first.
            val dash = (2 * Math.PI * r / 20).toFloat()
            drawCircle(color, r, style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
        }
        PiStopState.Complete, PiStopState.ActiveCount -> Modifier.background(color, CircleShape)
        PiStopState.Now -> Modifier.border(STROKE * 2, color, CircleShape)
        else -> Modifier.border(STROKE, color, CircleShape)
    }
    Box(modifier.size(STOP).then(ring), contentAlignment = Alignment.Center) {
        if (state == PiStopState.Now) Box(Modifier.size(8.dp).background(color, CircleShape))
        else if (state == PiStopState.Complete) PiIcon(PiIcons.Check, Modifier.size(14.dp), tint = PiTheme.palette.pageBg)
        else if (state == PiStopState.ActiveCount) Text("$number", style = PiType.monoSmall, color = PiTheme.palette.contrastOn(color))
        else if (number > 0) Text("$number", style = PiType.monoSmall, color = if (state == PiStopState.Broken || state == PiStopState.Joining) color else PiTheme.palette.muted, maxLines = 1, softWrap = false)
    }
}

/** On the row that begins with a [PiLineStop]: the line from there to the next row, dashed when that one is [broken] off. */
@Composable
fun Modifier.piLineBelow(broken: Boolean, centered: Boolean = false, /** Below a [PiLineStart]. */ start: Boolean = false): Modifier {
    val color = stopColor(if (broken) PiStopState.Broken else PiStopState.Waiting)
    return drawBehind {
        val x = STOP.toPx() / 2
        val shift = if (centered) (48.dp.toPx() - STOP.toPx()) / 2 else 0f
        link(color, Offset(x, (if (start) (STOP + START) / 2 else STOP).toPx() + shift), Offset(x, size.height + shift), broken, 4.dp.toPx())
    }
}

/** The same line, small and lying down, with the first one out on the right. [stops] are in the order they go out; [broken]: those cut off from the one before them. */
@Composable
fun PiLineMini(stops: List<PiStopState>, broken: List<Boolean>, modifier: Modifier = Modifier) {
    val colors = stops.map { stopColor(it) }
    val plain = stopColor(PiStopState.Waiting)
    val cut = stopColor(PiStopState.Broken)
    Canvas(modifier.width(SMALL * stops.size + SMALL_GAP * (stops.size - 1).coerceAtLeast(0)).height(SMALL)) {
        val r = SMALL.toPx() / 2
        val step = (SMALL + SMALL_GAP).toPx()
        val stroke = STROKE.toPx()
        stops.forEachIndexed { i, stop ->
            val x = size.width - r - i * step
            if (stop == PiStopState.Now) drawCircle(colors[i], r, Offset(x, r)) else drawCircle(colors[i], r - stroke / 2, Offset(x, r), style = Stroke(stroke))
            // To the one before it.
            if (i > 0) link(if (broken[i]) cut else plain, Offset(x + r, r), Offset(x + step - r, r), broken[i], 2.dp.toPx())
        }
    }
}

private fun DrawScope.link(color: Color, from: Offset, to: Offset, broken: Boolean, dash: Float) =
    drawLine(color, from, to, STROKE.toPx(), pathEffect = if (broken) PathEffect.dashPathEffect(floatArrayOf(dash, dash)) else null)

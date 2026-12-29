package app.pi.ui.render

import android.animation.ValueAnimator
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.pi.ui.chat.TailGlide
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel

/** A reply on its way to the screen: [CalmPace] moved by the display's frames (openspec calm-streaming-text). */
@Stable
internal class TextFlow(text: String) {
    // Opened in the middle of a reply: what is there is there.
    val pace = CalmPace(text, if (text.length > FRESH) text.length else 0)
    private val news = Channel<Unit>(Channel.CONFLATED)
    /** Read while drawing: another frame has passed. */
    var frame by mutableLongStateOf(0L); private set
    var laidOut by mutableIntStateOf(pace.laidOut); private set
    var finished by mutableStateOf(false); private set

    fun offer(text: String, writing: Boolean) {
        if (finished || (text == pace.text && writing == pace.writing)) return
        pace.offer(text, writing); news.trySend(Unit)
    }

    suspend fun run() {
        while (!finished) {
            // Nothing to show means no frames are asked for.
            if (!pace.needsFrames) news.receive()
            withFrameNanos { nanos ->
                pace.step(nanos / 1e6)
                frame++
                laidOut = pace.laidOut
                if (pace.finished) finished = true
            }
        }
    }

    private companion object { const val FRESH = 240 }
}

/** [text] as far as it is laid out. [writing] stays on until its last letter is there. */
internal class FlowingText(val text: String, val writing: Boolean, val flow: TextFlow?)

/**
 * For a chat where the finished message is another row than the one being written: it goes on where that one was,
 * instead of showing the rest at once. One for each list. [glide] lets the growing row rise softly.
 */
@Stable
internal class FlowHandOver {
    private var flow by mutableStateOf<TextFlow?>(null)
    val glide = TailGlide()
    private var height = -1
    /** A row is growing or still on its way up. */
    val moving: Boolean get() = flow?.finished == false || glide.offsetPx > 0f

    fun writing(text: String): TextFlow {
        flow?.takeIf { !it.finished && text.startsWith(it.pace.text) }?.let { return it }
        height = -1
        return TextFlow(text).also { flow = it }
    }
    /** The flow that [finished] is the end of. Any other message was there before. */
    fun ending(finished: String): TextFlow? = flow?.takeIf { val said = it.pace.text.trimEnd(); !it.finished && said.isNotEmpty() && finished.startsWith(said) }

    internal fun grown(to: Int, maxPx: Float, follow: Boolean) {
        val before = height; height = to
        if (before >= 0 && to != before) { if (follow) glide.grow(to - before, maxPx) else glide.stop() }
    }
}

internal val LocalFlowHandOver = staticCompositionLocalOf<FlowHandOver?> { null }

/**
 * The newest row of a list that hangs from its bottom. It says it is a little lower than it is, so that a new line
 * comes up from beneath the message box, together with everything above it.
 */
internal fun Modifier.risingRow(hand: FlowHandOver, follow: Boolean): Modifier = layout { measurable, constraints ->
    val placed = measurable.measure(constraints)
    hand.grown(placed.height, TailGlide.MAX_DP.dp.toPx(), follow)
    layout(placed.width, (placed.height - hand.glide.offsetPx.roundToInt()).coerceAtLeast(0)) { placed.place(0, 0) }
}

@Composable
internal fun rememberFlowingText(key: Any, text: String, writing: Boolean, hand: FlowHandOver? = null): FlowingText {
    val flow = remember(key, hand) {
        when {
            !ValueAnimator.areAnimatorsEnabled() -> null
            hand != null -> if (writing) hand.writing(text) else hand.ending(text)
            writing -> TextFlow(text)
            else -> null
        }
    }
    if (flow == null || flow.finished) return FlowingText(text, writing, null)
    SideEffect { flow.offer(text, writing) }
    LaunchedEffect(flow) { flow.run() }
    return FlowingText(text.take(flow.laidOut), true, flow)
}

/** The flow a piece of Markdown belongs to, and where in the message it begins. */
internal data class TextReveal(val flow: TextFlow, val from: Int)

internal val LocalTextReveal = compositionLocalOf<TextReveal?> { null }

/** What the Markdown gets for the part of a reply that is growing: open marks are closed, and code keeps its caret. */
internal fun flowingMarkdown(text: String, flow: TextFlow): String = when {
    text.isBlank() -> STREAMING_CURSOR
    flow.pace.inCode(flow.laidOut) -> withStreamingCursor(text)
    else -> closeOpenMarks(text)
}

/**
 * Shows only the letters whose turn has come, the newest ones faint, with the caret after them (D2).
 * It changes what is drawn and nothing else: no layout and no parsing for a frame. The paragraph has a layer of its
 * own, or every frame would draw the whole message again.
 */
internal fun Modifier.revealed(
    flow: TextFlow,
    /** The place in the message of each letter. */
    places: IntArray,
    caret: Color,
    caretHeight: Float,
    layout: () -> TextLayoutResult?,
): Modifier = graphicsLayer().drawWithContent {
    val text = layout()
    if (places.isEmpty() || text == null || text.layoutInput.text.length != places.size) return@drawWithContent drawContent()
    val pace = flow.pace
    val last = places.last()
    val caretHere = !flow.finished && pace.front > places.first() && pace.front <= last + 3
    if (pace.lit <= last || caretHere) flow.frame // Asks to be drawn again with the next frame.
    val solid = firstAtLeast(places, pace.lit)
    val shown = firstAtLeast(places, pace.front)
    if (solid >= places.size) drawContent() else drawTail(text, places, pace, solid, shown)
    if (caretHere && shown > 0 && !pace.inCode(pace.front)) {
        val box = text.getBoundingBox(shown - 1)
        val line = text.getLineForOffset(shown - 1)
        val height = caretHeight
        val width = 2.2.dp.toPx()
        val middle = (text.getLineTop(line) + text.getLineBottom(line)) / 2f
        drawRoundRect(caret, Offset(min(box.right + 3.dp.toPx(), size.width - width), middle - height / 2f), Size(width, height), CornerRadius(width / 2f))
    }
}

private fun ContentDrawScope.drawTail(text: TextLayoutResult, places: IntArray, pace: CalmPace, solid: Int, shown: Int) {
    val line = text.getLineForOffset(solid)
    val top = text.getLineTop(line)
    if (top > 0f) clipRect(bottom = top) { this@drawTail.drawContent() }
    if (shown <= solid && solid == (if (line == 0) 0 else text.getLineStart(line))) return
    val lastLine = text.getLineForOffset(max(solid, shown - 1))
    val bottom = text.getLineBottom(lastLine)
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        // Only these few lines are drawn aside and thinned out.
        val saved = native.saveLayer(0f, top, size.width, bottom, null)
        native.clipRect(0f, top, size.width, bottom)
        drawContent()
        for (l in line..lastLine) {
            val start = max(solid, text.getLineStart(l)); val end = min(places.size, text.getLineEnd(l))
            val y0 = text.getLineTop(l); val y1 = text.getLineBottom(l)
            for (i in start until min(shown, end)) {
                val alpha = pace.alphaAt(places[i])
                if (alpha >= 1f) continue
                val box = text.getBoundingBox(i)
                thin.alpha = ((1f - alpha) * 255).roundToInt()
                native.drawRect(box.left.roundToInt().toFloat(), y0, box.right.roundToInt().toFloat(), y1, thin)
            }
            val hidden = max(shown, start)
            if (hidden < end) {
                val first = text.getBoundingBox(hidden); val final = text.getBoundingBox(end - 1)
                thin.alpha = 255
                native.drawRect(min(first.left, final.left).roundToInt().toFloat(), y0, max(first.right, final.right).roundToInt() + 1f, y1, thin)
            }
        }
        native.restoreToCount(saved)
    }
}

/** Takes away what is under it. Drawing happens on one thread. */
private val thin = Paint().apply { isAntiAlias = false; xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

private fun firstAtLeast(places: IntArray, place: Int): Int {
    var low = 0; var high = places.size
    while (low < high) { val mid = (low + high) ushr 1; if (places[mid] < place) low = mid + 1 else high = mid }
    return low
}

package app.pi.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.launch

/** How far the content goes on before ([end] false) or after what is seen. Nothing until it is measured. */
private fun ScrollState.beyond(end: Boolean): Int = if (maxValue == Int.MAX_VALUE) 0 else if (end) maxValue - value else value

/**
 * Fades content out at each side where it goes on. Goes before `horizontalScroll(state)`, or on a box around it.
 * [start] false: only at the end, for a row that begins at the edge of the screen.
 * [clear]: room at the edge with nothing in it, for a sign; the fade then comes gradually with the first [clear] scrolled.
 */
fun Modifier.piScrollEdgeFade(state: ScrollState, clear: Dp = 0.dp, start: Boolean = true): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val empty = clear.toPx()
        val fade = empty + FADE.toPx().coerceAtMost(size.width * 0.25f)
        if (fade <= 1f) return@drawWithContent
        for (end in if (start) listOf(false, true) else listOf(true)) {
            val beyond = state.beyond(end)
            if (beyond <= 0) continue
            val gone = Color.Black.copy(alpha = if (empty > 0f) 1f - (beyond / empty).coerceAtMost(1f) else 0f)
            val from = if (end) size.width else 0f
            val to = if (end) size.width - fade else fade
            drawRect(
                Brush.horizontalGradient(0f to gone, empty / fade to gone, 1f to Color.Black, startX = from, endX = to),
                topLeft = Offset(minOf(from, to), 0f), size = Size(fade, size.height), blendMode = BlendMode.DstIn,
            )
        }
    }
private val FADE = 18.dp

/** The same at the top and bottom. Goes before `verticalScroll(state)`. */
fun Modifier.piScrollEdgeFadeVertical(state: ScrollState): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fade = FADE_DOWN.toPx().coerceAtMost(size.height * 0.25f)
        if (fade <= 1f) return@drawWithContent
        for (end in listOf(false, true)) {
            val beyond = state.beyond(end)
            if (beyond <= 0) continue
            // It comes with the first of the way, so nothing jumps when scrolling begins.
            val gone = Color.Black.copy(alpha = 1f - (beyond / fade).coerceAtMost(1f))
            val from = if (end) size.height else 0f
            val to = if (end) size.height - fade else fade
            drawRect(
                Brush.verticalGradient(listOf(gone, Color.Black), startY = from, endY = to),
                topLeft = Offset(0f, minOf(from, to)), size = Size(size.width, fade), blendMode = BlendMode.DstIn,
            )
        }
    }
private val FADE_DOWN = 36.dp

/** Where to scroll so that an item from [start] to [end] is seen, [margin] clear of the edges. Its start counts more. */
internal fun scrollToShow(start: Int, end: Int, now: Int, room: Int, max: Int, margin: Int): Int =
    maxOf(now, end + margin - room).coerceAtMost(start - margin).coerceIn(0, max)

/**
 * Choices in one line that may be wider than their place. A side with more has an arrow, because a fade alone shows
 * nothing when an item happens to end at the edge. Item [selected] is brought into sight (openspec canvas-glass-and-picker).
 */
@Composable
fun PiScrollRow(count: Int, selected: Int, modifier: Modifier = Modifier, inset: Dp = 0.dp, item: @Composable (Int) -> Unit) {
    val state = rememberScrollState()
    val places = remember(count) { mutableStateMapOf<Int, IntRange>() }
    val margin = with(LocalDensity.current) { ARROW.roundToPx() }
    // The first time without a movement, and again without one when the room changes, as when the phone is unfolded.
    val shown = remember { arrayOf<Any?>(null) }
    val place = places[selected]
    LaunchedEffect(selected, place, state.viewportSize, state.maxValue) {
        if (place == null || state.viewportSize == 0 || state.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        val goal = scrollToShow(place.first, place.last, state.value, state.viewportSize, state.maxValue, margin)
        val room = state.viewportSize to state.maxValue
        if (shown[0] == room) state.animateScrollTo(goal, PiMotion.tweenStandard()) else state.scrollTo(goal)
        shown[0] = room
    }
    Box(modifier) {
        Row(Modifier.piScrollEdgeFade(state, SIGN).horizontalScroll(state).padding(inset)) {
            repeat(count) { i ->
                Box(Modifier.onPlaced { val x = it.positionInParent().x.toInt(); places[i] = x..(x + it.size.width) }) { item(i) }
            }
        }
        Arrow(state, end = false, PiIcons.ChevronLeft, tr("前面还有", "More before"))
        Arrow(state, end = true, PiIcons.ChevronRight, tr("后面还有", "More after"))
    }
}
/** The place of an arrow to the finger and to the eye. */
private val ARROW = 48.dp
private val SIGN = 30.dp

@Composable
private fun BoxScope.Arrow(state: ScrollState, end: Boolean, icon: ImageVector, label: String) {
    val slack = with(LocalDensity.current) { 6.dp.roundToPx() }
    val more by remember(state, slack) { derivedStateOf { state.beyond(end) > slack } }
    if (!more) return
    val scope = rememberCoroutineScope()
    Box(Modifier.matchParentSize(), contentAlignment = if (end) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(
            Modifier.width(ARROW).fillMaxHeight()
                .piClickable(role = Role.Button, haptic = PiHaptic.Tick, indication = null) {
                    val step = (state.viewportSize * 0.7f).toInt()
                    scope.launch { state.animateScrollTo((state.value + if (end) step else -step).coerceIn(0, state.maxValue), PiMotion.tweenStandard()) }
                }
                .semantics { contentDescription = label }
                .graphicsLayer { alpha = (state.beyond(end) / SIGN.toPx()).coerceIn(0f, 1f) }
                .padding(horizontal = 9.dp),
            contentAlignment = if (end) Alignment.CenterEnd else Alignment.CenterStart,
        ) { PiIcon(icon, size = PiIconSize.Inline, tint = PiTheme.palette.text) }
    }
}

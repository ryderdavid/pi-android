package app.pi.ui.components

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import app.pi.i18n.tr
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiPaneDivider
import app.pi.ui.theme.PiPanes
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The list is never narrower than this. Let go below [LET_GO], it is hidden (openspec add-research-tab D10). */
internal const val PANE_LIST_LEAST = 280f
private const val LET_GO = 190f

/** Where the list comes to rest when it is let go at [width] and may be [most] wide, in dp. 0: hidden. */
internal fun paneRest(width: Float, most: Float): Float = if (width < LET_GO) 0f else width.coerceIn(PANE_LIST_LEAST, most.coerceAtLeast(PANE_LIST_LEAST))

/** How wide the list beside something is. The owner drags it, and it is kept for the next time. */
@Stable
internal class PiPaneSplit(context: Context, private val name: String, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("pi_panes.v1", Context.MODE_PRIVATE)
    /** What he chose. Null: nothing yet. */
    private var chosen by mutableStateOf(prefs.getFloat("$name.width", 0f).takeIf { it > 0f })
    var hidden by mutableStateOf(prefs.getBoolean("$name.hidden", false)); private set
    var dragging by mutableStateOf(false); private set
    private var normal = 0f
    private var most = 0f
    /** Now, in dp, also between two places. Read it where it is laid out, not where it is composed. */
    val now = Animatable(0f)
    /** The window that [now] is for. In another one it is where it rests, from the first frame on. */
    var fits by mutableStateOf<Float?>(null)

    /** In a window [room] wide. The list has [usual] until he chooses. */
    fun fit(room: Float, usual: Float) { most = room - PiPanes.detailMin.value; normal = usual }
    /** Where it rests in a window of this size: what is beside it measures itself by this. */
    fun rest(room: Float, usual: Float): Float = if (hidden) 0f else paneRest((chosen ?: usual).coerceAtLeast(PANE_LIST_LEAST), room - PiPanes.detailMin.value)

    fun toggle() = settle(if (hidden) paneRest((chosen ?: normal).coerceAtLeast(PANE_LIST_LEAST), most) else 0f, choose = false)
    fun step(by: Float) = settle(when { by < 0 && now.value + by < PANE_LIST_LEAST -> 0f; hidden -> PANE_LIST_LEAST; else -> now.value + by })
    fun settle(width: Float, choose: Boolean = true) {
        val to = paneRest(width, most)
        dragging = false; hidden = to == 0f
        if (choose && to > 0f) chosen = to
        prefs.edit { putBoolean("$name.hidden", hidden); chosen?.let { putFloat("$name.width", it) } }
        scope.launch { now.animateTo(to, PiMotion.tweenStandard()) }
    }
    fun drag(by: Float) { dragging = true; scope.launch { now.snapTo((now.value + by).coerceIn(0f, most)) } }
}

@Composable
internal fun rememberPiPaneSplit(name: String): PiPaneSplit {
    val context = LocalContext.current.applicationContext; val scope = rememberCoroutineScope()
    return remember(name) { PiPaneSplit(context, name, scope) }
}

/**
 * [list] and [detail] beside each other, with a handle between them. Without a [split] there is one page, and [detail] lies over [list]:
 * both keep their place in the tree, so that folding the phone changes nothing in them.
 */
@Composable
internal fun PiSplitPanes(split: PiPaneSplit?, room: Float, usual: Float, modifier: Modifier = Modifier, /** What stands below the panes, such as the tabs: the handle is in the middle of the screen. */ under: Dp = 0.dp, list: @Composable () -> Unit, detail: @Composable () -> Unit) {
    val density = LocalDensity.current; val ime = WindowInsets.ime
    if (split != null) {
        remember(split, room, usual) { split.fit(room, usual); 0 }
        // Another window, not a movement of his.
        LaunchedEffect(split, room, usual) { if (split.fits != room) { split.now.snapTo(split.rest(room, usual)); split.fits = room } }
    }
    Layout(modifier = modifier.fillMaxSize().clipToBounds(), contents = listOf(
        { Box(Modifier.fillMaxSize()) { list() } }, { Box(Modifier.fillMaxSize()) { detail() } },
        { if (split != null) PiPaneDivider() }, { if (split != null) PiPaneHandle(split, room) },
    )) { (first, second, line, grip), constraints ->
        val w = constraints.maxWidth; val h = constraints.maxHeight
        if (split == null) {
            val under = first.first().measure(constraints); val over = second.first().measure(constraints)
            return@Layout layout(w, h) { under.place(0, 0); over.place(0, 0) }
        }
        val at = (if (split.fits == room) split.now.value else split.rest(room, usual)).dp.roundToPx().coerceIn(0, w); val least = PANE_LIST_LEAST.dp.roundToPx()
        val left = first.first().measure(Constraints.fixed(maxOf(least, at), h))
        val right = second.first().measure(Constraints.fixed(w - at, h))
        val rule = line.first().measure(Constraints(maxHeight = h, maxWidth = w)); val handle = grip.first().measure(Constraints())
        layout(w, h) {
            // Hidden, nobody finds it either.
            if (at > 0) left.place(minOf(0, at - least), 0)
            right.place(at, 0)
            if (at > 0) rule.place(at, 0)
            // On the line, or just inside the edge of what is alone.
            handle.place((at - 12.dp.roundToPx()).coerceAtLeast(0), (h - ime.getBottom(density) + if (ime.getBottom(density) > 0) 0 else under.roundToPx()) / 2 - handle.height / 2)
        }
    }
}

@Composable
private fun PiPaneHandle(split: PiPaneSplit, room: Float) {
    val palette = PiTheme.palette; val density = LocalDensity.current
    val held by animateFloatAsState(if (split.dragging) 1f else 0f, PiMotion.tweenQuick(), label = "handle")
    val label = tr("列表宽度", "Width of the list")
    val most = room - PiPanes.detailMin.value
    Box(
        Modifier.size(28.dp, 120.dp).testTag("pane-handle").systemGestureExclusion().pointerHoverIcon(PointerIcon.Hand)
            .draggable(rememberDraggableState { split.drag(it / density.density) }, Orientation.Horizontal, startDragImmediately = true, onDragStopped = { split.settle(split.now.value) })
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(split.now.targetValue, 0f..most.coerceAtLeast(PANE_LIST_LEAST))
                setProgress { to -> if (to < split.now.targetValue) split.step(-40f) else split.step(40f); true }
            },
    ) {
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((if (split.now.value > 0f) 10.dp else 5.dp).roundToPx(), 36.dp.roundToPx()) }.size(4.dp, 48.dp)
            .graphicsLayer { scaleX = 1f + 0.5f * held; scaleY = 1f + 0.17f * held }.background(if (split.dragging) palette.accent else palette.muted, CircleShape))
    }
}

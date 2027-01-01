package app.pi.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Where the Sessions drawer is, 0 closed to 1 open (openspec chat-gestures-and-pin D1/D2).
 *
 * The button, the back gesture and the swipes all move this one value. Whether the drawer *is* open
 * stays with `PiSessionViewModel.overlay`: a finger only draws it, and [onRelease] reports the outcome.
 */
@Stable
class SessionDrawerMotion(open: Boolean, private val scope: CoroutineScope) {
    var position by mutableFloatStateOf(if (open) 1f else 0f)
        private set
    var dragging by mutableStateOf(false)
        private set
    /** It goes by fading where it stands, as when a chat begins in it (openspec start-bar). */
    var fades by mutableStateOf(false)
    private var target by mutableFloatStateOf(position)

    /** Whether the drawer needs composing. Changes twice per opening, not per frame. */
    val shown: Boolean by computedStateOf { dragging || target > 0f || position > 0f }

    /** Told whether the drawer ended open after a swipe. Set by the owner of the overlay. */
    var onRelease: (open: Boolean) -> Unit = {}

    /** Whether the overlay is raised, whatever is drawn. Set by its owner. */
    var isOpen: () -> Boolean = { false }

    private var settling: Job? = null
    private var widthPx = 1f
    private var startPosition = 0f
    private var opening = true

    fun startDrag(widthPx: Int, opening: Boolean) {
        settling?.cancel()
        this.widthPx = widthPx.coerceAtLeast(1).toFloat()
        this.opening = opening
        startPosition = position
        fades = false
        dragging = true
    }

    fun dragBy(deltaPx: Float) {
        if (dragging) position = (position + deltaPx / widthPx).coerceIn(0f, 1f)
    }

    /** Ends the drag and returns whether it did what it set out to do. */
    fun release(velocityPx: Float, flickPx: Float, distancePx: Float): Boolean {
        if (!dragging) return false
        val toward = if (opening) 1f else -1f
        val completed = drawerSwipeCompletes(
            travelPx = (position - startPosition) * widthPx * toward,
            velocityPx = velocityPx * toward,
            widthPx = widthPx,
            flickPx = flickPx,
            distancePx = distancePx,
        )
        val open = completed == opening
        settleTo(open, velocityPx)
        onRelease(open)
        return completed
    }

    /** The touch was taken away (system gesture, screen change). Never raises a drawer closed meanwhile. */
    fun cancelDrag() {
        if (dragging) settleTo(isOpen())
    }

    fun settleTo(open: Boolean, velocityPx: Float = 0f) {
        dragging = false
        val end = if (open) 1f else 0f
        if (open) fades = false
        // The overlay changing right after a release must not restart the animation without its speed.
        if (settling?.isActive == true && target == end) return
        settling?.cancel()
        target = end
        if (position == end) return
        settling = scope.launch {
            animate(position, end, velocityPx / widthPx, SETTLE) { value, _ -> position = value.coerceIn(0f, 1f) }
            position = end
        }
    }

    private companion object {
        val SETTLE = spring(Spring.DampingRatioNoBouncy, stiffness = 520f, visibilityThreshold = 0.001f)
    }
}

internal enum class DrawerSwipeIntent { Wait, Claim, Reject }

/**
 * Decides who a touch belongs to (D3). [alongPx] is the distance in the swipe's own direction.
 * [contested] means a scrolling list already took the touch, so the swipe has to be clearly sideways.
 */
internal fun drawerSwipeIntent(alongPx: Float, acrossPx: Float, slopPx: Float, contested: Boolean): DrawerSwipeIntent {
    val across = abs(acrossPx)
    return when {
        alongPx < -slopPx -> DrawerSwipeIntent.Reject
        across > slopPx && across >= alongPx -> DrawerSwipeIntent.Reject
        alongPx > slopPx && alongPx > across * (if (contested) 1.5f else 1f) -> DrawerSwipeIntent.Claim
        else -> DrawerSwipeIntent.Wait
    }
}

/** The release rule (D6). Travel and velocity are positive in the direction the swipe set out in. */
internal fun drawerSwipeCompletes(
    travelPx: Float,
    velocityPx: Float,
    widthPx: Float,
    flickPx: Float,
    distancePx: Float,
): Boolean = when {
    velocityPx >= flickPx -> true
    velocityPx <= -flickPx -> false
    else -> travelPx >= minOf(distancePx, widthPx * 0.25f)
}

/** Notes what the content under the finger did with the touch; never takes anything itself (D4/D5). */
private class ContentScrollWatch(private val direction: Float) : NestedScrollConnection {
    /** A list scrolled up or down. */
    var vertical = false

    /** Sideways content moved, so the swipe is its own. */
    var sideways = false

    /** Sideways content had nowhere to go, so the swipe is free. */
    var spare = false

    fun reset() {
        vertical = false
        sideways = false
        spare = false
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) {
            if (consumed.x != 0f) sideways = true else if (available.x * direction > 0f) spare = true
            if (consumed.y != 0f || available.y != 0f) vertical = true
        }
        return Offset.Zero
    }
}

private val FLICK_PER_SECOND = 300.dp
private val PULL_DISTANCE = 72.dp

/**
 * Swipe right in the chat to pull the Sessions drawer in ([opening]), or left in the drawer to push it out.
 *
 * A touch consumed by a `clickable` still counts, because only *moves* decide. A list that is still
 * moving, or that sees a fast diagonal first, consumes moves too: those are given back once the list
 * reports it was only scrolling vertically. Anything else that consumes moves (a slider, a text
 * selection, a zoomed diagram) keeps them.
 *
 * While [enabled] says no, every touch stays with the content: Changes swipes between its stages (pia-lh9y).
 */
@Composable
internal fun Modifier.sessionDrawerSwipe(drawer: SessionDrawerMotion?, opening: Boolean, enabled: () -> Boolean = { true }): Modifier {
    if (drawer == null) return this
    // Attach this to something that stays put: on the drawer itself the finger's position would move with it.
    val backZone by rememberUpdatedState(WindowInsets.systemGestures)
    val haptic = LocalHapticFeedback.current
    val mayTake by rememberUpdatedState(enabled)
    val direction = if (opening) 1f else -1f
    val watch = remember(direction) { ContentScrollWatch(direction) }
    return this
        .nestedScroll(watch)
        .pointerInput(drawer, opening) {
            val slop = viewConfiguration.touchSlop
            val flick = FLICK_PER_SECOND.toPx()
            val distance = PULL_DISTANCE.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                watch.reset()
                if (!mayTake()) return@awaitEachGesture
                val x = down.position.x
                val left = backZone.getLeft(this, LayoutDirection.Ltr)
                val right = backZone.getRight(this, LayoutDirection.Ltr)
                if (x < left || x > size.width - right) return@awaitEachGesture
                val tracker = VelocityTracker().apply { addPointerInputChange(down) }
                var contested = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if (event.changes.size > 1 || !change.pressed || watch.sideways) return@awaitEachGesture
                    if (change.changedToDownIgnoreConsumed()) continue
                    tracker.addPointerInputChange(change)
                    if (change.isConsumed) contested = true
                    val along = (change.position.x - down.position.x) * direction
                    when (drawerSwipeIntent(along, change.position.y - down.position.y, slop, contested)) {
                        DrawerSwipeIntent.Reject -> return@awaitEachGesture
                        DrawerSwipeIntent.Wait -> continue
                        DrawerSwipeIntent.Claim -> Unit
                    }
                    // Scroll reports arrive a moment after the touch, so keep watching until one does.
                    if (contested && !watch.vertical && !watch.spare) continue
                    change.consume()
                    drawer.startDrag(size.width, opening)
                    drawer.dragBy((along - slop) * direction)
                    break
                }
                try {
                    while (true) {
                        // Initial pass: nothing underneath may react to a swipe that is ours.
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes
                            .firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            // The system taking the touch arrives as an already consumed lift.
                            if (change.isConsumed) break
                            change.consume()
                            if (drawer.release(tracker.calculateVelocity().x, flick, distance)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            break
                        }
                        tracker.addPointerInputChange(change)
                        drawer.dragBy(change.positionChangeIgnoreConsumed().x)
                        change.consume()
                    }
                } finally {
                    drawer.cancelDrag()
                }
            }
        }
}

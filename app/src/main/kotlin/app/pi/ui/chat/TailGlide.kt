package app.pi.ui.chat

import android.animation.ValueAnimator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.channels.Channel

/**
 * Lets the chat glide up by a new line instead of jumping (openspec calm-streaming-text, D4).
 *
 * It is only drawn: the list has already scrolled to its true place and is drawn [offsetPx] lower, which eases to
 * nothing. [TailFollow] and the scroll position know nothing of it, so following works as without it.
 */
internal class TailGlide {
    var offsetPx by mutableFloatStateOf(0f); private set
    private val moves = Channel<Unit>(Channel.CONFLATED)
    private var speed = 0f
    private var viewportEnd = -1
    private var bottomPadding = -1
    private var items = -1

    /** Following moves the list by [movedPx] now. A keyboard, a new row or a large jump does not glide. */
    fun onPin(movedPx: Int, maxPx: Float, viewportEndPx: Int, bottomPaddingPx: Int, totalItems: Int) {
        val same = viewportEndPx == viewportEnd && bottomPaddingPx == bottomPadding && totalItems == items
        viewportEnd = viewportEndPx; bottomPadding = bottomPaddingPx; items = totalItems
        if (!same) { stop(); return }
        grow(movedPx, maxPx)
    }

    /** The newest row has become [byPx] higher. */
    fun grow(byPx: Int, maxPx: Float) {
        if (byPx <= 0) return // A little less, such as another margin, does not end what is under way.
        if (byPx > maxPx || !ValueAnimator.areAnimatorsEnabled()) { stop(); return }
        offsetPx = (offsetPx + byPx).coerceAtMost(maxPx)
        moves.trySend(Unit)
    }

    internal fun place(px: Float) { offsetPx = px }

    /** The owner's finger decides. */
    fun stop() { offsetPx = 0f; speed = 0f }

    suspend fun run() {
        var last = 0L
        while (true) {
            if (offsetPx == 0f) { moves.receive(); last = 0L }
            withFrameNanos { now ->
                if (last != 0L) step((now - last) / 1e6f)
                last = now
            }
        }
    }

    /** A spring without a bounce: it sets off as softly as it arrives, and a new line on the way only adds to it. */
    internal fun step(ms: Float) {
        val t = ms.coerceIn(0f, 50f) / 1000f
        val push = speed + PULL * offsetPx
        val left = exp(-PULL * t)
        val next = (offsetPx + push * t) * left
        speed = (speed - PULL * push * t) * left
        offsetPx = next
        if (next < 0.5f && abs(speed) < 20f) stop()
    }

    companion object {
        /** At least this far; as far as the top bar is high, nobody sees that the list is drawn lower. */
        const val MAX_DP = 64
        private const val PULL = 16f
    }
}

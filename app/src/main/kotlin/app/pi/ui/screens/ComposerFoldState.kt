package app.pi.ui.screens

import kotlin.math.abs

/**
 * Pure scroll-fold state tracker for the chat compose bubble
 * (openspec chat-composer-fold-and-margins D1/D2).
 *
 * Accumulates vertical user-drag scroll distance (ignoring programmatic tail-follow
 * scrolls) and folds once the drag crosses [thresholdPx]. Re-expansion happens only
 * through an explicit [expand] call (tapping the folded bar or compose actions).
 */
internal class ComposerFoldController(
    private val thresholdPx: Float,
) {
    var folded: Boolean = false
        private set
    private var dragAccumPx: Float = 0f

    /**
     * Records a user-input scroll delta on the transcript.
     *
     * @param deltaY vertical scroll delta in pixels (either direction).
     * @param canFold false while IME is visible, an autocomplete palette is open,
     *   or the transcript is empty.
     * @return current [folded] state after applying this delta.
     */
    fun onUserScroll(deltaY: Float, canFold: Boolean): Boolean {
        if (folded || !canFold) {
            dragAccumPx = 0f
            return folded
        }
        val dy = abs(deltaY)
        if (dy <= 0f) return folded
        dragAccumPx += dy
        if (dragAccumPx >= thresholdPx) {
            folded = true
            dragAccumPx = 0f
        }
        return folded
    }

    /** Resets partial drag accumulation when a scroll gesture ends below threshold. */
    fun onScrollGestureEnd() {
        dragAccumPx = 0f
    }

    /** Restores the expanded multi-row composer. */
    fun expand(): Boolean {
        folded = false
        dragAccumPx = 0f
        return false
    }
}

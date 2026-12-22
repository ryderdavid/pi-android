package app.pi.studio.board

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/** Where each screen of a direction sits, in CSS pixels at one common scale. */
@Immutable
internal data class BoardLayout(val frames: Map<String, Rect>, val size: Size)

/**
 * Rows of screens in their own order, wrapped where the whole board comes out largest in a [viewport] of
 * that shape. [gap] is wide enough for a screen's label when the board is fitted.
 */
internal fun boardLayout(screens: List<BoardScreen>, viewport: Size, gap: Float = 90f): BoardLayout {
    if (screens.isEmpty()) return BoardLayout(emptyMap(), Size.Zero)
    fun wrap(maxWidth: Float): BoardLayout {
        val frames = LinkedHashMap<String, Rect>()
        var x = 0f; var y = 0f; var row = 0f; var width = 0f
        for (s in screens) {
            if (x > 0f && x + s.width > maxWidth) { x = 0f; y += row + gap * 1.5f; row = 0f }
            frames[s.key] = Rect(x, y, x + s.width, y + s.height)
            width = maxOf(width, x + s.width); row = maxOf(row, s.height.toFloat()); x += s.width + gap
        }
        return BoardLayout(frames, Size(width, y + row))
    }
    // Every useful wrap width is the width of some run of neighbours.
    val widths = screens.indices.flatMap { i ->
        var w = -gap
        (i until screens.size).map { j -> w += screens[j].width + gap; w }
    }.toSet().filter { w -> screens.all { it.width <= w } }
    return widths.map(::wrap).maxBy { minOf(viewport.width / it.size.width, viewport.height / it.size.height) }
}

/** Board to view: `view = board * scale + offset`, in pixels. */
@Immutable
internal data class BoardCamera(val scale: Float, val offset: Offset) {
    fun toBoard(view: Offset): Offset = (view - offset) / scale
    fun toView(r: Rect): Rect = Rect(r.left * scale + offset.x, r.top * scale + offset.y, r.right * scale + offset.x, r.bottom * scale + offset.y)

    /** Zoom by [factor] keeping the point under [centre] still, then move by [pan]. */
    fun transformed(centre: Offset, pan: Offset, factor: Float, range: ClosedFloatingPointRange<Float>): BoardCamera {
        val next = (scale * factor).coerceIn(range)
        val f = next / scale
        return BoardCamera(next, centre - (centre - offset) * f + pan)
    }

    /** Keeps at least [margin] pixels of the board inside [clear], so it can never be lost off screen. */
    fun kept(board: Size, clear: Rect, margin: Float): BoardCamera {
        val r = toView(Rect(Offset.Zero, board))
        val dx = when { r.right < clear.left + margin -> clear.left + margin - r.right; r.left > clear.right - margin -> clear.right - margin - r.left; else -> 0f }
        val dy = when { r.bottom < clear.top + margin -> clear.top + margin - r.bottom; r.top > clear.bottom - margin -> clear.bottom - margin - r.top; else -> 0f }
        return copy(offset = offset + Offset(dx, dy))
    }

    companion object {
        /** Fits [target] into the part of the view the controls leave [clear]. */
        fun fit(target: Rect, clear: Rect, max: Float): BoardCamera {
            val scale = minOf(clear.width / target.width, clear.height / target.height, max).coerceAtLeast(0.001f)
            return BoardCamera(scale, clear.center - target.center * scale)
        }
    }
}

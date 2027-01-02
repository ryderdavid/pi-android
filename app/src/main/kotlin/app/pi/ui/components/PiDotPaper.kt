package app.pi.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Whether what scrolls here lies on dot paper (openspec tabs-on-the-page). */
internal val LocalDotPaper = staticCompositionLocalOf { false }

/** Paper with dots, as the canvas behind design boards: one tile, which the graphics chip repeats. */
internal class PiDotPaper(page: Color, dot: Color, density: Density) {
    /** Whole pixels, or the dots would differ from each other. */
    val gap = with(density) { 22.dp.toPx() }.roundToInt().coerceAtLeast(2)
    private val tile = ImageBitmap(gap, gap).also { image ->
        val canvas = Canvas(image); val paint = Paint().apply { isAntiAlias = true }
        paint.color = page; canvas.drawRect(0f, 0f, gap.toFloat(), gap.toFloat(), paint)
        paint.color = dot; canvas.drawCircle(Offset(gap / 2f, gap / 2f), with(density) { 1.dp.toPx() }, paint)
    }
    /** One for all frames: the paper is moved, not made again. */
    private val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))

    /** All of it, with a dot at [dot] and every [gap] from there. */
    fun DrawScope.drawPaper(dot: Offset) {
        fun corner(at: Float) = (at.mod(gap.toFloat()) - gap / 2f).roundToInt().toFloat() - gap
        clipRect { translate(corner(dot.x), corner(dot.y)) { drawRect(brush, size = Size(size.width + 2 * gap, size.height + 2 * gap)) } }
    }
}

@Composable
internal fun rememberDotPaper(): PiDotPaper {
    val page = MaterialTheme.colorScheme.background; val dot = MaterialTheme.colorScheme.outlineVariant; val density = LocalDensity.current
    return remember(page, dot, density) { PiDotPaper(page, dot, density) }
}

/**
 * How far a list has gone. It does not know that itself, so its rows are followed: the first one that is there now and was there
 * before says it. When none is left from before, nobody can see where the paper was, and it stays.
 */
internal class PaperTravel {
    // Numbers of its own: a list moves the rows it has given out, and what was kept of them would move along.
    private var keys = arrayOfNulls<Any>(24)
    private var offsets = IntArray(24)
    private var count = 0
    private var gone = 0

    fun to(now: List<LazyListItemInfo>): Int {
        if (now.isEmpty()) return gone
        for (i in now.indices) {
            val was = (0 until count).firstOrNull { keys[it] == now[i].key } ?: continue
            gone += now[i].offset - offsets[was]
            break
        }
        if (now.size > keys.size) { keys = arrayOfNulls(now.size * 2); offsets = IntArray(now.size * 2) }
        count = now.size
        for (i in now.indices) { keys[i] = now[i].key; offsets[i] = now[i].offset }
        return gone
    }
}

/**
 * The dots under what scrolls, where there is dot paper: they belong to the content of [list], move with it and go out with it behind
 * the fades of the page (openspec tabs-on-the-page D1). Without a list they stand. [shift]: what moves the list only while it is drawn.
 * The list is read while drawing, so that scrolling composes nothing.
 */
@Composable
internal fun PiScrollingPaper(list: LazyListState? = null, shift: () -> Float = { 0f }) {
    if (!LocalDotPaper.current) return
    val paper = rememberDotPaper()
    val travel = remember(list) { PaperTravel() }
    val side = (LocalWindowInfo.current.containerSize.width % paper.gap) / 2f
    Box(Modifier.fillMaxSize().graphicsLayer { }.drawBehind {
        val gone = if (list == null) 0 else travel.to(list.layoutInfo.visibleItemsInfo)
        with(paper) { drawPaper(Offset(side, gap / 2f + gone + shift())) }
    })
}

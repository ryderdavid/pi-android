package app.pi.ui.components

import android.graphics.ComposeShader
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Whether the page of this place is dot paper (openspec dot-paper-research D4). */
internal val LocalDotPaper = staticCompositionLocalOf { false }

/** The page with its dots, as on the canvas behind design boards: one tile, which the graphics chip repeats. */
internal class PiDotPaper(page: Color, dot: Color, density: Density) {
    /** Whole pixels, or the dots would differ from each other. */
    val gap = with(density) { 22.dp.toPx() }.roundToInt().coerceAtLeast(2)
    private val tile = ImageBitmap(gap, gap).also { image ->
        val canvas = Canvas(image); val paint = Paint().apply { isAntiAlias = true }
        paint.color = page; canvas.drawRect(0f, 0f, gap.toFloat(), gap.toFloat(), paint)
        paint.color = dot; canvas.drawCircle(Offset(gap / 2f, gap / 2f), with(density) { 1.dp.toPx() }, paint)
    }

    /** The paper with a corner between four dots at [corner]. With [steps], how much of it covers what is below, from the top (0) to the bottom (1) of [height]. */
    fun brush(corner: Offset, height: Float = 0f, steps: List<Pair<Float, Float>>? = null): ShaderBrush {
        val dots: Shader = ImageShader(tile, TileMode.Repeated, TileMode.Repeated)
        dots.setLocalMatrix(Matrix().apply { setTranslate(corner.x.roundToInt().toFloat(), corner.y.roundToInt().toFloat()) })
        val shader = if (steps == null) dots else ComposeShader(
            dots, LinearGradientShader(Offset.Zero, Offset(0f, height), steps.map { Color.Black.copy(alpha = it.second) }, steps.map { it.first }), PorterDuff.Mode.DST_IN,
        )
        return object : ShaderBrush() { override fun createShader(size: androidx.compose.ui.geometry.Size) = shader }
    }

    /** All of it, moved by [offset]: a canvas that can be panned. */
    fun DrawScope.drawPaper(offset: Offset) = drawRect(brush(Offset(offset.x.mod(gap.toFloat()) - gap / 2f, offset.y.mod(gap.toFloat()) - gap / 2f)))
}

@Composable
internal fun rememberDotPaper(): PiDotPaper {
    val page = MaterialTheme.colorScheme.background; val dot = MaterialTheme.colorScheme.outlineVariant; val density = LocalDensity.current
    return remember(page, dot, density) { PiDotPaper(page, dot, density) }
}

/**
 * The page behind everything, or a fade in its colour with [steps] (see [PiEdgeScrim]). On dot paper it has the dots. They belong to the
 * window, so that a page, its fades and the panes beside each other show one grid that stands still (openspec dot-paper-research D1, D3).
 */
@Composable
internal fun Modifier.piPage(color: Color, steps: List<Pair<Float, Float>>? = null): Modifier {
    if (!LocalDotPaper.current || color != MaterialTheme.colorScheme.background) return if (steps == null) background(color) else piFade(color, steps)
    val paper = rememberDotPaper()
    var corner by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { me ->
        val at = me.positionInRoot(); val gap = paper.gap.toFloat()
        corner = Offset(((me.findRootCoordinates().size.width % paper.gap) / 2f - gap / 2f - at.x).mod(gap), (-at.y).mod(gap))
    }.drawBehind { if (size.height > 0f) drawRect(paper.brush(corner, size.height, steps)) }
}

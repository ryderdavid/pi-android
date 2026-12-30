package app.pi.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.pi.R
import app.pi.ui.theme.PiContrast
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiTheme
import kotlin.math.roundToInt

private val MARK = 150.dp
/** Where the letter begins and ends in its picture, and where the lines beside it stop. */
private const val TOP = 0.134f
private const val FOOT = 0.866f
private const val BESIDE = 0.56f
/** The part of a line, at its outer end, that is not there yet. */
private const val FAINT = 0.06f

/** Nothing here has a colour of its own: shadow is a darker tone of the page, and light is the catchlight of every card. */
private class Stone(palette: PiPalette, dark: Boolean) {
    val shade = PiContrast.mixOklab(Color.Black, palette.pageBg, if (dark) 0.22f else 0.34f)
    val shine = if (dark) PiContrast.mixOklab(Color.White, palette.text, 0.22f) else PiContrast.mixOklab(Color.White, palette.pageBg, 0.30f)
    val shadeInGroove = if (dark) 0.62f else 0.46f
    val shadeInLine = if (dark) 0.50f else 0.34f
    val shineAnywhere = if (dark) 0.26f else 1f
}

/**
 * The brand's pi, cut into the page (openspec carved-pi): a groove along its outline, and the two lines a letter cutter scribes first, which run
 * out to the edges of the page. [bleed] is the page's margin on both sides, which the lines cross.
 */
@Composable
internal fun PiCarvedMark(bleed: Dp, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette; val dark = PiTheme.isDark
    val stone = remember(palette, dark) { Stone(palette, dark) }
    val shade = ImageBitmap.imageResource(R.drawable.pi_groove_shade); val light = ImageBitmap.imageResource(R.drawable.pi_groove_light)
    Box(modifier.fillMaxWidth().height(MARK).testTag("carved-pi").drawWithCache {
        val side = size.height; val middle = size.width / 2; val edge = bleed.toPx()
        // On whole pixels, or one line would look fainter than the other.
        val thick = 1.dp.toPx().roundToInt().coerceAtLeast(1).toFloat()
        val at = IntOffset((middle - side / 2).roundToInt(), 0); val fit = IntSize(side.roundToInt(), side.roundToInt())
        fun fading(color: Color, alpha: Float, outer: Float, inner: Float) = Brush.horizontalGradient(0f to Color.Transparent, FAINT to color.copy(alpha = 0f), 1f to color.copy(alpha = alpha), startX = outer, endX = inner)
        val lines = listOf(-edge to middle - side * BESIDE, size.width + edge to middle + side * BESIDE).map { (outer, inner) ->
            Triple(minOf(outer, inner), fading(stone.shade, stone.shadeInLine, outer, inner), fading(stone.shine, stone.shineAnywhere, outer, inner))
        }
        val long = middle - side * BESIDE + edge
        onDrawBehind {
            drawImage(shade, dstOffset = at, dstSize = fit, alpha = stone.shadeInGroove, colorFilter = ColorFilter.tint(stone.shade))
            drawImage(light, dstOffset = at, dstSize = fit, alpha = stone.shineAnywhere, colorFilter = ColorFilter.tint(stone.shine))
            for (y in listOf(TOP, FOOT)) for ((x, dim, lit) in lines) {
                val top = (side * y).roundToInt().toFloat()
                drawRect(dim, Offset(x, top), Size(long, thick)); drawRect(lit, Offset(x, top + thick), Size(long, thick))
            }
        }
    })
}

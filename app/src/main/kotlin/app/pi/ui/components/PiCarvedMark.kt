package app.pi.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.pi.R
import app.pi.ui.theme.PiContrast
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiTheme
import kotlin.math.roundToInt

private val MARK = 150.dp
/** Nothing here has a colour of its own: shadow is a darker tone of the page, and light is the catchlight of every card. */
private class Stone(palette: PiPalette, dark: Boolean) {
    val shade = PiContrast.mixOklab(Color.Black, palette.pageBg, if (dark) 0.22f else 0.34f)
    val shine = if (dark) PiContrast.mixOklab(Color.White, palette.text, 0.22f) else PiContrast.mixOklab(Color.White, palette.pageBg, 0.30f)
    val shadeInGroove = if (dark) 0.62f else 0.46f
    val shineAnywhere = if (dark) 0.26f else 1f
}

/** The brand's pi, cut into the page with light and shadow. */
@Composable
internal fun PiCarvedMark(modifier: Modifier = Modifier) {
    val palette = PiTheme.palette; val dark = PiTheme.isDark
    val stone = remember(palette, dark) { Stone(palette, dark) }
    val shade = ImageBitmap.imageResource(R.drawable.pi_groove_shade); val light = ImageBitmap.imageResource(R.drawable.pi_groove_light)
    Box(modifier.fillMaxWidth().height(MARK).testTag("carved-pi").drawWithCache {
        val side = size.height; val middle = size.width / 2
        val at = IntOffset((middle - side / 2).roundToInt(), 0); val fit = IntSize(side.roundToInt(), side.roundToInt())
        onDrawBehind {
            drawImage(shade, dstOffset = at, dstSize = fit, alpha = stone.shadeInGroove, colorFilter = ColorFilter.tint(stone.shade))
            drawImage(light, dstOffset = at, dstSize = fit, alpha = stone.shineAnywhere, colorFilter = ColorFilter.tint(stone.shine))
        }
    })
}

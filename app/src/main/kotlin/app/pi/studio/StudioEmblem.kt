package app.pi.studio

import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import app.pi.R
import app.pi.studio.icon.AppIcons
import app.pi.ui.components.PiOctoIcon
import kotlin.math.roundToInt

/** Which app icon the owner has chosen ([AppIcons.SETTING]). */
internal val LocalAppIcon = staticCompositionLocalOf { AppIcons.PI }

/** An app icon inside the app: the one he chose, or [which]. */
@Composable
internal fun AppEmblem(size: Dp, description: String?, modifier: Modifier = Modifier, which: String = LocalAppIcon.current) {
    val named = if (description == null) modifier else modifier.semantics { contentDescription = description }
    if (which == AppIcons.OCTO) PiOctoIcon(size, named)
    else Image(piEmblemPainter(), contentDescription = null, contentScale = ContentScale.Crop, modifier = named.size(size).clip(RoundedCornerShape(size * CORNER)))
}
private const val CORNER = 0.257f

/** The launcher's central 72 units of Pi's own icon. */
@Composable
private fun piEmblemPainter(): Painter {
    val context = LocalContext.current
    return remember(context) {
        val artwork = context.getDrawable(R.mipmap.ic_launcher)!!.mutate() as AdaptiveIconDrawable
        object : Painter() {
            override val intrinsicSize = Size(72f, 72f)
            override fun DrawScope.onDraw() {
                val width = size.width.roundToInt()
                val height = size.height.roundToInt()
                val dx = width / 4
                val dy = height / 4
                artwork.background.setBounds(-dx, -dy, width + dx, height + dy)
                artwork.foreground.setBounds(-dx, -dy, width + dx, height + dy)
                drawIntoCanvas { canvas ->
                    artwork.background.draw(canvas.nativeCanvas)
                    artwork.foreground.draw(canvas.nativeCanvas)
                }
            }
        }
    }
}

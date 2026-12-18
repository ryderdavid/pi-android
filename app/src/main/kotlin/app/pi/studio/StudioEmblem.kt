package app.pi.studio

import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import app.pi.R
import kotlin.math.roundToInt

/** Draw the launcher's central 72 units with the existing ceramic card's clip. */
@Composable
internal fun studioEmblemPainter(): Painter {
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

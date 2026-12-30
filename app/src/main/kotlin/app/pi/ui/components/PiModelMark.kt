package app.pi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** The two sizes of a [PiModelMark]: the plate, the logo on it, and the disc at its corner with its glyph and the gap around it. */
enum class PiModelMarkSize(internal val plate: Dp, internal val shape: Shape, internal val logo: PiIconSize, internal val disc: Dp, internal val glyph: Dp, internal val gap: Dp) {
    Tile(44.dp, PiShapes.cardInner, PiIconSize.Hero, 20.dp, 13.dp, 2.5.dp),
    Row(PiSpacing.glyphBox, PiShapes.cardInner, PiIconSize.Control, 15.dp, 10.dp, 2.dp),
}

/**
 * Who made a model, and at the lower right who serves it (openspec pinned-model-tiles D4). Both are names for
 * [PiProviderIcons]. Every logo has the same plate and is evened out by [PiLogoFits], so all marks have one size. The disc
 * takes no room: a mark is as large with it as without. It stands in a ring of [surface], the colour below.
 */
@Composable
fun PiModelMark(maker: String?, service: String?, surface: Color, size: PiModelMarkSize, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val ink = PiTheme.palette.text
    val plate = MaterialTheme.colorScheme.surfaceContainerHighest
    val fit = PiLogoFits[PiProviderIcons.drawableOf(maker)]
    Box(modifier.size(size.plate).semantics { contentDescription?.let { this.contentDescription = it } }, contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().background(plate, size.shape))
        PiIcon(
            PiProviderIcons.of(maker), size = size.logo, tint = ink,
            modifier = if (fit == null) Modifier else Modifier.graphicsLayer {
                scaleX = fit.scale
                scaleY = fit.scale
                translationX = fit.x * fit.scale * this.size.width
                translationY = fit.y * fit.scale * this.size.height
            },
        )
        if (service != null) {
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = size.disc * 0.42f + size.gap, y = size.disc * 0.24f + size.gap)
                    .size(size.disc + size.gap * 2).background(surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(size.disc).background(plate, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(PiProviderIcons.of(service), contentDescription = null, tint = ink, modifier = Modifier.size(size.glyph))
                }
            }
        }
    }
}

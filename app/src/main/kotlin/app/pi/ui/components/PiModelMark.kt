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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiTheme

/** The two sizes of a [PiModelMark]: the logo, the disc at its corner with its glyph, and the gap around the disc. */
enum class PiModelMarkSize(internal val logo: PiIconSize, internal val disc: Dp, internal val glyph: Dp, internal val gap: Dp) {
    Tile(PiIconSize.Mark, 22.dp, 14.dp, 2.5.dp),
    Row(PiIconSize.Row, 16.dp, 10.dp, 2.dp),
}

/**
 * Who made a model, and at the lower right who serves it (openspec pinned-model-tiles D4). Both are names for
 * [PiProviderIcons]. The disc stands in a ring of [surface], the colour below, so the two never run into each other.
 */
@Composable
fun PiModelMark(maker: String?, service: String?, surface: Color, size: PiModelMarkSize, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val ink = PiTheme.palette.text
    Box(modifier.size(size.logo.glyph).semantics { contentDescription?.let { this.contentDescription = it } }) {
        PiIcon(PiProviderIcons.of(maker), size = size.logo, tint = ink)
        if (service != null) {
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = size.disc * 0.68f + size.gap, y = size.disc * 0.34f + size.gap)
                    .size(size.disc + size.gap * 2).background(surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(size.disc).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(PiProviderIcons.of(service), contentDescription = null, tint = ink, modifier = Modifier.size(size.glyph))
                }
            }
        }
    }
}

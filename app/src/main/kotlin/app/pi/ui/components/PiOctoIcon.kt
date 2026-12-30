package app.pi.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiTheme

/** The owner's octopus, in the 108 units of an app icon. `tools/octo-icon.py` reads it from here. */
internal const val OCTO_OUTLINE = "M54 28 C44 28 36 35 36 44C36 50 39 54 43 57.5C43 62 41 65 37.5 64C33 63 34 53 26 58C24.8 59 25 60 26.6 59.5C32 57.5 29 71 40 68.5C38 74 41 72 43 69.5C43 76 34 76 35.5 78C36.5 79.5 46 78 48 68.5C50 66 47 77 50 74.5C53 72 52 68 54 68C56 68 55 72 58 74.5C61 77 58 66 60 68.5C62 78 71.5 79.5 72.5 78C74 76 65 76 65 69.5C67 72 70 74 68 68.5C79 71 76 57.5 81.4 59.5C83 60 83.2 59 82 58C74 53 75 63 70.5 64C67 65 65 62 65 57.5C69 54 72 50 72 44C72 35 64 28 54 28ZM41 44a3 3 0 1 0 6 0a3 3 0 1 0 -6 0ZM61 44a3 3 0 1 0 6 0a3 3 0 1 0 -6 0ZM49.35 52a4.65 4.65 0 1 0 9.3 0a4.65 4.65 0 1 0 -9.3 0ZM51.95 52a2.05 2.05 0 1 0 4.1 0a2.05 2.05 0 1 0 -4.1 0Z"

/** What a launcher shows of the 108 units. */
private const val FROM = 18f
private const val SEEN = 72f
private const val TOP = 28f
private const val FOOT = 78f
private const val RIM = 1.3f
/** The corner of the icon inside the app. A launcher cuts it as it likes. */
private const val CORNER = 0.257f

private object OctoShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Generic(octopus(size.width / SEEN))
}
private fun octopus(scale: Float): Path = PathParser().parsePathString(OCTO_OUTLINE).toPath().apply {
    fillType = PathFillType.EvenOdd
    transform(Matrix().apply { scale(scale, scale); translate(-FROM, -FROM) })
}

/** One shadow of the octopus: in units of the icon, so that it is the same at every size. */
private class Fall(val color: Color, val strength: Float, val blur: Float, val drop: Float)

/**
 * The app icon "Octo-Agents" in the colours of the theme (openspec app-icon-in-theme): by day a light octopus on the accent colour, at night
 * one in the accent colour that glows on the dark button. Surface, rim and glow are those of the app's buttons.
 */
@Composable
internal fun PiOctoIcon(size: Dp, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette; val dark = PiTheme.isDark; val accent = palette.accent
    val button = remember(palette) { lerp(palette.cardBg, palette.text, 0.09f) }
    val paper = remember(palette) { lerp(Color.White, palette.pageBg, 0.30f) }
    val falls = remember(palette, dark) {
        if (dark) listOf(Fall(accent, 0.44f, 4.6f, 2.6f), Fall(Color.Black, 0.42f, 1.1f, 1.3f))
        else listOf(Fall(lerp(accent, Color.Black, 0.5f), 0.36f, 2.6f, 3.2f), Fall(lerp(accent, Color.Black, 0.6f), 0.42f, 0.7f, 0.9f))
    }
    Box(modifier.size(size).clip(RoundedCornerShape(size * CORNER)).drawWithCache {
        val ground = if (dark) Brush.verticalGradient(listOf(lerp(button, palette.text, 0.07f), button)) else piAccentFill(accent)
        val edge = if (dark) Brush.verticalGradient(listOf(palette.text.copy(alpha = 0.20f), Color.Black.copy(alpha = 0.30f))) else piAccentRim(accent)
        val line = 0.9f * this.size.width / SEEN
        onDrawBehind {
            drawRect(ground)
            drawRoundRect(edge, Offset(line / 2, line / 2), Size(this.size.width - line, this.size.height - line), CornerRadius(this.size.width * CORNER - line / 2), style = Stroke(line))
        }
    }) {
        // Skia blurs a radius with 0.577 of it as the deviation.
        fun Modifier.fall(f: Fall) = dropShadow(OctoShape, Shadow(radius = size * (f.blur / SEEN / 0.577f), color = f.color.copy(alpha = f.strength), offset = DpOffset(0.dp, size * (f.drop / SEEN))))
        Box(Modifier.fillMaxSize().fall(falls[0]).fall(falls[1]).drawWithCache {
            val scale = this.size.width / SEEN; val shape = octopus(scale); val top = (TOP - FROM) * scale; val foot = (FOOT - FROM) * scale
            val fill = if (dark) piAccentFill(accent, top, foot) else Brush.verticalGradient(listOf(lerp(paper, Color.White, 0.4f), paper), startY = top, endY = foot)
            val rim = if (dark) piAccentRim(accent, top, foot) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.9f), lerp(accent, Color.Black, 0.34f).copy(alpha = 0.16f)), startY = top, endY = foot)
            onDrawBehind { drawPath(shape, fill); clipPath(shape) { drawPath(shape, rim, style = Stroke(RIM * scale)) } }
        })
    }
}

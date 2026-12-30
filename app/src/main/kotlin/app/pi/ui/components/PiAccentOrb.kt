package app.pi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/**
 * The glossy filled circle of the composer's send button: a top-lit vertical gradient and a lit rim. Every round primary action uses this one surface.
 */
fun Modifier.piAccentOrb(color: Color): Modifier = piAccentSurface(color, CircleShape)

/** The tinted shadow of a large button in a form. Round buttons beside a message box have none (openspec composer-without-glow). */
internal fun Modifier.piAccentGlow(color: Color, isDark: Boolean, shape: Shape): Modifier = this.dropShadow(
    shape = shape,
    shadow = Shadow(radius = if (isDark) 10.dp else 9.dp, color = color.copy(alpha = if (isDark) 0.44f else 0.30f), offset = DpOffset(0.dp, 3.dp)),
)

internal fun Modifier.piAccentSurface(color: Color, shape: Shape): Modifier = this
    .clip(shape)
    .background(piAccentFill(color))
    .border(0.9.dp, piAccentRim(color), shape)

/** The light on an accent surface, from [top] to [bottom]. */
internal fun piAccentFill(color: Color, top: Float = 0f, bottom: Float = Float.POSITIVE_INFINITY): Brush = Brush.verticalGradient(
    0.00f to lerp(color, Color.White, 0.18f),
    0.48f to color,
    1.00f to lerp(color, Color.Black, 0.16f),
    startY = top, endY = bottom,
)

/** The light on its edge. */
internal fun piAccentRim(color: Color, top: Float = 0f, bottom: Float = Float.POSITIVE_INFINITY): Brush = Brush.verticalGradient(
    0.00f to lerp(color, Color.White, 0.42f).copy(alpha = 0.78f),
    0.55f to color.copy(alpha = 0.25f),
    1.00f to lerp(color, Color.Black, 0.34f).copy(alpha = 0.65f),
    startY = top, endY = bottom,
)

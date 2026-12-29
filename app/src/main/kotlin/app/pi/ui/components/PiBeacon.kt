package app.pi.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The mark of something that is running: a dot in a circle that breathes with [pulse] (0..1, null when
 * animations are off).
 *
 * Both circles are drawn around the centre of one box. As two centred boxes they were each rounded to
 * whole pixels, which put them up to a pixel apart (openspec bare-working-line). The pulse is read while
 * drawing, so it never causes a layout.
 */
@Composable
internal fun PiBeacon(tone: Color, pulse: State<Float>?, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Spacer(
        modifier.size(size).drawBehind {
            val phase = pulse?.value
            val breath = phase ?: 0.5f
            drawCircle(tone, radius = HALO.toPx() / 2 * (0.72f + breath * 0.36f), alpha = 0.32f - breath * 0.20f)
            drawCircle(tone, radius = DOT.toPx() / 2, alpha = 0.72f + (phase ?: 0.7f) * 0.28f)
        },
    )
}

private val HALO = 18.dp
private val DOT = 8.dp

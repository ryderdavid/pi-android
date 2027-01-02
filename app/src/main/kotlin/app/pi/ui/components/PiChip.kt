package app.pi.ui.components

import androidx.compose.ui.graphics.compositeOver
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

private val CHIP_SHAPE = RoundedCornerShape(10.dp)

/**
 * Unified tactile filter / selection chip backed by [piSurface].
 *
 * Selected chips lift slightly (`PiDepth.Card`) with a tinted accent border and crisp specular
 * catchlight; unselected chips sit cleanly at `PiDepth.Flat` with press micro-scale and tick haptic.
 */
@Composable
fun PiChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    glyph: String? = null,
    leadingIcon: ImageVector? = null,
    /** Such as an arrow for a chip that opens a choice. */
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
    accentColor: Color? = null,
    /** An action in a shaded line, such as Redraw under a graphic: no outline, no shadow, a little larger. */
    plain: Boolean = false,
    /** Something waits for the owner: as large as [plain], with an outline, bold words and the icon in the accent. */
    waits: Boolean = false,
) {
    val large = plain || waits
    val palette = PiTheme.palette
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val tone = accentColor ?: palette.accent

    val bg by animateColorAsState(
        targetValue = if (selected) {
            // Opaque: a list may pass behind it.
            tone.copy(alpha = if (PiTheme.isDark) 0.18f else 0.13f).compositeOver(if (waits) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = PiMotion.tweenQuick(),
        label = "pi-chip-bg",
    )
    val border by animateColorAsState(
        targetValue = if (selected) {
            tone.copy(alpha = 0.56f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
        },
        animationSpec = PiMotion.tweenQuick(),
        label = "pi-chip-border",
    )
    val fg = if (selected) tone else MaterialTheme.colorScheme.onSurface.copy(alpha = if (waits) 1f else 0.84f)

    Row(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .piPressScale(interaction, pressedScale = PiMotion.pressScale, enabled = enabled)
            .height(if (large) 34.dp else 32.dp)
            .piSurface(
                depth = if (selected && enabled && !large) PiDepth.Card else PiDepth.Flat,
                shape = if (large) CircleShape else CHIP_SHAPE,
                containerColor = bg,
                borderColor = if (plain || waits && selected) Color.Transparent else border,
                borderWidth = if (selected) 1.dp else PiSpacing.hairlineThin,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
            ) {
                PiTactile.tick(view)
                onClick()
            }
            .padding(start = if (waits) 12.dp else 11.dp, end = if (waits && trailingIcon != null) 10.dp else if (large) 14.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 7.dp else 5.dp, Alignment.CenterHorizontally),
    ) {
        if (leadingIcon != null) {
            PiIcon(leadingIcon, if (waits) Modifier.size(PiSpacing.controlGlyph) else Modifier, size = PiIconSize.Inline, tint = if (waits) tone else fg, contentDescription = null)
        }
        if (!glyph.isNullOrEmpty()) {
            Text(
                text = glyph,
                style = PiTheme.text.monoSmall,
                color = fg,
                maxLines = 1,
            )
        }
        Text(
            text = text,
            style = (if (large) PiType.body else PiTheme.text.meta).copy(
                fontWeight = if (selected || waits) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingIcon != null) PiIcon(trailingIcon, if (waits) Modifier.size(PiSpacing.controlGlyph) else Modifier, size = PiIconSize.Inline, tint = fg, contentDescription = null)
    }
}

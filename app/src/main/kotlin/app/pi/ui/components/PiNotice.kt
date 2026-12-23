package app.pi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pi.protocol.Notice
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiTheme

/**
 * The one in-app notice (openspec shared-notice-surface): the chat header pills' surface with the
 * tone's colour on its icon, edge and action. Callers own placement, timing and gestures.
 *
 * @param gestures applied inside the clipped surface, so a ripple keeps the notice's shape.
 */
@Composable
fun PiNoticeBar(
    tone: Notice.Tone,
    modifier: Modifier = Modifier,
    gestures: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    message: @Composable (Modifier) -> Unit,
) {
    val palette = PiTheme.palette
    val container = when (tone) {
        Notice.Tone.Info -> MaterialTheme.colorScheme.surfaceContainerHigh
        Notice.Tone.Warning -> palette.infoBg
        Notice.Tone.Error -> palette.toolErrorBg
    }
    val accent = when (tone) {
        Notice.Tone.Info -> palette.accent
        Notice.Tone.Warning -> palette.warning
        Notice.Tone.Error -> palette.error
    }
    val icon = when (tone) {
        Notice.Tone.Info -> PiIcons.Info
        Notice.Tone.Warning -> PiIcons.Warning
        Notice.Tone.Error -> PiIcons.Close
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .piFloatingCapsule(
                shape = PiShapes.snackbar,
                lifted = true,
                containerColor = container,
                borderColor = accent.copy(alpha = 0.28f),
            )
            .then(gestures)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PiIconTile(icon = icon, size = 22.dp, iconSize = 14.dp, tone = accent, shape = CircleShape)
        message(Modifier.weight(1f))
        if (actionLabel != null) {
            Text(
                text = actionLabel,
                modifier = Modifier
                    .piInteractiveSurface(
                        // Flat: a drop shadow shows through the translucent tint and muddies it.
                        depth = PiDepth.Flat,
                        shape = RoundedCornerShape(8.dp),
                        containerColor = accent.copy(alpha = 0.16f),
                        borderColor = accent.copy(alpha = 0.40f),
                        role = Role.Button,
                        pressedScale = PiMotion.pressScale,
                        haptic = PiHaptic.Tick,
                        onClick = onAction,
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
            )
        }
    }
}

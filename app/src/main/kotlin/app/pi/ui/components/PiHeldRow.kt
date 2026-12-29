package app.pi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import app.pi.ui.theme.PiSpacing

/** One thing that can be done with what the owner holds: icon and words, on a floating surface. */
@Composable
fun PiHeldRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().piClickable(role = Role.Button, haptic = PiHaptic.Tick, onClick = onClick).heightIn(min = PiSpacing.tapTarget).padding(horizontal = PiSpacing.unit),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
    ) {
        PiIcon(icon, size = PiIconSize.Control, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
    }
}

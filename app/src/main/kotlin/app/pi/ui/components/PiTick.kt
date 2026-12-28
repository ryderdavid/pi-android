package app.pi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn

private val SHAPE = RoundedCornerShape(6.dp)

/** A box to tick, with a 48 dp target around it. [label] says what is picked. */
@Composable
fun PiTick(checked: Boolean, label: String, onToggle: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val palette = PiTheme.palette
    val view = LocalView.current
    Box(
        modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox) { PiTactile.tick(view); onToggle() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(20.dp).then(if (checked) Modifier.background(palette.accent, SHAPE) else Modifier.border(1.5.dp, palette.dim, SHAPE)),
            contentAlignment = Alignment.Center,
        ) { if (checked) PiIcon(PiIcons.Check, size = PiIconSize.Inline, tint = palette.contrastOn(palette.accent), contentDescription = null) }
    }
}

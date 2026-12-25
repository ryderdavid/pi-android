package app.pi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn

/**
 * A problem or fine, or not said yet: null. A second tap on a mark takes it back. [label] names what is judged,
 * because a screen reader reaches each mark on its own.
 */
@Composable
fun PiVerdictToggle(works: Boolean?, onChange: (Boolean?) -> Unit, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val palette = PiTheme.palette
    val view = LocalView.current
    @Composable
    fun mark(icon: ImageVector, value: Boolean, fill: Color, text: String) {
        val on = works == value
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .selectable(selected = on, enabled = enabled, role = Role.RadioButton) { PiTactile.tick(view); onChange(if (on) null else value) }
                .semantics { contentDescription = text },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(34.dp).clip(CircleShape)
                    .then(if (on) Modifier.background(fill) else Modifier.border(PiSpacing.hairline, MaterialTheme.colorScheme.outlineVariant, CircleShape)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = if (on) palette.contrastOn(fill) else palette.muted, modifier = Modifier.size(18.dp)) }
        }
    }
    Row(modifier.selectableGroup()) {
        mark(PiIcons.Close, false, palette.warning, tr("$label：有问题", "$label: problem"))
        mark(PiIcons.Check, true, palette.accent, tr("$label：正常", "$label: works"))
    }
}

package app.pi.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiTheme

/**
 * The round blue "new session" action: the send button's own surface ([piAccentOrb]), a 42 dp
 * circle. Shared by the chat header and the Sessions drawer dock so the two are the same control.
 */
@Composable
fun PiNewSessionOrb(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(42.dp)
            .piPressScale(interaction, pressedScale = PiMotion.pressScale)
            .piAccentOrb(PiTheme.palette.accent, PiTheme.isDark)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PiIcon(icon = PiIcons.Add, size = PiIconSize.Control, tint = MaterialTheme.colorScheme.onPrimary, contentDescription = tr("新建会话", "New session"))
    }
}

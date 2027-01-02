package app.pi.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiTheme

/** Which version of something he sees: the history icon with its number, in the accent colour while there is a newer one. [modifier] brings its ground. */
@Composable
fun PiVersionBadge(number: Int, behind: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 32.dp, side: Dp = 10.dp, /** On a card, where it has no glass: a thin line around it, and a bolder number. */ onCard: Boolean = false) {
    val ink = if (behind) PiTheme.palette.accent else PiTheme.palette.text
    Row(
        modifier.clip(CircleShape).then(if (onCard) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape) else Modifier).clickable(role = Role.Button, onClick = onClick).heightIn(min = height).padding(horizontal = side).semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PiIcon(PiIcons.History, size = PiIconSize.Inline, tint = ink)
        Text("$number", style = if (onCard) PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold) else PiType.chipLabel, color = ink)
    }
}

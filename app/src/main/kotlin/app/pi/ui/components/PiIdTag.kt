package app.pi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiTheme

/** The id of an issue. [busy]: someone is working on it. [done]: it is closed. [description] is what a screen reader says. */
@Composable
internal fun PiIdTag(id: String, modifier: Modifier = Modifier, busy: Boolean = false, done: Boolean = false, description: String = id) {
    val palette = PiTheme.palette
    Row(
        modifier.clip(RoundedCornerShape(6.dp))
            .background(if (busy) palette.selectedBg else palette.userMessageBg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (done) PiIcon(PiIcons.Check, Modifier.size(11.dp), tint = palette.muted)
        Text(id, style = PiType.monoSmall, color = if (busy) palette.accent else palette.muted, maxLines = 1, softWrap = false)
    }
}

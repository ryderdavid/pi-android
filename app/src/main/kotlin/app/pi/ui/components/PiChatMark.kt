package app.pi.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** Something that happened by itself, between the messages of a chat: a scheduled look, the end of a job. */
@Composable
internal fun PiChatMark(text: String, modifier: Modifier = Modifier, onClickLabel: String? = null, onClick: (() -> Unit)? = null) = Text(
    text,
    modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.piClickable(role = Role.Button, onClickLabel = onClickLabel, haptic = PiHaptic.Tick, onClick = onClick)).padding(vertical = PiSpacing.small),
    style = PiType.caption, color = PiTheme.palette.muted, textAlign = TextAlign.Center,
)

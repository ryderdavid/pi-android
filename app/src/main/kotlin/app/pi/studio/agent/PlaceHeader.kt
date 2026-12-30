package app.pi.studio.agent

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.pi.i18n.tr
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** The top of a place: the way back if there is one, what this is, and one thing to do. */
@Composable
internal fun PlaceHeader(title: String, line: String?, onBack: (() -> Unit)? = null, /** The [line] says that something did not work, and why. */ warns: Boolean = false, action: (@Composable () -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = PiSpacing.topBarHeight).padding(horizontal = PiSpacing.pageHorizontal), verticalAlignment = Alignment.CenterVertically,
) {
    if (onBack != null) RoundButton(PiIcons.ArrowBack, tr("返回", "Back"), onClick = onBack)
    Column(Modifier.weight(1f).padding(start = if (onBack != null) PiSpacing.cardPadding else PiSpacing.small, end = PiSpacing.cardPadding)) {
        Text(title, Modifier.semantics { heading() }, style = PiType.screenTitle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (line != null) Text(line, Modifier.testTag("place-line"), style = PiType.caption, color = if (warns) PiTheme.palette.warning else PiTheme.palette.muted, maxLines = if (warns) 2 else 1, overflow = TextOverflow.Ellipsis)
    }
    if (action != null) action() else Spacer(Modifier.size(PiSpacing.tapTarget))
}

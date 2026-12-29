package app.pi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn

/** The check on the one that is in use. */
@Composable
fun PiCheckDisc(modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    Box(modifier.size(PiIconSize.Row.box).background(palette.accent, CircleShape), contentAlignment = Alignment.Center) {
        PiIcon(PiIcons.Check, size = PiIconSize.Inline, tint = palette.contrastOn(palette.accent))
    }
}

package app.pi.studio

import androidx.compose.runtime.Composable
import app.pi.ui.PiRoot

/** Chat and Code are the same Pi session on different Mac Studio workspaces, so the shell is PiRoot. */
@Composable
internal fun StudioRoot() {
    PiRoot()
}

package app.pi.studio.agent

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs

/** The assistant's part above the app's bar, as `PiRoot` shows it. Coding is not there. */
@Composable
internal fun InTabs() = AppTabFrame(AppTabs.place, { if (it == AppTabs.place) AppTabs.begin() else AppTabs.place = it }) { AgentScreen(PaddingValues(), covered = false) }

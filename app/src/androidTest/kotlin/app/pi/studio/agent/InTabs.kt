package app.pi.studio.agent

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.ui.navigation.LocalTabBar
import androidx.compose.runtime.Composable
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs

/** The assistant's part above the app's bar, as `PiRoot` shows it. Coding is not there. */
@Composable
internal fun InTabs() = AppTabFrame(AppTabs.place, { if (it == AppTabs.place) AppTabs.begin() else AppTabs.place = it }) { AgentScreen(belowPage(), covered = false) }

/** What `PiRoot` tells a page of the system's own bar: nothing while the tabs stand on it, its height while they stand at the side. */
@Composable
internal fun belowPage(top: Dp = 0.dp) = PaddingValues(top = top, bottom = if (LocalTabBar.current) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())

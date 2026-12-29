package app.pi.ui.components

import app.pi.ui.theme.PiSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.theme.PiTheme

/** One tab: an [icon], or a [figure] of its own. [dot]: something new is there. */
@Immutable
internal class PiTab(val tag: String, val label: String, val icon: ImageVector? = null, val dot: Boolean = false, val figure: (@Composable () -> Unit)? = null)

private val MARK_WIDTH = 60.dp
private val MARK_HEIGHT = 32.dp

/** How tall the bar is without the system's own bar below it. It grows with the text. */
@Composable
internal fun piTabBarHeight(): Dp = 7.dp + MARK_HEIGHT + 2.dp + with(LocalDensity.current) { PiType.label.lineHeight.toDp() } + 5.dp

/** The tabs at the bottom of one part of the app (openspec assistant-team D6). It reaches to the edge of the screen. */
@Composable
internal fun PiTabBar(tabs: List<PiTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme
    val view = LocalView.current
    Column(modifier.fillMaxWidth().background(scheme.surfaceContainer).testTag("pi-tab-bar")) {
        PiDivider()
        Row(Modifier.windowInsetsPadding(WindowInsets.navigationBars).fillMaxWidth().height(piTabBarHeight() - 1.dp).selectableGroup()) {
            tabs.forEachIndexed { index, tab ->
                val on = index == selected
                val news = tr("有新内容", "Something new")
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(on, role = Role.Tab) { if (!on) PiTactile.click(view); onSelect(index) }
                        .semantics { if (tab.dot) stateDescription = news }.padding(top = PiSpacing.gutter).testTag("tab:" + tab.tag),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PiSpacing.tiny),
                ) {
                    Box(Modifier.size(MARK_WIDTH, MARK_HEIGHT).clip(CircleShape).background(if (on) palette.accent.copy(alpha = if (PiTheme.isDark) 0.22f else 0.14f) else scheme.surfaceContainer), contentAlignment = Alignment.Center) {
                        tab.figure?.invoke()
                        tab.icon?.let { PiIcon(it, size = PiIconSize.Tile, tint = if (on) palette.accent else palette.muted) }
                        if (tab.dot) Box(Modifier.align(Alignment.TopCenter).offset(x = 15.dp, y = 5.dp).size(8.dp).clip(CircleShape).background(palette.accent).testTag("tab-dot:" + tab.tag))
                    }
                    Text(tab.label, style = PiType.label.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium), color = if (on) palette.accent else palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

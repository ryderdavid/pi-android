package app.pi.ui.components

import app.pi.ui.theme.PiSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.pi.ui.theme.PiPaneDivider
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import app.pi.ui.theme.PiPaneLine
import app.pi.i18n.tr
import app.pi.ui.theme.PiTheme

/** One tab: an [icon], or a [figure] of its own. [dot]: something new is there. */
@Immutable
internal class PiTab(val tag: String, val label: String, val icon: ImageVector? = null, val dot: Boolean = false, val figure: (@Composable () -> Unit)? = null,
    val menuLabel: String? = null, val menu: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
)

private val MARK_WIDTH = 60.dp
private val MARK_HEIGHT = 32.dp

/** How tall the bar is without the system's own bar below it. It grows with the text. */
@Composable
internal fun piTabBarHeight(): Dp = 7.dp + MARK_HEIGHT + 2.dp + with(LocalDensity.current) { PiType.label.lineHeight.toDp() } + 5.dp

/** On a wide window the tabs stand no further apart than on the folded phone, in the middle (openspec add-research-tab D9). */
private val BAR_WIDEST = 445.dp

/** How wide the tabs are when they stand at the side. */
internal val PiTabRailWidth = 80.dp
private val RAIL_TAB = 58.dp

/** The tabs at the bottom of one part of the app (openspec assistant-team D6). It reaches to the edge of the screen. */
@Composable
internal fun PiTabBar(tabs: List<PiTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).testTag("pi-tab-bar"), horizontalAlignment = Alignment.CenterHorizontally) {
        PiDivider()
        Row(Modifier.windowInsetsPadding(WindowInsets.navigationBars).widthIn(max = BAR_WIDEST).fillMaxWidth().height(piTabBarHeight() - 1.dp).selectableGroup()) {
            tabs.forEachIndexed { index, tab -> TabOf(tab, index == selected, { onSelect(index) }, Modifier.weight(1f).fillMaxHeight(), PiSpacing.gutter) }
        }
    }
}

/** How far below the phone's clock the side of the tabs has come out of the page. */
private val RAIL_FADE = 40.dp

/** The same tabs at the left of an unfolded phone. Their ground and its edge end below the status bar, so that nothing cuts through its text. */
@Composable
internal fun PiTabRail(tabs: List<PiTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val clock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val ground = MaterialTheme.colorScheme.surfaceContainer
    Box(modifier.width(PiTabRailWidth).fillMaxHeight().background(MaterialTheme.colorScheme.background).testTag("pi-tab-rail")) {
        Column(Modifier.fillMaxSize().padding(top = clock)) {
            PiEdgeScrim(isTop = false, color = ground, modifier = Modifier.fillMaxWidth().height(RAIL_FADE))
            Box(Modifier.fillMaxWidth().weight(1f).background(ground))
        }
        Column(Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = clock)) {
            PiEdgeScrim(isTop = false, color = PiPaneLine, modifier = Modifier.width(PiSpacing.hairlineThin).height(RAIL_FADE))
            Box(Modifier.weight(1f)) { PiPaneDivider() }
        }
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars).only(WindowInsetsSides.Vertical))
                // With large text on a low window there may be more than fits.
                .verticalScroll(rememberScrollState()).padding(vertical = PiSpacing.inline).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.small),
        ) {
            tabs.forEachIndexed { index, tab -> TabOf(tab, index == selected, { onSelect(index) }, Modifier.fillMaxWidth().heightIn(min = RAIL_TAB), PiSpacing.small) }
        }
    }
}

@Composable
private fun TabOf(tab: PiTab, on: Boolean, onSelect: () -> Unit, modifier: Modifier, top: Dp) {
    val palette = PiTheme.palette
    val view = LocalView.current
    val news = tr("有新内容", "Something new")
    val click = { if (!on) PiTactile.click(view); onSelect() }
    val menu = tab.menu
    val open = remember(tab.tag) { mutableStateOf(false) }
    val target = if (menu == null) modifier.selectable(on, role = Role.Tab, onClick = click)
        else modifier.combinedClickable(
            role = Role.Tab, onLongClickLabel = tab.menuLabel,
            onLongClick = { open.value = true }, onClick = click,
        ).semantics { selected = on }
    Column(
        target
            .semantics { if (tab.dot) stateDescription = news }.testTag("tab:" + tab.tag),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PiSpacing.tiny),
    ) {
        if (open.value && menu != null) menu { open.value = false }
        // Keep the popup anchored to the whole tab, not the inset icon.
        Box(Modifier.padding(top = top).size(MARK_WIDTH, MARK_HEIGHT).clip(CircleShape).background(if (on) palette.accent.copy(alpha = if (PiTheme.isDark) 0.22f else 0.14f) else Color.Transparent), contentAlignment = Alignment.Center) {
            tab.figure?.invoke()
            tab.icon?.let { PiIcon(it, size = PiIconSize.Tile, tint = if (on) palette.accent else palette.muted) }
            if (tab.dot) Box(Modifier.align(Alignment.TopCenter).offset(x = 15.dp, y = 5.dp).size(8.dp).clip(CircleShape).background(palette.accent).testTag("tab-dot:" + tab.tag))
        }
        Text(tab.label, style = PiType.label.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium), color = if (on) palette.accent else palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

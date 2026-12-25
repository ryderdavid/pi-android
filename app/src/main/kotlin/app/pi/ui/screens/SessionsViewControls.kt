package app.pi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.PiSeg
import app.pi.ui.PiTopBarIcon
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiNewSessionOrb
import app.pi.ui.components.PiPopover
import app.pi.ui.components.PiSwitchRow
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiTheme

// The Sessions list's own controls in the top bar (openspec sessions-controls-on-top): search, view and +,
// and the line above the list that shows what is filtered out.

/** How the list is shown, and how to change it. Null: the option makes no difference now and is not offered. */
internal class SessionsViewOptions(
    val byProject: Boolean, val onByProject: (Boolean) -> Unit,
    val projectOnly: Boolean, val onProjectOnly: ((Boolean) -> Unit)?, val projectName: String?,
    val namedOnly: Boolean, val onNamedOnly: (Boolean) -> Unit,
    val alphabetical: Boolean, val onAlphabetical: ((Boolean) -> Unit)?,
    val forkTree: Boolean, val onForkTree: ((Boolean) -> Unit)?,
) { val filtered: Boolean get() = projectOnly || namedOnly }

@Composable
internal fun SessionsBarControls(options: SessionsViewOptions, count: String, onSearch: () -> Unit, onNewSession: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.testTag("sessions-search-open")) { PiTopBarIcon(onClick = onSearch, contentDescription = tr("搜索会话", "Search sessions"), icon = PiIcons.Search) }
        val state = if (options.filtered) tr("已筛选", "Filtered") else ""
        Box(Modifier.testTag("sessions-view").semantics { if (state.isNotEmpty()) stateDescription = state }) {
            PiTopBarIcon(onClick = { open = true }, contentDescription = tr("显示方式", "View"), icon = PiIcons.Tune, highlighted = open || options.filtered)
            if (options.filtered) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(7.dp).clip(CircleShape).background(PiTheme.palette.accent))
            if (open) PiPopover(onDismiss = { open = false }, below = 52.dp, alignEnd = true, modifier = Modifier.width(272.dp).testTag("sessions-view-menu")) { ViewMenu(options, count) }
        }
        Spacer(Modifier.width(2.dp))
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { PiNewSessionOrb(onClick = onNewSession, modifier = Modifier.testTag("sessions-new")) }
    }
}

@Composable
private fun ViewMenu(options: SessionsViewOptions, count: String) {
    PiSeg(
        options = listOf(tr("最近", "Recent"), tr("按项目", "By project")), selectedIndex = if (options.byProject) 1 else 0,
        onSelect = { options.onByProject(it == 1) }, modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 4.dp), fillWidth = true,
    )
    options.onProjectOnly?.let { PiSwitchRow(tr("仅当前项目", "This project only"), options.projectName, options.projectOnly, it) }
    PiSwitchRow(tr("仅已命名", "Named only"), null, options.namedOnly, options.onNamedOnly)
    options.onAlphabetical?.let { PiSwitchRow(tr("项目按 A–Z 排序", "Projects A–Z"), null, options.alphabetical, it) }
    options.onForkTree?.let { PiSwitchRow(tr("分支显示为树", "Forks as a tree"), null, options.forkTree, it) }
    // Not while it says that it is loading.
    val counted = if (count.lastOrNull()?.isDigit() == true) tr(count, if (count == "1") "1 session" else "$count sessions") else count
    Text(counted, Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 8.dp), style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"), color = PiTheme.palette.muted, maxLines = 1)
}

/** Above the list while something is filtered out or searched for. [order]: the search's order, tapped to change it. */
@Composable
internal fun SessionsFilterLine(options: SessionsViewOptions, count: String, error: String?, order: String?, onOrder: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PiSettingsMetrics.pageHorizontal).padding(top = 6.dp).heightIn(min = 40.dp).testTag("sessions-filters"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (order != null) Chip(order, null, tr("更改排序", "Change the order"), onOrder)
            if (options.projectOnly) Chip(options.projectName ?: tr("仅当前项目", "This project only"), true, tr("显示全部项目", "Show all projects"), { options.onProjectOnly?.invoke(false) }, Modifier.weight(1f, fill = false))
            if (options.namedOnly) Chip(tr("仅已命名", "Named only"), true, tr("显示全部会话", "Show all sessions"), { options.onNamedOnly(false) })
        }
        Text(error ?: count, style = if (error != null) PiType.caption else PiType.monoSmall.copy(fontFeatureSettings = "tnum"), color = if (error != null) PiTheme.palette.error else PiTheme.palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** [clears]: tapping it takes the filter away. */
@Composable
private fun Chip(text: String, clears: Boolean?, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val on = clears == true
    Row(
        modifier.clip(PiShapes.chip).background(if (on) slimGroupColors().activeContainer else MaterialTheme.colorScheme.surfaceContainerLow)
            .piClickable(onClickLabel = label, onClick = onClick).heightIn(min = 34.dp).padding(start = 13.dp, end = if (on) 10.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text, Modifier.weight(1f, fill = false), style = PiType.chipLabel, color = if (on) palette.accent else palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (on) PiIcon(PiIcons.Close, size = PiIconSize.Inline, tint = palette.accent, contentDescription = null)
    }
}

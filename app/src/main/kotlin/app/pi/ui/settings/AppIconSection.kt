package app.pi.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.AppEmblem
import app.pi.studio.icon.AppIcons
import app.pi.ui.components.PiCardGroup
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

private val ICON = 60.dp

/** Which icon the app has on the home screen (openspec app-icon-in-theme, board `design/boards/made-right` a/icon). */
@Composable
internal fun AppIconSection(chosen: String, onChoose: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(PiSettingsMetrics.groupHeaderGap)) {
    AppearanceSectionHeader(tr("应用图标", "App Icon"))
    PiCardGroup(Modifier.padding(horizontal = PiSettingsMetrics.pageHorizontal).testTag("app-icon")) {
        item(contentPadding = PaddingValues(horizontal = PiSettingsMetrics.rowPaddingHorizontal, vertical = PiSpacing.cardPadding)) {
            Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.tiny)) {
                    Text(tr("主屏幕", "Home Screen"), style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface)
                    val follows = tr("离开应用后，主屏幕会更新。", "The home screen follows when you leave the app.")
                    Text(
                        if (chosen == AppIcons.OCTO) tr("OctoAgents 使用你的主题配色。", "OctoAgents takes the colours of your theme. ") + follows else follows,
                        style = PiTheme.text.meta, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    IconTile(AppIcons.PI, "Pi", tr("始终钴蓝", "Cobalt, always"), chosen, onChoose, Modifier.weight(1f))
                    IconTile(AppIcons.OCTO, "OctoAgents", tr("随主题配色", "In your theme"), chosen, onChoose, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun IconTile(which: String, name: String, look: String, chosen: String, onChoose: (String) -> Unit, modifier: Modifier) {
    val on = which == chosen; val accent = PiTheme.palette.accent
    ChoiceTile(on, { onChoose(which) }, modifier.testTag("app-icon-$which").semantics(mergeDescendants = true) { selected = on }) {
        Box { AppEmblem(ICON, null, which = which) }
        Text(name, Modifier.padding(top = PiSpacing.small), style = PiType.body.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal), color = if (on) accent else MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(look, style = PiTheme.text.meta, color = if (on) accent else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

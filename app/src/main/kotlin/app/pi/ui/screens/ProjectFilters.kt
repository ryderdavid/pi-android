package app.pi.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiChip
import app.pi.ui.settings.PiSettingsMetrics

/** Above the list: everything, or one project (openspec app-tabs D6). */
@Composable
internal fun ProjectFilters(projects: List<SessionGroup>, chosen: String?, onChoose: (String?) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = PiSettingsMetrics.pageHorizontal).padding(top = 8.dp, bottom = 2.dp).testTag("project-filters"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    PiChip(tr("全部", "All"), { onChoose(null) }, Modifier.semantics { selected = chosen == null }.testTag("project-filter:all"), selected = chosen == null)
    for (p in projects) {
        val key = projectKeyOf(p)
        PiChip(p.label, { onChoose(key.takeIf { it != chosen }) }, Modifier.widthIn(max = 180.dp).semantics { selected = chosen == key }.testTag("project-filter:" + p.label), selected = chosen == key)
    }
}

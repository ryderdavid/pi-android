package app.pi.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiComposerField
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.piComposerCrown
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.theme.PiSpacing

/** What was written into the entry field and is not sent yet. It outlives the page. */
internal object SessionsDraft { var text by mutableStateOf("") }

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

/** At the bottom of the list: write, and a new chat begins with it (D7). [onSend] says whether it did. */
@Composable
internal fun SessionsEntry(project: SessionGroup?, projects: List<SessionGroup>, onProject: (SessionGroup) -> Unit, onSend: (String) -> Boolean, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    val hint = tr("开始新的对话", "Start something new")
    PiComposerShell(focused = focused, busy = false, modifier = modifier.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap).testTag("sessions-entry")) {
        Column(Modifier.piComposerCrown(focused = focused)) {
            PiComposerField(SessionsDraft.text, { SessionsDraft.text = it }, hint, Modifier.testTag("sessions-entry-field").semantics { contentDescription = hint }, onFocus = { focused = it }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.composerChipSendGap)) {
                    if (project != null) Box {
                        val says = tr("在 ${project.label} 中开始，点按更改", "Starts in ${project.label}. Tap to change")
                        PiChip(project.label, { choosing = true }, Modifier.widthIn(max = 130.dp).semantics { contentDescription = says }.testTag("sessions-entry-project"), selected = true, enabled = projects.size > 1)
                        PiMenu(choosing, { choosing = false }, projects.map { p ->
                            PiMenuItem(p.label, symbol = if (projectKeyOf(p) == projectKeyOf(project)) "✓" else "") { choosing = false; onProject(p) }
                        }, PiMenuPlacement.Above, alignEnd = true)
                    }
                    PiComposerSendButton(ready = SessionsDraft.text.isNotBlank() && project != null, label = tr("开始新对话", "Start a new chat"), onSend = { if (onSend(SessionsDraft.text.trim())) SessionsDraft.text = "" }, modifier = Modifier.testTag("sessions-entry-send"))
                }
            }
        }
    }
}

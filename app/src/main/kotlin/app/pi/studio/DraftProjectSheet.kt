package app.pi.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.remote.Workspace
import app.pi.ui.components.PiCardGroupMetrics
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSearchField
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.CancellationException

internal fun additionalDraftFolders(folders: List<Workspace>, known: List<String>, query: String): List<String> =
    folders.map { it.id }.filter { isCodeWorkspace(it) && it !in known && projectLabel(it).contains(query.trim(), ignoreCase = true) }
        .distinct().sortedBy { projectLabel(it).lowercase() }

/** No network round trip to show known projects. Only Add folder browses the Mac's allowed roots. */
@Composable
internal fun DraftProjectSheet(
    current: String?,
    known: List<String>,
    load: suspend () -> List<Workspace>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var browsing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var folders by remember { mutableStateOf<List<Workspace>?>(null) }
    var failed by remember { mutableStateOf(false) }
    if (browsing && !failed && folders == null) LaunchedEffect(Unit) {
        try {
            folders = load()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        }
    }
    val palette = PiTheme.palette
    val rows = remember(browsing, known, folders, query) {
        if (browsing) additionalDraftFolders(folders.orEmpty(), known, query) else known
    }
    val add = tr("添加文件夹", "Add folder")
    fun back() {
        browsing = false
        query = ""
        failed = false
        folders = null
    }
    PiSheet(onDismiss = onDismiss) {
        BackHandler(enabled = browsing) { back() }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (browsing) PiIconSquareButton(PiIcons.ChevronLeft, tr("返回", "Back"), { back() }, size = 48.dp)
                Text(if (browsing) add else tr("选择项目", "Choose project"), Modifier.weight(1f),
                    style = PiType.sectionTitle, color = palette.text)
                PiIconSquareButton(PiIcons.Close, tr("关闭", "Close"), onDismiss, size = 48.dp)
            }
            if (browsing && folders != null) {
                PiSearchField(query, { query = it }, tr("搜索文件夹", "Find a folder"), Modifier.fillMaxWidth())
            }
            when {
                browsing && failed -> {
                    Text(tr("无法读取电脑上的文件夹。", "Couldn't load folders from your computer."), style = PiType.body)
                    PiTextAction(tr("重试", "Retry"), { failed = false })
                }
                browsing && folders == null -> PiSpinner(Modifier.align(Alignment.CenterHorizontally))
                rows.isEmpty() -> Text(when {
                    !browsing -> tr("还没有项目。", "No projects yet.")
                    query.isNotBlank() -> tr("没有匹配的文件夹。", "No matching folders.")
                    else -> tr("没有其他可用的文件夹。", "No other folders available.")
                }, style = PiType.body, color = palette.muted)
                else -> LazyColumn(Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(PiCardGroupMetrics.itemGap)) {
                    itemsIndexed(rows, key = { _, id -> id }) { index, id ->
                        val selected = id == current
                        PiCardGroupRow(PiCardGroupPosition.of(index, rows.size),
                            Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            borderColor = if (selected) palette.accent else null,
                            onClick = { onSelect(id) }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PiIcon(PiIcons.Folder, tint = if (selected) palette.accent else palette.muted)
                                Text(projectLabel(id), Modifier.weight(1f), style = PiType.rowTitle,
                                    color = if (selected) palette.accent else palette.text,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (selected) PiIcon(PiIcons.Check, tint = palette.accent)
                            }
                        }
                    }
                }
            }
            if (!browsing) PiCardGroupRow(PiCardGroupPosition.Single, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                onClick = { browsing = true }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PiIcon(PiIcons.CreateNewFolder, tint = palette.accent)
                    Text(add, style = PiType.rowTitle, color = palette.accent)
                }
            }
        }
    }
}

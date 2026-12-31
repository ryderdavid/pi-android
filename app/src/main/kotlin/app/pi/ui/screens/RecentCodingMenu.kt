package app.pi.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.PiLocale
import app.pi.i18n.tr
import app.pi.ui.navigation.tabsStandAtSide
import app.pi.runtime.WorkspaceStore
import app.pi.session.SessionListQuery
import app.pi.session.SessionSummary
import app.pi.studio.StudioProjects
import app.pi.studio.activeStudio
import app.pi.studio.research.ResearchStore
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.*
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal fun recentCodingRows(groups: List<SessionGroup>, research: Boolean): List<FlatSessionRow> =
    flattenRecentSessions(groups.filter { it.available && !(research && it.scratch) })
        .asSequence().filterNot { research && app.pi.studio.isScratchSessionFile(it.summary.file) }
        .take(5).toList()

@Composable
internal fun RecentCodingMenu(session: PiSessionViewModel, inChat: Boolean, dismiss: () -> Unit, onOpened: () -> Unit) {
    val studio = activeStudio()
    val list by session.sessionList.collectAsStateWithLifecycle()
    val filtered = list.query.namedOnly || list.query.query.isNotBlank()
    // A search belongs to the drawer. Do not clear it just to show this shortcut.
    var all by remember(session, studio, filtered) { mutableStateOf<List<SessionSummary>?>(null) }
    var failed by remember(session, studio, filtered) { mutableStateOf(false) }
    LaunchedEffect(session, studio, filtered) {
        if (!filtered) session.ensureSessionList()
        else try {
            val library = session.sessionLibrary
            all = withContext(Dispatchers.IO) { library.list(SessionListQuery(), refresh = false).rows }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    val context = LocalContext.current
    val labels by produceState(emptyMap<String, String>(), context) {
        if (studio == null) value = withContext(Dispatchers.IO) { WorkspaceStore.labels(context) }
    }
    val partition = rememberDrawerPartition(session, if (filtered) all.orEmpty() else list.rows, true, labels)
    val research = ResearchStore.offered
    val rows = remember(partition, research) { recentCodingRows(partition.active, research) }
    val active by remember(session) { session.state.map { it.meta.sessionFile }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = session.state.value.meta.sessionFile)
    val index = studio?.let { StudioProjects.of(it.api.host) }
    val message = when {
        (if (filtered) failed else list.failed) -> tr("读不到会话列表", "Failed to load sessions")
        (if (filtered) all == null else list.loading) -> tr("正在读取会话…", "Loading sessions…")
        else -> tr("还没有编程会话。", "No coding sessions yet.")
    }
    RecentCodingPanel(rows, active?.substringAfterLast('/'), inChat, message, dismiss) { row, current ->
        session.openDrawerSession(row.summary, current, row.group.current, studio, index, onOpened)
    }
}

@Composable
private fun RecentCodingPanel(
    rows: List<FlatSessionRow>, activeFile: String?, inChat: Boolean, empty: String,
    dismiss: () -> Unit, open: (FlatSessionRow, Boolean) -> Unit,
) {
    val palette = PiTheme.palette
    val now = remember { System.currentTimeMillis() }
    PiMenuPanel(dismiss, if (tabsStandAtSide()) PiMenuPlacement.Side else PiMenuPlacement.Above, Modifier.width(PiSpacing.menuMaxWidth).testTag("recent-menu"), alignEnd = true) {
        Text(tr("最近的会话", "Recent sessions"), style = PiType.label.copy(lineHeightStyle = menuLineHeight), color = palette.muted,
            modifier = Modifier.fillMaxWidth().padding(horizontal = PiSpacing.gutter + PiSpacing.cardPadding)
                .padding(top = PiSpacing.inline, bottom = if (rows.isEmpty()) PiSpacing.tiny else PiSpacing.gutter).testTag("heading"))
        if (rows.isEmpty()) Text(empty, style = PiType.body.copy(lineHeightStyle = menuLineHeight), color = palette.text,
            modifier = Modifier.fillMaxWidth().padding(horizontal = PiSpacing.gutter + PiSpacing.cardPadding, vertical = PiSpacing.cardPadding).testTag("empty"))
        rows.forEachIndexed { i, row ->
            val current = row.summary.isCurrent || row.summary.file.name == activeFile
            val selected = current && inChat
            PiMenuRow(PiMenuItem(sessionTitleOf(row.summary), selected = selected, tag = "session-$i",
                aside = slimAgeLabel(now - row.summary.lastActivityAt, PiLocale.isZh),
            ) { if (!selected) open(row, current) }, dismiss, project = row.group.label)
        }
    }
}

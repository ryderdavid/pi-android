package app.pi.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.runtime.WorkspaceChoice
import app.pi.session.SessionSummary
import app.pi.remote.RemoteTailscaleTransport
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.StudioProjects
import app.pi.studio.StudioWorkspaceIndex
import app.pi.ui.PiSessionViewModel
import app.pi.ui.guestProjectsRoot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

// The inputs the Sessions drawer partitions into active and archived folders, shared with
// Settings → Messages so `Manage archived (N)` counts exactly what the drawer's bottom `Archived`
// row counts (openspec sessions-archive-and-chat-pin tasks 2.3 and 3.1).

/** The drawer's current-project folders: the guest workspace and, on Studio, its Mac path. */
internal fun drawerCurrentCwds(workspaceGuestPath: String, workspaceHostPath: String?): List<String> =
    buildList {
        add(WorkspaceChoice.canonicalSessionCwd(workspaceGuestPath))
        workspaceHostPath?.let { add(WorkspaceChoice.canonicalSessionCwd(it)) }
    }.distinct()

/**
 * The drawer's project folders before the archive partition: [buildSessionGroups], then on Studio
 * [withStudioWorkspaces]. [unfiltered] (no search query, Named off) adds the empty current folder
 * and the empty Scratch folder, as the drawer does.
 */
internal fun drawerSessionGroups(
    rows: List<SessionSummary>,
    currentCwds: List<String>,
    workspacesRoot: String,
    labels: Map<String, String>,
    activeFile: String?,
    unfiltered: Boolean,
    projectSort: ProjectGroupSort,
    studioActive: Boolean,
    studioIndex: StudioWorkspaceIndex?,
    currentIsScratch: Boolean,
): List<SessionGroup> {
    val groups = buildSessionGroups(
        rows = rows,
        currentCwds = currentCwds,
        workspacesRoot = workspacesRoot,
        labels = labels,
        activeFile = activeFile,
        withEmptyCurrent = unfiltered,
        studioIndex = if (studioActive) studioIndex else null,
        projectSort = projectSort,
    )
    if (!studioActive) return groups
    return withStudioWorkspaces(
        groups,
        studioIndex,
        projectSort = projectSort,
        withEmptyScratch = unfiltered,
        currentIsScratch = currentIsScratch,
    )
}

/** Drawer keys of [rows] whose guest session path is live and replying on Studio. */
internal fun runningSessionKeysOf(
    rows: List<SessionSummary>,
    liveRunningFiles: Set<String>,
    guestPathOf: (File) -> String?,
): Set<String> {
    if (liveRunningFiles.isEmpty()) return emptySet()
    return rows.mapNotNullTo(HashSet()) { r -> r.file.absolutePath.takeIf { guestPathOf(r.file) in liveRunningFiles } }
}

/** The Mac's workspace index while attached to Studio; null locally or until it was read once. */
@Composable
internal fun rememberStudioWorkspaceIndex(studio: RemoteTailscaleTransport?): StudioWorkspaceIndex? {
    LaunchedEffect(studio) { studio?.api?.let { api -> StudioProjects.read(api.host) { api.workspaces() } } }
    return studio?.let { StudioProjects.of(it.api.host) }
}

/** Guest session paths live and replying on Studio, refreshed when [refreshKey] changes. */
@Composable
internal fun rememberLiveRunningFiles(studio: RemoteTailscaleTransport?, refreshKey: Any?): Set<String> {
    val files by produceState<Set<String>>(emptySet(), studio, refreshKey) {
        value = studio?.let { link ->
            withContext(Dispatchers.IO) {
                runCatching {
                    link.api.liveSessions().orEmpty()
                        .filter { it.running }
                        .mapNotNull { it.sessionFile?.takeIf(String::isNotBlank) }
                        .toSet()
                }.getOrDefault(emptySet())
            }
        }.orEmpty()
    }
    return files
}

private data class ArchiveCountSlice(
    val sessionFile: String?,
    val workspaceGuestPath: String,
    val workspaceHostPath: String?,
)

/**
 * The counts behind the drawer's bottom `Archived` row, computed outside the drawer from the same
 * session list and inputs (Settings → Messages → `Manage archived (N)`). Null while nothing is
 * archived or while the drawer itself would show no row, i.e. during a search.
 *
 * Loads the archive and pin stores and the session list lazily, when the caller is first shown.
 */
@Composable
internal fun rememberArchivedFooterCounts(session: PiSessionViewModel): ArchivedFooterCounts? {
    val list by session.sessionList.collectAsStateWithLifecycle()
    LaunchedEffect(session) { session.ensureSessionList() }
    val partition = rememberDrawerPartition(session, list.rows, list.query.query.isBlank() && !list.query.namedOnly)
    return if (list.query.query.isBlank()) archivedFooterCounts(partition) else null
}

@Composable
internal fun rememberDrawerPartition(
    session: PiSessionViewModel, rows: List<SessionSummary>, unfiltered: Boolean, labels: Map<String, String> = emptyMap(),
): ArchivePartition {
    val context = LocalContext.current
    LaunchedEffect(context) {
        ArchivedSessionsStore.ensureLoaded(context)
        PinnedSessionsStore.ensureLoaded(context)
    }
    val slice by remember(session) {
        session.state.map { ArchiveCountSlice(it.meta.sessionFile, it.workspace.guestPath, it.workspace.hostPath) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = session.state.value.let {
            ArchiveCountSlice(it.meta.sessionFile, it.workspace.guestPath, it.workspace.hostPath)
        },
    )
    val studio = app.pi.studio.activeStudio()
    val studioIndex = rememberStudioWorkspaceIndex(studio)
    val uniqueRows = remember(rows) { rows.distinctBy { it.file.absolutePath } }
    val liveRunningFiles = rememberLiveRunningFiles(studio, uniqueRows.size)
    val activeFile = slice.sessionFile?.substringAfterLast('/')
    val currentCwds = remember(slice.workspaceGuestPath, slice.workspaceHostPath) {
        drawerCurrentCwds(slice.workspaceGuestPath, slice.workspaceHostPath)
    }
    val currentIsScratch = studio?.workspace == SCRATCH_WORKSPACE
    val projectSort = SessionGroupCollapse.projectSort
    val groups = remember(uniqueRows, currentCwds, activeFile, unfiltered, studio, studioIndex, projectSort, currentIsScratch, labels) {
        drawerSessionGroups(
            rows = uniqueRows,
            currentCwds = currentCwds,
            workspacesRoot = session.guestProjectsRoot(),
            labels = labels,
            activeFile = activeFile,
            unfiltered = unfiltered,
            projectSort = projectSort,
            studioActive = studio != null,
            studioIndex = studioIndex,
            currentIsScratch = currentIsScratch,
        )
    }
    val runningKeys = remember(uniqueRows, liveRunningFiles) {
        runningSessionKeysOf(uniqueRows, liveRunningFiles, session::guestSessionPath)
    }
    val pinnedKeys = PinnedSessionsStore.keys
    val archivedProjectCwds = ArchivedSessionsStore.archivedProjectCwds
    val archivedSessionKeys = ArchivedSessionsStore.archivedSessionKeys
    val autoArchiveDays = ArchivedSessionsStore.autoArchiveDays
    val keepNamed = ArchivedSessionsStore.autoArchiveKeepNamed
    return remember(
        groups, pinnedKeys, runningKeys, activeFile, archivedProjectCwds, archivedSessionKeys,
        autoArchiveDays, keepNamed,
    ) {
        partitionArchivedGroups(
            groups,
            SessionArchiveInputs(
                archivedProjectCwds = archivedProjectCwds,
                archivedSessionKeys = archivedSessionKeys,
                pinnedKeys = pinnedKeys.toSet(),
                runningSessionKeys = runningKeys,
                autoArchiveDays = autoArchiveDays,
                keepNamed = keepNamed,
                nowMs = System.currentTimeMillis(),
                activeFile = activeFile,
            ),
        )
    }
}

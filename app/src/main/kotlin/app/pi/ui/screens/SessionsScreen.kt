package app.pi.ui.screens

import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import app.pi.studio.agent.RoundButton
import app.pi.ui.components.PiFloatingPage
import app.pi.ui.startChatWith
import app.pi.ui.components.PiNewSessionOrb
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import app.pi.studio.agent.CodingCard
import app.pi.studio.agent.StudioCoding
import app.pi.studio.attention.AttentionKind
import app.pi.ui.components.PiDockScrim
import app.pi.ui.navigation.ChatListPlace
import app.pi.ui.navigation.LocalChatListPlace
import app.pi.studio.attention.AttentionRules
import app.pi.studio.attention.StudioAttention
import app.pi.studio.builds.StudioBuilds
import app.pi.studio.changes.ChangeNavigation
import app.pi.studio.changes.ChangesState
import app.pi.studio.changes.Watch
import app.pi.studio.chat.openSessionRow
import app.pi.studio.chat.openFreshStudioSession
import app.pi.studio.library.ARCHIVE_UNDO_MS
import app.pi.studio.library.undoSecondsLeft
import app.pi.studio.library.SessionLibrarySync
import app.pi.studio.library.sessionRecordKey
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.PiLocale
import app.pi.i18n.tr
import app.pi.protocol.PiResponses
import app.pi.runtime.WorkspaceChoice
import app.pi.runtime.WorkspaceStore
import app.pi.session.SessionSort
import app.pi.session.SessionSummary
import java.io.File
import app.pi.session.list.displayText
import app.pi.session.list.sessionAgeLabel
import app.pi.ui.NAVIGATE_BUSY_LABEL
import app.pi.ui.PiSeg
import app.pi.ui.PiSessionViewModel
import app.pi.ui.PiTopBar
import app.pi.ui.PiTopBarIcon
import app.pi.ui.guestHome
import app.pi.ui.guestProjectsRoot
import app.pi.ui.chat.RenameSessionDialog
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiCardGroup
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiDialogAction
import app.pi.ui.components.PiDialogActions
import app.pi.ui.components.PiDialogBody
import app.pi.ui.components.PiDialogTitle
import app.pi.ui.components.PiEmptyState
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconTile
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiIllustrationScene
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSheetChromeMetrics
import app.pi.ui.components.PiSkeletonCard
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piPressScale
import app.pi.ui.components.piSurface
import app.pi.ui.components.rememberPiShimmerPhase
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.settings.settingsPageTopInset
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.StateTone
import app.pi.ui.theme.piStagger
import app.pi.ui.tree.SessionTreeView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiTextField

private data class SessionsOverlaySlice(
    val sessionFile: String?,
    val workspaceGuestPath: String,
    val workspaceHostPath: String?,
    val tree: PiResponses.TreePage?,
    val treeError: String?,
    val busy: String?,
    val streaming: Boolean,
)

private fun PiSessionViewModel.UiState.toSessionsOverlaySlice(): SessionsOverlaySlice = SessionsOverlaySlice(
    sessionFile = meta.sessionFile,
    workspaceGuestPath = workspace.guestPath,
    workspaceHostPath = workspace.hostPath,
    tree = tree,
    treeError = treeError,
    busy = busy,
    streaming = streaming,
)

/** 覆盖层里的两个视图，嵌入顶栏分段控件直接切换。 */
enum class SessionsView {
    List,
    Tree, Changes;

    val label: String
        get() = when (this) {
            Changes -> tr("变更", "Changes")
            List -> tr("会话", "Sessions")
            Tree -> tr("会话树", "Tree")
        }
}

/**
 * 旗舰会话与会话树面板：
 *  - 列表页常驻极简陶瓷搜索框（零额外点击直达搜索）+ 柔和筛选胶囊 + 右对齐等宽计数；
 *  - 「最近 / 按项目」两种视图（D8）：最近视图平铺全部活跃会话、按最近活动排序，每行带项目胶囊；
 *  - 紧凑双行会话行（D9，SessionSlimRow.kt）：同一分区共用一张细线分隔的圆角卡片，当前会话用柔和主色釉面，
 *    行首不画竖条；首行标题 + 相对时间，次行项目/状态/归档/分支胶囊 + 条数，尾部 `…`（置顶区为 `×`）；
 *  - 分支模式在卡片内的缩进区绘制柔和圆角折线轨道，不侵占正文排版；
 *  - 严格保留全部防回退不变量：常驻 VM 缓存秒开、0 消息新会话即时置顶、局部进度不抹除缓存、
 *    中文拼音 IME 独立状态、搜索态保持官方相关度平铺排序、多路径 CWD 兼容。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SessionsScreen(
    contentPadding: PaddingValues,
    session: PiSessionViewModel,
    onOpenChat: () -> Unit,
    onBack: () -> Unit,
    initialView: SessionsView = SessionsView.List,
) {
    val page = LocalChatListPlace.current != ChatListPlace.Panel
    val list by session.sessionList.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hostView = LocalView.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // 仅订阅会话列表/会话树所需字段，避免后台流式生成逐 token 触发整张覆盖层重组。
    val sessionSlice by remember(session) {
        session.state.map { it.toSessionsOverlaySlice() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = session.state.value.toSessionsOverlaySlice())
    var treeReselect by remember { mutableStateOf<String?>(null) }

    var confirming by remember { mutableStateOf<SessionSummary?>(null) }
    var actions by remember { mutableStateOf<SessionSummary?>(null) }
    var renaming by remember { mutableStateOf<SessionSummary?>(null) }
    // Archive UI (openspec sessions-archive-and-chat-pin 2.1–2.4).
    var projectSheet by remember { mutableStateOf<SessionGroup?>(null) }
    var archivedSheetOpen by remember { mutableStateOf(false) }
    var archiveUndo by remember { mutableStateOf<ArchiveUndo?>(null) }
    val studio = app.pi.studio.activeStudio()
    // The app belongs to a Mac that is not there yet, or out of reach.
    val waiting = studio == null && remember(studio) { app.pi.studio.StudioSettings(context).remote }
    val changeReturn = remember { ChangeNavigation.returning?.takeIf { it.host == studio?.api?.host } }
    val changes = remember(studio?.api?.host) {
        ChangesState(studio?.api?.host.orEmpty(), changeReturn?.takeIf { ChangeNavigation.returning === it })
    }
    var viewIndex by rememberSaveable { mutableIntStateOf(initialView.ordinal) }
    var menuOpen by remember { mutableStateOf(false) }

    var treeSearchOpen by rememberSaveable { mutableStateOf(false) }
    // The list's search, in place of the top bar (openspec sessions-controls-on-top).
    var searchOpen by rememberSaveable { mutableStateOf(list.query.query.isNotBlank()) }
    var treeShowStamps by rememberSaveable { mutableStateOf(false) }
    var treeJumpCurrentTick by remember { mutableIntStateOf(0) }

    val views = buildList {
        add(SessionsView.List)
        if (studio != null && viewIndex != SessionsView.Tree.ordinal) add(SessionsView.Changes)
        if (studio == null || viewIndex == SessionsView.Tree.ordinal) add(SessionsView.Tree)
    }
    val view = SessionsView.entries.getOrNull(viewIndex)?.takeIf { it in views } ?: SessionsView.List
    LaunchedEffect(initialView) {
        viewIndex = if (changeReturn != null && initialView == SessionsView.List) SessionsView.Changes.ordinal else initialView.ordinal
        ChangeNavigation.returning = null
        ChangeNavigation.leave()
    }
    if (studio != null) changes.Watch(studio.api, view == SessionsView.Changes, context, StudioBuilds.line, StudioBuilds.ready)

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) session.importSession(uri)
    }

    // 读一次、之后秒开：依赖 VM 后台常驻列表与静默刷新。
    LaunchedEffect(Unit) { session.ensureSessionList() }
    androidx.compose.runtime.DisposableEffect(session) {
        onDispose { session.cancelSessionListLoad() }
    }
    LaunchedEffect(view, sessionSlice.sessionFile) {
        if (view == SessionsView.Tree) session.refreshTree()
    }

    val activeFile = sessionSlice.sessionFile?.substringAfterLast('/')
    val zh = PiLocale.isZh

    val uniqueRows = remember(list.rows) { list.rows.distinctBy { it.file.absolutePath } }
    val forkParentNames = remember(uniqueRows, zh) {
        val nameOf = HashMap<String, String>(uniqueRows.size)
        for (r in uniqueRows) nameOf.putIfAbsent(r.file.name, sessionTitleOf(r))
        uniqueRows.associate { r ->
            r.file.absolutePath to r.parentSession
                ?.takeIf { it.isNotBlank() }
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotEmpty() }
                ?.let(nameOf::get)
        }
    }

    val labelsKey = Triple(sessionSlice.workspaceGuestPath, uniqueRows.size, uniqueRows.firstOrNull()?.file?.name)
    val workspaceLabels by produceState(emptyMap<String, String>(), labelsKey) {
        value = withContext(Dispatchers.IO) { WorkspaceStore.labels(context) }
    }
    val workspacesRoot = remember(sessionSlice.workspaceGuestPath) { session.guestProjectsRoot() }
    val activeGuestHome = remember(sessionSlice.workspaceGuestPath) { session.guestHome() }
    val currentCwds = remember(sessionSlice.workspaceGuestPath, sessionSlice.workspaceHostPath) {
        drawerCurrentCwds(sessionSlice.workspaceGuestPath, sessionSlice.workspaceHostPath)
    }
    // Fold and project-sort state live for the app process (openspec sessions-drawer-folder-layout D2/D3).
    val collapsedGroups = SessionGroupCollapse.collapsed
    val pinnedCollapsed = SessionGroupCollapse.pinnedCollapsed
    val scratchExpanded = SessionGroupCollapse.scratchExpanded
    val projectSort = SessionGroupCollapse.projectSort
    LaunchedEffect(context) { PinnedSessionsStore.ensureLoaded(context) }
    val pinnedKeys = PinnedSessionsStore.keys
    val pinnedKeySet = remember(pinnedKeys) { pinnedKeys.toSet() }
    // Studio: every project on the Mac is listed; each group opens in its own workspace.
    // Shared with Settings → Messages so `Manage archived (N)` matches this drawer (SessionArchiveSource.kt).
    val studioIndex = rememberStudioWorkspaceIndex(studio)
    // As a page it is open for long, so it keeps up by itself while it can be seen.
    var pulse by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(10_000); pulse++; if (pulse % 3 == 0) session.ensureSessionList() } } }
    val liveRunningFiles = rememberLiveRunningFiles(studio, uniqueRows.size to pulse)
    // What each chat is on. Composed only while the drawer is open.
    LaunchedEffect(studio) {
        while (true) {
            app.pi.studio.StudioWork.refresh(studio?.api)
            if (studio == null) break
            kotlinx.coroutines.delay(20_000)
        }
    }
    // Running Studio sessions, by drawer key, so auto-archive never hides a reply in flight.
    val runningSessionKeys = remember(uniqueRows, liveRunningFiles) {
        runningSessionKeysOf(uniqueRows, liveRunningFiles, session::guestSessionPath)
    }
    LaunchedEffect(context) { ArchivedSessionsStore.ensureLoaded(context) }
    val archivedProjectCwds = ArchivedSessionsStore.archivedProjectCwds
    val archivedSessionKeys = ArchivedSessionsStore.archivedSessionKeys
    val autoArchiveDays = ArchivedSessionsStore.autoArchiveDays
    val autoArchiveKeepNamed = ArchivedSessionsStore.autoArchiveKeepNamed
    LaunchedEffect(ArchivedSessionsSheetRequest.pending) {
        if (ArchivedSessionsSheetRequest.pending) {
            ArchivedSessionsSheetRequest.pending = false
            viewIndex = SessionsView.List.ordinal
            archivedSheetOpen = true
        }
    }
    val currentIsScratch = studio?.workspace == app.pi.studio.SCRATCH_WORKSPACE
    // The chats of Scratch are Research's where the Mac has it (openspec add-research-tab D5).
    val researchHasThem = app.pi.studio.research.ResearchStore.offered
    val allGroups = remember(uniqueRows, currentCwds, workspaceLabels, activeFile, list.query.query, list.query.namedOnly, studioIndex, projectSort, currentIsScratch, researchHasThem) {
        drawerSessionGroups(
            rows = uniqueRows,
            currentCwds = currentCwds,
            workspacesRoot = workspacesRoot,
            labels = workspaceLabels,
            activeFile = activeFile,
            unfiltered = list.query.query.isBlank() && !list.query.namedOnly,
            projectSort = projectSort,
            studioActive = studio != null,
            studioIndex = studioIndex,
            currentIsScratch = currentIsScratch,
        ).let { groups -> if (researchHasThem) groups.filterNot { it.scratch } else groups }
    }
    // The current project opens unfolded whenever it becomes current (D3); Scratch has its own rule.
    val currentProjectCwds = remember(allGroups, currentCwds) {
        (currentCwds + allGroups.filter { it.current && !it.scratch }.map { it.cwd }).toSet()
    }
    LaunchedEffect(currentProjectCwds) {
        val folded = SessionGroupCollapse.collapsed
        if (folded.any { it in currentProjectCwds }) SessionGroupCollapse.collapsed = folded - currentProjectCwds
    }
    val projects = remember(allGroups) { sessionProjects(allGroups) }
    // A project without a chat left has no filter any more.
    val chosenProject = SessionGroupCollapse.project?.takeIf { key -> projects.any { projectKeyOf(it) == key } }
    val visibleGroups = remember(allGroups, chosenProject) { visibleSessionGroups(allGroups, chosenProject) }
    // Pinned resolves before the archive partition, so pins inside rolled-up folders stay reachable.
    val pinnedEntries = remember(pinnedKeys, archivedSessionKeys, visibleGroups) {
        resolvePinnedSessions(pinnedKeys.filterNot { it in archivedSessionKeys }, visibleGroups)
    }
    // Archive partition over every folder (D2/D3); auto-archive is evaluated against now at render.
    // While searching it only supplies badges: search keeps showing active and archived hits (D4).
    val archivePartition = remember(
        allGroups, archivedProjectCwds, archivedSessionKeys, pinnedKeySet, runningSessionKeys,
        autoArchiveDays, autoArchiveKeepNamed, activeFile,
    ) {
        partitionArchivedGroups(
            allGroups,
            SessionArchiveInputs(
                archivedProjectCwds = archivedProjectCwds,
                archivedSessionKeys = archivedSessionKeys,
                pinnedKeys = pinnedKeySet,
                runningSessionKeys = runningSessionKeys,
                autoArchiveDays = autoArchiveDays,
                keepNamed = autoArchiveKeepNamed,
                nowMs = System.currentTimeMillis(),
                activeFile = activeFile,
            ),
        )
    }
    val activeVisibleGroups = remember(archivePartition, chosenProject) {
        visibleSessionGroups(archivePartition.active, chosenProject)
    }.let { groups -> remember(groups, pinnedEntries) { withoutPinned(groups, pinnedEntries) } }
    val activeVisibleRowCount = remember(activeVisibleGroups, pinnedEntries) { activeVisibleGroups.sumOf { it.rows.size } + pinnedEntries.size }
    val archivedFooter = remember(archivePartition) { archivedFooterCounts(archivePartition) }
    // Recent / By project (D8), persisted beside the archive state.
    val viewMode = ArchivedSessionsStore.drawerViewMode
    val recentRows = remember(activeVisibleGroups) { flattenRecentSessions(activeVisibleGroups) }
    // Another project than the filter's, chosen in the entry field for the next chat.
    var startIn by remember(studio?.api?.host) { mutableStateOf<SessionGroup?>(null) }
    LaunchedEffect(chosenProject) { startIn = null }
    // Chats that need the owner (openspec chat-attention), with the drawer's own row where it has one.
    // A pinned chat shows what it needs in the Pinned card instead (openspec sessions-drawer-pinned-card D3).
    val attentionAll = StudioAttention.shown.let { all -> if (app.pi.studio.research.ResearchStore.offered) all.filterNot { app.pi.studio.research.ResearchStore.owns(it.workspaceId) } else all }
    // The assistant's sessions have their own card on top (openspec coding-updates-in-coding D2).
    val codingAll = StudioCoding.rows
    val codingRows = remember(codingAll, chosenProject) { StudioCoding.of(codingAll, chosenProject) }
    val codingInSight = remember(codingRows, StudioCoding.unfolded, StudioCoding.doneShown) { StudioCoding.inSight(codingRows, StudioCoding.unfolded, StudioCoding.doneShown) }
    val attentionShown = remember(attentionAll, pinnedEntries, codingAll) {
        val elsewhere = pinnedEntries.mapTo(HashSet()) { sessionRecordKey(it.summary.file.absolutePath) } + codingAll.map { it.chat }
        attentionAll.filterNot { it.id in elsewhere }
    }
    val attentionRows = remember(attentionShown, allGroups, chosenProject) {
        val known = HashMap<String, Pair<SessionSummary, SessionGroup>>()
        if (attentionShown.isNotEmpty()) for (g in allGroups) for (r in g.rows) known.putIfAbsent(sessionRecordKey(r.file.path), r to g)
        AttentionRules.section(attentionShown).map { chat ->
            val row = known[chat.id]
            AttentionRow(chat, row?.first ?: chat.row(session.sessionLibrary.hostFileOf(chat.sessionFile) ?: File(chat.sessionFile)), row?.second)
        }.filter { chosenProject == null || it.group?.let(::projectKeyOf) == chosenProject }
    }
    // The open session replying locally or on Studio; other replying Studio sessions come from runningSessionKeys.
    val activeRunning = sessionSlice.streaming || session.isTurnRunning()
    val parts = remember(recentRows, codingInSight, attentionRows, SessionGroupCollapse.attentionCollapsed, runningSessionKeys, activeRunning, activeFile, chosenProject) {
        sessionsNow(
            recentRows.filterNot { sessionRecordKey(it.summary.file.path) in codingInSight }, elsewhere = if (SessionGroupCollapse.attentionCollapsed) emptySet() else attentionRows.mapTo(HashSet()) { it.summary.file.absolutePath },
            running = { it.file.absolutePath in runningSessionKeys || activeRunning && (it.isCurrent || it.file.name == activeFile) },
            now = System.currentTimeMillis(), fold = chosenProject == null,
        )
    }
    val groupOfKey = remember(allGroups) {
        HashMap<String, SessionGroup>().also { map ->
            for (g in allGroups) for (r in g.rows) map.putIfAbsent(r.file.absolutePath, g)
        }
    }
    // The chat just left from its own menu or by asking the agent (openspec archive-on-mac D6, D7).
    val leaving = SessionLibrarySync.leaving
    LaunchedEffect(leaving) {
        if (leaving == null) return@LaunchedEffect
        archiveUndo = ArchiveUndo(tr("即将归档「${leaving.title}」", "Archiving \"${leaving.title}\""), leaving.until) {
            SessionLibrarySync.leaving = null
            ArchivedSessionsStore.unarchiveSession(context, leaving.key)
        }
        delay((leaving.until - System.currentTimeMillis()).coerceAtLeast(0L))
        if (SessionLibrarySync.leaving === leaving) SessionLibrarySync.leaving = null
    }
    // Folder guide rail tints (D5), read here because the LazyColumn builder is not composable.
    val folderRailCurrent = PiTheme.palette.accent.copy(alpha = if (PiTheme.isDark) 0.36f else 0.28f)
    val folderRailOther = PiTheme.palette.borderMuted.copy(alpha = if (PiTheme.isDark) 0.55f else 0.65f)

    /** The folder header's `+` action (D4), or null when a new session can't start in [group]. */
    fun newSessionAction(group: SessionGroup): (() -> Unit)? {
        val link = studio
        if (link != null) {
            if (!group.available || (group.workspaceId == null && !group.current)) return null
            val target = group.workspaceId ?: link.workspace
            return fun() {
                PiTactile.click(hostView)
                keyboard?.hide()
                // Same idle workspace: start in place; otherwise a fresh Mac process, leaving any running turn alone.
                if (target == link.workspace && !session.isTurnRunning()) {
                    session.newSession()
                } else {
                    session.openFreshStudioSession(target)
                }
                onOpenChat()
            }
        }
        if (!group.current) return null
        return fun() {
            PiTactile.click(hostView)
            keyboard?.hide()
            session.newSession()
            onOpenChat()
        }
    }

    fun openSummary(summary: SessionSummary, isActive: Boolean, groupCurrent: Boolean) {
        PiTactile.click(hostView)
        session.openDrawerSession(summary, isActive, groupCurrent, studio, studioIndex, onOpenChat)
    }

    val tree = list.query.sort == SessionSort.Threaded && list.query.query.isBlank()
    val listState = rememberLazyListState()
    // A list keeps its first visible row in place, which would leave a new Pinned card just above the screen.
    val hasPinned = pinnedEntries.isNotEmpty()
    val hadPinned = remember { booleanArrayOf(hasPinned) }
    SideEffect {
        if (hasPinned && !hadPinned[0] && !listState.canScrollBackward) listState.requestScrollToItem(0)
        hadPinned[0] = hasPinned
    }
    val played = remember { mutableSetOf<Any>() }
    val listScrolled by remember {
        computedStateOf { listState.canScrollBackward }
    }
    var treeScrolled by remember { mutableStateOf(false) }

    val listSearch = searchOpen && view == SessionsView.List
    val searching = list.query.query.isNotBlank()
    fun closeSearch() { keyboard?.hide(); searchOpen = false; session.setSessionQuery("") }
    // Composed only now, so it is newer than the drawer's own handler and gets the press first.
    if (listSearch) BackHandler { closeSearch() }
    val byProject = viewMode == DrawerViewMode.ByProject
    val options = SessionsViewOptions(
        byProject = byProject,
        onByProject = { ArchivedSessionsStore.setDrawerViewMode(context, if (it) DrawerViewMode.ByProject else DrawerViewMode.Recent) },
        namedOnly = list.query.namedOnly,
        onNamedOnly = session::setSessionNamedOnly,
        alphabetical = projectSort == ProjectGroupSort.Alphabetical,
        onAlphabetical = if (byProject && chosenProject == null && allGroups.count { !it.scratch && !it.current } >= 2) {
            { SessionGroupCollapse.projectSort = if (it) ProjectGroupSort.Alphabetical else ProjectGroupSort.Recent }
        } else null,
        // Relevance is the order of a search; the list itself falls back to the tree.
        forkTree = list.query.sort != SessionSort.Recent,
        onForkTree = if (byProject) { { session.setSessionSort(if (it) SessionSort.Threaded else SessionSort.Recent) } } else null,
        showPath = list.showPath, onShowPath = session::toggleSessionPath, onImport = { importPicker.launch("*/*") },
    )
    val hits = remember(uniqueRows, chosenProject, visibleGroups) {
        if (chosenProject == null) uniqueRows else visibleGroups.flatMapTo(HashSet()) { g -> g.rows.map { it.file.absolutePath } }.let { own -> uniqueRows.filter { it.file.absolutePath in own } }
    }
    // Not searching: the active sessions; archived ones sit behind the footer row (D7).
    val countText = sessionCountText(list, visibleCount = if (searching) hits.size else activeVisibleRowCount)

    val bottomInset = contentPadding.calculateBottomPadding()
    // A new chat starts here (openspec app-tabs D7); beside an open chat from the round button.
    val beside = LocalChatListPlace.current == ChatListPlace.Beside
    val entry = view == SessionsView.List && !listSearch && !searching && !beside
    PiFloatingPage(under = bottomInset + PiSpacing.composerBottomGap, top = {
        Spacer(Modifier.height(contentPadding.calculateTopPadding()))
        if (listSearch) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { if (list.query.query.isEmpty()) runCatching { focus.requestFocus() } }
            PiTopBar(
                floating = true,
                onBack = ::closeSearch,
                navigationContentDescription = tr("关闭搜索", "Close search"),
                scrolled = listScrolled,
                titleContent = {
                    SessionSearchField(
                        query = list.query.query,
                        loading = list.loading && searching,
                        onChange = session::setSessionQuery,
                        error = null,
                        modifier = Modifier.weight(1f).focusRequester(focus).testTag("sessions-search"),
                    )
                },
                actions = { SessionsViewButton(options, countText) },
            )
        } else PiTopBar(
            floating = true,
            // As a page it can only go back from what is open in it: Sessions and Changes are two sides of one toggle.
            onBack = when {
                view == SessionsView.Changes && (changes.selected != null || changes.search) -> ({ changes.back(); Unit })
                !page -> onBack
                view == SessionsView.Tree -> ({ viewIndex = SessionsView.List.ordinal })
                else -> null
            },
            scrolled = when (view) { SessionsView.Changes -> changes.scroll.canScrollBackward; SessionsView.List -> listScrolled; SessionsView.Tree -> treeScrolled },
            titleContent = {
                PiSeg(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    options = views.map { it.label },
                    selectedIndex = views.indexOf(view),
                    dotIndices = buildSet {
                        if (view != SessionsView.Changes && changes.fresh && SessionsView.Changes in views) add(views.indexOf(SessionsView.Changes))
                    },
                    onSelect = { index ->
                        val item = views[index]
                        viewIndex = item.ordinal
                        if (item == SessionsView.Tree) session.refreshTree()
                    },
                )
            },
            actions = {
                if (view == SessionsView.Changes) RoundButton(PiIcons.Search, tr("搜索变更", "Search changes"), tag = "changes-search", lit = changes.search) {
                    changes.selected = null; changes.document = null; changes.search = !changes.search; if (!changes.search) changes.choose(changes.filter.copy(query = ""))
                } else if (view == SessionsView.Tree) Box {
                    PiTopBarIcon(
                        onClick = { menuOpen = true },
                        contentDescription = tr("更多", "More"),
                        icon = PiIcons.More,
                    )
                    if (menuOpen) {
                        PiMenu(
                            expanded = true,
                            onDismiss = { menuOpen = false },
                            placement = PiMenuPlacement.Below,
                            items = buildList {
                                    add(
                                        PiMenuItem(
                                            if (treeShowStamps) tr("隐藏书签时间", "Hide label timestamps") else tr("显示书签时间", "Show label timestamps"),
                                            icon = PiIcons.Schedule,
                                        ) {
                                            menuOpen = false
                                            treeShowStamps = !treeShowStamps
                                        },
                                    )
                                    add(
                                        PiMenuItem(tr("刷新会话树", "Refresh session tree"), icon = PiIcons.Refresh) {
                                            menuOpen = false
                                            session.refreshTree()
                                        },
                                    )
                            },
                        )
                    }
                }
                if (view == SessionsView.Tree) {
                    PiTopBarIcon(
                        onClick = { treeJumpCurrentTick++ },
                        contentDescription = tr("定位当前位置", "Jump to current position"),
                        icon = PiIcons.Locate,
                    )
                    PiTopBarIcon(
                        onClick = { treeSearchOpen = !treeSearchOpen },
                        contentDescription = if (treeSearchOpen) tr("收起搜索", "Hide search") else tr("搜索", "Search"),
                        icon = PiIcons.Search,
                        highlighted = treeSearchOpen,
                    )
                } else if (view == SessionsView.List) {
                    RoundButton(PiIcons.Search, tr("搜索和显示方式", "Search and view"), tag = "sessions-search-open", lit = options.namedOnly) { searchOpen = true }
                }
            },
        )
        if (view == SessionsView.List) {
            if (projects.size > 1) ProjectFilters(projects, chosenProject) { SessionGroupCollapse.project = it }
            if (searching || options.namedOnly) {
                val relevance = list.query.sort == SessionSort.Relevance
                SessionsFilterLine(
                    options = options, count = countText, error = list.queryError,
                    order = if (!searching) null else if (relevance) tr("最相关", "Relevance") else tr("最新", "Newest"),
                    onOrder = { session.setSessionSort(if (relevance) SessionSort.Recent else SessionSort.Relevance) },
                )
            }
        }
        if (view == SessionsView.Changes && studio != null && changes.selected == null) ChangesFilters(changes)
    }, dock = if (!entry) null else ({
            // Also where there is no chat yet, such as in Scratch.
            val places = remember(allGroups, startIn, studioIndex) { startPlaces(projects, allGroups, startIn, studioIndex) }.filter { newSessionAction(it) != null }
            // Without the Mac nobody knows its projects. What is written stays in the field.
            val target = if (waiting) null else startPlace(places, startIn, chosenProject)
            StartBar(
                session = session, project = target, projects = places, mac = studio?.api,
                onProject = { startIn = it.copy(rows = emptyList()) },
                onSend = { words, pictures, choice ->
                    val go = target?.let(::newSessionAction)
                    (go != null && session.startChatWith(words, pictures, choice, target.workspaceId, go)).also { if (it) startIn = null }
                },
                modifier = Modifier.padding(bottom = bottomInset),
            )
    })) { space ->
        AnimatedContent(
            targetState = view,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val toTree = targetState.ordinal > initialState.ordinal
                val slideSpec = spring<IntOffset>(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                )
                if (toTree) {
                    (slideInHorizontally(slideSpec) { it / 10 } + fadeIn(tween(170)))
                        .togetherWith(slideOutHorizontally(slideSpec) { -it / 10 } + fadeOut(tween(130)))
                } else {
                    (slideInHorizontally(slideSpec) { -it / 10 } + fadeIn(tween(170)))
                        .togetherWith(slideOutHorizontally(slideSpec) { it / 10 } + fadeOut(tween(130)))
                }
            },
            label = "sessions-view-switch",
        ) { activeView ->
            if (activeView == SessionsView.Changes && studio != null) {
                ChangesPane(changes, studio.api, session, PaddingValues(top = space.calculateTopPadding(), bottom = bottomInset), onOpenChat)
            } else if (activeView == SessionsView.Tree) {
                SessionTreeView(
                    roots = sessionSlice.tree?.tree.orEmpty(),
                    leafId = sessionSlice.tree?.leafId,
                    loading = sessionSlice.tree == null && sessionSlice.treeError == null,
                    error = sessionSlice.treeError,
                    onRetry = { session.refreshTree() },
                    busy = sessionSlice.busy?.takeIf { it == NAVIGATE_BUSY_LABEL },
                    streaming = sessionSlice.streaming,
                    searchOpen = treeSearchOpen,
                    showStamps = treeShowStamps,
                    jumpCurrentTick = treeJumpCurrentTick,
                    bottomPadding = bottomInset,
                    homeDir = activeGuestHome,
                    initialFilter = remember { session.treeFilterMode() },
                    reselect = treeReselect,
                    onReselected = { treeReselect = null },
                    onFork = { entryId ->
                        session.forkFrom(entryId)
                    },
                    onNavigate = { entryId, choice, instructions ->
                        session.navigateTo(entryId, choice, instructions, onAborted = { treeReselect = entryId })
                    },
                    onLabel = { entryId, label -> session.setEntryLabel(entryId, label) },
                    onHideFromContext = { entryId -> session.hideEntryFromContext(entryId) },
                    onReplaceInContext = { entryId, text -> session.replaceEntryInContext(entryId, text) },
                    onAbortSummary = { session.abortBranchSummary() },
                    skipSummaryPrompt = { session.branchSummarySkipPrompt() },
                    onScrolledChange = { treeScrolled = it },
                    modifier = Modifier.fillMaxSize().padding(top = space.calculateTopPadding()),
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    val underDock = space.calculateBottomPadding() + if (beside && !listSearch) 62.dp else 0.dp
                    var pulled by remember { mutableStateOf(false) }
                    val pulling = rememberPullToRefreshState()
                    LaunchedEffect(pulled, list.loading) { if (pulled && !list.loading) { delay(400); pulled = false } }
                    PullToRefreshBox(isRefreshing = pulled, onRefresh = { pulled = true; session.refreshSessions() }, modifier = Modifier.fillMaxSize(), state = pulling,
                        indicator = { PullToRefreshDefaults.Indicator(pulling, pulled, Modifier.align(Alignment.TopCenter).padding(top = space.calculateTopPadding())) }) {
                        val rows = hits
                        val noQuery = list.query.query.isBlank()
                        // Only the list itself passes behind the parts that stay.
                        val clear = Modifier.padding(space)
                        when {
                            uniqueRows.isEmpty() && list.loading -> SessionsLoading(list.loaded, list.loadTotal, clear)
                            uniqueRows.isEmpty() && list.failed -> SessionsEmpty(
                                modifier = clear,
                                illustration = PiIllustrationScene.Network,
                                title = tr("读不到会话列表", "Failed to load sessions"),
                                body = "",
                                actionLabel = tr("重试", "Retry"),
                                actionIcon = PiIcons.Refresh,
                                onAction = { session.refreshSessions() },
                            )
                            uniqueRows.isEmpty() && list.queryError != null -> SessionsEmpty(
                                modifier = clear,
                                illustration = PiIllustrationScene.Search,
                                title = tr("搜索写法有误", "Invalid search syntax"),
                                body = "",
                                actionLabel = tr("清空搜索", "Clear search"),
                                actionIcon = PiIcons.Close,
                                onAction = { session.setSessionQuery("") },
                            )
                            uniqueRows.isEmpty() && noQuery && list.query.namedOnly -> SessionsEmpty(
                                modifier = clear,
                                illustration = PiIllustrationScene.Search,
                                title = tr("没有已命名的会话", "No named sessions"),
                                body = "",
                                actionLabel = tr("显示全部会话", "Show all sessions"),
                                onAction = { session.setSessionNamedOnly(false) },
                            )
                            uniqueRows.isEmpty() && noQuery -> SessionsEmpty(
                                modifier = clear,
                                illustration = PiIllustrationScene.Sessions,
                                title = if (waiting) tr("正在连接电脑", "Connecting to your computer") else tr("还没有会话", "No sessions yet"),
                                body = "",
                            )
                            searching && rows.isEmpty() -> SessionsEmpty(
                                modifier = clear,
                                illustration = PiIllustrationScene.Search,
                                title = tr("没有匹配的会话", "No matching sessions"),
                                body = "",
                                actionLabel = if (chosenProject != null) tr("查看全部项目", "Show all projects") else tr("清空筛选", "Clear filters"),
                                actionIcon = if (chosenProject != null) PiIcons.FolderOpen else PiIcons.Close,
                                onAction = {
                                    if (chosenProject != null) {
                                        SessionGroupCollapse.project = null
                                    } else {
                                        session.setSessionQuery("")
                                        if (list.query.namedOnly) session.setSessionNamedOnly(false)
                                    }
                                },
                            )
                            noQuery && visibleGroups.isEmpty() -> SessionsEmpty(
                                modifier = clear,
                                illustration = PiIllustrationScene.Project,
                                title = tr("当前项目暂无会话", "No sessions in this project"),
                                body = "",
                                actionLabel = tr("查看全部项目", "Show all projects"),
                                onAction = { SessionGroupCollapse.project = null },
                            )
                            else -> LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().testTag("sessions-list"),
                                contentPadding = PaddingValues(
                                    top = space.calculateTopPadding(),
                                    bottom = PiSpacing.scrollBottom + underDock,
                                ),
                            ) {
                                if (searching) {
                                    // 对照官方 SDK：搜索态严格保留相关度/时间平铺排序，不打散分组。
                                    itemsIndexed(rows, key = { _, r -> r.file.absolutePath }, contentType = { _, _ -> "session_row" }) { index, summary ->
                                        val key = summary.file.absolutePath
                                        val isActive = summary.isCurrent || (activeFile != null && summary.file.name == activeFile)
                                        val hitGroup = groupOfKey[key]
                                        val wsLabel = hitGroup?.label ?: studioIndex?.nameFor(summary.cwd) ?: WorkspaceChoice.sessionGroupLabel(
                                            summary.cwd.trimEnd('/'),
                                            workspacesRoot,
                                            workspaceLabels,
                                        )
                                        DrawerSessionRow(
                                            modifier = Modifier.piStagger(index = index, key = key, played = played),
                                            summary = summary,
                                            context = SlimRowContext.Search,
                                            position = PiCardGroupPosition.of(index, rows.size),
                                            active = isActive,
                                            running = isActive && activeRunning || key in runningSessionKeys,
                                            pinned = sessionRecordKey(key) in pinnedKeySet,
                                            project = SlimRowProject(wsLabel, scratch = hitGroup?.scratch == true),
                                            forkedFrom = forkParentNames[key],
                                            // Archived hits stay in search with a muted pill (D4).
                                            archiveLabel = archivePartition.reasonFor(summary)?.let(::archiveReasonLabel),
                                            showPath = list.showPath,
                                            onOpen = {
                                                openSummary(summary, isActive, WorkspaceChoice.canonicalSessionCwd(summary.cwd) in currentCwds)
                                            },
                                            onLongPress = {
                                                PiTactile.longPress(hostView)
                                                actions = summary
                                            },
                                            onTrailing = { actions = summary },
                                        )
                                    }
                                } else {
                                    if (codingRows.isNotEmpty()) {
                                        item(key = "coding-card", contentType = "coding_card") {
                                            CodingCard(
                                                codingRows, Modifier.padding(horizontal = PiSettingsMetrics.pageHorizontal).padding(bottom = PiSpacing.cardPadding),
                                                onActions = { row -> allGroups.firstNotNullOfOrNull { g -> g.rows.firstOrNull { sessionRecordKey(it.file.path) == row.chat } }?.let { actions = it } },
                                            )
                                        }
                                    }
                                    if (attentionRows.isNotEmpty()) {
                                        item(key = "attention-section", contentType = "attention_section") {
                                            AttentionSection(
                                                rows = attentionRows,
                                                total = if (chosenProject == null) attentionShown.count { !it.agent } else attentionRows.size,
                                                showPath = list.showPath,
                                                pinnedKeys = pinnedKeySet,
                                                collapsed = SessionGroupCollapse.attentionCollapsed,
                                                onToggle = {
                                                    PiTactile.tick(hostView)
                                                    SessionGroupCollapse.attentionCollapsed = !SessionGroupCollapse.attentionCollapsed
                                                },
                                                onClear = {
                                                    PiTactile.tick(hostView)
                                                    StudioAttention.seen(if (chosenProject == null) attentionShown else attentionRows.map { it.chat })
                                                },
                                                onOpen = { row ->
                                                    val current = row.group?.current == true
                                                    if (row.group != null) openSummary(row.summary, false, current)
                                                    else session.openSessionRow(row.summary, row.chat.workspaceId, false, onOpenChat)
                                                },
                                                onActions = { if (it.group != null) actions = it.summary },
                                            )
                                        }
                                    }
                                    if (pinnedEntries.isNotEmpty()) {
                                        item(key = "pinned-section", contentType = "pinned_section") {
                                            PinnedSessionsCard(
                                                entries = pinnedEntries,
                                                activeFile = activeFile,
                                                activeTurnRunning = activeRunning,
                                                runningSessionKeys = runningSessionKeys,
                                                attention = attentionAll,
                                                showPath = list.showPath,
                                                collapsed = pinnedCollapsed,
                                                onToggle = {
                                                    PiTactile.tick(hostView)
                                                    SessionGroupCollapse.pinnedCollapsed = !SessionGroupCollapse.pinnedCollapsed
                                                },
                                                onOpen = { entry, isActive ->
                                                    openSummary(entry.summary, isActive, entry.group.current)
                                                },
                                                onLongPress = { entry ->
                                                    PiTactile.longPress(hostView)
                                                    actions = entry.summary
                                                },
                                                onUnpin = { entry ->
                                                    PiTactile.tick(hostView)
                                                    PinnedSessionsStore.unpin(context, entry.summary.file.absolutePath)
                                                },
                                            )
                                        }
                                    }
                                    if (viewMode == DrawerViewMode.Recent) {
                                        // By what is happening (openspec app-tabs D6); every row names its project.
                                        if (recentRows.isEmpty() && pinnedEntries.isEmpty() && attentionRows.isEmpty() && codingRows.isEmpty()) {
                                            item(key = "recent-empty", contentType = "recent_empty") {
                                                Text(
                                                    tr("没有可显示的会话", "No sessions to show"),
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = PiSettingsMetrics.pageHorizontal).padding(horizontal = 4.dp, vertical = 14.dp),
                                                    style = PiTheme.text.meta, color = PiTheme.palette.muted,
                                                )
                                            }
                                        }
                                        fun part(name: String, title: String?, rows: List<FlatSessionRow>) {
                                            if (rows.isEmpty()) return
                                            if (title != null) item(key = "part:$name", contentType = "part") { SessionsPart(title, Modifier.testTag("sessions-part:$name")) }
                                            itemsIndexed(rows, key = { _, r -> r.summary.file.absolutePath }, contentType = { _, _ -> "session_row" }) { index, row ->
                                                val summary = row.summary
                                                val key = summary.file.absolutePath
                                                val isActive = summary.isCurrent || (activeFile != null && summary.file.name == activeFile)
                                                DrawerSessionRow(
                                                    modifier = Modifier.piStagger(index = index, key = key, played = played),
                                                    summary = summary, context = SlimRowContext.Recent, position = PiCardGroupPosition.of(index, rows.size),
                                                    active = isActive, running = isActive && activeRunning || key in runningSessionKeys, pinned = sessionRecordKey(key) in pinnedKeySet,
                                                    project = SlimRowProject(row.group.label, row.group.scratch, !row.group.available), forkedFrom = forkParentNames[key], archiveLabel = null, showPath = list.showPath,
                                                    onOpen = { openSummary(summary, isActive, row.group.current) },
                                                    onLongPress = { PiTactile.longPress(hostView); actions = summary },
                                                    onTrailing = { actions = summary },
                                                )
                                            }
                                        }
                                        part("working", tr("正在进行", "Working now"), parts.working)
                                        part("recent", tr("最近", "Recent").takeIf { parts.working.isNotEmpty() || attentionRows.isNotEmpty() || pinnedEntries.isNotEmpty() || codingRows.isNotEmpty() }, parts.recent)
                                        if (parts.older.isNotEmpty()) {
                                            item(key = "older", contentType = "archived_footer") {
                                                ArchivedFooterRow(
                                                    label = if (SessionGroupCollapse.olderShown) tr("收起一周前的", "Fold what is older than a week") else tr("一周前的 ${parts.older.size} 个", "${parts.older.size} older than a week"),
                                                    onClick = { PiTactile.tick(hostView); SessionGroupCollapse.olderShown = !SessionGroupCollapse.olderShown }, modifier = Modifier.testTag("sessions-older"),
                                                )
                                            }
                                            if (SessionGroupCollapse.olderShown) part("older", null, parts.older)
                                        }
                                    } else activeVisibleGroups.forEachIndexed { groupIndex, group ->
                                        val collapsed = isGroupCollapsed(group, collapsedGroups, scratchExpanded)
                                        val onNewInGroup = newSessionAction(group)
                                        val railColor = if (group.current) folderRailCurrent else folderRailOther
                                        item(key = "hdr:${group.cwd}", contentType = "group_hdr") {
                                            WorkspaceGroupHeader(
                                                modifier = Modifier
                                                    .piStagger(index = groupIndex, key = "hdr:${group.cwd}", played = played)
                                                    .padding(top = if (groupIndex == 0) 0.dp else 10.dp, bottom = 6.dp),
                                                label = group.label,
                                                count = group.rows.size,
                                                current = group.current,
                                                unavailable = !group.available,
                                                scratch = group.scratch,
                                                collapsed = collapsed,
                                                onToggle = {
                                                    PiTactile.tick(hostView)
                                                    // Current Scratch always stays unfolded (D3).
                                                    if (!(group.scratch && group.current)) SessionGroupCollapse.toggle(group)
                                                },
                                                onLongPress = {
                                                    PiTactile.longPress(hostView)
                                                    projectSheet = group
                                                },
                                                onNewSession = onNewInGroup,
                                            )
                                        }
                                        if (collapsed) {
                                            item(key = "gap:${group.cwd}", contentType = "group_gap") {
                                                Spacer(Modifier.height(4.dp))
                                            }
                                            return@forEachIndexed
                                        }
                                        if (group.rows.isEmpty()) {
                                            item(key = "empty:${group.cwd}", contentType = "group_empty") {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .sessionFolderRail(railColor, last = true)
                                                        .padding(start = SESSION_FOLDER_CARD_START, end = PiSettingsMetrics.pageHorizontal)
                                                        .padding(bottom = 8.dp)
                                                        .piSurface(
                                                            depth = PiDepth.Flat,
                                                            shape = SESSION_CARD_SHAPE,
                                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                                                alpha = if (PiTheme.isDark) 0.35f else 0.55f,
                                                            ),
                                                        )
                                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                                ) {
                                                    Text(
                                                        if (pinnedEntries.any { it.group.cwd == group.cwd }) {
                                                            tr("这个项目的会话都已置顶", "This project's chats are pinned above")
                                                        } else if (onNewInGroup != null) {
                                                            tr("这个项目还没有会话，点上方的 + 开始新对话", "No sessions in this project yet — tap + above to start one")
                                                        } else {
                                                            tr("这个项目还没有会话，点下方的 + 开始新对话", "No sessions in this project yet — tap + below to start one")
                                                        },
                                                        style = PiTheme.text.meta,
                                                        color = PiTheme.palette.muted,
                                                    )
                                                }
                                            }
                                        }
                                        itemsIndexed(group.rows, key = { _, r -> r.file.absolutePath }, contentType = { _, _ -> "session_row" }) { index, summary ->
                                            val key = summary.file.absolutePath
                                            val isActive = summary.isCurrent || (activeFile != null && summary.file.name == activeFile)
                                            DrawerSessionRow(
                                                modifier = Modifier.piStagger(index = index, key = key, played = played),
                                                summary = summary,
                                                context = SlimRowContext.ByProject,
                                                position = PiCardGroupPosition.of(index, group.rows.size),
                                                active = isActive,
                                                running = isActive && activeRunning || key in runningSessionKeys,
                                                pinned = sessionRecordKey(key) in pinnedKeySet,
                                                project = null,
                                                tree = tree,
                                                folderRail = railColor,
                                                folderRailLast = index == group.rows.lastIndex,
                                                showPath = list.showPath,
                                                forkedFrom = if (tree) null else forkParentNames[key],
                                                archiveLabel = null,
                                                onOpen = { openSummary(summary, isActive, group.current) },
                                                onLongPress = {
                                                    PiTactile.longPress(hostView)
                                                    actions = summary
                                                },
                                                onTrailing = { actions = summary },
                                            )
                                        }
                                        item(key = "gap:${group.cwd}", contentType = "group_gap") {
                                            Spacer(Modifier.height(6.dp))
                                        }
                                    }
                                    val footer = archivedFooter
                                    if (footer != null) {
                                        item(key = "archived-footer", contentType = "archived_footer") {
                                            ArchivedFooterRow(
                                                label = archivedFooterLabel(footer),
                                                onClick = {
                                                    PiTactile.tick(hostView)
                                                    archivedSheetOpen = true
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (beside && !listSearch) PiNewSessionOrb(
                            onClick = { val go = visibleGroups.takeIf { chosenProject != null }?.firstOrNull()?.let(::newSessionAction); if (go != null) go() else { PiTactile.click(hostView); session.newSession(); onOpenChat() } },
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = PiSettingsMetrics.pageHorizontal, bottom = bottomInset + 12.dp).semantics { contentDescription = tr("新对话", "New chat") }.testTag("sessions-new"),
                        )
                        archiveUndo?.let { undo ->
                            ArchiveUndoBar(
                                undo = undo,
                                onDone = { if (archiveUndo === undo) archiveUndo = null },
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = underDock),
                            )
                        }
                    }
                }
            }
        }
    }

    // 会话操作面板：重命名、跨项目分支到当前项目（官方 SessionManager.forkFrom）、删除。
    val acting = actions
    if (acting != null) {
        val actingIsCurrent = acting.isCurrent || (activeFile != null && acting.file.name == activeFile)
        val actingCwd = acting.cwd.trimEnd('/')
        val isOtherProject = actingCwd.isNotEmpty() && actingCwd !in currentCwds
        PiSheet(onDismiss = { actions = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = PiSettingsMetrics.pageHorizontal,
                        end = PiSettingsMetrics.pageHorizontal,
                        top = PiSettingsMetrics.sheetHeadTop,
                        bottom = PiSettingsMetrics.sheetHeadBottom,
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (actingIsCurrent) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(PiTheme.palette.accent),
                        )
                    }
                    Text(
                        sessionTitleOf(acting),
                        modifier = Modifier.weight(1f, fill = false),
                        style = PiType.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    buildString {
                        append(sessionAgeLabel(System.currentTimeMillis() - acting.lastActivityAt, zh))
                        append(" · ").append(acting.messageCount).append(tr(" 条", if (acting.messageCount == 1) " msg" else " msgs"))
                        if (acting.cwdShort.isNotEmpty()) append(" · ").append(acting.cwdShort)
                    },
                    modifier = Modifier.padding(top = PiSettingsMetrics.supportingGap),
                    style = PiTheme.text.meta.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    acting.pathShort,
                    modifier = Modifier.padding(top = PiSettingsMetrics.supportingGap),
                    style = PiTheme.text.monoSmall,
                    color = PiTheme.palette.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val sheetCardBg = PiSheetChromeMetrics.sheetCardBg
            val actingKey = acting.file.absolutePath
            val actingPinned = sessionRecordKey(actingKey) in pinnedKeySet
            val actingGroup = groupOfKey[actingKey]
            val actingReason = archivePartition.reasons[actingKey]
            val actingProjectArchived = actingGroup != null && !actingGroup.scratch &&
                WorkspaceChoice.canonicalSessionCwd(actingGroup.cwd) in archivedProjectCwds
            val archiveAction = sessionArchiveAction(
                isCurrent = actingIsCurrent,
                reason = actingReason,
                projectArchived = actingProjectArchived,
                manuallyArchived = sessionRecordKey(actingKey) in archivedSessionKeys,
            )
            PiCardGroup(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PiSettingsMetrics.pageHorizontal)
                    .padding(bottom = 16.dp),
            ) {
                // Auto-archived rows offer Keep pinned in the archive slot instead of a second pin row.
                if (archiveAction != SessionArchiveAction.KeepPinned) item(
                    key = "session-pin",
                    containerColor = sheetCardBg,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    SessionActionRow(
                        icon = if (actingPinned) PiIcons.PinOff else PiIcons.Pin,
                        label = if (actingPinned) tr("取消置顶", "Unpin") else tr("置顶到顶部", "Pin to top"),
                        subtitle = if (actingPinned) {
                            tr("移出置顶，回到会话列表", "Move back to the list below")
                        } else {
                            tr("移到会话列表最上方的置顶区", "Move to Pinned at the top of the drawer")
                        },
                        destructive = false,
                    ) {
                        actions = null
                        PiTactile.tick(hostView)
                        PinnedSessionsStore.toggle(context, actingKey)
                    }
                }
                item(
                    key = "session-archive",
                    containerColor = sheetCardBg,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    val projectLabel = actingGroup?.label.orEmpty()
                    when (archiveAction) {
                        SessionArchiveAction.Archive -> SessionActionRow(
                            icon = PiIcons.Archive,
                            label = tr("归档", "Archive"),
                            subtitle = tr("从列表隐藏，不删除；搜索仍能找到", "Hide from the drawer without deleting; search still finds it"),
                        ) {
                            actions = null
                            PiTactile.tick(hostView)
                            ArchivedSessionsStore.archiveSession(context, actingKey)
                            archiveUndo = ArchiveUndo(tr("会话已归档", "Session archived")) {
                                ArchivedSessionsStore.unarchiveSession(context, actingKey)
                            }
                        }
                        SessionArchiveAction.UnarchiveSession -> SessionActionRow(
                            icon = PiIcons.ArchiveRestore,
                            label = tr("取消归档", "Unarchive"),
                            subtitle = tr("放回会话列表", "Return it to the drawer"),
                        ) {
                            actions = null
                            PiTactile.tick(hostView)
                            ArchivedSessionsStore.unarchiveSession(context, actingKey)
                        }
                        SessionArchiveAction.UnarchiveProject -> SessionActionRow(
                            icon = PiIcons.ArchiveRestore,
                            label = tr("取消归档项目", "Unarchive project"),
                            subtitle = tr(
                                "它随项目「$projectLabel」一起归档，将整个项目放回列表",
                                "Archived with its project \"$projectLabel\"; returns the whole project to the drawer",
                            ),
                        ) {
                            actions = null
                            PiTactile.tick(hostView)
                            actingGroup?.let { ArchivedSessionsStore.unarchiveProject(context, it.cwd) }
                            ArchivedSessionsStore.unarchiveSession(context, actingKey)
                        }
                        SessionArchiveAction.KeepPinned -> SessionActionRow(
                            icon = PiIcons.Pin,
                            label = tr("置顶保留", "Keep pinned"),
                            subtitle = (actingReason as? ArchiveReason.AutoAged)?.let { aged ->
                                tr(
                                    "超过 ${aged.days} 天未活动已自动归档；置顶后一直显示",
                                    "Auto-archived after ${aged.days} days idle; pinning keeps it visible",
                                )
                            },
                        ) {
                            actions = null
                            PiTactile.tick(hostView)
                            if (!actingPinned) PinnedSessionsStore.toggle(context, actingKey)
                        }
                        SessionArchiveAction.BlockedCurrent -> SessionActionRow(
                            icon = PiIcons.Archive,
                            label = tr("归档", "Archive"),
                            subtitle = tr("这是当前打开的会话，请在对话菜单里归档", "This session is open. Archive it from the chat menu"),
                            enabled = false,
                        ) {}
                    }
                }
                item(
                    key = "session-rename",
                    containerColor = sheetCardBg,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    SessionActionRow(
                        icon = PiIcons.Edit,
                        label = tr("重命名", "Rename"),
                        subtitle = null,
                        destructive = false,
                    ) {
                        actions = null
                        renaming = acting
                    }
                }
                if (acting.file.isFile || acting.messageCount > 0) {
                    item(
                        key = "session-fork",
                        containerColor = sheetCardBg,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        SessionActionRow(
                            icon = PiIcons.Tree,
                            label = if (isOtherProject) tr("分支到当前项目", "Fork into current project") else tr("分支为新会话", "Fork as new session"),
                            subtitle = if (isOtherProject) {
                                tr("保留历史上下文，以当前项目目录继续对话", "Keep history and branch into the current project directory")
                            } else {
                                tr("从当前历史分出一条独立新会话", "Start an independent session from this history")
                            },
                            destructive = false,
                        ) {
                            actions = null
                            session.forkSessionToCurrentWorkspace(acting)
                            onOpenChat()
                        }
                    }
                }
                item(
                    key = "session-delete",
                    containerColor = sheetCardBg,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    SessionActionRow(
                        icon = PiIcons.Delete,
                        label = tr("删除会话", "Delete session"),
                        subtitle = if (actingIsCurrent) tr("将自动新建对话并删除当前会话", "Starts a new chat and deletes this active session") else null,
                        destructive = true,
                    ) {
                        actions = null
                        confirming = acting
                    }
                }
            }
        }
    }

    // Project folder long-press sheet (2.1): Archive / Unarchive project, guardrails, repo & worktrees.
    val projectTarget = projectSheet
    if (projectTarget != null) {
        val options = projectArchiveOptions(projectTarget, allGroups, archivedProjectCwds)
        ProjectArchiveSheet(
            group = projectTarget,
            options = options,
            onDismiss = { projectSheet = null },
            onArchive = {
                projectSheet = null
                PiTactile.tick(hostView)
                ArchivedSessionsStore.archiveProject(context, projectTarget.cwd)
                archiveUndo = ArchiveUndo(tr("已归档「${projectTarget.label}」", "Archived \"${projectTarget.label}\"")) {
                    ArchivedSessionsStore.unarchiveProject(context, projectTarget.cwd)
                }
            },
            onArchiveFamily = {
                projectSheet = null
                PiTactile.tick(hostView)
                val cwds = options.familyCwds
                cwds.forEach { ArchivedSessionsStore.archiveProject(context, it) }
                archiveUndo = ArchiveUndo(tr("已归档 ${cwds.size} 个文件夹", "Archived ${cwds.size} folders")) {
                    cwds.forEach { ArchivedSessionsStore.unarchiveProject(context, it) }
                }
            },
            onUnarchive = {
                projectSheet = null
                PiTactile.tick(hostView)
                ArchivedSessionsStore.unarchiveProject(context, projectTarget.cwd)
            },
        )
    }

    // The Archived browser (2.3), behind the bottom `Archived · …` row.
    if (archivedSheetOpen) {
        ArchivedSessionsSheet(
            archived = archivePartition.archived,
            onDismiss = { archivedSheetOpen = false },
            onOpen = { summary, group ->
                archivedSheetOpen = false
                val isActive = summary.isCurrent || (activeFile != null && summary.file.name == activeFile)
                openSummary(summary, isActive, group.current)
            },
            onUnarchiveProject = { group -> ArchivedSessionsStore.unarchiveProject(context, group.cwd) },
            onRestoreSession = { row, entry ->
                val key = row.summary.file.absolutePath
                when (sessionArchiveBadge(row.reason)?.action) {
                    ArchiveBadgeAction.UnarchiveProject -> {
                        ArchivedSessionsStore.unarchiveProject(context, entry.group.cwd)
                        ArchivedSessionsStore.unarchiveSession(context, key)
                    }
                    ArchiveBadgeAction.KeepPinned -> if (sessionRecordKey(key) !in pinnedKeySet) PinnedSessionsStore.toggle(context, key)
                    else -> ArchivedSessionsStore.unarchiveSession(context, key)
                }
            },
            onDelete = { summary -> confirming = summary },
        )
    }

    val renameTarget = renaming
    if (renameTarget != null) {
        RenameSessionDialog(
            initial = renameTarget.name,
            onConfirm = { name ->
                session.renameSessionFromList(renameTarget, name)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }

    val pending = confirming
    if (pending != null) {
        val isActive = pending.isCurrent || (activeFile != null && pending.file.name == activeFile)
        val pendingTitle = sessionTitleOf(pending)
        PiDialog(onDismissRequest = { confirming = null }) {
            PiDialogTitle(
                title = tr("删除会话", "Delete Session"),
                glyph = "!",
                glyphTone = PiTheme.palette.error,
            )
            PiDialogBody(
                if (isActive) {
                    tr(
                        "将自动新建空白对话并删除当前会话「$pendingTitle」。有回收站时会移到回收站，没有就直接删除，无法恢复。",
                        "A new empty chat will be created and active session \"$pendingTitle\" will be deleted (moved to Trash if available, otherwise permanently deleted).",
                    )
                } else {
                    tr(
                        "删除「$pendingTitle」？有回收站时会移到回收站，没有就直接删除，无法恢复。",
                        "Delete \"$pendingTitle\"? It will be moved to Trash if available, or permanently deleted.",
                    )
                },
            )
            PiDialogActions {
                PiDialogAction(label = tr("取消", "Cancel"), primary = false, onClick = { confirming = null })
                PiDialogAction(
                    label = tr("删除", "Delete"),
                    primary = true,
                    tone = PiTheme.palette.error,
                    onClick = {
                        PinnedSessionsStore.unpin(context, pending.file.absolutePath)
                        ArchivedSessionsStore.unarchiveSession(context, pending.file.absolutePath)
                        session.deleteSession(pending)
                        confirming = null
                    },
                )
            }
        }
    }
}

internal fun PiSessionViewModel.openDrawerSession(
    summary: SessionSummary, isActive: Boolean, groupCurrent: Boolean,
    studio: app.pi.remote.RemoteTailscaleTransport?, index: app.pi.studio.StudioWorkspaceIndex?, onOpenChat: () -> Unit,
) {
    val scratchRow = app.pi.studio.isScratchSessionFile(summary.file)
    val sameWorkspace = groupCurrent && (scratchRow == (studio?.workspace == app.pi.studio.SCRATCH_WORKSPACE))
    if (studio != null && index == null && !sameWorkspace && !scratchRow) {
        return pushNotice(
            tr("正在读取电脑上的项目，请稍后再试。", "Still loading the projects on your computer. Try again in a moment."),
            app.pi.protocol.Notice.Tone.Warning,
        )
    }
    val target = when {
        studio == null -> null
        scratchRow -> app.pi.studio.SCRATCH_WORKSPACE
        sameWorkspace -> studio.workspace
        else -> index?.workspaceFor(summary.cwd, scratchFile = false)
    }
    openSessionRow(summary, target, isActive, onOpenChat)
}

internal fun sessionTitleOf(summary: SessionSummary): String =
    displayText(summary.name, summary.firstMessage).ifEmpty { tr("（空会话）", "(Empty session)") }

private fun sessionCountText(
    list: PiSessionViewModel.SessionListState,
    visibleCount: Int = list.rows.size,
): String = when {
    list.loading && list.query.query.isNotBlank() && list.loadTotal > 0 -> tr("搜索 ${list.loaded}/${list.loadTotal}", "${list.loaded}/${list.loadTotal}")
    list.loading && list.query.query.isNotBlank() -> tr("搜索中…", "Searching…")
    list.rows.isEmpty() && list.loading && list.loadTotal > 0 -> tr("读取 ${list.loaded}/${list.loadTotal}", "${list.loaded}/${list.loadTotal}")
    list.rows.isEmpty() && list.loading -> tr("读取中…", "Loading…")
    list.total > visibleCount -> tr("$visibleCount/${list.total} 条", "$visibleCount/${list.total}")
    else -> tr("$visibleCount 条", "$visibleCount")
}

@Composable
private fun SessionsEmpty(
    illustration: PiIllustrationScene,
    title: String,
    body: String,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    onAction: () -> Unit = {},
    progress: Float? = null,
    modifier: Modifier = Modifier,
) {
    val actionSlot: (@Composable () -> Unit)? = when {
        actionLabel != null -> {
            {
                PiChip(
                    text = actionLabel,
                    leadingIcon = actionIcon,
                    selected = true,
                    onClick = onAction,
                )
            }
        }
        progress != null -> {
            {
                Box(
                    Modifier
                        .fillMaxWidth(0.55f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .background(PiTheme.palette.accent),
                    )
                }
            }
        }
        else -> null
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        PiEmptyState(
            illustration = illustration,
            title = title,
            body = body,
            modifier = Modifier.padding(top = 64.dp),
            action = actionSlot,
        )
    }
}

@Composable
internal fun SessionSearchField(query: String, loading: Boolean, onChange: (String) -> Unit, error: String?, modifier: Modifier = Modifier, hint: String = tr("搜索会话、内容或目录…", "Search sessions, content, or folder…")) {
    // 本地独立状态：避免后台全文索引回流触发重组时打断中文拼音 IME 组合态。
    var localInput by remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query.isEmpty() && localInput.isNotEmpty()) localInput = ""
    }
    PiTextField(
        value = localInput,
        onValueChange = { next ->
            localInput = next
            onChange(next)
        },
        modifier = modifier,
        placeholder = hint,
        supporting = error,
        isError = error != null,
        singleLine = true,
        minHeight = 42.dp,
        shape = PiShapes.card,
        leading = {
            PiIcon(
                PiIcons.Search,
                size = PiIconSize.Control,
                tint = if (localInput.isNotEmpty()) PiTheme.palette.accent else PiTheme.palette.muted,
                contentDescription = null,
            )
        },
        trailing = if (loading || localInput.isNotEmpty()) {
            {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (loading) {
                    Text(
                        tr("索引中…", "Indexing…"),
                        style = PiTheme.text.meta,
                        color = PiTheme.palette.accent,
                    )
                }
                if (localInput.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .piClickable(
                                onClickLabel = tr("清除", "Clear"),
                                pressedScale = PiMotion.pressScaleStrong,
                                haptic = PiHaptic.Tick,
                            ) {
                                localInput = ""
                                onChange("")
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        PiIcon(
                            PiIcons.Close,
                            size = PiIconSize.Inline,
                            tint = PiTheme.palette.muted,
                            contentDescription = tr("清除", "Clear"),
                        )
                    }
                }
            }
            }
        } else {
            null
        },
    )
}

/**
 * A drawer session row (openspec sessions-archive-and-chat-pin D9): the slim 2-line row as one
 * segment of its section's hairline-divided card, placed in the page gutter or, under a project
 * folder, beside the folder guide rail. The last row of a section leaves an 8 dp gap below the card.
 */
@Composable
internal fun DrawerSessionRow(
    summary: SessionSummary,
    context: SlimRowContext,
    position: PiCardGroupPosition,
    active: Boolean,
    running: Boolean,
    pinned: Boolean,
    project: SlimRowProject?,
    forkedFrom: String?,
    archiveLabel: String?,
    showPath: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onTrailing: () -> Unit,
    modifier: Modifier = Modifier,
    tree: Boolean = false,
    /** Inside a card that brings its own margins, such as Pinned. */
    contained: Boolean = false,
    /** Inside a project folder: the folder guide rail's color (null outside folders). */
    folderRail: Color? = null,
    /** The last row of its folder, where the rail stops at the card's bottom edge. */
    folderRailLast: Boolean = false,
    /** What the chat asked or last said; the attention section and the Pinned card show it. */
    note: String? = null,
    attention: AttentionKind? = StudioAttention.shown.firstOrNull { it.id == sessionRecordKey(summary.file.path) }?.kind,
    left: Int? = StudioAttention.shown.firstOrNull { it.id == sessionRecordKey(summary.file.path) }?.left,
    work: app.pi.studio.ChatWork? = app.pi.studio.StudioWork.byChat[sessionRecordKey(summary.file.path)],
) {
    val zh = PiLocale.isZh
    val closesCard = position == PiCardGroupPosition.Bottom || position == PiCardGroupPosition.Single
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (folderRail != null) Modifier.sessionFolderRail(folderRail, folderRailLast) else Modifier)
            .then(
                if (contained) Modifier
                else Modifier.padding(
                    start = if (folderRail != null) SESSION_FOLDER_CARD_START else PiSettingsMetrics.pageHorizontal,
                    end = PiSettingsMetrics.pageHorizontal,
                    bottom = if (closesCard) 8.dp else 0.dp,
                ),
            ),
    ) {
        SlimSessionRow(
            title = sessionTitleOf(summary),
            ageText = slimAgeLabel(System.currentTimeMillis() - summary.lastActivityAt, zh),
            countText = "",
            chips = slimRowChips(
                context = context,
                project = project,
                running = running,
                archiveLabel = archiveLabel,
                forkLabel = slimForkLabel(forkedFrom, zh),
                attention = attention,
                left = left,
            ),
            trailing = slimRowTrailing(context),
            onOpen = onOpen,
            onLongPress = onLongPress,
            onTrailing = onTrailing,
            position = position,
            active = active,
            // The Pinned card itself says the row is pinned.
            pinned = pinned && context != SlimRowContext.Pinned,
            named = !summary.name.isNullOrBlank(),
            tree = if (tree) SlimRowTree(summary.depth, summary.isLast, summary.ancestorContinues) else null,
            detail = if (showPath) summary.pathShort else null,
            note = note,
            work = work,
        )
    }
}

/**
 * 项目分组头：柔和文件夹图标槽 + 清晰项目名 + 当前/置顶标记 + 等宽数量胶囊 + GPU 旋转箭头 + 独立的素净 `+`。
 * The fold toggle covers everything except `+`, so tapping `+` never folds or unfolds the group.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceGroupHeader(
    label: String,
    count: Int,
    current: Boolean,
    unavailable: Boolean,
    scratch: Boolean,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onNewSession: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** Opens the folder's archive sheet (openspec sessions-archive-and-chat-pin 2.1). */
    onLongPress: (() -> Unit)? = null,
) {
    val angle by animateFloatAsState(if (collapsed) 0f else 90f, PiMotion.tweenQuick(), label = "group-chevron")
    val pressInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val palette = PiTheme.palette
    val accent = palette.accent
    val isDark = PiTheme.isDark

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PiSettingsMetrics.pageHorizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .then(
                    if (onLongPress == null) {
                        Modifier.piClickable(
                            onClickLabel = if (collapsed) tr("展开", "Expand") else tr("收起", "Collapse"),
                            pressedScale = PiMotion.pressScaleSubtle,
                            haptic = PiHaptic.Tick,
                            onClick = onToggle,
                        )
                    } else {
                        // onToggle ticks itself; the long press opens the archive sheet.
                        Modifier
                            .piPressScale(pressInteraction, pressedScale = PiMotion.pressScaleSubtle)
                            .combinedClickable(
                                interactionSource = pressInteraction,
                                indication = androidx.compose.foundation.LocalIndication.current,
                                onClickLabel = if (collapsed) tr("展开", "Expand") else tr("收起", "Collapse"),
                                onLongClickLabel = tr("项目操作", "Project actions"),
                                onLongClick = onLongPress,
                                onClick = onToggle,
                            )
                    },
                )
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        if (current) {
                            accent.copy(alpha = if (isDark) 0.18f else 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                PiIcon(
                    icon = if (scratch) PiIcons.Lightbulb else PiIcons.FolderOpen,
                    size = PiIconSize.Inline,
                    tint = if (current) accent else palette.muted,
                    contentDescription = null,
                )
            }
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = label,
                    modifier = Modifier.weight(1f, fill = false),
                    style = PiType.rowTitle.copy(
                        fontSize = 13.5.sp,
                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (current) {
                    Text(
                        text = tr("当前项目", "Current"),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent.copy(alpha = if (isDark) 0.16f else 0.10f))
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        style = PiType.label,
                        color = accent,
                        maxLines = 1,
                    )
                } else if (scratch) {
                    Text(
                        text = tr("置顶", "Pinned"),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        style = PiType.label,
                        color = palette.muted,
                        maxLines = 1,
                    )
                }
                if (unavailable) {
                    Text(
                        text = tr("不可用", "Unavailable"),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        style = PiType.label,
                        color = palette.muted,
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = "$count",
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                    .padding(horizontal = 7.dp, vertical = 1.5.dp),
                style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"),
                color = palette.muted,
                maxLines = 1,
            )
            PiIcon(
                icon = PiIcons.ChevronRight,
                modifier = Modifier.graphicsLayer { rotationZ = angle },
                size = PiIconSize.Inline,
                tint = palette.muted,
                contentDescription = null,
            )
        }
        if (onNewSession != null) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .piClickable(
                        onClickLabel = tr("在 $label 中新建会话", "New session in $label"),
                        pressedScale = PiMotion.pressScaleStrong,
                        haptic = PiHaptic.None,
                        onClick = onNewSession,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                PiIcon(
                    icon = PiIcons.Add,
                    size = PiIconSize.Inline,
                    tint = palette.muted,
                    contentDescription = tr("新建会话", "New session"),
                )
            }
        }
    }
}

/**
 * The folder guide rail (openspec sessions-drawer-folder-layout D5): a quiet vertical line in the
 * start gutter under the folder icon's center. On a folder's [last] row it stops at the card's bottom edge.
 */
private fun Modifier.sessionFolderRail(color: Color, last: Boolean): Modifier = drawBehind {
    val x = SESSION_FOLDER_RAIL_X.toPx()
    val bottom = if (last) size.height - 8.dp.toPx() else size.height
    drawLine(color, Offset(x, 0f), Offset(x, bottom.coerceAtLeast(0f)), SESSION_FOLDER_RAIL_WIDTH.toPx(), cap = StrokeCap.Round)
}

/** 柔和主色釉面筛选胶囊：选中态使用克制主色底 + 细描边，避免黑底白字突兀硬块。 */
@Composable
private fun SessionsLoading(loaded: Int, total: Int, modifier: Modifier) {
    val shimmer = rememberPiShimmerPhase()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = PiSettingsMetrics.pageHorizontal, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (total > 0) {
            Text(
                text = tr(
                    "正在读取会话 $loaded/$total…",
                    "Loading sessions $loaded/$total…",
                ),
                style = PiTheme.text.meta.copy(fontFeatureSettings = "tnum"),
                color = PiTheme.palette.muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        PiSkeletonCard(
            rows = 2,
            phase = shimmer,
            showLeading = false,
            showTrailing = true,
        )
        PiSkeletonCard(
            rows = 2,
            phase = shimmer,
            showLeading = false,
            showTrailing = true,
        )
        PiSkeletonCard(
            rows = 2,
            phase = shimmer,
            showLeading = false,
            showTrailing = true,
        )
    }
}

@Composable
internal fun SessionActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String?,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tone = if (destructive) PiTheme.palette.error else MaterialTheme.colorScheme.onSurface
    val iconWellBg = if (destructive) {
        PiTheme.palette.error.copy(alpha = if (enabled) 0.12f else 0.06f)
    } else {
        PiSheetChromeMetrics.sheetControlBg
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .piClickable(
                enabled = enabled,
                pressedScale = PiMotion.pressScaleSubtle,
                haptic = if (destructive) PiHaptic.Reject else PiHaptic.Click,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PiIconTile(
            icon = icon,
            size = 32.dp,
            iconSize = 17.dp,
            tone = if (destructive) PiTheme.palette.error else null,
            containerColor = iconWellBg,
            shape = RoundedCornerShape(9.dp),
            modifier = if (enabled) Modifier else Modifier.graphicsLayer { alpha = 0.45f },
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = PiType.rowTitle,
                color = if (enabled) tone else tone.copy(alpha = 0.45f),
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = PiTheme.text.meta,
                    color = PiTheme.palette.muted,
                )
            }
        }
    }
}

/** An archive the owner can take back from the snackbar until [until]. */
internal class ArchiveUndo(
    val message: String,
    val until: Long = System.currentTimeMillis() + ARCHIVE_UNDO_MS,
    val undo: () -> Unit,
)

/** The Undo bar with its seconds counting down (openspec archive-button-countdown). Ticks recompose only this bar. */
@Composable
internal fun ArchiveUndoBar(undo: ArchiveUndo, onDone: () -> Unit, modifier: Modifier = Modifier) {
    var left by remember(undo) { mutableStateOf(undoSecondsLeft(undo.until, System.currentTimeMillis())) }
    LaunchedEffect(undo) {
        while (true) {
            val now = System.currentTimeMillis()
            left = undoSecondsLeft(undo.until, now)
            if (left == 0) break
            // To the next whole second, so a late wake-up does not add up.
            delay((undo.until - now - (left - 1) * 1_000L).coerceAtLeast(1L))
        }
        onDone()
    }
    if (left == 0) return
    WorkspaceSnackBar(
        message = WorkspaceSnack(undo.message, StateTone.Muted),
        modifier = modifier,
        action = WorkspaceSnackAction(tr("撤销 · $left 秒", "Undo · ${left}s")) {
            undo.undo()
            onDone()
        },
    )
}


/**
 * The quiet bottom `Archived · …` row (openspec sessions-archive-and-chat-pin D3): a muted archive
 * icon, the counts and a chevron. Only rendered when something is archived.
 */
@Composable
internal fun ArchivedFooterRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PiSettingsMetrics.pageHorizontal)
            .padding(top = 4.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .piClickable(
                onClickLabel = tr("查看已归档", "Show archived"),
                pressedScale = PiMotion.pressScaleSubtle,
                haptic = PiHaptic.None,
                onClick = onClick,
            )
            .testTag("sessions-archived-footer")
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            PiIcon(icon = PiIcons.Archive, size = PiIconSize.Inline, tint = palette.dim, contentDescription = null)
        }
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = PiType.rowTitle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
            color = palette.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        PiIcon(icon = PiIcons.ChevronRight, size = PiIconSize.Inline, tint = palette.dim, contentDescription = null)
    }
}

/**
 * A project folder's long-press sheet (openspec sessions-archive-and-chat-pin 2.1): Archive or
 * Unarchive project. Scratch and the current project show Archive disabled with the reason;
 * `Archive repo & worktrees` appears only when sibling worktrees can be archived too.
 */
@Composable
private fun ProjectArchiveSheet(
    group: SessionGroup,
    options: ProjectArchiveOptions,
    onDismiss: () -> Unit,
    onArchive: () -> Unit,
    onArchiveFamily: () -> Unit,
    onUnarchive: () -> Unit,
) {
    PiSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = PiSettingsMetrics.pageHorizontal,
                    end = PiSettingsMetrics.pageHorizontal,
                    top = PiSettingsMetrics.sheetHeadTop,
                    bottom = PiSettingsMetrics.sheetHeadBottom,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PiIcon(
                    icon = if (group.scratch) PiIcons.Lightbulb else PiIcons.FolderOpen,
                    size = PiIconSize.Control,
                    tint = PiTheme.palette.muted,
                    contentDescription = null,
                )
                Text(
                    group.label,
                    modifier = Modifier.weight(1f, fill = false),
                    style = PiType.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                buildString {
                    append(tr("${group.rows.size} 个会话", if (group.rows.size == 1) "1 session" else "${group.rows.size} sessions"))
                    if (group.cwd.isNotBlank()) append(" · ").append(group.cwd)
                },
                modifier = Modifier.padding(top = PiSettingsMetrics.supportingGap),
                style = PiTheme.text.monoSmall,
                color = PiTheme.palette.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val sheetCardBg = PiSheetChromeMetrics.sheetCardBg
        PiCardGroup(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PiSettingsMetrics.pageHorizontal)
                .padding(bottom = 16.dp),
        ) {
            item(key = "project-archive", containerColor = sheetCardBg, contentPadding = PaddingValues(0.dp)) {
                if (options.archived) {
                    SessionActionRow(
                        icon = PiIcons.ArchiveRestore,
                        label = tr("取消归档项目", "Unarchive project"),
                        subtitle = tr("把项目和它的会话放回列表", "Return the project and its sessions to the drawer"),
                        onClick = onUnarchive,
                    )
                } else {
                    SessionActionRow(
                        icon = PiIcons.Archive,
                        label = tr("归档项目", "Archive project"),
                        subtitle = when (options.block) {
                            ProjectArchiveBlock.Scratch -> tr("草稿区不能归档，可以逐个归档其中的旧会话", "Scratch can't be archived. Archive its old sessions one by one")
                            ProjectArchiveBlock.Current -> tr("这是当前项目，先切换到别的项目再归档", "This is the current project. Switch to another one first")
                            ProjectArchiveBlock.NoFolder -> tr("这组会话没有项目文件夹", "These sessions have no project folder")
                            null -> tr("从列表隐藏，不删除任何会话；搜索仍能找到", "Hide from the drawer without deleting anything; search still finds it")
                        },
                        enabled = options.canArchive,
                        onClick = onArchive,
                    )
                }
            }
            if (options.familyCwds.isNotEmpty()) {
                item(key = "project-archive-family", containerColor = sheetCardBg, contentPadding = PaddingValues(0.dp)) {
                    val n = options.familyCwds.size
                    SessionActionRow(
                        icon = PiIcons.FolderZip,
                        label = tr("归档仓库和工作树", "Archive repo & worktrees"),
                        subtitle = tr("归档同一仓库下的全部 $n 个文件夹", "Archive all $n folders that share this repo"),
                        onClick = onArchiveFamily,
                    )
                }
            }
        }
    }
}

private val SESSION_CARD_SHAPE = RoundedCornerShape(14.dp)

/** Folder icon center: the header's page inset + 4 dp inner pad + half the 24 dp folder tile. */
private val SESSION_FOLDER_RAIL_X: Dp = PiSettingsMetrics.pageHorizontal + 16.dp
private val SESSION_FOLDER_RAIL_WIDTH = 1.5.dp
/** Gap from the folder rail to the start of the session cards inside the folder. */
private val SESSION_FOLDER_INDENT = 14.dp
private val SESSION_FOLDER_CARD_START: Dp = SESSION_FOLDER_RAIL_X + SESSION_FOLDER_INDENT

/** The name of a part of the list. */
@Composable
private fun SessionsPart(title: String, modifier: Modifier) = Text(
    title, modifier.fillMaxWidth().padding(horizontal = PiSettingsMetrics.pageHorizontal).padding(start = 4.dp, top = 10.dp, bottom = 8.dp).semantics { heading() },
    style = PiType.caption.copy(fontWeight = FontWeight.SemiBold), color = PiTheme.palette.muted,
)

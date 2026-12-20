package app.pi.ui.screens

import app.pi.studio.chat.openSessionRow
import app.pi.studio.chat.openFreshStudioSession
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
    Tree;

    val label: String
        get() = when (this) {
            List -> tr("会话", "Sessions")
            Tree -> tr("会话树", "Tree")
        }
}

/**
 * 旗舰会话与会话树面板：
 *  - 列表页常驻极简陶瓷搜索框（零额外点击直达搜索）+ 柔和筛选胶囊 + 右对齐等宽计数；
 *  - 独立 14dp 呼吸感会话卡片，当前会话带柔和主色釉面与状态标识，一眼定位；
 *  - 标题行右对齐相对时间，次行承载条数/项目/分支标签与紧凑操作键，信息层次清晰不拥挤；
 *  - 分支模式在卡片外侧绘制柔和圆角折线轨道，不侵占正文排版；
 *  - 严格保留全部防回退不变量：常驻 VM 缓存秒开、0 消息新会话即时置顶、局部进度不抹除缓存、
 *    中文拼音 IME 独立状态、搜索态保持官方相关度平铺排序、多路径 CWD 兼容。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SessionsScreen(
    contentPadding: PaddingValues,
    session: PiSessionViewModel,
    onOpenChat: () -> Unit,
    onBack: () -> Unit,
    initialView: SessionsView = SessionsView.List,
) {
    val list by session.sessionList.collectAsStateWithLifecycle()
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
    var viewIndex by rememberSaveable { mutableIntStateOf(initialView.ordinal) }
    var menuOpen by remember { mutableStateOf(false) }

    var treeSearchOpen by rememberSaveable { mutableStateOf(false) }
    var treeShowStamps by rememberSaveable { mutableStateOf(false) }
    var treeJumpCurrentTick by remember { mutableIntStateOf(0) }
    var currentProjectOnly by rememberSaveable { mutableStateOf(false) }

    val view = SessionsView.entries.getOrNull(viewIndex) ?: SessionsView.List
    LaunchedEffect(initialView) { viewIndex = initialView.ordinal }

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

    val context = LocalContext.current
    val labelsKey = Triple(sessionSlice.workspaceGuestPath, uniqueRows.size, uniqueRows.firstOrNull()?.file?.name)
    val workspaceLabels by produceState(emptyMap<String, String>(), labelsKey) {
        value = withContext(Dispatchers.IO) { WorkspaceStore.labels(context) }
    }
    val workspacesRoot = remember(sessionSlice.workspaceGuestPath) { session.guestProjectsRoot() }
    val activeGuestHome = remember(sessionSlice.workspaceGuestPath) { session.guestHome() }
    val currentCwds = remember(sessionSlice.workspaceGuestPath, sessionSlice.workspaceHostPath) {
        buildList {
            add(WorkspaceChoice.canonicalSessionCwd(sessionSlice.workspaceGuestPath))
            sessionSlice.workspaceHostPath?.let { host ->
                add(WorkspaceChoice.canonicalSessionCwd(host))
            }
        }.distinct()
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
    val studio = app.pi.studio.activeStudio()
    val studioIndex by produceState<app.pi.studio.StudioWorkspaceIndex?>(null, studio) {
        value = studio?.let { link ->
            withContext(Dispatchers.IO) {
                runCatching { app.pi.studio.StudioWorkspaceIndex(link.api.workspaces()) }.getOrNull()
            }
        }
    }
    val liveRunningFiles by produceState<Set<String>>(emptySet(), studio, uniqueRows.size) {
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
    // Running Studio sessions, by drawer key, so auto-archive never hides a reply in flight.
    val runningSessionKeys = remember(uniqueRows, liveRunningFiles) {
        if (liveRunningFiles.isEmpty()) {
            emptySet()
        } else {
            uniqueRows.mapNotNullTo(HashSet()) { r ->
                r.file.absolutePath.takeIf { session.guestSessionPath(r.file) in liveRunningFiles }
            }
        }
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
    val allGroups = remember(uniqueRows, currentCwds, workspaceLabels, activeFile, list.query.query, list.query.namedOnly, studioIndex, projectSort, currentIsScratch) {
        val unfiltered = list.query.query.isBlank() && !list.query.namedOnly
        buildSessionGroups(
            rows = uniqueRows,
            currentCwds = currentCwds,
            workspacesRoot = workspacesRoot,
            labels = workspaceLabels,
            activeFile = activeFile,
            withEmptyCurrent = unfiltered,
            projectSort = projectSort,
        ).let { groups ->
            if (studio == null) {
                groups
            } else {
                withStudioWorkspaces(
                    groups,
                    studioIndex,
                    projectSort = projectSort,
                    withEmptyScratch = unfiltered,
                    currentIsScratch = currentIsScratch,
                )
            }
        }
    }
    // The current project opens unfolded whenever it becomes current (D3); Scratch has its own rule.
    val currentProjectCwds = remember(allGroups, currentCwds) {
        (currentCwds + allGroups.filter { it.current && !it.scratch }.map { it.cwd }).toSet()
    }
    LaunchedEffect(currentProjectCwds) {
        val folded = SessionGroupCollapse.collapsed
        if (folded.any { it in currentProjectCwds }) SessionGroupCollapse.collapsed = folded - currentProjectCwds
    }
    val visibleGroups = remember(allGroups, currentProjectOnly) { visibleSessionGroups(allGroups, currentProjectOnly) }
    // Pinned resolves before the archive partition, so pins inside rolled-up folders stay reachable.
    val pinnedEntries = remember(pinnedKeys, visibleGroups) { resolvePinnedSessions(pinnedKeys, visibleGroups) }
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
    val activeVisibleGroups = remember(archivePartition, currentProjectOnly) {
        visibleSessionGroups(archivePartition.active, currentProjectOnly)
    }
    val activeVisibleRowCount = remember(activeVisibleGroups) { activeVisibleGroups.sumOf { it.rows.size } }
    val archivedFooter = remember(archivePartition) { archivedFooterCounts(archivePartition) }
    val groupOfKey = remember(allGroups) {
        HashMap<String, SessionGroup>().also { map ->
            for (g in allGroups) for (r in g.rows) map.putIfAbsent(r.file.absolutePath, g)
        }
    }
    LaunchedEffect(archiveUndo) {
        if (archiveUndo != null) {
            delay(ARCHIVE_UNDO_MS)
            archiveUndo = null
        }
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
        val index = studioIndex
        val scratchRow = app.pi.studio.isScratchSessionFile(summary.file)
        val sameWorkspace = groupCurrent && (scratchRow == (studio?.workspace == app.pi.studio.SCRATCH_WORKSPACE))
        if (studio != null && index == null && !sameWorkspace && !scratchRow) {
            return session.pushNotice(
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
        session.openSessionRow(summary, target, isActive, onOpenChat)
    }

    val tree = list.query.sort == SessionSort.Threaded && list.query.query.isBlank()
    val listState = rememberLazyListState()
    val played = remember { mutableSetOf<Any>() }
    val listScrolled by remember {
        computedStateOf { listState.canScrollBackward }
    }
    var treeScrolled by remember { mutableStateOf(false) }

    // Return swipe: sessions opens with a right swipe from the chat, so a left swipe goes back.
    val backLatest by androidx.compose.runtime.rememberUpdatedState(onBack)
    val returnSwipePx = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .settingsPageTopInset(contentPadding)
            .pointerInput(returnSwipePx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Main)
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Main)
                        if (event.changes.size > 1) return@awaitEachGesture
                        val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        if (!change.pressed || change.isConsumed) return@awaitEachGesture
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (dx > viewConfiguration.touchSlop) return@awaitEachGesture
                        if (kotlin.math.abs(dy) > viewConfiguration.touchSlop && kotlin.math.abs(dy) > -dx * 0.9f) return@awaitEachGesture
                        if (-dx >= returnSwipePx && -dx > kotlin.math.abs(dy) * 1.6f) {
                            change.consume()
                            PiTactile.click(hostView)
                            backLatest()
                            return@awaitEachGesture
                        }
                    }
                }
            },
    ) {
        PiTopBar(
            onBack = onBack,
            scrolled = if (view == SessionsView.List) listScrolled else treeScrolled,
            titleContent = {
                PiSeg(
                    options = SessionsView.entries.map { it.label },
                    selectedIndex = view.ordinal,
                    onSelect = { index ->
                        val item = SessionsView.entries[index]
                        viewIndex = item.ordinal
                        if (item == SessionsView.Tree) session.refreshTree()
                    },
                )
            },
            actions = {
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
                }
                Box {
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
                                if (view == SessionsView.List) {
                                    add(
                                        PiMenuItem(
                                            if (list.showPath) tr("隐藏文件路径", "Hide file paths") else tr("显示文件路径", "Show file paths"),
                                        ) {
                                            menuOpen = false
                                            session.toggleSessionPath()
                                        },
                                    )
                                    add(
                                        PiMenuItem(tr("导入会话 (.jsonl)", "Import session (.jsonl)")) {
                                            menuOpen = false
                                            importPicker.launch("*/*")
                                        },
                                    )
                                    add(
                                        PiMenuItem(tr("刷新会话列表", "Refresh sessions")) {
                                            menuOpen = false
                                            session.refreshSessions()
                                        },
                                    )
                                } else {
                                    add(
                                        PiMenuItem(
                                            if (treeShowStamps) tr("隐藏书签时间", "Hide label timestamps") else tr("显示书签时间", "Show label timestamps"),
                                        ) {
                                            menuOpen = false
                                            treeShowStamps = !treeShowStamps
                                        },
                                    )
                                    add(
                                        PiMenuItem(tr("刷新会话树", "Refresh session tree")) {
                                            menuOpen = false
                                            session.refreshTree()
                                        },
                                    )
                                }
                            },
                        )
                    }
                }
            },
        )
        AnimatedContent(
            targetState = view,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val toTree = targetState == SessionsView.Tree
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
            if (activeView == SessionsView.Tree) {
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
                    bottomPadding = contentPadding.calculateBottomPadding(),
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
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    val searching = list.query.query.isNotBlank()

                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        val rows = remember(uniqueRows, currentProjectOnly, currentCwds) {
                            if (!currentProjectOnly) uniqueRows
                            else uniqueRows.filter { it.cwd.trimEnd('/') in currentCwds }
                        }
                        val noQuery = list.query.query.isBlank()
                        when {
                            uniqueRows.isEmpty() && list.loading -> SessionsLoading(list.loaded, list.loadTotal)
                            uniqueRows.isEmpty() && list.failed -> SessionsEmpty(
                                illustration = PiIllustrationScene.Network,
                                title = tr("读不到会话列表", "Failed to load sessions"),
                                body = "",
                                actionLabel = tr("重试", "Retry"),
                                actionIcon = PiIcons.Refresh,
                                onAction = { session.refreshSessions() },
                            )
                            uniqueRows.isEmpty() && list.queryError != null -> SessionsEmpty(
                                illustration = PiIllustrationScene.Search,
                                title = tr("搜索写法有误", "Invalid search syntax"),
                                body = "",
                                actionLabel = tr("清空搜索", "Clear search"),
                                actionIcon = PiIcons.Close,
                                onAction = { session.setSessionQuery("") },
                            )
                            uniqueRows.isEmpty() && noQuery && list.query.namedOnly -> SessionsEmpty(
                                illustration = PiIllustrationScene.Search,
                                title = tr("没有已命名的会话", "No named sessions"),
                                body = "",
                                actionLabel = tr("显示全部会话", "Show all sessions"),
                                onAction = { session.setSessionNamedOnly(false) },
                            )
                            uniqueRows.isEmpty() && noQuery -> SessionsEmpty(
                                illustration = PiIllustrationScene.Sessions,
                                title = tr("还没有会话", "No sessions yet"),
                                body = "",
                            )
                            searching && rows.isEmpty() -> SessionsEmpty(
                                illustration = PiIllustrationScene.Search,
                                title = tr("没有匹配的会话", "No matching sessions"),
                                body = "",
                                actionLabel = if (currentProjectOnly) tr("查看全部项目", "Show all projects") else tr("清空筛选", "Clear filters"),
                                actionIcon = if (currentProjectOnly) PiIcons.FolderOpen else PiIcons.Close,
                                onAction = {
                                    if (currentProjectOnly) {
                                        currentProjectOnly = false
                                    } else {
                                        session.setSessionQuery("")
                                        if (list.query.namedOnly) session.setSessionNamedOnly(false)
                                    }
                                },
                            )
                            noQuery && visibleGroups.isEmpty() -> SessionsEmpty(
                                illustration = PiIllustrationScene.Project,
                                title = tr("当前项目暂无会话", "No sessions in this project"),
                                body = "",
                                actionLabel = tr("查看全部项目", "Show all projects"),
                                onAction = { currentProjectOnly = false },
                            )
                            else -> LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    top = 2.dp,
                                    bottom = PiSpacing.scrollBottom,
                                ),
                            ) {
                                if (searching) {
                                    // 对照官方 SDK：搜索态严格保留相关度/时间平铺排序，不打散分组。
                                    itemsIndexed(rows, key = { _, r -> r.file.absolutePath }, contentType = { _, _ -> "session_row" }) { index, summary ->
                                        val isActive = summary.isCurrent || (activeFile != null && summary.file.name == activeFile)
                                        val wsLabel = studioIndex?.nameFor(summary.cwd) ?: WorkspaceChoice.sessionGroupLabel(
                                            summary.cwd.trimEnd('/'),
                                            workspacesRoot,
                                            workspaceLabels,
                                        )
                                        SessionCardItem(
                                            modifier = Modifier
                                                .piStagger(index = index, key = summary.file.absolutePath, played = played)
                                                .padding(bottom = 8.dp),
                                            summary = summary,
                                            active = isActive,
                                            pinned = summary.file.absolutePath in pinnedKeySet,
                                            tree = false,
                                            showPath = list.showPath,
                                            forkedFrom = forkParentNames[summary.file.absolutePath],
                                            workspaceTag = wsLabel,
                                            // Archived hits stay in search with a muted pill (D4).
                                            archiveLabel = archivePartition.reasonFor(summary)?.let(::archiveReasonLabel),
                                            onOpen = {
                                                openSummary(summary, isActive, WorkspaceChoice.canonicalSessionCwd(summary.cwd) in currentCwds)
                                            },
                                            onLongPress = {
                                                PiTactile.longPress(hostView)
                                                actions = summary
                                            },
                                        )
                                    }
                                } else {
                                    if (pinnedEntries.isNotEmpty()) {
                                        item(key = "pinned-section", contentType = "pinned_section") {
                                            PinnedSessionsSection(
                                                entries = pinnedEntries,
                                                activeFile = activeFile,
                                                activeTurnRunning = session.isTurnRunning(),
                                                liveRunningFiles = liveRunningFiles,
                                                guestPathOf = session::guestSessionPath,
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
                                    activeVisibleGroups.forEachIndexed { groupIndex, group ->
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
                                                        if (onNewInGroup != null) {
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
                                            val isActive = summary.isCurrent || (activeFile != null && summary.file.name == activeFile)
                                            SessionCardItem(
                                                modifier = Modifier.piStagger(index = index, key = summary.file.absolutePath, played = played),
                                                summary = summary,
                                                active = isActive,
                                                pinned = summary.file.absolutePath in pinnedKeySet,
                                                tree = tree,
                                                folderRail = railColor,
                                                folderRailLast = index == group.rows.lastIndex,
                                                showPath = list.showPath,
                                                forkedFrom = if (tree) null else forkParentNames[summary.file.absolutePath],
                                                onOpen = { openSummary(summary, isActive, group.current) },
                                                onLongPress = {
                                                    PiTactile.longPress(hostView)
                                                    actions = summary
                                                },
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
                        archiveUndo?.let { undo ->
                            WorkspaceSnackBar(
                                message = WorkspaceSnack(undo.message, StateTone.Muted),
                                modifier = Modifier.align(Alignment.BottomCenter),
                                action = WorkspaceSnackAction(tr("撤销", "Undo")) {
                                    undo.undo()
                                    archiveUndo = null
                                },
                            )
                        }
                    }
                    // 轻量单行筛选胶囊 + 右端等宽计数
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = PiSettingsMetrics.pageHorizontal,
                                end = PiSettingsMetrics.pageHorizontal,
                                top = 8.dp,
                                bottom = 6.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            if (allGroups.size > 1 || currentProjectOnly) {
                                SessionFilterPill(
                                    text = if (currentProjectOnly) tr("当前项目", "Current") else tr("全部项目", "All projects"),
                                    icon = PiIcons.FolderOpen,
                                    active = currentProjectOnly,
                                    onClick = { currentProjectOnly = !currentProjectOnly },
                                )
                            }
                            if (!searching && !currentProjectOnly && allGroups.count { !it.scratch && !it.current } >= 2) {
                                val alphabetical = projectSort == ProjectGroupSort.Alphabetical
                                SessionFilterPill(
                                    text = if (alphabetical) tr("项目：A–Z", "Projects: A–Z") else tr("项目：最近", "Projects: Recent"),
                                    icon = if (alphabetical) PiIcons.Sort else PiIcons.Schedule,
                                    active = alphabetical,
                                    onClick = {
                                        SessionGroupCollapse.projectSort =
                                            if (alphabetical) ProjectGroupSort.Recent else ProjectGroupSort.Alphabetical
                                    },
                                )
                            }
                            val effectiveSort = if (!searching && list.query.sort == SessionSort.Relevance) {
                                SessionSort.Threaded
                            } else {
                                list.query.sort
                            }
                            SessionFilterPill(
                                text = when (effectiveSort) {
                                    SessionSort.Threaded -> if (searching) tr("按时间", "Recent") else tr("按分支", "Threaded")
                                    SessionSort.Recent -> tr("按时间", "Recent")
                                    SessionSort.Relevance -> tr("最相关", "Relevance")
                                },
                                icon = when (effectiveSort) {
                                    SessionSort.Threaded -> if (searching) PiIcons.Schedule else PiIcons.Tree
                                    SessionSort.Recent -> PiIcons.Schedule
                                    SessionSort.Relevance -> PiIcons.Sort
                                },
                                active = false,
                                onClick = {
                                    val next = if (searching) {
                                        if (effectiveSort == SessionSort.Relevance) SessionSort.Recent else SessionSort.Relevance
                                    } else {
                                        if (effectiveSort == SessionSort.Threaded) SessionSort.Recent else SessionSort.Threaded
                                    }
                                    session.setSessionSort(next)
                                },
                            )
                            SessionFilterPill(
                                text = tr("已命名", "Named"),
                                icon = PiIcons.Bookmark,
                                active = list.query.namedOnly,
                                onClick = { session.setSessionNamedOnly(!list.query.namedOnly) },
                            )
                        }
                        Spacer(Modifier.width(PiSpacing.inline))
                        val searchFilteredRows = remember(uniqueRows, currentProjectOnly, currentCwds) {
                            if (!currentProjectOnly) uniqueRows
                            else uniqueRows.filter { it.cwd.trimEnd('/') in currentCwds }
                        }
                        Text(
                            text = sessionCountText(
                                list = list,
                                // Not searching: the active sessions shown above; archived ones sit behind the footer row (D7).
                                visibleCount = if (searching) searchFilteredRows.size else activeVisibleRowCount,
                            ),
                            style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"),
                            color = if (list.loading) PiTheme.palette.accent else PiTheme.palette.dim,
                            maxLines = 1,
                        )
                    }


                    // Every list control sits at the bottom, within thumb reach: filters, then search and +.
                    SessionsDock(
                        query = list.query.query,
                        loading = list.loading && searching,
                        error = list.queryError,
                        onQueryChange = session::setSessionQuery,
                        onNewSession = {
                            PiTactile.click(hostView)
                            keyboard?.hide()
                            session.newSession()
                            onOpenChat()
                        },
                        bottomInset = contentPadding.calculateBottomPadding(),
                    )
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
            val actingPinned = actingKey in pinnedKeySet
            val actingGroup = groupOfKey[actingKey]
            val actingReason = archivePartition.reasons[actingKey]
            val actingProjectArchived = actingGroup != null && !actingGroup.scratch &&
                WorkspaceChoice.canonicalSessionCwd(actingGroup.cwd) in archivedProjectCwds
            val archiveAction = sessionArchiveAction(
                isCurrent = actingIsCurrent,
                reason = actingReason,
                projectArchived = actingProjectArchived,
                manuallyArchived = actingKey in archivedSessionKeys,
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
                            tr("从顶部置顶区移除，仍保留在所属项目中", "Remove from the top Pinned section; stays in its project")
                        } else {
                            tr("固定到会话列表最上方，方便快速切换", "Keep at the top of the Sessions drawer for quick access")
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
                            subtitle = tr("这是当前打开的会话，先切换到别的会话再归档", "This session is open. Switch to another one to archive it"),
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
                    ArchiveBadgeAction.KeepPinned -> if (key !in pinnedKeySet) PinnedSessionsStore.toggle(context, key)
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

private fun sessionTitleOf(summary: SessionSummary): String =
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
) {
    val actionSlot: (@Composable () -> Unit)? = when {
        actionLabel != null -> {
            {
                SessionFilterPill(
                    text = actionLabel,
                    icon = actionIcon,
                    active = true,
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
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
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
private fun SessionSearchField(query: String, loading: Boolean, onChange: (String) -> Unit, error: String?, modifier: Modifier = Modifier) {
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
        placeholder = tr("搜索会话、内容或目录…", "Search sessions, content, or folder…"),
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
 * 独立陶瓷会话卡片：
 *  - 当前会话使用柔和主色釉面 + 清晰细描边 + 轻抬升，一眼识别；
 *  - 第一行左标题右相对时间（tnum），第二行元信息 + 紧凑胶囊操作键，杜绝右侧大块空白挤压正文；
 *  - 分支模式下在卡片外侧绘制柔和圆角折线轨道，卡片内部始终保持干净排版。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionCardItem(
    summary: SessionSummary,
    active: Boolean,
    tree: Boolean,
    showPath: Boolean,
    forkedFrom: String?,
    workspaceTag: String? = null,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    /** Inside a project folder: the folder guide rail's color (null for flat search rows). */
    folderRail: Color? = null,
    /** The last row of its folder, where the rail stops at the card's bottom edge. */
    folderRailLast: Boolean = false,
    /** Muted archive pill (`Archived`, `Auto > 30d`) on archived search hits; null when not archived. */
    archiveLabel: String? = null,
) {
    val isDark = PiTheme.isDark
    val palette = PiTheme.palette
    val accent = palette.accent
    val levels = if (tree) summary.depth.coerceAtMost(3) else 0
    val lineColor = palette.borderMuted.copy(alpha = if (isDark) 0.65f else 0.78f)
    val named = !summary.name.isNullOrBlank()
    val zh = PiLocale.isZh
    val title = sessionTitleOf(summary)
    val ageText = sessionAgeLabel(System.currentTimeMillis() - summary.lastActivityAt, zh)
    val baseSurface = MaterialTheme.colorScheme.surfaceContainerLow
    val cardBg = if (active) {
        lerp(baseSurface, accent, if (isDark) 0.11f else 0.065f)
    } else {
        baseSurface
    }
    val cardBorder = if (active) {
        accent.copy(alpha = if (isDark) 0.42f else 0.36f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.42f else 0.62f)
    }
    val treeIndent = SESSIONS_TREE_UNIT * levels

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (folderRail != null) Modifier.sessionFolderRail(folderRail, folderRailLast) else Modifier)
            .padding(
                start = if (folderRail != null) SESSION_FOLDER_CARD_START else PiSettingsMetrics.pageHorizontal,
                end = PiSettingsMetrics.pageHorizontal,
            )
            // Fork connectors are drawn from here, inside the folder indent, clear of the folder rail.
            .drawBehind {
                if (levels > 0) {
                    val unit = SESSIONS_TREE_UNIT.toPx()
                    val stroke = 1.25.dp.toPx()
                    val cardMid = (size.height - 8.dp.toPx()) / 2f
                    val r = 6.dp.toPx()
                    summary.ancestorContinues.forEachIndexed { i, continues ->
                        if (i in 1 until levels && continues) {
                            val x = (i - 0.5f) * unit
                            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), stroke, cap = StrokeCap.Round)
                        }
                    }
                    val x = (levels - 0.5f) * unit
                    val endX = levels * unit - 3.dp.toPx()
                    if (!summary.isLast) {
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), stroke, cap = StrokeCap.Round)
                        drawLine(lineColor, Offset(x, cardMid), Offset(endX, cardMid), stroke, cap = StrokeCap.Round)
                    } else {
                        val elbow = Path().apply {
                            moveTo(x, 0f)
                            lineTo(x, (cardMid - r).coerceAtLeast(0f))
                            quadraticTo(x, cardMid, (x + r).coerceAtMost(endX), cardMid)
                            lineTo(endX, cardMid)
                        }
                        drawPath(elbow, color = lineColor, style = Stroke(width = stroke, cap = StrokeCap.Round))
                    }
                }
            }
            .padding(start = treeIndent, bottom = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .piSurface(
                    depth = if (active) PiDepth.Raised else PiDepth.Card,
                    shape = SESSION_CARD_SHAPE,
                    containerColor = cardBg,
                    borderColor = cardBorder,
                    borderWidth = if (active) 1.dp else PiSpacing.hairlineThin,
                )
                .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // Row 1：主标题 + 命名标记 + 右对齐相对时间
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (active) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                    }
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f, fill = false),
                        style = PiType.rowTitle.copy(
                            fontWeight = if (active || named) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (pinned) {
                        PiIcon(
                            icon = PiIcons.Pin,
                            size = PiIconSize.Inline,
                            tint = if (active) accent else palette.muted,
                            contentDescription = tr("已置顶", "Pinned"),
                        )
                    }
                    if (named) {
                        PiIcon(
                            icon = PiIcons.Bookmark,
                            size = PiIconSize.Inline,
                            tint = if (active) accent else palette.muted,
                            contentDescription = tr("已命名", "Named"),
                        )
                    }
                }
                Text(
                    text = ageText,
                    modifier = Modifier.padding(top = 2.dp),
                    style = PiType.caption.copy(fontFeatureSettings = "tnum"),
                    color = if (active) accent.copy(alpha = 0.88f) else palette.muted,
                    maxLines = 1,
                )
            }

            // Row 2：清晰元信息标签 + 紧凑操作按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (active) {
                        Text(
                            text = tr("当前对话", "Active"),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(accent.copy(alpha = if (isDark) 0.18f else 0.13f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            style = PiType.label.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = summary.messageCount.toString() + tr(" 条消息", if (summary.messageCount == 1) " msg" else " msgs"),
                        style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.muted,
                        maxLines = 1,
                    )
                    if (archiveLabel != null) SessionArchivePill(archiveLabel)
                    if (!workspaceTag.isNullOrBlank()) {
                        SessionTag(
                            text = workspaceTag,
                            icon = PiIcons.FolderOpen,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (forkedFrom != null) {
                        SessionTag(
                            text = if (forkedFrom.length > 10) tr("分支", "Fork") else tr("自 $forkedFrom", "From $forkedFrom"),
                            icon = PiIcons.Tree,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) {
                                accent.copy(alpha = if (isDark) 0.14f else 0.10f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                            },
                        )
                        .piClickable(
                            onClickLabel = tr("会话操作", "Session actions"),
                            pressedScale = PiMotion.pressScaleStrong,
                            haptic = PiHaptic.Tick,
                            onClick = onLongPress,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    PiIcon(
                        icon = PiIcons.MoreHorizontal,
                        size = PiIconSize.Inline,
                        tint = if (active) accent else palette.muted,
                        contentDescription = tr("更多操作", "More actions"),
                    )
                }
            }

            if (showPath) {
                Text(
                    summary.pathShort,
                    style = PiType.monoSmall,
                    color = palette.dim,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Compact 1-line Pinned sessions section at the very top of the drawer (openspec
 * sessions-drawer-pinned-section). Uses one grouped card with hairline dividers, inline project
 * and Active/Replying chips, a dedicated trailing unpin target, and no left vertical accent bar.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedSessionsSection(
    entries: List<PinnedSessionEntry>,
    activeFile: String?,
    activeTurnRunning: Boolean,
    liveRunningFiles: Set<String>,
    guestPathOf: (java.io.File) -> String?,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onOpen: (PinnedSessionEntry, Boolean) -> Unit,
    onLongPress: (PinnedSessionEntry) -> Unit,
    onUnpin: (PinnedSessionEntry) -> Unit,
) {
    val angle by animateFloatAsState(if (collapsed) 0f else 90f, PiMotion.tweenQuick(), label = "pinned-chevron")
    val palette = PiTheme.palette
    val accent = palette.accent
    val isDark = PiTheme.isDark
    val baseSurface = MaterialTheme.colorScheme.surfaceContainerLow
    val cardBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.42f else 0.62f)
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.34f else 0.48f)
    val hasActive = entries.any { e -> e.summary.isCurrent || (activeFile != null && e.summary.file.name == activeFile) }
    val railColor = if (hasActive) {
        accent.copy(alpha = if (isDark) 0.36f else 0.28f)
    } else {
        palette.borderMuted.copy(alpha = if (isDark) 0.55f else 0.65f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (collapsed) 4.dp else 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PiSettingsMetrics.pageHorizontal)
                .padding(bottom = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .piClickable(
                    onClickLabel = if (collapsed) tr("展开置顶", "Expand pinned") else tr("收起置顶", "Collapse pinned"),
                    pressedScale = PiMotion.pressScaleSubtle,
                    haptic = PiHaptic.Tick,
                    onClick = onToggle,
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
                        if (hasActive) {
                            accent.copy(alpha = if (isDark) 0.18f else 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                PiIcon(
                    icon = PiIcons.Pin,
                    size = PiIconSize.Inline,
                    tint = if (hasActive) accent else palette.muted,
                    contentDescription = null,
                )
            }
            Text(
                text = tr("置顶会话", "Pinned"),
                modifier = Modifier.weight(1f),
                style = PiType.rowTitle.copy(
                    fontSize = 13.5.sp,
                    fontWeight = if (hasActive) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (hasActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${entries.size}",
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
        if (!collapsed) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .sessionFolderRail(railColor, last = true)
                    .padding(start = SESSION_FOLDER_CARD_START, end = PiSettingsMetrics.pageHorizontal)
                    .padding(bottom = 8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .piSurface(
                            depth = PiDepth.Card,
                            shape = SESSION_CARD_SHAPE,
                            containerColor = baseSurface,
                            borderColor = cardBorder,
                            borderWidth = PiSpacing.hairlineThin,
                        ),
                ) {
                entries.forEachIndexed { index, entry ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .height(PiSpacing.hairlineThin)
                                .background(dividerColor),
                        )
                    }
                    val summary = entry.summary
                    val isActive = summary.isCurrent || (activeFile != null && summary.file.name == activeFile)
                    val guestPath = remember(summary.file) { guestPathOf(summary.file) }
                    val isRunning = (isActive && activeTurnRunning) || (guestPath != null && guestPath in liveRunningFiles)
                    val rowBg = if (isActive) {
                        lerp(baseSurface, accent, if (isDark) 0.11f else 0.065f)
                    } else {
                        Color.Transparent
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                            .combinedClickable(
                                onClick = { onOpen(entry, isActive) },
                                onLongClick = { onLongPress(entry) },
                            )
                            .padding(start = 12.dp, top = 7.dp, bottom = 7.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                        }
                        Text(
                            text = sessionTitleOf(summary),
                            modifier = Modifier.weight(1f),
                            style = PiType.rowTitle.copy(
                                fontSize = 13.5.sp,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier
                                .widthIn(max = 108.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.5.dp),
                        ) {
                            PiIcon(
                                icon = if (entry.group.scratch) PiIcons.Lightbulb else PiIcons.FolderOpen,
                                size = PiIconSize.Inline,
                                tint = palette.muted,
                                contentDescription = null,
                            )
                            Text(
                                text = entry.group.label,
                                style = PiType.label,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isRunning) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.success.copy(alpha = if (isDark) 0.18f else 0.12f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.5.dp)
                                        .clip(CircleShape)
                                        .background(palette.success),
                                )
                                Text(
                                    text = tr("回复中", "Replying"),
                                    style = PiType.label.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.success,
                                    maxLines = 1,
                                )
                            }
                        } else if (isActive) {
                            Text(
                                text = tr("当前", "Active"),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accent.copy(alpha = if (isDark) 0.18f else 0.13f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                style = PiType.label.copy(fontWeight = FontWeight.SemiBold),
                                color = accent,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .piClickable(
                                    onClickLabel = tr("取消置顶", "Unpin"),
                                    pressedScale = PiMotion.pressScaleStrong,
                                    haptic = PiHaptic.None,
                                    onClick = { onUnpin(entry) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            PiIcon(
                                icon = PiIcons.Close,
                                size = PiIconSize.Inline,
                                tint = palette.dim,
                                contentDescription = tr("取消置顶", "Unpin"),
                            )
                        }
                    }
                }
            }
            }
        }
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
private fun SessionFilterPill(
    text: String,
    icon: ImageVector?,
    active: Boolean,
    onClick: () -> Unit,
) {
    PiChip(
        text = text,
        selected = active,
        onClick = onClick,
        leadingIcon = icon,
    )
}

@Composable
private fun SessionsLoading(loaded: Int, total: Int) {
    val shimmer = rememberPiShimmerPhase()
    Column(
        modifier = Modifier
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
private fun SessionTag(
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            PiIcon(
                icon = icon,
                size = PiIconSize.Inline,
                tint = PiTheme.palette.muted,
                contentDescription = null,
            )
        }
        Text(
            text = text,
            style = PiTheme.text.meta,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SessionActionRow(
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

/** An archive the owner can take back from the snackbar for [ARCHIVE_UNDO_MS]. */
private class ArchiveUndo(val message: String, val undo: () -> Unit)

private const val ARCHIVE_UNDO_MS = 5_000L

/**
 * The quiet bottom `Archived · …` row (openspec sessions-archive-and-chat-pin D3): a muted archive
 * icon, the counts and a chevron. Only rendered when something is archived.
 */
@Composable
private fun ArchivedFooterRow(label: String, onClick: () -> Unit) {
    val palette = PiTheme.palette
    Row(
        modifier = Modifier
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
private val SESSIONS_TREE_UNIT = 16.dp

/** Folder icon center: the header's page inset + 4 dp inner pad + half the 24 dp folder tile. */
private val SESSION_FOLDER_RAIL_X: Dp = PiSettingsMetrics.pageHorizontal + 16.dp
private val SESSION_FOLDER_RAIL_WIDTH = 1.5.dp
/** Gap from the folder rail to the start of the session cards inside the folder. */
private val SESSION_FOLDER_INDENT = 14.dp
private val SESSION_FOLDER_CARD_START: Dp = SESSION_FOLDER_RAIL_X + SESSION_FOLDER_INDENT

/**
 * The drawer's bottom row (openspec redesign-sessions-bottom-dock): the search field and the chat
 * header's own + in a 48 dp target. The row centres both 42 dp controls; with an error line under
 * the field, the + stays level with the input instead.
 */
@Composable
internal fun SessionsDock(
    query: String,
    loading: Boolean,
    error: String?,
    onQueryChange: (String) -> Unit,
    onNewSession: () -> Unit,
    bottomInset: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = PiSettingsMetrics.pageHorizontal,
                end = PiSettingsMetrics.pageHorizontal,
                top = 2.dp,
                bottom = 8.dp + bottomInset,
            ),
        verticalAlignment = if (error == null) Alignment.CenterVertically else Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SessionSearchField(
            query = query,
            loading = loading,
            onChange = onQueryChange,
            error = error,
            modifier = Modifier.weight(1f).testTag("sessions-search"),
        )
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            app.pi.ui.components.PiNewSessionOrb(onClick = onNewSession, modifier = Modifier.testTag("sessions-new"))
        }
    }
}

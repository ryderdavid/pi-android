package app.pi.studio.research

import androidx.compose.ui.semantics.contentDescription
import app.pi.ui.components.PiPlacePill
import androidx.compose.runtime.derivedStateOf
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.pi.studio.agent.RoundButton
import app.pi.remote.StudioHttpException
import app.pi.studio.chat.StudioMoveRequests
import app.pi.studio.chat.holdForFiles
import app.pi.studio.chat.openStudioConversation
import app.pi.ui.PiTopBar
import app.pi.ui.blocks.PiImageViewer
import app.pi.ui.chat.ModelPickerSheet
import app.pi.ui.chat.composePromptWithFiles
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiCardGroup
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiDialogAction
import app.pi.ui.components.PiDialogActions
import app.pi.ui.components.PiDialogBody
import app.pi.ui.components.PiDialogTitle
import app.pi.ui.components.PiSheet
import app.pi.ui.navigation.ChatListPlace
import app.pi.ui.navigation.LocalChatListPlace
import app.pi.ui.navigation.LocalTabBar
import app.pi.ui.navigation.tabBarSpace
import app.pi.ui.screens.ArchiveUndo
import app.pi.ui.screens.ArchiveUndoBar
import app.pi.ui.screens.AttachmentBudget
import app.pi.ui.screens.AttachmentPickerSheet
import app.pi.ui.screens.ComposerAttachments
import app.pi.ui.chat.RenameSessionDialog
import app.pi.ui.screens.SessionActionRow
import app.pi.ui.screens.SessionSearchField
import app.pi.ui.screens.copiedPicture
import app.pi.ui.screens.takeAttachments
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.pi.di.SessionPlace
import app.pi.i18n.PiLocale
import android.content.res.Configuration
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import app.pi.ui.components.PANE_LIST_LEAST
import app.pi.ui.components.PiNewSessionOrb
import app.pi.ui.components.PiPaneSplit
import app.pi.ui.components.PiSplitPanes
import app.pi.ui.components.rememberPiPaneSplit
import app.pi.ui.theme.piListPaneWidth
import app.pi.ui.theme.piWidthClass
import app.pi.ui.blocks.toggleContent
import app.pi.ui.components.PiSpinner
import app.pi.ui.theme.PiShapes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import app.pi.i18n.tr
import app.pi.protocol.ModelChange
import app.pi.protocol.ThinkingBlock
import app.pi.protocol.TranscriptItem
import app.pi.studio.LocalEngineHost
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.StudioProfile
import app.pi.studio.StudioSettings
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.inStudioScratch
import app.pi.studio.isCodeWorkspace
import app.pi.studio.agent.OnTabAgain
import app.pi.studio.chat.openFreshStudioSession
import app.pi.studio.chat.openSessionRow
import app.pi.studio.chat.studioTransport
import app.pi.studio.isScratchSessionFile
import app.pi.studio.library.SessionLibrarySync
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.PiSessionViewModel
import app.pi.ui.StartChoice
import app.pi.ui.applyLatestHostState
import app.pi.ui.archiveOpenChat
import app.pi.ui.call
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.LocalDotPaper
import app.pi.ui.components.PiScrollingPaper
import app.pi.ui.components.PiFloatingPage
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiProviderIcons
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piDockBox
import app.pi.ui.navigation.spaceBelowPage
import app.pi.ui.screens.ArchivedSessionsStore
import app.pi.ui.screens.ChatBox
import app.pi.ui.screens.ChatChrome
import app.pi.ui.screens.ChatScreen
import app.pi.ui.screens.LocalChatChrome
import app.pi.ui.screens.PinnedSessionsStore
import app.pi.ui.screens.SlimRowTrailing
import app.pi.ui.screens.SlimSessionRow
import app.pi.ui.screens.rememberLiveRunningFiles
import app.pi.ui.screens.rememberStudioWorkspaceIndex
import app.pi.ui.screens.slimAgeLabel
import app.pi.ui.startChatWith
import app.pi.ui.switchStudio
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Research's own session (openspec add-research-tab D1). It lives as long as the activity, whichever tab is open. */
@Composable
internal fun researchSession(): PiSessionViewModel {
    val context = LocalContext.current
    val activity = remember(context) { generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<ComponentActivity>().first() }
    return viewModel(viewModelStoreOwner = activity, key = "research", factory = remember(activity) {
        viewModelFactory { initializer { PiSessionViewModel(activity.applicationContext as Application, SessionPlace.Research) } }
    })
}

private data class ResearchFacts(val chat: String?, val messages: Int, val working: Boolean, val provider: String?, val model: String?, val effort: String?, val modelName: String?, val live: String?)

/** The place to look things up (openspec add-research-tab, board research-tab): the earlier questions, and the chat over them. */
@Composable
internal fun ResearchScreen(contentPadding: PaddingValues, covered: Boolean) {
    val session = researchSession()
    LaunchedEffect(session) { session.boot() }
    ResearchPage(session, contentPadding, covered)
}

@Composable
internal fun ResearchPage(session: PiSessionViewModel, contentPadding: PaddingValues, covered: Boolean) {
    CompositionLocalProvider(LocalEngineHost provides session.host, LocalDotPaper provides true) {
        var open by rememberSaveable { mutableStateOf(false) }
        var ask by remember { mutableIntStateOf(0) }
        val facts by remember(session) {
            session.state.map { s -> ResearchFacts(s.meta.sessionFile, s.meta.messageCount, s.streaming, s.meta.model?.provider, s.meta.model?.id, s.meta.thinkingLevel, s.meta.model?.name, s.meta.sessionId) }.distinctUntilChanged()
        }.collectAsStateWithLifecycle(ResearchFacts(null, 0, false, null, null, null, null, null))
        val transport = session.studioTransport().takeIf { facts.live != null }
        LaunchedEffect(transport?.sessionId) { transport?.sessionId?.let { ResearchStore.readLevels(it) } }
        val shown = facts.chat?.let(::sessionRecordKey).takeIf { open && !covered }
        DisposableEffect(shown) { ResearchStore.looking = shown; onDispose { if (ResearchStore.looking == shown) ResearchStore.looking = null } }
        // Seen is what has ended and is in front of him. What it says comes from the Mac a moment later, and counts as well.
        LifecycleResumeEffect(shown, facts.working, facts.messages, ResearchStore.conclusions[shown]) { if (shown != null && !facts.working) ResearchStore.looked(shown); onPauseOrDispose { } }
        val opening = ResearchStore.opening
        LaunchedEffect(opening, facts.live) {
            // After a cold start the Mac is still being connected, and this runs again when it is.
            if (opening == null || facts.live == null) return@LaunchedEffect
            ResearchStore.opening = null
            val key = sessionRecordKey(opening.file.path)
            session.openSessionRow(opening.copy(file = session.sessionLibrary.hostFileOf(opening.file.path) ?: opening.file), SCRATCH_WORKSPACE, shown == key) { open = true }
        }

        // What the session asks for: its own chat opens here, everything else is where it always was.
        val nav by remember(session) { session.state.map { it.navRequest to it.navSeq }.distinctUntilChanged() }.collectAsStateWithLifecycle(null to 0L)
        val coding: PiSessionViewModel = viewModel(viewModelStoreOwner = LocalContext.current.let { c -> remember(c) { generateSequence(c) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<ComponentActivity>().first() } })
        LaunchedEffect(nav) {
            val (request, seq) = nav
            if (request == null || !session.claimNav(seq)) return@LaunchedEffect
            when (request) {
                app.pi.ui.NavRequest.Chat -> open = true
                app.pi.ui.NavRequest.SessionList, app.pi.ui.NavRequest.SessionTree -> open = false
                else -> coding.requestNav(request)
            }
        }
        OnTabAgain { if (open) open = false else ask++ }
        BackHandler(enabled = open && !covered) { open = false }

        val window = LocalConfiguration.current; val room = window.screenWidthDp
        val beside = piWidthClass().isTwoPane; val usual = piListPaneWidth().value
        val kept = rememberPiPaneSplit("research"); val split = kept.takeIf { beside }
        val listRoom = kept.rest(room.toFloat(), usual).toInt()
        // Pictures, tables and the sources beside an answer are measured by the screen, so each side is told its own room, once it rests.
        val ofList = remember(window, beside, listRoom) { if (!beside) window else Configuration(window).apply { screenWidthDp = maxOf(listRoom, PANE_LIST_LEAST.toInt()) } }
        val ofChat = remember(window, beside, listRoom) { if (!beside) window else Configuration(window).apply { screenWidthDp = room - listRoom } }
        PiSplitPanes(split, room.toFloat(), usual, under = if (LocalTabBar.current) tabBarSpace() else 0.dp, list = {
            // Folded, all of Research lies on dot paper. Beside the chat the list is plain, so that the dots are the chat's (openspec research-page-touches).
            // Under an open chat it is only drawn, for the movement: nobody finds or taps anything there.
            Box(if (if (beside) kept.hidden else open) Modifier.fillMaxSize().clearAndSetSemantics { } else Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalConfiguration provides ofList, LocalDotPaper provides !beside) { ResearchList(session, facts, ask, beside, covered = covered || open && !beside, shown = shown.takeIf { beside }, onOpen = { open = true }) }
            }
        }, detail = {
            CompositionLocalProvider(LocalConfiguration provides ofChat) {
                if (split != null && !open) ResearchStart(session, ask, split)
                AnimatedVisibility(open, enter = slideInHorizontally(PiMotion.standard()) { if (beside) 0 else it / 5 } + fadeIn(PiMotion.quick()), exit = slideOutHorizontally(PiMotion.standard()) { if (beside) 0 else it / 5 } + fadeOut(PiMotion.quick())) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { ResearchChat(session, contentPadding, facts, split, onBack = { open = false }) }
                }
            }
        })
        // What this session says and asks. The app's own host belongs to Coding's.
        if (!covered) app.pi.ui.extension.ExtensionUiHost(session, snackbarBottomPadding = contentPadding.calculateBottomPadding() + PiSpacing.inline)
    }
}

/** Shows or hides the list beside an answer. */
@Composable
private fun ListButton(split: PiPaneSplit) = RoundButton(PiIcons.PanelLeft, if (split.hidden) tr("显示列表", "Show the list") else tr("隐藏列表", "Hide the list"), tag = "research-list-button") { split.toggle() }

/** Beside the list, while no question is open. */
@Composable
private fun ResearchStart(session: PiSessionViewModel, ask: Int, split: PiPaneSplit) {
    var again by remember { mutableIntStateOf(0) }
    val below = spaceBelowPage()
    PiFloatingPage(
        under = below + PiSpacing.composerBottomGap,
        top = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = PiSpacing.composerPageMargin, vertical = PiSpacing.gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                ListButton(split)
                PiNewSessionOrb(onClick = { again++ })
            }
        },
        dock = { StartBox(session, ask + again, Modifier.piDockBox().padding(horizontal = PiSpacing.composerPageMargin).padding(bottom = below + PiSpacing.composerBottomGap)) },
    ) { space ->
        PiScrollingPaper()
        Box(Modifier.fillMaxSize().padding(space).padding(horizontal = PiSpacing.pageHorizontal), contentAlignment = Alignment.Center) {
            Text(tr("想知道什么？", "What do you want to know?"), Modifier.testTag("research-start"), style = PiType.sectionTitle, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ResearchChat(session: PiSessionViewModel, contentPadding: PaddingValues, facts: ResearchFacts, split: PiPaneSplit?, onBack: () -> Unit) {
    val context = LocalContext.current
    val services = ResearchStore.services
    val now = levelNow(services, facts.provider, facts.model, facts.effort, ResearchStore.choice)
    val key = facts.chat?.let(::sessionRecordKey)
    val pinned = key != null && PinnedSessionsStore.keys.any { sessionRecordKey(it) == key }
    val latestNow by rememberUpdatedState(now)
    var renaming by remember { mutableStateOf(false) }
    if (renaming) RenameSessionDialog(initial = session.state.value.meta.sessionName, onConfirm = { renaming = false; session.renameSession(it) }, onDismiss = { renaming = false })
    val latestFacts by rememberUpdatedState(facts)
    val answered = remember(session) { HashMap<String, String>() }
    val chrome = remember(session, pinned, context, split) {
        ChatChrome(
            greeting = tr("想知道什么？", "What do you want to know?"),
            menu = { all ->
                listOfNotNull(
                    session.activeSessionPinKey()?.let { own -> PiMenuItem(if (pinned) tr("取消置顶", "Unpin") else tr("置顶", "Pin to top"), icon = if (pinned) PiIcons.PinOff else PiIcons.Pin, tag = "research-pin") { PinnedSessionsStore.toggle(context, own) } },
                    PiMenuItem(tr("重命名", "Rename"), icon = PiIcons.Edit, tag = "research-rename") { renaming = true },
                    PiMenuItem(tr("保存到笔记", "Save to notes"), icon = PiIcons.EditNote, tag = "research-note") { session.saveToNotes() },
                    PiMenuItem(tr("在编程中继续", "Continue in Coding"), icon = PiIcons.Pi, tag = "research-to-coding") { StudioMoveRequests.open() },
                    PiMenuItem(tr("归档", "Archive"), icon = PiIcons.Archive, tag = "research-archive") { session.archiveOpenChat() },
                    PiMenuItem(tr("所有对话工具", "All chat tools"), icon = PiIcons.Tune, dividerBefore = true, tag = "research-all-tools") { all() },
                )
            },
            box = { box ->
                val services = ResearchStore.services
                ResearchBox(box, tr("继续追问", "Ask a follow-up"), services, latestNow, latestFacts.modelName ?: latestFacts.model, onLevel = { s, l -> session.think(s, l) })
            },
            steps = { items, running, before, latest, next, live, all ->
                // A change of model stands in the conversation only once it is read again, so who answers is noted meanwhile.
                val key = items.first().key
                val by = if (latest && key !in answered) (latestNow?.let { (s, l) -> s.name + tr("，", ", ") + levelName(l) } ?: latestFacts.modelName)?.also { answered[key] = it } else answered[key] ?: answeredBy(before, items)
                val plate = remember(items) { researchPlate(items) }
                Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
                    // Under the short answer there is only the picture that is on its way: what was read stands above it.
                    if (plate?.alone != true) ReadingLine(readingLine(researchReading(items), running, by), items, running, all)
                    if (plate != null) PlateSteps(plate, next, live)
                }
            },
            failure = { error, last -> researchLimit(error.message + " " + error.detail.orEmpty(), error.ts)?.let { limit -> { LimitCard(session, limit, latestNow, last) } } },
            after = { copy -> AfterAnswer(session, latestNow, copy) },
            lead = split?.let { { ListButton(it) } },
            arrange = ::answerFirst,
            voice = { latestNow?.first?.name },
        )
    }
    CompositionLocalProvider(LocalChatChrome provides chrome, LocalChatListPlace provides if (split != null) ChatListPlace.Beside else ChatListPlace.Page) {
        ChatScreen(contentPadding = contentPadding, session = session, onOpenSessions = onBack, onOpenWorkspace = { session.requestNav(app.pi.ui.NavRequest.Settings) }, onOpenSettings = { session.requestNav(app.pi.ui.NavRequest.Settings) })
    }
}

/** What Research asks of [coding], wherever the owner is. */
@Composable
internal fun ResearchInCoding(coding: PiSessionViewModel) {
    LaunchedEffect(ResearchStore.offered) { if (ResearchStore.offered) coding.leaveScratch() }
    val continued = ResearchStore.continued
    LaunchedEffect(continued) {
        val (workspace, file) = continued ?: return@LaunchedEffect
        ResearchStore.continued = null
        // It asks for the page of its chat itself, which leads to Coding.
        coding.openStudioConversation(workspace, null, file)
    }
}

/**
 * Coding may still be in Scratch when the Mac turns out to have Research, as on the day of the update or right after pairing.
 * It goes to the last project, or the first one there is, and nobody is led anywhere by it.
 */
private suspend fun PiSessionViewModel.leaveScratch() {
    state.first { it.engineLive() }
    if (!inStudioScratch()) return
    val target = withContext(Dispatchers.IO) {
        val settings = StudioSettings(getApplication())
        runCatching { settings.load() }.getOrNull()?.let { now ->
            (settings.codeStartWorkspace ?: runCatching { now.api().workspaces().firstOrNull { isCodeWorkspace(it.id) }?.id }.getOrNull())?.let { StudioProfile(now.endpoint, now.token, it) }
        }
    } ?: return
    switchStudio(target) { }
}

/** The last answer as a page in his notes. Again: the same page, brought up to date. */
internal fun PiSessionViewModel.saveToNotes() {
    val link = studioTransport() ?: return
    viewModelScope.launch {
        val saved = withContext(Dispatchers.IO) { runCatching { link.api.saveNote(link.sessionId) } }
        saved.getOrNull()?.let { notifyUser(tr("已保存到笔记：$it", "Saved to your notes: $it")) } ?: notifyUser(
            if ((saved.exceptionOrNull() as? StudioHttpException)?.status == 422) tr("还没有可以保存的回答。", "There is no answer to save yet.") else tr("无法保存到笔记。", "Couldn't save to your notes."), warning = true)
    }
}

/** Who did it, as far as the conversation tells: the service, and the level where its thinking says so. */
private fun answeredBy(before: ModelChange?, items: List<TranscriptItem>): String? {
    val services = ResearchStore.services
    val model = before ?: return null
    val service = services.firstOrNull { s -> s.levels.any { it.model?.provider == model.provider } } ?: return null
    val effort = items.firstNotNullOfOrNull { (it as? ThinkingBlock)?.level }
    val level = service.levels.firstOrNull { it.model?.id == model.modelId && it.effort == effort }
    return if (level == null) service.name else service.name + tr("，", ", ") + levelName(level)
}

/** One quiet line for what was done before an answer. Opened, it lists what was read; from there on to every step. */
@Composable
private fun ReadingLine(says: String, items: List<app.pi.protocol.TranscriptItem>, running: Boolean, all: @Composable () -> Unit) {
    val palette = PiTheme.palette
    var opened by rememberSaveable(items.first().key) { mutableStateOf(false) }
    var every by rememberSaveable(items.first().key) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.clip(PiShapes.menuRow).toggleContent(opened, { opened = !opened; if (!opened) every = false }).heightIn(min = PiSpacing.tapTarget).testTag("research-reading"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            if (running) PiSpinner(size = PiSpacing.controlGlyph) else PiIcon(PiIcons.Language, size = PiIconSize.Inline, tint = palette.muted)
            Text(says, Modifier.weight(1f, fill = false), style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val turned by animateFloatAsState(if (opened) 90f else 0f, PiMotion.tweenQuick(), label = "reading")
            PiIcon(PiIcons.ChevronRight, Modifier.graphicsLayer { rotationZ = turned }, size = PiIconSize.Inline, tint = palette.muted)
        }
        AnimatedVisibility(opened, enter = PiMotion.expandFold(), exit = PiMotion.collapseFold()) {
            if (every) Box(Modifier.padding(top = PiSpacing.small)) { all() } else Column(Modifier.fillMaxWidth().padding(start = READ_START).testTag("research-reads")) {
                for (read in remember(items) { researchReads(items) }) Row(Modifier.padding(vertical = PiSpacing.small), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    read.title?.let { Text(it, Modifier.weight(1f, fill = false), style = PiType.caption.copy(fontWeight = FontWeight.Medium), color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Text(read.place, style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                PiTextAction(tr("所有步骤", "All steps"), { every = true }, Modifier.offset(x = -PiSpacing.inner).heightIn(min = PiSpacing.tapTarget).testTag("research-steps"), tone = palette.muted)
            }
        }
    }
}
/** The place of the picture while it is painted (openspec research-pages D6), until the page that shows it is being written. */
@Composable
private fun PlateSteps(plate: ResearchPlate, next: app.pi.protocol.TranscriptItem?, live: Boolean) {
    val store = app.pi.ui.a2ui.LocalA2uiStore.current
    val answer = next as? app.pi.protocol.AssistantText
    // A page grows here while it is written, and goes on in the answer once that is there.
    if (plate.html != null && store != null) {
        if (standsAlone(plate, next, live)) app.pi.ui.a2ui.PageGrowing(remember(store) { store() }, plate.call, plate.html, ended = plate.step != "drawing", says = when (plate.step) {
            "drawing" -> tr("正在绘制图示", "Drawing it"); "checking" -> tr("正在检查", "Checking it"); "again" -> tr("再修正一次", "One more correction"); else -> null
        }, Modifier.padding(top = PiSpacing.blockGap))
        return
    }
    if (plate.step == "drawing" && plate.waits && live && store != null) app.pi.ui.a2ui.PageWarm(remember(store) { store() }, plate.call)
    when (plate.step) {
        // The answer may still show it another way, and then nothing has to be said.
        "none" -> if (plate.refused && answer != null && !answer.streaming && "```" !in answer.text) Row(Modifier.padding(top = PiSpacing.blockGap).testTag("plate-none"), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            PiIcon(PiIcons.Paintbrush, Modifier.padding(top = PiSpacing.tiny), size = PiIconSize.Inline, tint = PiTheme.palette.muted)
            Text(tr("没有图画通过检查，所以这个回答只用文字。", "No picture held up to the check, so this answer stays in words."), style = PiType.body, color = PiTheme.palette.muted)
        }
        "ready" -> if (live && next == null && plate.file != null && store != null) app.pi.ui.a2ui.PlateCard(remember(store) { store() }, plate.file, tr("正在添加标注", "Adding the labels"), Modifier.padding(top = PiSpacing.blockGap), plate.shape)
        else -> if (live && next == null && plate.waits) app.pi.ui.genui.GenPendingCard(null, Modifier.padding(top = PiSpacing.blockGap).testTag("plate-waiting"), label = when (plate.step) {
            "drawing" -> tr("正在绘制图示", "Drawing it"); "checking" -> tr("正在检查", "Checking them"); "again" -> tr("再修正一次", "One more correction"); "states" -> tr("正在绘制另一种状态", "Painting its other state")
            else -> tr("正在绘制三个版本", "Painting three versions")
        }, room = if (plate.step == "drawing") PAGE_ROOM else PLATE_ROOM)
    }
}
private val PLATE_ROOM = 184.dp
/** With its line above, as high as the picture that comes. */
private val PAGE_ROOM = 194.dp

private val READ_START = PiSpacing.controlGlyph + PiSpacing.inline

private fun readingLine(read: ResearchReading, running: Boolean, by: String?): String {
    if (running) return when (val now = read.doing) {
        is ResearchDoing.Page -> tr("正在阅读 ${now.site}", "Reading ${now.site}")
        is ResearchDoing.Search -> when (now.where) {
            "notes" -> tr("正在查看你的笔记", "Looking in your notes"); "mail" -> tr("正在查看你的邮件", "Looking in your mail"); "calendar" -> tr("正在查看你的日历", "Looking in your calendar")
            else -> tr("正在搜索网页", "Searching the web")
        }
        ResearchDoing.Calculating -> tr("正在计算", "Calculating")
        ResearchDoing.Thinking, null -> tr("正在思考", "Thinking")
    }
    val pages = if (read.pages == 1) tr("1 个网页", "a page") else tr("${read.pages} 个网页", "${read.pages} pages")
    val notes = if (read.notes == 1) tr("1 条笔记", "a note") else tr("${read.notes} 条笔记", "${read.notes} notes")
    val did = when {
        read.pages > 0 && read.notes > 0 -> tr("读了 ${pages}和 $notes", "Read $pages and $notes")
        read.pages > 0 -> tr("读了 $pages", "Read $pages")
        read.notes > 0 -> tr("读了 $notes", "Read $notes")
        read.searches > 0 -> tr("搜索过", "Searched")
        read.calculated -> tr("计算过", "Calculated")
        else -> tr("思考过", "Thought about it")
    }
    return if (by == null) did else "$did · $by"
}

/** Under the last answer: one level deeper, or another service's view of it. */
@Composable
private fun AfterAnswer(session: PiSessionViewModel, now: Pair<ResearchService, ResearchLevel>?, copy: () -> Unit) {
    val services = ResearchStore.services
    var asking by remember { mutableStateOf(false) }
    val more = now?.let { (s, l) -> deeper(s, l) }
    val others = elsewhere(services, now?.first?.id, now?.second?.id)
    FlowRow(Modifier.offset(x = -PiSpacing.inline).testTag("research-after"), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        val tall = Modifier.heightIn(min = PiSpacing.tapTarget)
        if (more != null) PiTextAction(tr("再深入", "Go deeper"), { session.think(now.first, more) { send(tr("再深入查一查。", "Go deeper.")) } }, tall.testTag("research-deeper"), leadingIcon = PiIcons.UnfoldMore)
        if (others.isNotEmpty()) Box {
            PiTextAction(tr("换个看法", "Second opinion"), { asking = true }, tall.testTag("research-second"), leadingIcon = PiIcons.SecondOpinion)
            PiMenu(asking, { asking = false }, others.map { (s, l) ->
                PiMenuItem(tr("问 ${s.name}", "Ask ${s.name}"), figure = { PiIcon(PiProviderIcons.of(s.maker()), size = PiIconSize.Control, tint = PiTheme.palette.text) }, tag = "research-ask-" + s.id) {
                    session.think(s, l) { send(tr("对上面的回答，说说你自己的看法。", "Give me a second opinion on this.")) }
                }
            }, PiMenuPlacement.Above)
        }
        PiTextAction(tr("复制", "Copy"), copy, tall.testTag("research-copy"), tone = PiTheme.palette.muted, leadingIcon = PiIcons.Copy)
    }
}

/** A service has no allowance left (board research-tab, limit): the question stays, and another one can take it. [last]: nothing came after it. */
@Composable
private fun LimitCard(session: PiSessionViewModel, limit: ResearchLimit, now: Pair<ResearchService, ResearchLevel>?, last: Boolean) {
    // Who it was then: the choice may have changed since.
    val who = remember { now?.first }
    val at = remember { now?.second }
    val name = who?.name ?: tr("这个服务", "This service")
    PiCard(Modifier.fillMaxWidth().testTag("research-limit"), contentPadding = PaddingValues(top = PiSpacing.pageHorizontal, bottom = if (last) PiSpacing.small else PiSpacing.pageHorizontal)) {
        Column {
            Row(Modifier.padding(horizontal = PiSpacing.pageHorizontal), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                PiIcon(PiIcons.Error, size = PiIconSize.Control, tint = PiTheme.palette.warning)
                Text(tr("$name 的用量已到上限", "$name is at its limit"), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = PiTheme.palette.text)
            }
            val again = limit.again?.let { android.text.format.DateUtils.formatDateTime(LocalContext.current, it, android.text.format.DateUtils.FORMAT_SHOW_TIME or if (android.text.format.DateUtils.isToday(it)) 0 else android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY) }
            val kept = tr("你的问题还在。", "Your question is kept.")
            Text(if (again == null) kept else tr("$again 后可以再次回答。", "It can answer again at $again. ") + kept, Modifier.padding(start = PiSpacing.pageHorizontal, end = PiSpacing.pageHorizontal, top = PiSpacing.gutter), style = PiType.caption, color = PiTheme.palette.muted)
            // The words of the first one begin under the text above.
            if (last) FlowRow(Modifier.padding(horizontal = PiSpacing.gutter).padding(top = PiSpacing.small), horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                val tall = Modifier.heightIn(min = PiSpacing.tapTarget)
                for ((s, l) in elsewhere(ResearchStore.services, who?.id, at?.id)) PiTextAction(tr("问 ${s.name}", "Ask ${s.name}"), { session.think(s, l) { retryLastPrompt() } }, tall.testTag("research-limit-ask-" + s.id), leadingIcon = PiProviderIcons.of(s.maker()))
                PiTextAction(tr("再试一次", "Try again"), session::retryLastPrompt, tall.testTag("research-limit-again"), tone = PiTheme.palette.muted)
            }
        }
    }
}

/** Sets a level in the open conversation, from the next question on, and for the next new one. [then]: once it is set. */
internal fun PiSessionViewModel.think(service: ResearchService, level: ResearchLevel, then: (PiSessionViewModel.() -> Unit)? = null) {
    val model = level.model ?: return
    ResearchStore.choose(service, level)
    var set = false
    // Asked only when it is set: the wrong service must not answer.
    call(tr("更换思考方式", "Change how hard it thinks"), onSettled = { if (set) then?.invoke(this) }) { api ->
        api.setModel(model.provider, model.id, persist = false)
        api.setThinkingLevel(level.effort, false)
        applyLatestHostState()
        set = true
    }
}

@Composable
private fun ResearchList(session: PiSessionViewModel, facts: ResearchFacts, ask: Int, /** The chat stands beside it and has the message box. */ beside: Boolean, covered: Boolean, /** The question that is open there. */ shown: String?, onOpen: () -> Unit) {
    val context = LocalContext.current
    val list by session.sessionList.collectAsStateWithLifecycle()
    val transport = session.studioTransport().takeIf { facts.live != null }
    val index = rememberStudioWorkspaceIndex(transport)
    LaunchedEffect(context) { PinnedSessionsStore.ensureLoaded(context); ArchivedSessionsStore.ensureLoaded(context) }
    var pulse by remember { mutableIntStateOf(0) }
    LaunchedEffect(facts.live, covered) { if (!covered && facts.live != null) while (true) { session.ensureSessionList(); pulse++; delay(15_000) } }
    val chats = remember(list.rows, index) { list.rows.filter { isScratchSessionFile(it.file) || index?.isScratchCwd(it.cwd) == true } }
    val runningFiles = rememberLiveRunningFiles(transport, chats.size to pulse)
    val running = remember(runningFiles, facts.working, facts.chat) { runningFiles.mapTo(HashSet(), ::sessionRecordKey).apply { if (facts.working) facts.chat?.let { add(sessionRecordKey(it)) } } }
    // Read again when an answer has ended, and when the list has other chats.
    val known = remember(chats) { chats.map { sessionRecordKey(it.file.path) } }
    LaunchedEffect(known, running, facts.messages) { ResearchStore.readConclusions(known) }
    val now = remember(chats, pulse) { System.currentTimeMillis() }
    // How far the question on screen is. Of one that goes on elsewhere the app knows only that it does.
    val read by remember(session) { session.state.map { s -> if (s.streaming) researchReading(s.transcript.takeLastWhile { it !is app.pi.protocol.UserMessage }).pages else 0 }.distinctUntilChanged().flowOn(Dispatchers.Default) }.collectAsStateWithLifecycle(0)
    var searching by rememberSaveable { mutableStateOf(false) }
    val found = searching && list.query.query.isNotBlank()
    // A search also finds what is archived.
    val archived = if (found) emptySet() else ArchivedSessionsStore.archivedSessionKeys
    val groups = remember(chats, PinnedSessionsStore.keys, archived, running, ResearchStore.conclusions, now) {
        researchGroups(chats, PinnedSessionsStore.keys, archived, running, ResearchStore.conclusions, now)
    }
    // What is open beside the list he sees already.
    val rows = groups.flatMap { it.rows }
    LaunchedEffect(groups) { ResearchStore.settle(rows) }
    fun fresh(row: ResearchRow) = row.key != shown && ResearchStore.isNew(row)
    val looking = rows.count { it.running }
    val state = rememberLazyListState()
    val scrolled by remember(state) { derivedStateOf { state.canScrollBackward } }
    fun endSearch() { searching = false; session.setSessionQuery("") }
    BackHandler(enabled = searching && !covered) { endSearch() }
    var acting by remember { mutableStateOf<ResearchRow?>(null) }
    var undo by remember { mutableStateOf<ArchiveUndo?>(null) }
    // The open question was archived from its own menu, which leads here (openspec archive-on-mac D6).
    val leaving = SessionLibrarySync.leaving
    LaunchedEffect(leaving) {
        if (leaving == null || known.none { it == leaving.key }) return@LaunchedEffect
        undo = ArchiveUndo(tr("即将归档「${leaving.title}」", "Archiving \"${leaving.title}\""), leaving.until) { SessionLibrarySync.leaving = null; ArchivedSessionsStore.unarchiveSession(context, leaving.key) }
        delay((leaving.until - System.currentTimeMillis()).coerceAtLeast(0L))
        if (SessionLibrarySync.leaving === leaving) SessionLibrarySync.leaving = null
    }
    var older by rememberSaveable { mutableStateOf(false) }
    val below = spaceBelowPage()
    // Beside a chat the list has no box: it fades above the system's bar, and ends at the tabs where they stand below.
    val fades = if (LocalTabBar.current) 0.dp else PiSpacing.composerGradientFade
    PiFloatingPage(
        // The field and its arrow have no surface of their own.
        floating = !searching,
        under = if (beside) below else below + PiSpacing.composerBottomGap,
        top = {
            if (searching) {
                val field = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
                Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                PiTopBar(floating = true, onBack = ::endSearch, navigationContentDescription = tr("关闭搜索", "Close search"), titleContent = {
                    SessionSearchField(list.query.query, list.loading && found, session::setSessionQuery, null, Modifier.weight(1f).focusRequester(field).testTag("research-search"), hint = tr("搜索问过的问题", "Search earlier questions"))
                })
            } else PiPlacePill(
                tr("研究", "Research"), PiIcons.BookOpen, emptyList(), lifted = scrolled, unread = rows.count(::fresh), unreadWords = { tr("$it 个新回答", if (it == 1) "1 new answer" else "$it new answers") },
                line = if (looking == 0) null else tr("正在查找 $looking 个", "$looking still looking"), busy = true,
            ) { RoundButton(PiIcons.Search, tr("搜索", "Search"), tag = "research-search-open", lifted = scrolled) { searching = true } }
        },
        dock = {
            Column {
                undo?.let { u -> ArchiveUndoBar(u, onDone = { undo = null }, Modifier.padding(horizontal = PiSpacing.composerPageMargin, vertical = PiSpacing.inline)) }
                if (beside) Spacer(Modifier.height(below + fades)) else StartBox(session, ask, Modifier.piDockBox().padding(horizontal = PiSpacing.composerPageMargin).padding(bottom = below + PiSpacing.composerBottomGap))
            }
        },
    ) { space ->
        // A list keeps its first visible row in place, which would leave a new question just above the screen.
        val first = groups.firstOrNull()?.rows?.firstOrNull()?.key to groups.sumOf { it.rows.size }
        val before = remember { arrayOf(first) }
        SideEffect { if (before[0] != first) { if (state.firstVisibleItemIndex <= 2) state.requestScrollToItem(0); before[0] = first } }
        PiScrollingPaper(state)
        LazyColumn(Modifier.fillMaxSize().testTag("research-list"), state, contentPadding = space) {
            for (group in groups) {
                val folded = group.day == ResearchDay.Older && !older && !found
                if (group.day == ResearchDay.Older && !found) item(key = "older", contentType = "older") {
                    app.pi.ui.screens.ArchivedFooterRow(
                        label = if (older) tr("收起一周前的", "Fold what is older than a week") else tr("一周前的 ${group.rows.size} 个", "${group.rows.size} older than a week"),
                        onClick = { older = !older }, modifier = Modifier.padding(top = PiSpacing.inline).heightIn(min = PiSpacing.tapTarget).testTag("research-older"),
                    )
                } else item(key = "day:" + group.day.name, contentType = "day") {
                    Text(dayName(group.day), Modifier.padding(start = PiSpacing.unit, top = if (group === groups.first()) 0.dp else PiSpacing.unit + PiSpacing.inline, bottom = PiSpacing.gutter).semantics { heading() }, style = PiType.caption, color = PiTheme.palette.muted)
                }
                if (!folded) items(group.rows.size, key = { group.rows[it].key }, contentType = { "row" }) { i ->
                    val row = group.rows[i]
                    SlimSessionRow(
                        title = row.chat.displayName, ageText = if (group.day == ResearchDay.Pinned) "" else slimAgeLabel(now - row.chat.lastActivityAt, PiLocale.isZh), countText = "", chips = emptyList(),
                        trailing = SlimRowTrailing.More, onOpen = { session.openSessionRow(row.chat, SCRATCH_WORKSPACE, row.current, onOpen) }, onLongPress = { acting = row }, onTrailing = { acting = row },
                        modifier = Modifier.padding(horizontal = PiSpacing.pageHorizontal), position = PiCardGroupPosition.of(i, group.rows.size), active = shown != null && row.key == shown, dot = false,
                        line = { Conclusion(row, if (row.key == facts.chat?.let(::sessionRecordKey)) read else 0, fresh(row)) },
                    )
                }
            }
            if (found && groups.isEmpty() && !list.loading) item(key = "nothing") { Text(tr("没有找到", "Nothing found"), Modifier.padding(PiSpacing.unit), style = PiType.body, color = PiTheme.palette.muted) }
            item(key = "end") { Spacer(Modifier.height(PiSpacing.unit)) }
        }
    }
    acting?.let { row -> RowActions(session, row, onDismiss = { acting = null }, onUndo = { undo = it }) }
}

/** What can be done with an earlier question, in the rows that a coding chat has. */
@Composable
private fun RowActions(session: PiSessionViewModel, row: ResearchRow, onDismiss: () -> Unit, onUndo: (ArchiveUndo) -> Unit) {
    val context = LocalContext.current
    val file = row.chat.file.absolutePath
    val pinned = PinnedSessionsStore.keys.any { sessionRecordKey(it) == row.key }
    var deleting by remember { mutableStateOf(false) }
    if (deleting) {
        PiDialog(onDismissRequest = onDismiss) {
            PiDialogTitle(tr("删除会话", "Delete Session"), glyph = "!", glyphTone = PiTheme.palette.error)
            PiDialogBody(tr("删除「${row.chat.displayName}」？有回收站时会移到回收站，没有就直接删除，无法恢复。", "Delete \"${row.chat.displayName}\"? It will be moved to Trash if available, or permanently deleted."))
            PiDialogActions {
                PiDialogAction(tr("取消", "Cancel"), onDismiss, false)
                PiDialogAction(tr("删除", "Delete"), tone = PiTheme.palette.error, onClick = { onDismiss(); PinnedSessionsStore.unpin(context, file); ArchivedSessionsStore.unarchiveSession(context, file); session.deleteSession(row.chat) }, primary = true)
            }
        }
        return
    }
    PiSheet(onDismiss = onDismiss) {
        Text(row.chat.displayName, Modifier.padding(horizontal = PiSpacing.pageHorizontal).padding(bottom = PiSpacing.cardPadding), style = PiType.title, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
        PiCardGroup(Modifier.fillMaxWidth().padding(horizontal = PiSpacing.pageHorizontal).padding(bottom = PiSpacing.scrollBottom).testTag("research-row-actions")) {
            fun row(key: String, content: @Composable () -> Unit) = item(key = key, contentPadding = PaddingValues(0.dp)) { content() }
            row("pin") { SessionActionRow(if (pinned) PiIcons.PinOff else PiIcons.Pin, if (pinned) tr("取消置顶", "Unpin") else tr("置顶", "Pin to top"), null) { onDismiss(); PinnedSessionsStore.toggle(context, file) } }
            row("archive") {
                SessionActionRow(PiIcons.Archive, tr("归档", "Archive"), if (row.current && row.running) tr("请等回答结束", "Wait until the answer is there") else tr("从列表隐藏；搜索仍能找到", "Hide from the list; search still finds it"), enabled = !row.running) {
                    onDismiss(); ArchivedSessionsStore.archiveSession(context, file)
                    onUndo(ArchiveUndo(tr("已归档", "Archived")) { ArchivedSessionsStore.unarchiveSession(context, file) })
                }
            }
            row("delete") { SessionActionRow(PiIcons.Delete, tr("删除", "Delete"), null, destructive = true, enabled = !row.running) { deleting = true } }
        }
    }
}

@Composable
private fun Conclusion(row: ResearchRow, pages: Int, fresh: Boolean) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.gutter)) {
    val palette = PiTheme.palette
    if (row.running) Box(Modifier.size(PiSpacing.gutter).clip(CircleShape).background(palette.success))
    else if (fresh) Box(Modifier.size(PiSpacing.gutter).clip(CircleShape).background(palette.accent).semantics { contentDescription = tr("新回答", "New answer") }.testTag("research-new"))
    Text(if (row.running) when (pages) { 0 -> tr("正在查找", "Still looking"); 1 -> tr("正在深入查找，已读 1 页", "Digging, 1 page so far"); else -> tr("正在深入查找，已读 $pages 页", "Digging, $pages pages so far") } else row.conclusion ?: tr("还没有回答", "No answer yet"), Modifier.fillMaxWidth().testTag("research-conclusion"),
        style = PiType.caption, color = if (row.running) palette.success else palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private fun dayName(day: ResearchDay) = when (day) {
    ResearchDay.Pinned -> tr("已置顶", "Pinned"); ResearchDay.Today -> tr("今天", "Today"); ResearchDay.Week -> tr("本周", "This week"); ResearchDay.Older -> tr("更早", "Older")
}

/** The message box under the list: what is sent there begins a question of its own. */
@Composable
private fun StartBox(session: PiSessionViewModel, ask: Int, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var text by session.startDraft.text
    var pictures by session.startDraft.attachments
    var files by session.startDraft.files
    var choice by session.startChoice
    val models by remember(session) { session.state.map { it.models }.distinctUntilChanged() }.collectAsStateWithLifecycle(session.state.value.models)
    val services = ResearchStore.services
    // A model from the whole list counts for the next question only; the level stays what it was.
    val now = if (choice.model != null) null else chosen(services, ResearchStore.choice)
    val level = now?.second
    val model = choice.model ?: level?.model?.let { m -> models.firstOrNull { it.provider == m.provider && it.id == m.id } }
    var taking by remember { mutableIntStateOf(0) }
    var attaching by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var viewed by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(session) { if (session.state.value.models.isEmpty()) session.refreshModels() }
    fun take(uris: List<Uri>) {
        if (uris.isEmpty()) return
        taking++
        scope.launch { try { session.takeAttachments(context, uris, session.startDraft, session.startUploads, model) } finally { taking-- } }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(AttachmentBudget.MAX_PI_SIZED_IMAGES.coerceAtLeast(2))) { take(it) }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { take(it) }
    val ready = (text.isNotBlank() || pictures.isNotEmpty() || files.isNotEmpty()) && taking == 0
    fun send() {
        if (!ready || session.holdForFiles(files)) return
        val sent = files
        val question = composePromptWithFiles(text.trim(), sent.map { it.relativePath })
        // The keyboard goes, so that the whole answer can be seen.
        focus.clearFocus(force = true)
        if (!session.startChatWith(question, pictures, StartChoice(model = model, effort = level?.effort ?: choice.effort), SCRATCH_WORKSPACE) { session.openFreshStudioSession(SCRATCH_WORKSPACE) }) return
        session.startUploads.sent(sent)
        session.startDraft.clear(); choice = StartChoice()
    }
    Column {
        ComposerAttachments(
            attachments = pictures, onAttachments = { pictures = it }, stagedFiles = files,
            onRemoveStagedFile = { i -> files.getOrNull(i)?.let { f -> files = files - f; session.startUploads.discard(listOf(f)); f.hostPath?.let { java.io.File(it).delete() } } },
            onRetryStagedFile = { f -> f.uploadId?.let(session.startUploads::retry) },
            processingAttachmentsCount = taking, showNonVisionWarning = model?.acceptsImages == false, onPreviewAttachment = { viewed = it },
            onClearAllAttachments = { val all = files; pictures = emptyList(); files = emptyList(); session.startUploads.discard(all); all.forEach { f -> f.hostPath?.let { java.io.File(it).delete() } } },
        )
        ResearchBox(
            ChatBox(text, { text = it }, ready = ready, working = false, focusRevision = ask, onAttach = { attaching = true }, onSend = ::send, onStop = { }, onModels = { session.refreshModels(); picking = true }),
            tr("查点什么", "Look something up"), services, now, other = choice.model?.let { it.name ?: it.id }, onLevel = { s, l -> choice = StartChoice(); ResearchStore.choose(s, l) }, modifier = modifier,
        )
    }
    if (attaching) {
        val copied = remember { copiedPicture(context) }
        AttachmentPickerSheet(
            hasClipboardImage = copied != null, stagedCount = pictures.size, maxPerMessage = model?.inputLimits?.images?.maxPerMessage,
            onPickPhotos = { attaching = false; photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            onPickFiles = { attaching = false; documents.launch(arrayOf("*/*")) },
            onPasteClipboardImage = { attaching = false; copiedPicture(context)?.let { take(listOf(it)) } },
            onInsertMention = null, onDismiss = { attaching = false },
        )
    }
    if (picking) ModelPickerSheet(
        models = models, current = model, busy = false, onPick = { m, _ -> picking = false; choice = StartChoice(model = m, effort = m.supportedThinkingLevels.let { l -> if ("medium" in l) "medium" else l.firstOrNull() }) },
        onRefresh = { session.refreshModelsCatalog() }, onDismiss = { picking = false }, onManageProviders = { picking = false; session.requestNav(app.pi.ui.NavRequest.SettingsFocus("hub:models")) },
    )
    viewed?.let { i -> if (i in pictures.indices) PiImageViewer(pictures, i, onDismiss = { viewed = null }, onMessage = { session.notifyUser(it) }) }
}

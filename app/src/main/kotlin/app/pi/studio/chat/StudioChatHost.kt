package app.pi.studio.chat

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.protocol.AssistantText
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.studio.bench.LiveBenchColumn
import app.pi.studio.bench.LiveBenchPlaces
import app.pi.studio.bench.LocalLiveBenchPlaces
import app.pi.studio.side.SideChatPane
import app.pi.studio.side.SideChatSheet
import app.pi.studio.agent.StudioPlaceArrival
import app.pi.studio.agent.StudioPlaces
import app.pi.ui.PiSessionViewModel
import app.pi.ui.archiveOpenChat
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenSource
import app.pi.ui.genui.GenTurn
import app.pi.ui.genui.GenUiHost
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.genui.answeredChoices
import app.pi.ui.theme.PiMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

/**
 * What the chat is currently showing beside (or over) the conversation: the Sources
 * list, one source's detail, an expanded block, or the handoff of a brief.
 *
 * On the cover screen each of these is a sheet drawn by [StudioChatHost]. Unfolded,
 * [StudioCanvasPane] draws the same holder beside the conversation instead (and
 * [GenUiHost.hasCanvas] is true). The holder outlives both, so a fold keeps what is open.
 */
@Stable
internal class StudioCanvasState {
    /** Non-null while the Sources list is open. */
    var sources by mutableStateOf<List<GenSource>?>(null)
    /** A non-web source the user asked to read; shown inside the Sources surface. */
    var source by mutableStateOf<GenSource?>(null)
    /** A block opened large. */
    var expanded by mutableStateOf<GenBlock?>(null)
    /** A brief whose "Set up this change" consent flow is open. */
    var brief by mutableStateOf<GenBlock.Brief?>(null)
    /** A design board open full screen, over everything else: `design/boards/<name>`. */
    var board by mutableStateOf<String?>(null)
    /** Opened from the assistant's chat, and closes to it unless he wrote something here. */
    var boardFromAgent = false

    /** The one whose number was tapped. */
    var lit by mutableStateOf<Int?>(null)

    fun showSources(list: List<GenSource>, tapped: Int? = null) {
        lit = tapped
        expanded = null
        brief = null
        source = null
        sources = list
    }

    fun closeSources() {
        sources = null
        source = null
    }
}

/** What the slot beside the chat is showing. */
private enum class Slot { Canvas, Side, Bench }

/** The chat's canvas state, or null outside the chat screen. */
internal val LocalStudioCanvas = staticCompositionLocalOf<StudioCanvasState?> { null }

/**
 * The [GenUiHost] blocks talk to inside a live chat. Reads that drive recomposition
 * ([canReply]) come from snapshot state, so one stable instance serves the whole screen.
 */
@Stable
private class StudioGenUiHost(
    private val session: PiSessionViewModel,
    private val canvas: StudioCanvasState,
    private val replyable: State<Boolean>,
    private val uriHandler: State<UriHandler>,
    private val wide: State<Boolean>,
    private val moveTargets: State<StudioMoveTargets?>,
    private val answered: State<Map<GenBlock.Choice, String>?>,
    private val links: State<State<HandoffLinks>>,
) : GenUiHost {
    override val answers: Map<GenBlock.Choice, String>? get() = answered.value
    override val canReply: Boolean get() = replyable.value
    // Snapshot state, so block chrome relabels itself when the device folds or unfolds.
    override val hasCanvas: Boolean get() = wide.value

    override fun notice(text: String, warning: Boolean): Boolean { session.notifyUser(text, warning); return true }

    override fun reply(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !replyable.value) return
        // The composer's own path: `send` steers into a running turn and queues during a
        // compaction, exactly as a typed message would (PiSessionTurnOps.sendImpl).
        session.send(trimmed)
    }

    override fun showSources(sources: List<GenSource>) {
        val list = if (sources.isEmpty()) {
            StudioSourceScan.conversationSources(session.state.value.transcript)
        } else {
            StudioSourceScan.dedupe(sources)
        }
        canvas.showSources(list)
    }

    override fun openSource(source: GenSource) {
        val url = webUrl(source)
        if (url != null) {
            runCatching { uriHandler.value.openUri(url) }
            return
        }
        // Notes, mail and calendar refs are citations, not links: show them, never open them.
        if (canvas.sources == null) canvas.sources = listOf(source)
        canvas.source = source
    }

    override fun openCitation(n: Int) {
        val all = StudioSourceScan.conversationSources(session.state.value.transcript)
        val hit = all.lastOrNull { it.n == n }
        if (hit != null) openSource(hit) else if (all.isNotEmpty()) canvas.showSources(all)
    }

    override fun startInCode(brief: GenBlock.Brief) {
        canvas.expanded = null
        canvas.closeSources()
        canvas.brief = brief
    }

    override fun workerOf(brief: GenBlock.Brief) =
        links.value.value.workerFor(brief.fingerprint)?.let { worker -> worker.forCard { session.openHandoffChat(worker) } }

    override fun moveTarget(project: String): String? = moveTargets.value?.workspaceFor(project)
    override val canMove: Boolean get() = moveTargets.value != null

    override fun moveToProject(workspaceId: String) = session.moveStudioConversation(workspaceId)

    override fun openMovedCopy(workspaceId: String, sessionFile: String) =
        session.openStudioConversation(workspaceId, null, sessionFile)

    override fun expand(block: GenBlock) {
        canvas.closeSources()
        canvas.expanded = block
    }

    override fun openBoard(path: String) { canvas.boardFromAgent = false; canvas.board = path }

    override fun act(action: app.pi.protocol.a2ui.A2uiActions.Outgoing): Boolean {
        if (action.name != app.pi.protocol.a2ui.A2uiActions.ARCHIVE_CHAT) return session.a2ui.act(action)
        // The tap is the approval, so the agent is not asked (openspec archive-button-countdown D1).
        session.archiveOpenChat()
        return true
    }
}

private fun turnsOf(transcript: List<TranscriptItem>): Sequence<GenTurn> = transcript.asSequence().mapNotNull {
    when (it) {
        is UserMessage -> GenTurn(true, it.text)
        is AssistantText -> GenTurn(false, it.text)
        else -> null
    }
}

/** An https link a web source may open in the browser; every other scheme stays a citation. */
internal fun webUrl(source: GenSource): String? {
    val ref = source.ref.trim()
    if (!ref.startsWith("https://", ignoreCase = true)) return null
    return runCatching { java.net.URI(ref) }.getOrNull()
        ?.takeIf { it.scheme.equals("https", ignoreCase = true) && !it.host.isNullOrBlank() }
        ?.toString()
}

/**
 * Wraps the chat screen and supplies [LocalGenUiHost] so generated blocks can reply,
 * show sources, open large, start the handoff of a brief and move a Scratch conversation into a
 * project. Also provides [LocalStudioCanvas].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
internal fun StudioChatHost(session: PiSessionViewModel, content: @Composable () -> Unit) {
    // Only the one boolean is observed, so streaming tokens never recompose this wrapper.
    // Research shows the numbers of an answer as buttons that lead to its list of sources.
    val researches = app.pi.ui.screens.LocalChatChrome.current != null
    val replyable = remember(session) {
        combine(session.state, session.host.session) { ui, engine -> ui.engineLive() && engine != null }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = session.state.value.engineLive())
    val uriHandler = rememberUpdatedState(LocalUriHandler.current)
    // Configuration width, like `piWidthClass()`: it changes on fold and unfold (the activity
    // handles those itself), and it avoids a subcomposing BoxWithConstraints around the chat.
    val widthDp = LocalConfiguration.current.screenWidthDp
    val wide = rememberUpdatedState(StudioCanvasLayout.wide(widthDp))
    val canvas = remember(session) { StudioCanvasState() }
    // Move targets exist only while the conversation is in Scratch (openspec unify-chat-into-idea-mode D6).
    val engine by session.host.session.collectAsStateWithLifecycle()
    val moveTargets = rememberUpdatedState(rememberMoveTargets(engine?.process as? app.pi.remote.RemoteTailscaleTransport))
    // Read when rows are added or a turn starts or ends, never per token (openspec yes-no-card D3).
    val answered = remember(session) {
        session.state
            .distinctUntilChanged { a, b ->
                a.transcript.size == b.transcript.size && a.streaming == b.streaming &&
                    a.transcript.firstOrNull()?.key == b.transcript.firstOrNull()?.key &&
                    a.transcript.lastOrNull()?.key == b.transcript.lastOrNull()?.key
            }
            .mapLatest { answeredChoices(turnsOf(it.transcript)) }
            .flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(initialValue = null)
    val links = rememberHandoffLinks(session, engine?.process as? app.pi.remote.RemoteTailscaleTransport)
    val latestLinks = rememberUpdatedState(links)
    val host = remember(session, canvas) { StudioGenUiHost(session, canvas, replyable, uriHandler, wide, moveTargets, answered, latestLinks) }
    val cite: ((Int) -> Unit)? = remember(session, canvas, researches) {
        if (researches) { n -> StudioSourceScan.conversationSources(session.state.value.transcript).let { if (it.isNotEmpty()) canvas.showSources(it, n) } } else null
    }
    // One form per brief, shared by sheet and pane so a fold mid-form loses nothing.
    val brief = canvas.brief
    val handoff = remember(brief) { brief?.let { StudioHandoffState(it) } }
    val view = studioCanvasView(handoff != null, canvas.sources != null, canvas.expanded != null)
    // A2UI (openspec add-a2ui-chat-surfaces): rows reach the session's store through a handle,
    // so the store is only created when a surface or receipt is actually drawn.
    val a2uiHandle = remember(session) { { session.a2ui } }
    // The live bench shares the pane's slot; a brief, sources or an expanded block opens over it.
    val bench = session.liveBench
    val places = remember(session) { LiveBenchPlaces(session) }
    places.reveal = {
        canvas.brief = null
        canvas.closeSources()
        canvas.expanded = null
    }
    // In Research the answer stands alone (board research-tab, wide): what was read is in its own line.
    val inResearch = app.pi.ui.screens.LocalChatChrome.current != null
    val benchShown = wide.value && !inResearch && !bench.collapsed && bench.cards.isNotEmpty()
    // The side chat takes the same slot and covers the bench until it is closed (openspec btw-side-chat D15).
    val side = session.sideChat
    LaunchedEffect(side.open) { if (side.open) places.reveal() }
    CompositionLocalProvider(
        LocalGenUiHost provides host,
        LocalStudioCanvas provides canvas,
        LocalLiveBenchPlaces provides places,
        LocalHandoffLinks provides links,
        app.pi.ui.a2ui.LocalA2uiStore provides a2uiHandle,
        app.pi.ui.render.LocalCitations provides cite,
    ) {
        // The chat keeps one place in the tree whether or not the pane is beside it, so its
        // scroll position, draft and focus survive the pane opening and the device folding.
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            val animate = remember { ValueAnimator.areAnimatorsEnabled() }
            AnimatedVisibility(
                visible = wide.value && (view != null || side.open || benchShown),
                // Slide and fade only: resizing the pane every frame would re-measure the
                // transcript every frame. The chat column changes width once.
                enter = if (animate) {
                    fadeIn(PiMotion.tweenStandard()) + slideInHorizontally(PiMotion.standard()) { it / 6 }
                } else EnterTransition.None,
                exit = if (animate) {
                    fadeOut(PiMotion.tweenQuick()) + slideOutHorizontally(PiMotion.standard()) { it / 6 }
                } else ExitTransition.None,
            ) {
                val paneWidth = StudioCanvasLayout.paneWidthDp(widthDp)
                // While the slot closes it keeps drawing what it showed last.
                val shows = remember { arrayOf(Slot.Canvas) }
                if (view != null) shows[0] = Slot.Canvas else if (side.open) shows[0] = Slot.Side else if (benchShown) shows[0] = Slot.Bench
                when (shows[0]) {
                    Slot.Canvas -> StudioCanvasPane(session, canvas, handoff, paneWidth)
                    Slot.Side -> SideChatPane(session, paneWidth)
                    Slot.Bench -> LiveBenchColumn(session, places, paneWidth)
                }
            }
        }
        // Research: what stood beside the answer goes when the list is dragged into its room. It does not come over the page.
        val stood = remember { arrayOf(wide.value) }
        val leaves = inResearch && stood[0] && !wide.value && view != null
        LaunchedEffect(wide.value) { if (inResearch && stood[0] && !wide.value) places.reveal(); stood[0] = wide.value }
        if (!wide.value && !leaves) StudioCanvasSheets(session, canvas, handoff, view)
        if (!wide.value && view == null && side.open) SideChatSheet(session)
        canvas.board?.let { path ->
            app.pi.studio.board.BoardViewer(path, canSend = host.canReply, onSend = { canvas.boardFromAgent = false; host.reply(it) },
                onClose = { canvas.board = null; if (canvas.boardFromAgent) { canvas.boardFromAgent = false; StudioPlaces.goBack() } })
        }
        StudioPlaceArrival(session, StudioPlaces.DRAWINGS) { place -> canvas.boardFromAgent = true; canvas.board = place.board; true }
        val continueRequest by StudioContinueRequests.request.collectAsStateWithLifecycle()
        continueRequest?.let { request ->
            StudioContinueSheet(session, request) { StudioContinueRequests.request.value = null }
        }
        val moving by StudioMoveRequests.open.collectAsStateWithLifecycle()
        if (moving) StudioMoveSheet(session, moveTargets.value) { StudioMoveRequests.open.value = false }
        if (session.a2uiStarted) { app.pi.ui.a2ui.A2uiLinkConfirm(session.a2ui); app.pi.ui.a2ui.A2uiSpaceScreen(session.a2ui) { rememberSpaceTalk(session, host) } }
    }
}

/** Writing to this chat from the full screen of a space (openspec space-screen-glass D5). Only while one is open. */
@Composable
private fun rememberSpaceTalk(session: PiSessionViewModel, host: StudioGenUiHost): app.pi.ui.a2ui.A2uiSpaceTalk {
    val state = remember(session) {
        session.state.map { ui ->
            val said = ui.transcript.lastOrNull { it is app.pi.protocol.AssistantText && !it.streaming } as? app.pi.protocol.AssistantText
            ui.streaming to said?.let { app.pi.ui.a2ui.SpaceSaid(it.key, it.text) }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(initialValue = null)
    val chrome = app.pi.ui.screens.LocalChatChrome.current
    return remember(session, host, chrome) {
        object : app.pi.ui.a2ui.A2uiSpaceTalk {
            override val name get() = chrome?.voice?.invoke() ?: "Pi"
            override val ready get() = host.canReply && state.value != null
            override val busy get() = state.value?.first == true
            override val last get() = state.value?.second
            override fun say(text: String) = host.reply(text)
        }
    }
}

/** Cover-screen presentation of [StudioCanvasState]: one sheet at a time. */
@Composable
private fun StudioCanvasSheets(
    session: PiSessionViewModel,
    canvas: StudioCanvasState,
    handoff: StudioHandoffState?,
    view: StudioCanvasView?,
) {
    when (view) {
        StudioCanvasView.Brief -> if (handoff != null) {
            StudioHandoffSheet(session, handoff, onDismiss = { canvas.brief = null })
        }
        StudioCanvasView.Sources -> canvas.sources?.let { sources ->
            StudioSourcesSheet(
                sources = sources,
                selected = canvas.source,
                onSelect = { canvas.source = it },
                onBack = { canvas.source = null },
                onDismiss = { canvas.closeSources() },
            )
        }
        StudioCanvasView.Expanded -> canvas.expanded?.let { expanded ->
            StudioExpandedSheet(expanded, onDismiss = { canvas.expanded = null })
        }
        null -> Unit
    }
}

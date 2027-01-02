package app.pi.studio.agent

import androidx.compose.runtime.derivedStateOf
import app.pi.ui.render.FlowHandOver
import app.pi.ui.render.LocalFlowHandOver
import app.pi.ui.render.risingRow
import app.pi.ui.navigation.spaceBelowPage
import app.pi.ui.components.PiSearchDock
import app.pi.ui.components.PiFloatingPage
import app.pi.ui.components.PiPlaceChoice
import app.pi.ui.components.PiPlaceFilter
import app.pi.ui.components.PiPlacePill
import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.attention.StudioAttention
import app.pi.studio.made.MadeScreen
import app.pi.studio.made.MadeStore
import app.pi.studio.voice.StudioVoice
import app.pi.studio.voice.VoiceNotice
import app.pi.studio.voice.VoiceState
import app.pi.studio.voice.VoiceStrip
import app.pi.studio.voice.VoiceTalkButton
import app.pi.ui.components.LocalOverlayOpened
import app.pi.ui.components.PiComposerField
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiComposerStopButton
import app.pi.ui.components.CHAT_EDGE_REACH
import app.pi.ui.components.PiDockScrim
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piComposerCrown
import app.pi.ui.components.piFloatingCapsule
import app.pi.studio.feed.FeedFilter
import app.pi.studio.feed.FeedFollowsSheet
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabs
import app.pi.ui.navigation.FillsTheScreen
import app.pi.ui.navigation.LocalTabBar
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import app.pi.studio.feed.FeedPage
import app.pi.studio.feed.FeedStore
import app.pi.studio.feed.feedLine
import app.pi.studio.feed.feedLines
import app.pi.studio.team.TeamScreen
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import app.pi.ui.screens.PiSidebarBarsGlyph
import app.pi.ui.screens.SessionDrawerMotion
import app.pi.ui.screens.sessionDrawerSwipe
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.a2ui.ElementDrawing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.piWidthClass
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the conversation shows, from the oldest loaded message to what is still being written. */
internal sealed interface AgentItem {
    val key: String
    data class Time(val at: Long, val of: String) : AgentItem { override val key get() = "time:$of" }
    data class Said(val message: AgentMessage, val close: Boolean, /** The line before says from whom it is. */ val named: Boolean = false) : AgentItem {
        /** It only says who speaks from here on. */
        val line get() = message.blocks.singleOrNull()?.kind == "turn"
        override val key get() = message.id }
    data class Writing(val text: String) : AgentItem { override val key get() = "writing" }
    data class Unsent(val item: AgentOutgoing) : AgentItem { override val key get() = "out:" + item.id }
}
private const val PAUSE_MS = 60 * 60_000L

internal fun itemsOf(messages: List<AgentMessage>, stray: List<AgentMessage>, writing: String, unsent: List<AgentOutgoing>): List<AgentItem> = buildList {
    var before: AgentMessage? = null
    for (m in messages) {
        if (m.at > 0 && (before == null || m.at - before.at > PAUSE_MS)) add(AgentItem.Time(m.at, m.id))
        val line = (lastOrNull() as? AgentItem.Said)?.takeIf { it.line }?.message?.blocks?.single()
        add(AgentItem.Said(m, close = line == null && before?.role == m.role && lastOrNull() is AgentItem.Said, named = line != null && m.blocks.any { it.report && it.kind == "crew" && it.who == line.who }))
        before = m
    }
    for (m in stray) { add(AgentItem.Time(m.at, m.id)); add(AgentItem.Said(m, close = false)) }
    if (writing.isNotBlank()) add(AgentItem.Writing(writing))
    for (o in unsent) add(AgentItem.Unsent(o))
}

/**
 * Everything but Coding (openspec app-tabs): the assistant's chat, what was made, and the feed, each with its place kept in [holder].
 * [covered]: something else lies over this screen. [opener]: the way from the feed to a coding chat. [onExit]: back from his chat.
 */
@Composable
internal fun AgentScreen(contentPadding: PaddingValues, covered: Boolean, onExit: () -> Unit = { }, holder: SaveableStateHolder = rememberSaveableStateHolder(), opener: @Composable () -> (String) -> (() -> Unit)? = { { null } }) {
    DisposableEffect(Unit) { AgentStore.enter(); onDispose { AgentStore.leave() } }
    val tab = AppTabs.place
    holder.SaveableStateProvider(tab.name) {
        BackHandler(enabled = !covered) { if (tab == AppTab.Agents || AppTab.Agents !in AppTabs.offered) onExit() else AppTabs.place = AppTab.Agents }
        if (tab == AppTab.Agents) Agents(contentPadding, covered) else {
            // Back from what was opened here ends here. His chat does this itself.
            remember { StudioPlaces.takeReturn() }
            if (tab == AppTab.Research) app.pi.studio.research.ResearchScreen(contentPadding, covered) else if (tab == AppTab.Artifacts) MadeScreen(covered, onShowInChat = { AppTabs.seek = it; AppTabs.place = AppTab.Agents }) else FeedTab(opener(), covered)
        }
    }
}

/** His chat, and his team over it. */
@Composable
private fun Agents(contentPadding: PaddingValues, covered: Boolean) {
    var team by rememberSaveable { mutableStateOf(false) }
    val offered = AgentStore.crew.team
    OnTabAgain { team = false }
    HisChat(contentPadding, covered || team, onTeam = if (offered) ({ team = true }) else null)
    BackHandler(enabled = team && !covered) { team = false }
    PageLayer(team && offered) { TeamScreen(covered, onBack = { team = false }) }
}

/** His tab was tapped while it was open. */
@Composable
internal fun OnTabAgain(work: () -> Unit) {
    val seen = remember { mutableIntStateOf(AppTabs.again) }
    val latest by rememberUpdatedState(work)
    LaunchedEffect(AppTabs.again) { if (seen.intValue != AppTabs.again) { seen.intValue = AppTabs.again; latest() } }
}

@Composable
private fun FeedTab(open: (String) -> (() -> Unit)?, covered: Boolean) {
    var tuning by remember { mutableStateOf(false) }
    if (tuning) FeedStore.state?.let { FeedFollowsSheet(it) { tuning = false } }
    var filter by rememberSaveable { mutableStateOf(FeedFilter.All) }
    var query by rememberSaveable { mutableStateOf("") }
    val running = FeedStore.state?.confirmed == true
    BackHandler(enabled = running && query.isNotEmpty() && !covered) { query = "" }
    val below = spaceBelowPage()
    val said = if (running) feedLine() else null
    var scrolled by remember { mutableStateOf(false) }
    // Before the first day is settled there is nothing to filter.
    PiFloatingPage(floating = true, under = below + PiSpacing.composerBottomGap, top = {
        PiPlacePill(
            tr("信息流", "Feed"), PiIcons.Newspaper, lifted = scrolled, line = said?.words, warns = said?.warns == true, lines = feedLines(), unread = if (running) FeedStore.unread else 0,
            filters = if (!running) emptyList() else listOf(PiPlaceFilter("feed-filter", FeedFilter.entries.map { f -> PiPlaceChoice(f.label, f == filter, "feed-filter-" + f.name) { filter = f } }, narrows = filter != FeedFilter.All, spread = true)),
        ) { RoundButton(PiIcons.Tune, tr("关注的内容", "What it follows"), lifted = scrolled) { tuning = true } }
    }, dock = if (!running) null else ({
        PiSearchDock(query, { query = it }, tr("搜索信息流", "Search your feed"), below, "feed-search")
    })) { space ->
        FeedPage(filter = filter, query = query, bottomInset = space.calculateBottomPadding(), topInset = space.calculateTopPadding(), onOpenAgent = { AppTabs.place = AppTab.Agents }, open = open, onScrolled = { scrolled = it }, onTune = { tuning = true })
    }
}

/** One ongoing conversation under the character, and his page (openspec add-agent-chat). */
@Composable
private fun HisChat(contentPadding: PaddingValues, covered: Boolean, onTeam: (() -> Unit)?) {
    DisposableEffect(Unit) { AgentStore.enter(chat = true); onDispose { AgentStore.leave(chat = true) } }
    ElementDrawing { AgentStore.drawing = it }
    val summary = AgentStore.summary; val view = AgentStore.view; val history = AgentStore.history
    val name = view?.name?.ifBlank { null } ?: summary?.name ?: AppTabs.name
    // At the start of the app the Mac is still being connected, which is worth a word only if it takes long.
    val connected = AgentStore.artworkSource() != null
    var late by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(connected) { if (connected) late = false else if (!late) { kotlinx.coroutines.delay(5_000); late = true } }
    val heard = AgentStore.heard && !late
    val reachable = heard && (view?.link ?: "live") != "unreachable" && view?.link != "signed_out"
    val onPi = view?.onPi ?: (summary?.onPi == true)
    val wide = piWidthClass().isTwoPane
    val voice = remember { VoiceNotice() }
    var pageOpen by rememberSaveable { mutableStateOf(false) }
    val showPage = pageOpen && !wide
    BackHandler(enabled = showPage && !covered) { pageOpen = false }
    // A side conversation of one of his specialists (openspec assistant-crew): over his chat, or beside it where there is room.
    var crewOpen by rememberSaveable { mutableStateOf<String?>(null) }
    val openCrew: (String) -> Unit = { pageOpen = false; crewOpen = it }
    BackHandler(enabled = crewOpen != null && !covered) { crewOpen = null }
    val openTeam: (() -> Unit)? = onTeam?.let { open -> { pageOpen = false; open() } }
    /** Something of its own stands where the chat was. */
    val aside = crewOpen != null && !wide

    val stray = remember(view, history) { view?.let { AgentRules.stray(it, history.messages) }.orEmpty() }
    val unsent = remember(AgentStore.outbox, history) { AgentRules.drawn(AgentStore.outbox, history.messages) }
    val room = AgentStore.room; val holder = room?.who?.let { AgentStore.crew.member(it) }
    val items = remember(history, stray, AgentStore.writing, unsent) { itemsOf(history.messages, stray, AgentStore.writing, unsent).asReversed() }
    val waiting = remember(history, stray) { (history.messages + stray).filter { it.waits }.reversed() }
    // Back from a place that he opened here: where he was (openspec coding-sessions-card D9).
    val left = remember { StudioPlaces.takeReturn() }
    val spot = remember { left?.lines?.firstNotNullOfOrNull { (key, offset) -> items.indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let { it to maxOf(-offset, 0) } } }
    val list = rememberLazyListState(spot?.first ?: 0, spot?.second ?: 0)
    // Stays at the newest message until the owner scrolls away from it.
    var follow by rememberSaveable { mutableStateOf(left == null) }
    // Only from the next message on: close to the end is not the end, and he would not find his place.
    LaunchedEffect(Unit) { if (left?.follow == true) follow = true }
    DisposableEffect(list) {
        val stand = { StudioPlaces.Return(list.layoutInfo.visibleItemsInfo.mapNotNull { i -> (i.key as? String)?.let { it to i.offset } }, follow) }
        StudioPlaces.standing = stand
        onDispose { if (StudioPlaces.standing === stand) StudioPlaces.standing = null }
    }
    val scope = rememberCoroutineScope()

    val uri = LocalUriHandler.current
    val openRakazo: (String) -> Unit = { where ->
        val chat = view?.openUrl.orEmpty()
        val target = if (where == "files" && "/app/" in chat) chat.substringBefore("/app/") + "/app/artifacts" else chat
        if (target.isNotEmpty()) runCatching { uri.openUri(target) }
    }
    val openCard: (AgentMessage) -> Unit = { card ->
        pageOpen = false; follow = false
        val at = items.indexOfFirst { it.key == card.id }
        if (at >= 0) scope.launch { list.scrollToItem(at) }
    }

    // Where a thing came up: perhaps further back than what was read.
    LaunchedEffect(AppTabs.seek, items.size) {
        val wanted = AppTabs.seek ?: return@LaunchedEffect
        follow = false; pageOpen = false; crewOpen = null
        val at = items.indexOfFirst { it.key == wanted }
        if (at >= 0) { list.scrollToItem(at); AppTabs.seek = null; return@LaunchedEffect }
        for (n in 1..40) { if (AgentStore.history.olderCursor == null) break; AgentStore.loadOlder(); kotlinx.coroutines.delay(500) }
        AppTabs.seek = null
    }

    val cleared = { pageOpen = false; follow = true }
    var computerOpen by rememberSaveable { mutableStateOf(false) }
    val computer = if (computerOpen) AgentStore.computer() else null
    // Small again each time he starts to use his screen (openspec live-view-in-chat D4).
    var liveUnfolded by rememberSaveable { mutableStateOf(false) }
    // Keep the owner's choice through short pauses, rotation and returning from full screen.
    var minimizedTurn by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(view?.driving == null) { if (view != null && view.driving == null) liveUnfolded = false }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val low = LocalConfiguration.current.screenHeightDp < 480
    val focus = LocalFocusManager.current
    // The keyboard of the message box would take half of his screen.
    LaunchedEffect(computerOpen) { if (computerOpen) focus.clearFocus() }
    // The picker takes the keyboard's place and gives it back (openspec agent-mail-and-model).
    val picker = remember { AgentPickerPlace() }
    val field = remember { FocusRequester() }
    val model = view?.model?.takeIf { reachable }
    if (model == null) SideEffect { picker.open = false }
    BackHandler(enabled = picker.open && !showPage && !covered && !computerOpen) { picker.open = false }
    val openPicker = { if (picker.open) picker.open = false else { picker.typing = typing; picker.open = true; focus.clearFocus() } }
    val picked = { if (picker.typing) { scope.launch { picker.giveBack { field.requestFocus() } } } else picker.open = false }
    OnTabAgain { pageOpen = false; crewOpen = null; computerOpen = false; picker.open = false; follow = true; scope.launch { list.scrollToItem(0) } }
    // The states are read here, while the bar is drawn.
    val oneColumn by rememberUpdatedState(!wide); val canPick by rememberUpdatedState(model != null)
    FillsTheScreen { (crewOpen != null && oneColumn) || (computerOpen && AgentStore.computer() != null) || (picker.open && canPick) }
    val driving = view?.driving?.takeIf { view.screen && !showPage && !aside && !computerOpen && !covered }
    val minimized = driving != null && driving == minimizedTurn
    val live = if (driving != null && !minimized) AgentStore.computer() else null
    val openComputer: (() -> Unit)? = if (view?.screen == true) ({ computerOpen = true }) else null

    // Voice does not go on where its Stop cannot be reached.
    CompositionLocalProvider(LocalOverlayOpened provides { StudioVoice.stop() }) {
    Box(Modifier.fillMaxSize()) {
    val barred = LocalTabBar.current
    val below = if (barred) 0.dp else contentPadding.calculateBottomPadding()
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("agent-screen")
        .then(if (computer != null) Modifier.clearAndSetSemantics { } else Modifier)) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val density = LocalDensity.current
            var boxHeight by remember { mutableStateOf(110.dp) }
            // What stands above his box: the cards, then the files.
            var cards by remember { mutableStateOf(0.dp) }; var filesHeight by remember { mutableStateOf(0.dp) }
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime).then(if (showPage || aside) Modifier.clearAndSetSemantics { } else Modifier)) {
                AgentCards { Feed(items, list, Modifier.fillMaxSize(), boxHeight + picker.taken, follow, { follow = it }, top = feedTop(typing || picker.open), reachable, onPi, openRakazo = { openRakazo("chat") }, openComputer, HisFeed, onOpenCrew = openCrew) }
                // The conversation passes behind the message box and is gone below it.
                val under = PiSpacing.composerBottomGap + (if (barred) 0.dp else with(density) { WindowInsets.navigationBars.exclude(WindowInsets.ime).getBottom(density).toDp() })
                // ui-check: allow scrim: the lower edge of a chat, whose list is no PiFloatingPage
                PiDockScrim(dock = boxHeight + picker.taken, under = under + picker.taken, color = MaterialTheme.colorScheme.background, modifier = Modifier.align(Alignment.BottomCenter), above = if (cards > 0.dp) cards else cards + filesHeight)
                Column(Modifier.align(Alignment.BottomCenter)) {
                    Column(Modifier.onSizeChanged { boxHeight = with(density) { it.height.toDp() } }
                        .then(if (picker.open && model != null) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime))), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (minimized) RoundButton(PiIcons.Monitor, tr("恢复电脑画面", "Restore computer preview"), tag = "agent-live-restore") {
                            minimizedTurn = null
                        }
                        if (live != null) AgentLiveStrip(live, name, working = view?.mood == "working", unfolded = liveUnfolded && !typing && !low,
                            onMinimize = { liveUnfolded = false; minimizedTurn = driving },
                            // There is no room to unfold it on a phone on its side.
                            onFold = { when { low -> computerOpen = true; typing -> { focus.clearFocus(); liveUnfolded = true }; else -> liveUnfolded = !liveUnfolded } }, onOpen = { computerOpen = true }, Modifier.padding(horizontal = PiSpacing.composerPageMargin))
                        VoiceStrip(view, history.messages, voice, hidden = showPage || computerOpen || covered || aside) { follow = true }
                        Column(Modifier.onPlaced { cards = with(density) { (it.positionInParent().y.toDp() - PiSpacing.inline).coerceAtLeast(0.dp) } }) {
                            Box(Modifier.onSizeChanged { filesHeight = with(density) { it.height.toDp() } }) { if (AgentStore.staged.isNotEmpty()) AgentStagedFiles(AgentStore.staged) }
                            MessageBox(holder?.name ?: name, room?.who.orEmpty(), view, reachable, model, voice, picker.open, field, onPicker = openPicker, onTyping = { if (it && !picker.givingBack) picker.open = false }, onSent = { follow = true; picker.open = false; scope.launch { list.scrollToItem(0) } })
                        }
                    }
                    if (picker.open && model != null) AgentModelPicker(model, AgentStore.cloud, busy = view.mood == "working", failed = AgentStore.modelFailed,
                        onOnce = { AgentStore.chooseCloud(it); picked() }, onStay = { AgentStore.useModel(it); picked() }, Modifier.inKeyboardPlace(picker))
                }
            }
            PageLayer(showPage) {
                AgentPagePanel(waiting, wide = false, openCard, openRakazo, onCleared = cleared, onOpenComputer = openComputer, onOpenCrew = openCrew, onTeam = openTeam, modifier =
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(top = headerHeight() + 6.dp).padding(horizontal = 14.dp))
            }
            if (!aside) Header(name, view, heard, small = !showPage && (typing || picker.open), showPage, canOpenPage = !wide, onPage = { pageOpen = !pageOpen }, onRakazo = if (onPi) null else ({ openRakazo("chat") }), onTeam = openTeam, onOpenCrew = openCrew)
            // What it showed stays while it leaves.
            var last by remember { mutableStateOf(crewOpen) }
            SideEffect { if (crewOpen != null) last = crewOpen }
            if (!wide) PageLayer(crewOpen != null) { (crewOpen ?: last)?.let { CrewScreen(it, covered, onClose = { crewOpen = null }) } }
        }
        if (wide) {
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            Box(Modifier.padding(top = top + 8.dp, bottom = below + 8.dp).width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            val side = crewOpen
            if (side != null) Box(Modifier.weight(1f).fillMaxHeight()) { CrewScreen(side, covered, onClose = { crewOpen = null }) }
            else AgentPagePanel(waiting, wide = true, openCard, openRakazo, onCleared = cleared, onOpenComputer = openComputer, onOpenCrew = openCrew, onTeam = openTeam, modifier =
                Modifier.weight(1f).fillMaxHeight().padding(top = top + 8.dp, bottom = below).padding(horizontal = 14.dp))
        }
    }
    if (computer != null) AgentComputerLayer(computer, remember(waiting) { AgentRules.request(waiting.reversed()) }, covered, onClose = { computerOpen = false; pageOpen = false })
    }
    }
}

/** His page rises over the conversation, which keeps its place and its draft beneath it. */
@Composable
internal fun PageLayer(shown: Boolean, content: @Composable () -> Unit) {
    val animated = remember(shown) { ValueAnimator.areAnimatorsEnabled() }
    val rise = with(LocalDensity.current) { 14.dp.roundToPx() }
    AnimatedVisibility(
        shown, Modifier.fillMaxSize(),
        enter = if (animated) fadeIn(tween(160)) + slideInVertically(tween(220)) { rise } else fadeIn(tween(0)),
        exit = fadeOut(tween(if (animated) 120 else 0)),
    ) { content() }
}

/** The space the character, his plate and the fade beneath them take. */
@Composable
internal fun headerHeight() = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + characterHeight() * 0.845f + 40.dp
@Composable
internal fun characterHeight() = AgentArtwork.sprite?.let { with(LocalDensity.current) { it.rules.cell.height.toDp() } } ?: 66.dp

/** What a list of messages needs from whoever keeps them. */
internal interface FeedSource {
    val answering: Set<String>
    fun loadOlder()
    fun answer(message: AgentMessage, block: AgentBlock, answer: String, onResult: (AgentStore.AnswerResult) -> Unit)
    fun discard(id: String)
}
private object HisFeed : FeedSource {
    override val answering get() = AgentStore.answering
    override fun loadOlder() = AgentStore.loadOlder()
    override fun answer(message: AgentMessage, block: AgentBlock, answer: String, onResult: (AgentStore.AnswerResult) -> Unit) = AgentStore.answer(message, block, answer, onResult)
    override fun discard(id: String) = AgentStore.discard(id)
}
@Composable
/** At rest the first message is clear of the whole fade. */
internal fun feedTop(small: Boolean) = if (small) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 97.dp else (headerHeight() + 24.dp) * CHAT_EDGE_REACH

@Composable
internal fun Feed(items: List<AgentItem>, state: LazyListState, modifier: Modifier, below: Dp, follow: Boolean, onFollow: (Boolean) -> Unit, top: Dp, reachable: Boolean, onPi: Boolean, openRakazo: () -> Unit, openComputer: (() -> Unit)?, of: FeedSource, onOpenCrew: (String) -> Unit = {}) {
    val near = with(LocalDensity.current) { 48.dp.toPx() }
    // Only the owner's own scrolling decides whether the newest message is followed.
    LaunchedEffect(state) {
        snapshotFlow { Triple(state.isScrollInProgress, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
            .collectLatest { (moving, index, offset) -> if (moving) onFollow(index == 0 && offset < near) }
    }
    LaunchedEffect(items.firstOrNull()?.key, items.size) { if (follow) state.scrollToItem(0) }
    LaunchedEffect(state, items.size) {
        snapshotFlow { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= state.layoutInfo.totalItemsCount - 6 }
            .collectLatest { if (it) of.loadOlder() }
    }
    val hand = remember { FlowHandOver() }
    LaunchedEffect(hand) { hand.glide.run() }
    val moving by remember(hand) { derivedStateOf { hand.moving } }
    val growing = items.firstOrNull { it is AgentItem.Writing } ?: items.firstOrNull { it is AgentItem.Said && !it.message.mine }
    // What he is writing has the place its finished message will have.
    val joins = growing is AgentItem.Writing && (items.getOrNull(items.indexOf(growing) + 1) as? AgentItem.Said)?.message?.role == "agent"
    CompositionLocalProvider(LocalFlowHandOver provides hand) { LazyColumn(
        modifier.fillMaxWidth().testTag("agent-feed"), state = state, reverseLayout = true,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = top, bottom = below + 12.dp),
    ) {
        items(items, key = { it.key }, contentType = { it::class }) { item ->
            // The newest is first, so what stands above comes next.
            val above = items.getOrNull(items.indexOf(item) + 1) as? AgentItem.Said
            Box((if (moving && item === growing) Modifier.risingRow(hand, follow) else Modifier).padding(top = when {
                // The line of a new speaker stands apart from what was before, and close to what he says.
                item is AgentItem.Said && item.line -> 16.dp; above?.line == true -> PiSpacing.gutter
                item is AgentItem.Said && item.close || item === growing && joins -> 5.dp; else -> PiSpacing.inner
            })) {
                when (item) {
                    is AgentItem.Time -> AgentTimeLine(item.at)
                    is AgentItem.Said -> AgentMessageView(item.message, busy = item.message.id in of.answering,
                        onAnswer = { block, answer, done -> of.answer(item.message, block, answer, done) }, onOpenRakazo = openRakazo, onOpenComputer = openComputer, onPi = onPi, onOpenCrew = onOpenCrew, named = item.named)
                    is AgentItem.Writing -> Column(Modifier.testTag("agent-writing"), verticalArrangement = Arrangement.spacedBy(6.dp)) { AgentText(item.text, streaming = true) }
                    is AgentItem.Unsent -> OutgoingMessage(item.item, reachable, onPi) { of.discard(item.item.id) }
                }
            }
        }
    } }
}

@Composable
private fun Header(name: String, view: AgentView?, heard: Boolean, small: Boolean, page: Boolean, canOpenPage: Boolean, onPage: () -> Unit, onRakazo: (() -> Unit)?, onTeam: (() -> Unit)?, onOpenCrew: (String) -> Unit) {
    val plate = AgentRules.plate(name, view, heard)
    val pose = AgentRules.pose(view, heard, AgentStore.summary?.attention)
    Box {
        // The conversation runs up behind him and fades on the way; his page starts below him.
        if (!page) AgentTop(plate, name, pose, small, onHim = onPage.takeIf { canOpenPage }, onOpen = onOpenCrew, onTeam = onTeam)
        else Row(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars).padding(start = 14.dp, end = 14.dp, top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top,
        ) {
            RoundButton(PiIcons.Close, tr("返回对话", "Back to chat"), onClick = onPage)
            val who = Modifier.weight(1f).padding(horizontal = 4.dp)
            // No press tint: it would show as a box around him. He moves a little instead.
            val press = Modifier.piClickable(enabled = canOpenPage, role = Role.Button, haptic = PiHaptic.Click, indication = null, pressedScale = PiMotion.pressScale,
                onClickLabel = tr("返回对话", "Back to chat"), onClick = onPage).testTag("agent-who")
            val dimmed = plate.tone == AgentPlate.Tone.Trouble
            Box(who, contentAlignment = Alignment.TopCenter) {
                StandingOnPlate(plate, pose, dimmed, press)
            }
            if (onRakazo != null) RoundButton(PiIcons.OpenInNew, tr("打开 Rakazo", "Open Rakazo"), onClick = onRakazo)
            else Spacer(Modifier.size(48.dp))
        }
    }
}

/** He stands on his plate, so the plate starts a little above his feet. */
@Composable
internal fun StandingOnPlate(plate: AgentPlate, pose: AgentPose, dimmed: Boolean, modifier: Modifier = Modifier, who: String? = null, /** A second line on the plate. */ about: String? = null, /** For him alone, without the plate. */ figure: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Everybody's circle and feet are where his are, whatever is drawn below the feet in the artwork.
        val his = AgentArtwork.sprite; val own = who?.let { AgentArtwork.of(it) }
        val lower = if (his == null || own == null) 0.dp else characterHeight() * ((own.body.last + 1f) / own.rules.cell.height - (his.body.last + 1f) / his.rules.cell.height)
        AgentCharacter(pose, Modifier.offset(y = -lower).then(figure), dimmed = dimmed, who = who)
        val overlap = characterHeight() * 0.055f
        NamePlate(plate, Modifier.layout { measurable, constraints ->
            val placed = measurable.measure(constraints); val up = overlap.roundToPx()
            layout(placed.width, placed.height - up) { placed.place(0, -up) }
        }, about = about)
    }
}

/** The small header (openspec agent-pill-alignment): he stands in his plate, with his head above it. */
@Composable
internal fun AgentPill(plate: AgentPlate, pose: AgentPose, dimmed: Boolean, modifier: Modifier = Modifier, who: String? = null, /** For him alone, without the plate. */ figure: Modifier = Modifier) {
    Layout(modifier = modifier, content = {
        NamePlate(plate, Modifier, height = PILL, start = 48.dp)
        AgentCharacter(pose, figure, scale = 0.5f, disc = false, dimmed = dimmed, stand = PILL_STAND, who = who)
    }) { (name, him), constraints ->
        val pill = name.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val body = him.measure(Constraints())
        // As tall as the round buttons beside it, so that both have the same centre line.
        val height = maxOf(pill.height, 48.dp.roundToPx())
        val lower = (height + pill.height) / 2
        layout(pill.width, height) {
            pill.place(0, lower - pill.height)
            val grown = pill.height / PILL.toPx()
            val middle = 24.dp.roundToPx() - body.width / 2
            if (AgentArtwork.sprite == null) body.place(middle, (height - body.height) / 2)
            else body.placeWithLayer(middle, lower - body.height) { transformOrigin = TransformOrigin(0.5f, 1f); scaleX = grown; scaleY = grown }
        }
    }
}
private val PILL = 40.dp
private val PILL_STAND = 46.dp
/** Where the feet are below the top of [AgentPill], and the middle of the figure from its left edge. */
internal val PillFeet = 44.dp
internal val PillFigure = 24.dp

/** What he is called or what he is doing. [outlined]: its edge has the accent colour too, for a place where no figure shows by its movement that something goes on. */
@Composable
internal fun NamePlate(plate: AgentPlate, modifier: Modifier, height: Dp = 32.dp, start: Dp = 14.dp, about: String? = null, outlined: Boolean = false) {
    val palette = PiTheme.palette
    Box(
        modifier.piFloatingCapsule(shape = PiShapes.chip, lifted = true, borderColor = palette.accent.takeIf { outlined && plate.tone == AgentPlate.Tone.Busy })
            .heightIn(min = height).padding(start = start, end = if (start > 14.dp) 18.dp else 14.dp, top = 4.dp, bottom = 4.dp).testTag("agent-plate").semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // From step to step (openspec smooth-agent-steps). The new words wait until the old ones are nearly gone. The capsule clips what is wider than it on the way.
            AnimatedContent(plate, contentAlignment = Alignment.Center, contentKey = { it.text }, label = "agent-plate", transitionSpec = {
                (fadeIn(tween(PiMotion.durationStandard, delayMillis = PiMotion.durationFast * 2 / 3)) + slideInVertically(tween(PiMotion.durationSlow, easing = PiMotion.emphasized)) { it / 2 }) togetherWith
                    (fadeOut(tween(PiMotion.durationFast)) + slideOutVertically(tween(PiMotion.durationSlow, easing = PiMotion.emphasized)) { -it / 2 }) using
                    SizeTransform(clip = false) { _, _ -> tween(PiMotion.durationSlow, easing = PiMotion.emphasized) }
            }) { said ->
                val color by animateColorAsState(when (said.tone) { AgentPlate.Tone.Busy -> palette.accent; AgentPlate.Tone.Trouble -> palette.warning; else -> MaterialTheme.colorScheme.onSurface }, PiMotion.tweenQuick(), label = "agent-plate-color")
                // What leaves is not read out again.
                val leaves = transition.targetState == EnterExitState.PostExit
                Text(said.text, if (leaves) Modifier.clearAndSetSemantics { } else Modifier, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, color = color)
            }
            if (about != null) Text(about, Modifier.testTag("agent-plate-about"), style = PiType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.muted)
        }
    }
}

/** A header pill like the main chat's, as a circle. */
@Composable
internal fun RoundButton(icon: ImageVector?, label: String, dot: Boolean = false, tag: String = "agent-round-button", /** What it opens is open. */ lit: Boolean = false, /** Something is behind it. */ lifted: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).testTag(tag).piClickable(role = Role.Button, haptic = PiHaptic.Tick, indication = null, pressedScale = PiMotion.pressScale, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(PiSpacing.chatTopBarAction).piFloatingCapsule(shape = CircleShape, lifted = lifted), contentAlignment = Alignment.Center) {
            // The Sessions glyph is the same as in every other chat.
            if (icon == null) PiSidebarBarsGlyph(color = scheme.onSurface) else PiIcon(icon, size = PiIconSize.Tile, tint = if (lit) PiTheme.palette.accent else scheme.onSurface)
        }
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(11.dp).clip(CircleShape).background(scheme.background).padding(2.dp).clip(CircleShape).background(PiTheme.palette.accent))
    }
}

/** Where the picker stands: in the keyboard's place while that goes away or comes back, so the message box stays put. */
@Stable
internal class AgentPickerPlace {
    var open by mutableStateOf(false)
    /** The keyboard was open before, and returns after the choice. */
    var typing by mutableStateOf(false)
    var givingBack by mutableStateOf(false); private set
    var height by mutableStateOf(0.dp)
    /** What it takes at the bottom, besides the keyboard. */
    val taken: Dp get() = if (open) height else 0.dp
    internal var full = 0
    internal var keyboard: () -> Int = { 0 }

    suspend fun giveBack(focus: () -> Unit) {
        givingBack = true
        try { focus(); withTimeoutOrNull(700) { snapshotFlow { keyboard() }.first { it >= full } } }
        finally { open = false; givingBack = false }
    }
}

/** As tall as what the keyboard leaves of it. Its own ground reaches the edge of the screen. */
@Composable
private fun Modifier.inKeyboardPlace(place: AgentPickerPlace): Modifier {
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    place.keyboard = { ime.getBottom(density) }
    return clipToBounds().layout { measurable, constraints ->
        val content = measurable.measure(constraints.copy(minHeight = 0))
        place.full = content.height
        val height = (content.height - ime.getBottom(density)).coerceAtLeast(0)
        place.height = height.toDp()
        layout(content.width, height) { content.place(0, 0) }
    }.background(MaterialTheme.colorScheme.surfaceContainer).windowInsetsPadding(WindowInsets.navigationBars)
}

/** What he goes back to after a model for one reply, where that is not one on the Mac. */
private fun usualName(model: AgentModel?) = model?.takeIf { it.cloudOnly }?.always?.name

/** What stands before the text: attaching, then where he thinks. */
private fun boxLeading(files: Boolean, onAttach: () -> Unit, mark: (@Composable () -> Unit)?): (@Composable () -> Unit)? =
    if (!files) mark else ({ Row { AgentAttachButton(onAttach); mark?.invoke() } })

/** The main composer's own parts, with only text, Send or Stop, and where he thinks: he brings his own tools. */
@Composable
private fun MessageBox(name: String, /** A specialist that gets what is written, or empty. */ who: String, view: AgentView?, reachable: Boolean, model: AgentModel?, voice: VoiceNotice, picking: Boolean, field: FocusRequester, onPicker: () -> Unit, onTyping: (Boolean) -> Unit, onSent: () -> Unit) {
    val draft = AgentStore.draft
    val working = view?.mood == "working" && reachable
    val stoppable = AgentRules.stoppable(view) && reachable
    var focused by remember { mutableStateOf(false) }
    val hint = tr("给${name}发消息", "Message $name")
    val attach = rememberAgentAttach()
    // Files wait for Send, so its place is not given to anything else.
    val empty = draft.isBlank() && AgentStore.staged.isEmpty()
    PiComposerShell(focused = focused, busy = working, modifier = Modifier.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap).testTag("agent-box")) {
        val line = AgentRules.cloudLine(model, AgentStore.cloud, AgentStore.outbox, AgentStore.missed)
        Column(Modifier.piComposerCrown(focused = focused)) {
            if (line != null) AgentCloudLine(line, onOpen = onPicker, onBack = if (!line.backTo) null else ({ AgentStore.chooseCloud(null) }), usual = usualName(model))
            PiComposerField(draft, AgentStore::edit, hint, Modifier.focusRequester(field).testTag("agent-input").semantics { contentDescription = hint }, onFocus = { focused = it; onTyping(it) },
                // What he thinks with, and files, are the assistant's.
                leading = if (who.isNotEmpty()) ({ Box(Modifier.testTag("writes-to:$who").padding(start = PiSpacing.small, end = PiSpacing.small).bodyInTheMiddle(PiSpacing.glyphBox)) { Figure(who, "finished", moves = false, tall = PiSpacing.glyphBox, disc = false) } })
                    else boxLeading(AgentStore.takesFiles && reachable, attach, if (line == null && model != null) ({ AgentModelMark(model.always, picking, onPicker) }) else null)) {
                val stop = tr("停止", "Stop"); val send = tr("发送", "Send")
                val talk = view?.onPi == true && StudioVoice.available
                if (talk && empty && (!stoppable || StudioVoice.state == VoiceState.Listening)) VoiceTalkButton(voice)
                else if (stoppable && empty) PiComposerStopButton(stop, ringColor = PiTheme.palette.accent, onStop = AgentStore::stop,
                    modifier = Modifier.testTag("agent-stop"), enabled = view?.stopping != true)
                else PiComposerSendButton(ready = AgentStore.ready, label = send, onSend = { AgentStore.send(); onSent() },
                    modifier = Modifier.testTag("agent-send"))
            }
        }
    }
}

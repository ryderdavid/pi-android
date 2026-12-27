package app.pi.studio.agent

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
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
import app.pi.ui.components.PiDockScrim
import app.pi.ui.components.PiEdgeScrim
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piComposerCrown
import app.pi.ui.components.piFloatingCapsule
import app.pi.ui.screens.PiSidebarBarsGlyph
import app.pi.ui.screens.SessionDrawerMotion
import app.pi.ui.screens.sessionDrawerSwipe
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.piWidthClass
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the conversation shows, from the oldest loaded message to what is still being written. */
private sealed interface Item {
    val key: String
    data class Time(val at: Long, val of: String) : Item { override val key get() = "time:$of" }
    data class Said(val message: AgentMessage, val close: Boolean) : Item { override val key get() = message.id }
    data class Writing(val text: String) : Item { override val key get() = "writing" }
    data class Unsent(val item: AgentOutgoing) : Item { override val key get() = "out:" + item.id }
}
private const val PAUSE_MS = 60 * 60_000L

private fun itemsOf(messages: List<AgentMessage>, stray: List<AgentMessage>, writing: String, unsent: List<AgentOutgoing>): List<Item> = buildList {
    var before: AgentMessage? = null
    for (m in messages) {
        if (m.at > 0 && (before == null || m.at - before.at > PAUSE_MS)) add(Item.Time(m.at, m.id))
        add(Item.Said(m, close = before?.role == m.role && lastOrNull() is Item.Said))
        before = m
    }
    for (m in stray) { add(Item.Time(m.at, m.id)); add(Item.Said(m, close = false)) }
    if (writing.isNotBlank()) add(Item.Writing(writing))
    for (o in unsent) add(Item.Unsent(o))
}

/**
 * The owner's agent (openspec add-agent-chat): one ongoing conversation under the character, and his page.
 * [covered]: something else, such as the Sessions drawer, lies over this screen.
 */
@Composable
internal fun AgentScreen(contentPadding: PaddingValues, covered: Boolean, onOpenSessions: () -> Unit, onLeave: () -> Unit, sessionDrawer: SessionDrawerMotion? = null) {
    DisposableEffect(Unit) { AgentStore.enter(chat = true); onDispose { AgentStore.leave(chat = true) } }
    val summary = AgentStore.summary; val view = AgentStore.view; val history = AgentStore.history
    val name = view?.name?.ifBlank { null } ?: summary?.name.orEmpty()
    val reachable = AgentStore.heard && (view?.link ?: "live") != "unreachable" && view?.link != "signed_out"
    val onPi = view?.onPi ?: (summary?.onPi == true)
    val wide = piWidthClass().isTwoPane
    val voice = remember { VoiceNotice() }
    var pageOpen by rememberSaveable { mutableStateOf(false) }
    val showPage = pageOpen && !wide
    BackHandler(enabled = showPage && !covered) { pageOpen = false }

    val stray = remember(view, history) { view?.let { AgentRules.stray(it, history.messages) }.orEmpty() }
    val unsent = remember(AgentStore.outbox, history) { AgentRules.unsent(AgentStore.outbox, history.messages) }
    val items = remember(history, stray, AgentStore.writing, unsent) { itemsOf(history.messages, stray, AgentStore.writing, unsent).asReversed() }
    val waiting = remember(history, stray) { (history.messages + stray).filter { it.waits }.reversed() }
    val list = rememberLazyListState()
    // Stays at the newest message until the owner scrolls away from it.
    var follow by rememberSaveable { mutableStateOf(true) }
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

    val cleared = { pageOpen = false; follow = true }
    var computerOpen by rememberSaveable { mutableStateOf(false) }
    val computer = if (computerOpen) AgentStore.computer() else null
    // Small again each time he starts to use his screen (openspec live-view-in-chat D4).
    var liveUnfolded by rememberSaveable { mutableStateOf(false) }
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
    val live = if (view?.screen == true && view.driving != null && !showPage && !computerOpen && !covered) AgentStore.computer() else null
    val openComputer: (() -> Unit)? = if (view?.screen == true) ({ computerOpen = true }) else null

    // Voice does not go on where its Stop cannot be reached.
    CompositionLocalProvider(LocalOverlayOpened provides { StudioVoice.stop() }) {
    Box(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxSize().sessionDrawerSwipe(sessionDrawer, opening = true).background(MaterialTheme.colorScheme.background).testTag("agent-screen")
        .then(if (computer != null) Modifier.clearAndSetSemantics { } else Modifier)) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val density = LocalDensity.current
            var boxHeight by remember { mutableStateOf(110.dp) }
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime).then(if (showPage) Modifier.clearAndSetSemantics { } else Modifier)) {
                AgentCards { Feed(items, list, Modifier.fillMaxSize(), boxHeight + picker.taken, follow, { follow = it }, small = typing || picker.open, reachable, onPi, openRakazo = { openRakazo("chat") }, openComputer) }
                // The conversation passes behind the message box and is gone below it. Nothing darkens above it.
                val under = PiSpacing.composerBottomGap + with(density) { WindowInsets.navigationBars.exclude(WindowInsets.ime).getBottom(density).toDp() }
                PiDockScrim(fade = boxHeight - under, solid = under + picker.taken, color = MaterialTheme.colorScheme.background, modifier = Modifier.align(Alignment.BottomCenter))
                Column(Modifier.align(Alignment.BottomCenter)) {
                    Column(Modifier.onSizeChanged { boxHeight = with(density) { it.height.toDp() } }
                        .then(if (picker.open && model != null) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime))), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (live != null) AgentLiveStrip(live, name, working = view?.mood == "working", unfolded = liveUnfolded && !typing && !low,
                            // There is no room to unfold it on a phone on its side.
                            onFold = { when { low -> computerOpen = true; typing -> { focus.clearFocus(); liveUnfolded = true }; else -> liveUnfolded = !liveUnfolded } }, onOpen = { computerOpen = true }, Modifier.padding(horizontal = PiSpacing.composerPageMargin))
                        VoiceStrip(view, history.messages, voice, hidden = showPage || computerOpen || covered) { follow = true }
                        MessageBox(name, view, reachable, model, voice, picker.open, field, onPicker = openPicker, onTyping = { if (it && !picker.givingBack) picker.open = false }, onSent = { follow = true; picker.open = false; scope.launch { list.scrollToItem(0) } })
                    }
                    if (picker.open && model != null) AgentModelPicker(model, AgentStore.cloud, busy = view.mood == "working", failed = AgentStore.modelFailed,
                        onOnce = { AgentStore.chooseCloud(it); picked() }, onStay = { AgentStore.useModel(it); picked() }, Modifier.inKeyboardPlace(picker))
                }
            }
            PageLayer(showPage) {
                AgentPagePanel(waiting, wide = false, openCard, openRakazo, onCleared = cleared, onOpenComputer = openComputer, modifier =
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(top = headerHeight() + 6.dp).padding(horizontal = 14.dp))
            }
            Header(name, view, small = !showPage && (typing || picker.open), showPage, canOpenPage = !wide, onSessions = onOpenSessions, onPage = { pageOpen = !pageOpen }, onRakazo = if (onPi) null else ({ openRakazo("chat") }))
        }
        if (wide) {
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            Box(Modifier.padding(top = top + 8.dp, bottom = contentPadding.calculateBottomPadding() + 8.dp).width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            AgentPagePanel(waiting, wide = true, openCard, openRakazo, onCleared = cleared, onOpenComputer = openComputer, modifier =
                Modifier.weight(1f).fillMaxHeight().padding(top = top + 8.dp, bottom = contentPadding.calculateBottomPadding()).padding(horizontal = 14.dp))
        }
    }
    if (computer != null) AgentComputerLayer(computer, remember(waiting) { AgentRules.request(waiting.reversed()) }, covered, onClose = { computerOpen = false; pageOpen = false })
    }
    }
    // The Mac says there is no agent any more.
    LaunchedEffect(summary == null, AgentStore.heard, view == null) { if (summary == null && view == null && AgentStore.heard && AgentStore.artworkSource() != null) { kotlinx.coroutines.delay(4000); onLeave() } }
}

/** His page rises over the conversation, which keeps its place and its draft beneath it. */
@Composable
private fun PageLayer(shown: Boolean, content: @Composable () -> Unit) {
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
private fun headerHeight() = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + characterHeight() * 0.845f + 40.dp
@Composable
private fun characterHeight() = AgentArtwork.sprite?.let { with(LocalDensity.current) { it.rules.cell.height.toDp() } } ?: 66.dp

@Composable
private fun Feed(items: List<Item>, state: LazyListState, modifier: Modifier, below: Dp, follow: Boolean, onFollow: (Boolean) -> Unit, small: Boolean, reachable: Boolean, onPi: Boolean, openRakazo: () -> Unit, openComputer: (() -> Unit)?) {
    val near = with(LocalDensity.current) { 48.dp.toPx() }
    // Only the owner's own scrolling decides whether the newest message is followed.
    LaunchedEffect(state) {
        snapshotFlow { Triple(state.isScrollInProgress, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
            .collectLatest { (moving, index, offset) -> if (moving) onFollow(index == 0 && offset < near) }
    }
    LaunchedEffect(items.firstOrNull()?.key, items.size) { if (follow) state.scrollToItem(0) }
    LaunchedEffect(state, items.size) {
        snapshotFlow { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= state.layoutInfo.totalItemsCount - 6 }
            .collectLatest { if (it) AgentStore.loadOlder() }
    }
    val top = if (small) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 70.dp else headerHeight() + 24.dp
    LazyColumn(
        modifier.fillMaxWidth().testTag("agent-feed"), state = state, reverseLayout = true,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = top, bottom = below + 12.dp),
    ) {
        items(items, key = { it.key }, contentType = { it::class }) { item ->
            Box(Modifier.padding(top = if (item is Item.Said && item.close) 5.dp else 10.dp)) {
                when (item) {
                    is Item.Time -> AgentTimeLine(item.at)
                    is Item.Said -> AgentMessageView(item.message, busy = item.message.id in AgentStore.answering,
                        onAnswer = { block, answer, done -> AgentStore.answer(item.message, block, answer, done) }, onOpenRakazo = openRakazo, onOpenComputer = openComputer, onPi = onPi)
                    is Item.Writing -> Column(Modifier.testTag("agent-writing"), verticalArrangement = Arrangement.spacedBy(6.dp)) { AgentText(item.text, streaming = true) }
                    is Item.Unsent -> OutgoingMessage(item.item, reachable, onPi) { AgentStore.discard(item.item.id) }
                }
            }
        }
    }
}

@Composable
private fun Header(name: String, view: AgentView?, small: Boolean, page: Boolean, canOpenPage: Boolean, onSessions: () -> Unit, onPage: () -> Unit, onRakazo: (() -> Unit)?) {
    val plate = AgentRules.plate(name, view, AgentStore.heard)
    val pose = AgentRules.pose(view, AgentStore.heard, AgentStore.summary?.attention)
    Box {
        // The conversation passes beneath him; his page starts below him.
        if (!page) PiEdgeScrim(isTop = true, color = MaterialTheme.colorScheme.background, modifier = Modifier.matchParentSize())
        Row(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars).padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = if (page) 0.dp else if (small) 20.dp else 34.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top,
        ) {
            val waiting = StudioAttention.shown.isNotEmpty()
            if (page) RoundButton(PiIcons.Close, tr("返回对话", "Back to chat"), onClick = onPage)
            else RoundButton(null, if (waiting) tr("会话，有内容需要关注", "Sessions, something needs attention") else tr("会话", "Sessions"), dot = waiting, onClick = onSessions)
            val who = Modifier.weight(1f).padding(horizontal = 4.dp)
            // No press tint: it would show as a box around him. He moves a little instead.
            val press = Modifier.piClickable(enabled = canOpenPage, role = Role.Button, haptic = PiHaptic.Click, indication = null, pressedScale = PiMotion.pressScale,
                onClickLabel = if (page) tr("返回对话", "Back to chat") else tr("打开${name}的页面", "Open $name’s page"), onClick = onPage).testTag("agent-who")
            val dimmed = plate.tone == AgentPlate.Tone.Trouble
            if (small) Box(who, contentAlignment = Alignment.TopCenter) {
                AgentPill(plate, pose, dimmed, press)
            } else Box(who, contentAlignment = Alignment.TopCenter) {
                Column(press, horizontalAlignment = Alignment.CenterHorizontally) {
                    // He stands on his plate, so the plate starts a little above his feet.
                    AgentCharacter(pose, dimmed = dimmed)
                    val overlap = characterHeight() * 0.055f
                    NamePlate(plate, Modifier.layout { measurable, constraints ->
                        val placed = measurable.measure(constraints); val up = overlap.roundToPx()
                        layout(placed.width, placed.height - up) { placed.place(0, -up) }
                    })
                }
            }
            if (page && onRakazo != null) RoundButton(PiIcons.OpenInNew, tr("打开 Rakazo", "Open Rakazo"), onClick = onRakazo) else Spacer(Modifier.size(48.dp))
        }
    }
}

/** The small header (openspec agent-pill-alignment): he stands in his plate, with his head above it. */
@Composable
internal fun AgentPill(plate: AgentPlate, pose: AgentPose, dimmed: Boolean, modifier: Modifier = Modifier) {
    Layout(modifier = modifier, content = {
        NamePlate(plate, Modifier, height = PILL, start = 48.dp)
        AgentCharacter(pose, scale = 0.5f, disc = false, dimmed = dimmed, stand = PILL_STAND)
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

@Composable
internal fun NamePlate(plate: AgentPlate, modifier: Modifier, height: Dp = 32.dp, start: Dp = 14.dp) {
    val palette = PiTheme.palette
    val busy = plate.tone == AgentPlate.Tone.Busy
    Box(
        modifier.piFloatingCapsule(shape = PiShapes.chip, lifted = true, borderColor = palette.accent.takeIf { busy })
            .heightIn(min = height).padding(start = start, end = if (start > 14.dp) 18.dp else 14.dp, top = 4.dp, bottom = 4.dp).testTag("agent-plate").semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        Text(plate.text, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = when (plate.tone) { AgentPlate.Tone.Busy -> palette.accent; AgentPlate.Tone.Trouble -> palette.warning; else -> MaterialTheme.colorScheme.onSurface })
    }
}

/** A header pill like the main chat's, as a circle. */
@Composable
internal fun RoundButton(icon: ImageVector?, label: String, dot: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).testTag("agent-round-button").piClickable(role = Role.Button, haptic = PiHaptic.Tick, indication = null, pressedScale = PiMotion.pressScale, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(PiSpacing.chatTopBarAction).piFloatingCapsule(shape = CircleShape, lifted = false), contentAlignment = Alignment.Center) {
            // The Sessions glyph is the same as in every other chat.
            if (icon == null) PiSidebarBarsGlyph(color = scheme.onSurface) else PiIcon(icon, size = PiIconSize.Tile, tint = scheme.onSurface)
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

/** The message box as it looks at rest, for the way between it and the pill in Sessions. Nothing in it can be used. */
@Composable
internal fun MessageBoxPicture(name: String, words: () -> Float) {
    val working = AgentStore.view?.mood == "working" && AgentStore.heard
    PiComposerShell(focused = false, busy = false) {
        val line = AgentRules.cloudLine(AgentStore.view?.model, AgentStore.cloud, AgentStore.outbox, AgentStore.missed)
        Column(Modifier.piComposerCrown(focused = false).graphicsLayer { alpha = words() }) {
            if (line != null) AgentCloudLine(line, onOpen = null, onBack = if (line.backTo) ({ }) else null, usual = usualName(AgentStore.view?.model))
            PiComposerField(AgentStore.draft, { }, tr("给${name}发消息", "Message $name"), enabled = false,
                leading = if (line == null && AgentStore.view?.model != null) ({ AgentModelMark(AgentStore.view?.model?.always, open = false, onClick = { }) }) else null) {
                if (working && AgentStore.draft.isBlank()) PiComposerStopButton("", ringColor = PiTheme.palette.accent, onStop = { }, enabled = false)
                else PiComposerSendButton(ready = AgentStore.draft.isNotBlank(), label = "", onSend = { })
            }
        }
    }
}

/** The main composer's own parts, with only text, Send or Stop, and where he thinks: he brings his own tools. */
@Composable
private fun MessageBox(name: String, view: AgentView?, reachable: Boolean, model: AgentModel?, voice: VoiceNotice, picking: Boolean, field: FocusRequester, onPicker: () -> Unit, onTyping: (Boolean) -> Unit, onSent: () -> Unit) {
    val draft = AgentStore.draft
    val working = view?.mood == "working" && reachable
    val stoppable = AgentRules.stoppable(view) && reachable
    var focused by remember { mutableStateOf(false) }
    val hint = tr("给${name}发消息", "Message $name")
    PiComposerShell(focused = focused, busy = working, modifier = Modifier.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap).onGloballyPositioned { AgentMorph.box = it.boundsInRoot() }) {
        val line = AgentRules.cloudLine(model, AgentStore.cloud, AgentStore.outbox, AgentStore.missed)
        Column(Modifier.piComposerCrown(focused = focused)) {
            if (line != null) AgentCloudLine(line, onOpen = onPicker, onBack = if (!line.backTo) null else ({ AgentStore.chooseCloud(null) }), usual = usualName(model))
            PiComposerField(draft, AgentStore::edit, hint, Modifier.focusRequester(field).testTag("agent-input").semantics { contentDescription = hint }, onFocus = { focused = it; onTyping(it) },
                leading = if (line == null && model != null) ({ AgentModelMark(model.always, picking, onPicker) }) else null) {
                val stop = tr("停止", "Stop"); val send = tr("发送", "Send")
                val talk = view?.onPi == true && StudioVoice.available
                if (talk && draft.isBlank() && (!stoppable || StudioVoice.state == VoiceState.Listening)) VoiceTalkButton(voice)
                else if (stoppable && draft.isBlank()) PiComposerStopButton(stop, ringColor = PiTheme.palette.accent, onStop = AgentStore::stop,
                    modifier = Modifier.testTag("agent-stop").semantics { contentDescription = stop }, enabled = view?.stopping != true)
                else PiComposerSendButton(ready = draft.isNotBlank(), label = send, onSend = { AgentStore.send(); onSent() },
                    modifier = Modifier.testTag("agent-send").semantics { contentDescription = send })
            }
        }
    }
}

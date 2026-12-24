package app.pi.studio.agent

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.tr
import app.pi.studio.attention.StudioAttention
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.screens.PiSidebarBarsGlyph
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import app.pi.ui.theme.piWidthClass
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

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
internal fun AgentScreen(contentPadding: PaddingValues, covered: Boolean, onOpenSessions: () -> Unit, onLeave: () -> Unit) {
    DisposableEffect(Unit) { AgentStore.enter(); onDispose { AgentStore.leave() } }
    val summary = AgentStore.summary; val view = AgentStore.view; val history = AgentStore.history
    val name = view?.name?.ifBlank { null } ?: summary?.name.orEmpty()
    val reachable = AgentStore.heard && (view?.link ?: "live") != "unreachable" && view?.link != "signed_out"
    val wide = piWidthClass().isTwoPane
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

    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("agent-screen")) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                    .then(if (showPage) Modifier.clearAndSetSemantics { } else Modifier),
            ) {
                Feed(items, list, Modifier.weight(1f), follow, { follow = it }, reachable, openRakazo = { openRakazo("chat") })
                MessageBox(name, view, reachable, onSent = { follow = true; scope.launch { list.scrollToItem(0) } })
            }
            PageLayer(showPage) {
                AgentPagePanel(waiting, wide = false, openCard, openRakazo,
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(top = headerHeight() + 6.dp).padding(horizontal = 14.dp))
            }
            Header(name, view, showPage, canOpenPage = !wide, onSessions = onOpenSessions, onPage = { pageOpen = !pageOpen }, onRakazo = { openRakazo("chat") })
        }
        if (wide) {
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            Box(Modifier.padding(top = top + 8.dp, bottom = contentPadding.calculateBottomPadding() + 8.dp).width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            AgentPagePanel(waiting, wide = true, openCard, openRakazo,
                Modifier.weight(1f).fillMaxHeight().padding(top = top + 8.dp, bottom = contentPadding.calculateBottomPadding()).padding(horizontal = 14.dp))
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
private fun Feed(items: List<Item>, state: LazyListState, modifier: Modifier, follow: Boolean, onFollow: (Boolean) -> Unit, reachable: Boolean, openRakazo: () -> Unit) {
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
    val small = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val top = if (small) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp else headerHeight() + 24.dp
    LazyColumn(
        modifier.fillMaxWidth().testTag("agent-feed"), state = state, reverseLayout = true,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = top, bottom = 12.dp),
    ) {
        items(items, key = { it.key }, contentType = { it::class }) { item ->
            Box(Modifier.padding(top = if (item is Item.Said && item.close) 5.dp else 10.dp)) {
                when (item) {
                    is Item.Time -> AgentTimeLine(item.at)
                    is Item.Said -> AgentMessageView(item.message, busy = item.message.id in AgentStore.answering,
                        onAnswer = { block, answer, done -> AgentStore.answer(item.message, block, answer, done) }, onOpenRakazo = openRakazo)
                    is Item.Writing -> AgentBubble(Modifier.testTag("agent-writing")) { PiMarkdownText(item.text, streaming = true) }
                    is Item.Unsent -> OutgoingMessage(item.item, reachable) { AgentStore.discard(item.item.id) }
                }
            }
        }
    }
}

@Composable
private fun Header(name: String, view: AgentView?, page: Boolean, canOpenPage: Boolean, onSessions: () -> Unit, onPage: () -> Unit, onRakazo: () -> Unit) {
    val ground = MaterialTheme.colorScheme.background
    val small = !page && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val plate = AgentRules.plate(name, view, AgentStore.heard)
    val pose = AgentRules.pose(view, AgentStore.heard, AgentStore.summary?.attention)
    Row(
        Modifier.fillMaxWidth()
            // The conversation passes beneath him; his page starts below him.
            .then(if (page) Modifier else Modifier.background(Brush.verticalGradient(0f to ground, 0.8f to ground, 0.9f to ground.copy(alpha = 0.7f), 1f to ground.copy(alpha = 0f))))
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
            Row(press, verticalAlignment = Alignment.CenterVertically) {
                AgentCharacter(pose, scale = 0.8f, disc = AgentArtwork.sprite == null, dimmed = dimmed)
                NamePlate(plate, Modifier.offset(x = (-8).dp).weight(1f, fill = false))
            }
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
        if (page) RoundButton(PiIcons.OpenInNew, tr("打开 Rakazo", "Open Rakazo"), onClick = onRakazo) else Spacer(Modifier.size(48.dp))
    }
}

@Composable
private fun NamePlate(plate: AgentPlate, modifier: Modifier) {
    val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    val busy = plate.tone == AgentPlate.Tone.Busy
    val fill = scheme.surfaceContainerHigh
    Box(
        modifier.shadow(6.dp, shape).clip(shape).background(fill)
            .then(if (busy) Modifier.background(palette.accent.copy(alpha = 0.12f)) else Modifier)
            .border(1.dp, if (busy) palette.accent else scheme.outlineVariant, shape)
            .heightIn(min = 32.dp).padding(horizontal = 15.dp, vertical = 4.dp).testTag("agent-plate").semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        Text(plate.text, style = PiType.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = when (plate.tone) { AgentPlate.Tone.Busy -> palette.accent; AgentPlate.Tone.Trouble -> palette.warning; else -> scheme.onSurface })
    }
}

/** The message box and the round buttons lie on the page like the bubbles do. */
@Composable
private fun chromeFill() = if (PiTheme.isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerHigh

@Composable
private fun RoundButton(icon: ImageVector?, label: String, dot: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp)) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(chromeFill()).border(1.dp, scheme.outlineVariant, CircleShape)
                .piClickable(role = Role.Button, haptic = PiHaptic.Tick, onClick = onClick).semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            // The Sessions glyph is the same as in every other chat.
            if (icon == null) PiSidebarBarsGlyph(color = scheme.onSurface) else Icon(icon, null, Modifier.size(21.dp), tint = scheme.onSurface)
        }
        if (dot) Box(Modifier.align(Alignment.TopEnd).size(11.dp).clip(CircleShape).background(scheme.background).padding(2.dp).clip(CircleShape).background(PiTheme.palette.accent))
    }
}

/** Text, and Send or Stop. Nothing else: he brings his own model and tools. */
@Composable
private fun MessageBox(name: String, view: AgentView?, reachable: Boolean, onSent: () -> Unit) {
    val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme
    val draft = AgentStore.draft
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .shadow(6.dp, shape).clip(shape).background(chromeFill()).border(1.dp, scheme.outlineVariant, shape)
            .heightIn(min = 54.dp).padding(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            draft, AgentStore::edit,
            Modifier.weight(1f).padding(start = 18.dp, end = 4.dp, top = 12.dp, bottom = 12.dp).testTag("agent-input")
                .semantics { contentDescription = tr("给${name}发消息", "Message $name") },
            textStyle = PiType.prose.copy(color = scheme.onSurface), cursorBrush = SolidColor(palette.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), maxLines = 6,
            decorationBox = { field ->
                Box { if (draft.isEmpty()) Text(tr("给${name}发消息", "Message $name"), style = PiType.prose, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis); field() }
            },
        )
        val stop = view?.mood == "working" && reachable && draft.isBlank()
        val send = draft.isNotBlank()
        val fill = when { stop -> scheme.onSurface; send -> palette.accent; else -> androidx.compose.ui.graphics.Color.Transparent }
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(fill)
                .piClickable(enabled = (stop && !view.stopping) || send, role = Role.Button, haptic = PiHaptic.Click) {
                    if (stop) AgentStore.stop() else { AgentStore.send(); onSent() }
                }
                .testTag(if (stop) "agent-stop" else "agent-send").semantics { contentDescription = if (stop) tr("停止", "Stop") else tr("发送", "Send") },
            contentAlignment = Alignment.Center,
        ) {
            if (stop) Box(Modifier.size(13.dp).clip(RoundedCornerShape(3.dp)).background(scheme.surface))
            else Icon(PiIcons.Send, null, Modifier.size(20.dp), tint = if (send) palette.contrastOn(palette.accent) else palette.muted)
        }
    }
}

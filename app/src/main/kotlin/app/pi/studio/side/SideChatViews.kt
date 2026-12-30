package app.pi.studio.side

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import app.pi.ui.render.FlowHandOver
import app.pi.ui.render.LocalFlowHandOver
import app.pi.ui.render.risingRow
import app.pi.ui.render.TextReveal
import app.pi.ui.render.flowingMarkdown
import app.pi.ui.render.rememberFlowingText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.chat.StudioCanvasHeader
import app.pi.studio.chat.StudioCanvasLayout
import app.pi.studio.chat.rememberSheetClose
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiComposerField
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiComposerStopButton
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSegmentedControl
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSheetChromeMetrics
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piSurface
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.screens.relativeTime
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val EDGE = 18.dp
private val TOUCH = 48.dp
/** The padding inside a PiTextAction, taken back so that its words line up with the text above. */
private val ACTION_INSET = 10.dp

/** The side chat over the chat, on a narrow screen (openspec btw-side-chat, board `side-chat`). */
@Composable
internal fun SideChatSheet(session: PiSessionViewModel) {
    val side = session.sideChat
    PiSheet(onDismiss = side::close, fullHeight = true) { SideChatPanel(session, rememberSheetClose(side::close)) }
}

/** The side chat beside the chat, in the slot of the canvas. */
@Composable
internal fun SideChatPane(session: PiSessionViewModel, widthDp: Int) {
    val side = session.sideChat
    BackHandler(enabled = side.open && side.page == SideChatStore.Page.Thread) { side.close() }
    Column(
        Modifier
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
            .padding(top = 10.dp, end = StudioCanvasLayout.PANE_END_GAP_DP.dp, bottom = PiSpacing.composerBottomGap)
            .width(widthDp.dp)
            .piSurface(depth = PiDepth.Floating, shape = PiShapes.input, containerColor = PiSheetChromeMetrics.containerColor),
    ) { SideChatPanel(session, side::close) }
}

@Composable
private fun ColumnScope.SideChatPanel(session: PiSessionViewModel, close: () -> Unit) {
    val side = session.sideChat
    val head = Modifier.padding(start = if (side.page == SideChatStore.Page.Thread) EDGE else 4.dp, end = 4.dp, top = 2.dp)
    BackHandler(enabled = side.page != SideChatStore.Page.Thread) { side.back() }
    when (side.page) {
        SideChatStore.Page.Thread -> {
            StudioCanvasHeader(tr("旁聊", "Side chat"), head, subtitle = tr("能看到这个对话和项目文件", "Sees this chat and its files"), onClose = close) {
                ThreadActions(side)
            }
            Thread(side, Modifier.weight(1f))
            MessageBox(side)
        }
        SideChatStore.Page.Pins -> {
            StudioCanvasHeader(tr("以后再说", "Pinned for later"), head, onBack = side::back, backLabel = tr("返回旁聊", "Back to side chat"), onClose = close)
            Pins(side, Modifier.weight(1f))
        }
        SideChatStore.Page.BringBack -> {
            StudioCanvasHeader(tr("带回主对话", "Bring back to main chat"), head, onBack = side::back, backLabel = tr("返回旁聊", "Back to side chat"), onClose = close)
            BringBack(session, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ThreadActions(side: SideChatStore) {
    val palette = PiTheme.palette
    val count = side.pins?.size
    if (side.view?.pins?.board != null) {
        val label = if (count == null) tr("以后再说", "Pinned for later") else tr("以后再说，$count 个", "Pinned for later, $count")
        Row(
            Modifier.heightIn(min = TOUCH).widthIn(min = TOUCH).piClickable(role = Role.Button, onClick = side::showPins)
                .semantics { contentDescription = label }.testTag("side-pins").padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            PiIcon(PiIcons.Pin, size = PiIconSize.Inline, tint = palette.muted)
            if (count != null) Text(count.toString(), style = PiType.body.copy(fontWeight = FontWeight.Medium), color = palette.text)
        }
    }
    if (side.view?.items.orEmpty().isNotEmpty()) Box {
        var menu by remember { mutableStateOf(false) }
        PiIconSquareButton(PiIcons.MoreHorizontal, tr("更多", "More"), { menu = true }, size = TOUCH)
        PiMenu(menu, { menu = false }, listOf(PiMenuItem(tr("重新开始旁聊", "Start over"), icon = PiIcons.Replay) { menu = false; side.startOver() }), PiMenuPlacement.Below, alignEnd = true)
    }
}

// ------------------------------------------------------------------------------- thread

@Composable
private fun Thread(side: SideChatStore, modifier: Modifier) {
    val view = side.view ?: SideView()
    if (view.items.isEmpty() && !side.asking) {
        Text(
            tr("在这里问，不会打断 Pi，也不会进入主对话。旁聊能看到这个对话和项目文件，但不会改动它们。", "Ask here without interrupting Pi or adding to the main chat. The side chat sees this chat and the project’s files, and changes nothing."),
            modifier.padding(horizontal = EDGE, vertical = 10.dp), style = PiType.body, color = PiTheme.palette.muted,
        )
        return
    }
    val list = rememberLazyListState()
    // Stays at the newest line until the owner scrolls away from it.
    var follow by remember { mutableStateOf(true) }
    val near = with(LocalDensity.current) { TOUCH.toPx() }
    LaunchedEffect(list) {
        snapshotFlow { Triple(list.isScrollInProgress, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) }
            .collectLatest { (moving, index, offset) -> if (moving) follow = index == 0 && offset < near }
    }
    LaunchedEffect(view.items.size, view.running) { if (follow || view.items.lastOrNull()?.role == "owner") { follow = true; list.scrollToItem(0) } }
    // The answer whose actions show besides the newest one's.
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val newest = remember(view.items) { view.items.asReversed() }
    val hand = remember { FlowHandOver() }
    LaunchedEffect(hand) { hand.glide.run() }
    val moving by remember(hand) { derivedStateOf { hand.moving } }
    val rising = if (moving) Modifier.risingRow(hand, follow) else Modifier
    CompositionLocalProvider(LocalFlowHandOver provides hand) { LazyColumn(
        modifier.fillMaxWidth().testTag("side-thread"), state = list, reverseLayout = true,
        contentPadding = PaddingValues(horizontal = EDGE, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Top),
    ) {
        if (view.running) item(key = "writing") { Box(rising) { Writing(side, view) } }
        if (view.interrupted) item(key = "interrupted") { Note(tr("回答被中断了，请再问一次。", "The answer was interrupted. Ask again.")) }
        items(newest, key = { it.id }, contentType = { it.role }) { item ->
            when (item.role) {
                "owner" -> OwnerLine(item.text)
                "pin" -> item.pin?.let { PinCard(side, item.id, it) }
                else -> Box(if (!view.running && item.id == view.lastAnswer) rising else Modifier) { Answer(side, item, shown = item.id == view.lastAnswer || item.id == picked, onPick = { picked = if (picked == item.id) null else item.id }) }
            }
        }
    } }
}

@Composable
private fun OwnerLine(text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        SelectionContainer(Modifier.padding(start = 48.dp)) {
            Text(
                text, Modifier.piSurface(depth = PiDepth.Flat, shape = PiShapes.bubbleOwner, containerColor = PiSheetChromeMetrics.sheetCardBg).padding(horizontal = 14.dp, vertical = 9.dp),
                style = PiType.prose, color = PiTheme.palette.text,
            )
        }
    }
}

@Composable
private fun Note(text: String, trouble: Boolean = false) =
    Text(text, style = PiType.caption, color = if (trouble) PiTheme.palette.error else PiTheme.palette.muted)

@Composable
private fun Answer(side: SideChatStore, item: SideItem, shown: Boolean, onPick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (item.text.isNotBlank()) Box(Modifier.piClickable(onClickLabel = tr("显示操作", "Show actions"), indication = null, onClick = onPick)) { Flowing(item.text, item.text, writing = false) }
        item.error?.let { Note(tr("没能回答：$it", "It could not answer: $it"), trouble = true) }
        if (item.stopped) Note(tr("已停止", "Stopped"))
        if (shown && item.text.isNotBlank()) Row(Modifier.offset(x = -ACTION_INSET), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PiTextAction(tr("带回主对话", "Bring back"), side::bringBack, Modifier.heightIn(min = TOUCH).testTag("side-bring-back"), leadingIcon = PiIcons.Reply)
            if (side.view?.pins?.available == true) PiTextAction(
                tr("以后再说", "Pin for later"), { side.pinAnswer(item.id) }, Modifier.heightIn(min = TOUCH).testTag("side-pin"),
                enabled = side.view?.running != true && !side.asking, leadingIcon = PiIcons.Pin,
            )
        }
    }
}

/** An answer, which flows in as in the main chat (openspec calm-streaming-text). */
@Composable
private fun Flowing(key: String, text: String, writing: Boolean) {
    val flowing = rememberFlowingText(key, text, writing, LocalFlowHandOver.current); val flow = flowing.flow
    PiMarkdownText(if (flow != null) flowingMarkdown(flowing.text, flow) else flowing.text, streaming = flowing.writing, reveal = flow?.let { TextReveal(it, 0) })
}

@Composable
private fun Writing(side: SideChatStore, view: SideView) {
    Column(Modifier.testTag("side-writing"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (side.writing.isNotBlank()) Flowing("writing", side.writing, writing = view.doing == null)
        if (side.writing.isBlank() || view.doing != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PiSpinner(size = 13.dp, strokeWidth = 1.5.dp, color = PiTheme.palette.accent)
            Note(SideRules.step(view.doing))
        }
    }
}

@Composable
private fun MessageBox(side: SideChatStore) {
    val running = side.view?.running == true
    var focused by remember { mutableStateOf(false) }
    val hint = tr("在旁边问一句", "Ask on the side")
    PiComposerShell(focused = focused, busy = running, modifier = Modifier.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, top = 4.dp, bottom = 12.dp)) {
        PiComposerField(side.draft, { side.draft = it }, hint, Modifier.testTag("side-input").semantics { contentDescription = hint }, onFocus = { focused = it }) {
            val stop = tr("停止", "Stop"); val send = tr("发送", "Send")
            if (running) PiComposerStopButton(stop, ringColor = PiTheme.palette.accent, onStop = side::stop)
            else PiComposerSendButton(ready = side.draft.isNotBlank() && !side.asking, label = send, onSend = side::sendDraft, modifier = Modifier.testTag("side-send"))
        }
    }
}

// ------------------------------------------------------------------------------- pins

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PinCard(side: SideChatStore, id: String, pin: SidePin) {
    val palette = PiTheme.palette
    val busy = id in side.busyPins
    if (pin.state == "undone") return Note(tr("已撤销：${pin.title}", "Undone: ${pin.title}"))
    var editing by rememberSaveable(id) { mutableStateOf(false) }
    PiCard(Modifier.fillMaxWidth().testTag("side-pin-card"), depth = PiDepth.Flat, containerColor = PiSheetChromeMetrics.sheetCardBg,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
        val (label, tone, icon) = when (pin.state) {
            "saved" -> Triple(tr("已记到 ${pin.board} 的看板", "Pinned to the ${pin.board} board"), palette.success, PiIcons.Check)
            "failed" -> Triple(tr("没有保存", "Not saved"), palette.error, PiIcons.Warning)
            else -> Triple(tr("这个想法属于哪个项目？", "Which project is this for?"), palette.accent, PiIcons.Pin)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            PiIcon(icon, size = PiIconSize.Inline, tint = tone)
            Text(label, style = PiType.caption.copy(fontWeight = FontWeight.Medium), color = tone)
        }
        if (editing && pin.state == "saved") {
            EditPin(pin, onCancel = { editing = false }) { title, note -> editing = false; side.editPin(id, title, note) }
            return@PiCard
        }
        Text(pin.title, Modifier.padding(top = 5.dp), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = palette.text)
        if (pin.note.isNotBlank()) Text(pin.note, Modifier.padding(top = 2.dp), style = PiType.body, color = palette.muted)
        pin.error?.let { Box(Modifier.padding(top = 4.dp)) { Note(it, trouble = true) } }
        if (pin.state == "choose") {
            var all by rememberSaveable(id) { mutableStateOf(false) }
            FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (all) pin.projects else pin.projects.take(FEW)).forEach { PiChip(it, { side.pinOn(id, it) }, enabled = !busy) }
                if (!all && pin.projects.size > FEW) PiChip(tr("还有 ${pin.projects.size - FEW} 个", "${pin.projects.size - FEW} more"), { all = true })
            }
        }
        Row(Modifier.offset(x = -ACTION_INSET), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val touch = Modifier.heightIn(min = TOUCH)
            if (pin.state == "saved") PiTextAction(tr("编辑", "Edit"), { editing = true }, touch, enabled = !busy)
            if (pin.state == "failed") pin.board?.let { board -> PiTextAction(tr("重试", "Try again"), { side.pinOn(id, board) }, touch, enabled = !busy) }
            PiTextAction(if (pin.state == "saved") tr("撤销", "Undo") else tr("放弃", "Discard"), { side.undoPin(id) }, touch.testTag("side-pin-undo"), enabled = !busy)
        }
    }
}
private const val FEW = 8

@Composable
private fun EditPin(pin: SidePin, onCancel: () -> Unit, onSave: (String, String) -> Unit) {
    var title by rememberSaveable { mutableStateOf(pin.title) }
    var note by rememberSaveable { mutableStateOf(pin.note) }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PiTextField(title, { title = it }, label = tr("标题", "Title"), singleLine = false)
        PiTextField(note, { note = it }, label = tr("说明", "Note"), singleLine = false)
        Row(Modifier.offset(x = -ACTION_INSET), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PiTextAction(tr("保存", "Save"), { onSave(title, note) }, Modifier.heightIn(min = TOUCH), enabled = title.isNotBlank())
            PiTextAction(tr("取消", "Cancel"), onCancel, Modifier.heightIn(min = TOUCH), tone = PiTheme.palette.muted)
        }
    }
}

@Composable
private fun Pins(side: SideChatStore, modifier: Modifier) {
    val palette = PiTheme.palette
    val board = side.view?.pins?.board.orEmpty()
    val pins = side.pins
    LazyColumn(modifier.fillMaxWidth().testTag("side-pin-list"), contentPadding = PaddingValues(horizontal = EDGE, vertical = 8.dp)) {
        item {
            Text(
                when {
                    pins.isNullOrEmpty() && side.pinsFailed -> tr("读不到 $board 的看板。", "The $board board could not be read.")
                    pins == null -> tr("正在读取…", "Loading…")
                    pins.isEmpty() -> tr("$board 还没有搁置的想法。在回答下面点“以后再说”。", "Nothing is set aside for $board yet. Tap Pin for later under an answer.")
                    else -> tr("为 $board 搁置的想法。你开始之前，Pi 不会去做。", "Ideas set aside for $board. Pi won’t pick them up until you start one.")
                },
                Modifier.padding(bottom = 6.dp), style = PiType.body, color = palette.muted,
            )
            if (pins.isNullOrEmpty() && side.pinsFailed) PiTextAction(tr("重试", "Try again"), side::loadPins, Modifier.heightIn(min = TOUCH))
        }
        items(pins.orEmpty(), key = { it.id }) { idea ->
            Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(idea.title, style = PiType.body.copy(fontWeight = FontWeight.Medium), color = palette.text)
                    val from = when {
                        idea.chat != null && idea.chat == side.view?.sessionId -> tr("来自这个对话", "from this chat")
                        idea.from != null -> tr("来自“${idea.from}”", "from “${idea.from}”")
                        else -> null
                    }
                    Text(listOfNotNull(idea.id, relativeTime(idea.at), from).joinToString(tr("，", ", ")), style = PiType.caption, color = palette.muted)
                }
                PiTextAction(tr("开始", "Start"), { side.start(idea) }, Modifier.heightIn(min = TOUCH))
            }
            PiDivider()
        }
    }
}

// ------------------------------------------------------------------------------- bringing back

@Composable
private fun ColumnScope.BringBack(session: PiSessionViewModel, modifier: Modifier) {
    val side = session.sideChat
    val palette = PiTheme.palette
    // Only this one fact of the main chat matters here.
    val working by remember(session) { session.state.map { it.streaming }.distinctUntilChanged() }.collectAsStateWithLifecycle(session.state.value.streaming)
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = EDGE, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PiSegmentedControl(listOf("summary" to tr("摘要", "Summary"), "whole" to tr("整个旁聊", "Whole side chat")), if (side.whole) "whole" else "summary", { side.choose(whole = it == "whole") }, Modifier.fillMaxWidth())
        val text = side.digest
        when {
            text != null -> PiTextField(text, { side.digest = it }, Modifier.testTag("side-digest"), singleLine = false)
            side.digestFailed -> {
                Note(tr("没能写出摘要。", "The summary could not be written."), trouble = true)
                PiTextAction(tr("重试", "Try again"), { side.choose(side.whole) }, Modifier.heightIn(min = TOUCH))
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PiSpinner(size = 13.dp, strokeWidth = 1.5.dp, color = palette.accent)
                Note(tr("正在写摘要", "Writing the summary"))
            }
        }
        if (working) Note(tr("Pi 还在工作，当前任务完成后才会读到这条。", "Pi is still working. It reads this when the current task finishes."))
    }
    PiPrimaryButton(
        tr("加到主对话", "Add to main chat"), side::addToMain,
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 14.dp).testTag("side-add"), enabled = !side.digest.isNullOrBlank(),
    )
}

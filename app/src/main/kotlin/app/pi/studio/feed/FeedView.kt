package app.pi.studio.feed

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.pi.i18n.tr
import app.pi.protocol.Notice
import app.pi.studio.agent.AgentStore
import app.pi.ui.a2ui.A2uiRemoteImage
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiNoticeBar
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiWidthClass
import app.pi.ui.theme.piWidthClass
import kotlinx.coroutines.delay

private val PICTURE = 150.dp
private const val UNDO_MS = 6_000L

/**
 * The feed (openspec add-feed, board `design/boards/feed` b): newest first, everything mixed, with filters on top.
 * [open]: the way to the coding chat a release checklist belongs to, if it is there.
 */
@Composable
internal fun FeedPage(
    bottomInset: androidx.compose.ui.unit.Dp,
    onOpenAgent: () -> Unit,
    open: (String) -> (() -> Unit)?,
    onScrolled: (Boolean) -> Unit,
    onTune: () -> Unit,
    /** What stands over the top of it. */
    topInset: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val context = LocalContext.current
    val state = FeedStore.state
    LifecycleResumeEffect(AgentStore.whom) { FeedStore.load(context); onPauseOrDispose { } }
    // Seen when it is on screen, not when it arrived.
    LaunchedEffect(state?.items, state?.confirmed) { if (state?.confirmed == true) FeedStore.markSeen(context) }
    var filter by rememberSaveable { mutableStateOf(FeedFilter.All) }
    var gone by remember { mutableStateOf<FeedItem?>(null) }
    LaunchedEffect(gone) { if (gone != null) { delay(UNDO_MS); gone = null } }

    Box(Modifier.fillMaxSize().testTag("feed")) {
        when {
            state == null -> FeedWaits(FeedStore.problem) { FeedStore.load(context) }
            !state.confirmed -> FeedFirstDay(state, topInset, bottomInset, onScrolled)
            else -> FeedStream(state, filter, { filter = it }, topInset, bottomInset, onScrolled, onTune) { item ->
                FeedCard(
                    item = item,
                    onStart = { if (AgentStore.say(FeedRules.start(item)) != null) FeedStore.set(item.id, "doing") },
                    onAgent = onOpenAgent,
                    onDiscuss = { AgentStore.edit(FeedRules.discuss(item, AgentStore.draft), typed = false); onOpenAgent() },
                    onSession = item.session?.let(open),
                    onSave = { FeedStore.set(item.id, if (item.saved) "open" else "saved") },
                    onDismiss = { gone = item; FeedStore.set(item.id, "dismissed") },
                )
            }
        }
        gone?.let { item ->
            PiNoticeBar(
                tone = Notice.Tone.Info,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = PiSpacing.pageHorizontal).padding(bottom = bottomInset + 12.dp).testTag("feed-undo"),
                actionLabel = tr("撤销", "Undo"),
                onAction = { gone = null; FeedStore.restore(item) },
            ) { m ->
                Text(if (item.news) tr("会减少这类内容", "Fewer like this") else tr("已移除", "Removed"), m, style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun FeedWaits(problem: String?, onRetry: () -> Unit) = Column(
    Modifier.fillMaxSize().padding(PiSpacing.unit), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
) {
    if (problem == null) PiSpinner() else {
        Text(problem, style = PiType.body, color = PiTheme.palette.muted)
        PiTextAction(tr("重试", "Try again"), onRetry)
    }
}

@Composable
private fun FeedStream(
    state: FeedState, filter: FeedFilter, onFilter: (FeedFilter) -> Unit, topInset: androidx.compose.ui.unit.Dp, bottomInset: androidx.compose.ui.unit.Dp,
    onScrolled: (Boolean) -> Unit, onTune: () -> Unit, card: @Composable (FeedItem) -> Unit,
) {
    val grid = rememberLazyStaggeredGridState()
    val scrolled by remember { derivedStateOf { grid.canScrollBackward } }
    LaunchedEffect(scrolled) { onScrolled(scrolled) }
    val shown = remember(state.items, filter) { state.items.filter(filter::takes) }
    // Unfolded there is room for two beside each other.
    val columns = if (piWidthClass() == PiWidthClass.Compact) 1 else 2
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(columns), state = grid, modifier = Modifier.fillMaxSize().testTag("feed-list"),
        contentPadding = PaddingValues(start = PiSpacing.pageHorizontal, end = PiSpacing.pageHorizontal, top = topInset + if (topInset > 0.dp) 0.dp else 10.dp, bottom = PiSpacing.scrollBottom + bottomInset),
        verticalItemSpacing = 12.dp, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "filters", span = StaggeredGridItemSpan.FullLine) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (f in FeedFilter.entries) PiChip(f.label, { onFilter(f) }, Modifier.testTag("feed-filter-" + f.name), selected = f == filter)
                }
                FeedLine(state)
            }
        }
        items(shown, key = { it.id }) { card(it) }
        if (shown.isEmpty()) item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
            Text(
                when {
                    filter == FeedFilter.Saved -> tr("保存的内容会留在这里。", "What you save stays here.")
                    state.items.isEmpty() && state.working == null -> tr("现在没有新内容。", "Nothing new right now.")
                    state.items.isEmpty() -> ""
                    else -> tr("这里现在没有内容。", "Nothing here right now.")
                },
                Modifier.fillMaxWidth().padding(vertical = 24.dp), style = PiType.body, color = PiTheme.palette.muted,
            )
        }
        if (shown.isNotEmpty() && filter == FeedFilter.All) item(key = "end", span = StaggeredGridItemSpan.FullLine) {
            Row { PiTextAction(tr("调整关注的内容", "Change what it follows"), onTune, Modifier.offset(x = (-8).dp)) }
        }
    }
}

/** When it was filled and when it comes again, or why not. */
@Composable
private fun FeedLine(state: FeedState) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = System.currentTimeMillis() } }
    val problem = FeedStore.problem ?: state.error?.let { tr("上次更新没有成功：$it。", "The last update didn’t work: $it.") }
    val next = FeedRules.clock(state.next)?.let { tr("下次 $it", "next $it") }
    val text = when {
        problem != null -> problem
        state.working != null -> tr("正在查找新内容", "Looking for something new")
        !state.on -> tr("信息流已关闭", "The feed is off")
        state.filled != null -> listOfNotNull(tr("${FeedRules.ago(FeedRules.millis(state.filled), now)}前更新", "Updated ${FeedRules.ago(FeedRules.millis(state.filled), now)}${if (now - FeedRules.millis(state.filled) < 60_000) "" else " ago"}"), next).joinToString(" · ")
        else -> next.orEmpty()
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.working != null && problem == null) PiSpinner()
        Text(text, Modifier.weight(1f).testTag("feed-line"), style = PiType.caption, color = if (problem != null) PiTheme.palette.warning else PiTheme.palette.muted)
    }
}

@Composable
internal fun FeedCard(
    item: FeedItem, onStart: () -> Unit, onAgent: () -> Unit, onDiscuss: () -> Unit, onSession: (() -> Unit)?, onSave: () -> Unit, onDismiss: () -> Unit,
) {
    val palette = PiTheme.palette
    val uris = LocalUriHandler.current
    val open: (() -> Unit)? = item.link?.let { { runCatching { uris.openUri(it) } } }
    PiCardGroupRow(PiCardGroupPosition.Single, Modifier.testTag("feed-item-" + item.id), onClick = open, contentPadding = PaddingValues(0.dp)) {
        item.image?.let { A2uiRemoteImage(it, null, autoLoad = true, compact = true, Modifier.fillMaxWidth().height(PICTURE), quiet = true) }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.gutter)) {
                val icon = when { item.news -> PiIcons.FileText; item.kind == "update" -> if (item.session != null) PiIcons.Checklist else PiIcons.Visibility; else -> PiIcons.Lightbulb }
                val from = when { item.news -> item.site.orEmpty(); item.session != null -> tr("你的发布", "Your release"); item.kind == "update" -> tr("持续关注", "Watching for you"); else -> tr("想法", "Idea") }
                PiIcon(icon, size = PiIconSize.Inline, tint = palette.muted, contentDescription = null)
                Text(from, Modifier.weight(1f), style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(FeedRules.ago(item.at, System.currentTimeMillis()), style = PiType.caption, color = palette.muted)
            }
            Text(item.title, Modifier.padding(top = 4.dp).semantics { heading() }, style = PiType.topBarTitle, color = palette.text)
            // What he already gave away needs no explanation any more.
            if (!item.doing) {
                Text(item.body, Modifier.padding(top = 3.dp), style = PiType.body, color = palette.text)
                (item.why ?: item.interest)?.let { Text(it, Modifier.padding(top = 6.dp), style = PiType.caption, color = palette.muted) }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                val him = AgentStore.summary?.name ?: tr("助手", "Your assistant")
                when {
                    item.doing -> {
                        PiSpinner()
                        Text(tr("$him 正在处理", "$him is on it"), Modifier.weight(1f).padding(start = 6.dp), style = PiType.chipLabel, color = palette.accent, maxLines = 2)
                        PiTextAction(tr("打开对话", "Open chat"), onAgent)
                    }
                    item.kind == "idea" -> { PiPrimaryButton(tr("开始", "Start"), onStart, compact = true, glow = false); PiTextAction(tr("讨论", "Discuss"), onDiscuss) }
                    onSession != null -> PiPrimaryButton(tr("打开对话", "Open the chat"), onSession, compact = true, glow = false)
                    item.kind == "update" && item.session == null -> PiPrimaryButton(tr("打开对话", "Open the chat"), onAgent, compact = true, glow = false)
                    else -> PiTextAction(tr("讨论", "Discuss"), onDiscuss, Modifier.offset(x = (-8).dp))
                }
                if (!item.doing) {
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    if (item.kind != "update") PiIconSquareButton(
                        PiIcons.Bookmark, if (item.saved) tr("取消保存", "Saved. Tap to undo") else tr("保存", "Save"), onSave,
                        tint = if (item.saved) palette.accent else palette.muted, size = PiSpacing.chatTopBarAction,
                        containerColor = if (item.saved) palette.selectedBg else androidx.compose.ui.graphics.Color.Transparent,
                    )
                    PiIconSquareButton(PiIcons.Close, tr("不感兴趣", "Not for me"), onDismiss, Modifier.offset(x = 10.dp), tint = palette.muted, size = PiSpacing.scrollArrowTap)
                }
            }
        }
    }
}

/** Before the first fill he says whether this is what he wants to hear about (D5). */
@Composable
private fun FeedFirstDay(state: FeedState, topInset: androidx.compose.ui.unit.Dp, bottomInset: androidx.compose.ui.unit.Dp, onScrolled: (Boolean) -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.canScrollBackward) { onScrolled(scroll.canScrollBackward) }
    // It looks by itself once. If that fails, the reason is there and he can try again or write his own.
    LaunchedEffect(Unit) { if (state.interests.isEmpty() && state.working == null && state.error == null) FeedStore.propose() }
    val looking = state.working == "propose"
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = PiSpacing.pageHorizontal).padding(top = 18.dp + topInset, bottom = PiSpacing.scrollBottom + bottomInset).testTag("feed-first"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = app.pi.ui.components.PiMeasure.prose), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(tr("你想看到这些内容吗？", "Is this what you want to hear about?"), Modifier.semantics { heading() }, style = PiType.screenTitle, color = PiTheme.palette.text)
            Text(tr("来自你的项目、笔记和日历。不合适的可以关掉。", "Taken from your projects, notes and calendar. Turn off what doesn’t fit."), style = PiType.body, color = PiTheme.palette.muted)
            if (looking) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PiSpinner()
                Text(tr("正在了解你关注什么", "Finding out what you follow"), style = PiType.body, color = PiTheme.palette.muted)
            }
            (FeedStore.problem ?: state.error)?.let {
                Text(tr("没有成功：$it", "That didn’t work: $it"), style = PiType.caption, color = PiTheme.palette.warning)
                PiTextAction(tr("重试", "Try again"), FeedStore::propose, Modifier.offset(x = (-8).dp))
            }
            FeedInterests(state)
            PiPrimaryButton(
                tr("现在开始", "Fill it now"), FeedStore::fill, Modifier.fillMaxWidth().testTag("feed-fill"),
                enabled = !looking && state.interests.any { it.on },
            )
            Text(tr("在后台进行，你可以离开。", "It fills in the background. You can leave."), style = PiType.caption, color = PiTheme.palette.muted)
        }
    }
}

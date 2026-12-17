package app.pi.knowledge

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.*
import app.pi.protocol.UserMessage
import app.pi.ui.blocks.UserMessageBlock
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.serialization.json.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.*
import androidx.navigation3.ui.NavDisplay
import app.pi.remote.StudioSourceProblem
import app.pi.studio.LocalStudioMode
import app.pi.ui.screens.ChatEmptyWelcome
import app.pi.ui.screens.ComposerSendButton
import app.pi.ui.screens.FloatingCapsuleIcon
import app.pi.ui.screens.FloatingTopCapsule
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable private data object ThreadKey : NavKey
@Serializable private data object SourcesKey : NavKey

@Composable
internal fun StudioModeControl(reader: Boolean) {
    val change = LocalStudioMode.current ?: return
    val knowledge = tr("知识", "Knowledge")
    val projects = tr("项目", "Projects")
    if (LocalConfiguration.current.screenWidthDp >= 620) {
        PiSegmentedControl(
            listOf("read" to knowledge, "code" to projects),
            if (reader) "read" else "code",
            { change(it == "read") },
            Modifier.width(210.dp),
        )
    } else if (LocalConfiguration.current.screenWidthDp >= 410) {
        PiChip(if (reader) projects else knowledge, { change(!reader) },
            leadingIcon = if (reader) PiIcons.Folder else PiIcons.Lightbulb)
    } else {
        FloatingTopCapsule(false) {
            FloatingCapsuleIcon({ change(!reader) }, if (reader) projects else knowledge,
                if (reader) PiIcons.Folder else PiIcons.Lightbulb)
        }
    }
}

@Composable
internal fun KnowledgeScreen(
    model: KnowledgeModel,
    reconnect: () -> Unit,
    target: @Composable () -> Unit,
    onProject: (String, (Boolean) -> Unit) -> Unit,
    render: @Composable (String) -> Unit,
) {
    val stack = rememberNavBackStack(ThreadKey)
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.ready) {
        while (state.ready) { model.refresh(); delay(60000) }
    }
    Column(Modifier.fillMaxSize().background(PiTheme.palette.pageBg)
        .statusBarsPadding().navigationBarsPadding().imePadding()) {
        if (state.error != null) {
            Column(Modifier.fillMaxWidth().padding(PiSpacing.pageHorizontal)) {
                Text(state.error.orEmpty(), style = PiType.body, color = PiTheme.palette.error)
                if (!state.ready) {
                    PiTextAction(tr("重新连接","Reconnect"), reconnect, leadingIcon = PiIcons.Refresh)
                    target()
                }
            }
        }
        NavDisplay(backStack = stack, onBack = { if (stack.size > 1) stack.removeLastOrNull() },
            entryProvider = entryProvider {
                entry<ThreadKey> {
                    ReaderThread(model, state, { stack.add(SourcesKey) }, onProject, render)
                }
                entry<SourcesKey> { Sources(model, state) { stack.removeLastOrNull() } }
            })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderThread(
    model: KnowledgeModel, s: KnowledgeState, sources: () -> Unit,
    onProject: (String, (Boolean) -> Unit) -> Unit, render: @Composable (String) -> Unit,
) {
    val list = rememberLazyListState()
    var expanded by rememberSaveable { mutableStateOf(true) }
    val unread = s.cards.filter { it.str("status") == "unread" }
    val canStart = s.ready && !s.loading && !s.running && s.draft.isBlank()
    val palette = PiTheme.palette
    val scrolled by remember { derivedStateOf { list.canScrollBackward } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = PiSpacing.composerPageMargin, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
            Box(Modifier.weight(1f)) {
                FloatingTopCapsule(scrolled) {
                    Row(Modifier.clickable { expanded = !expanded }.heightIn(min = 42.dp)
                        .padding(horizontal = PiSpacing.cardPadding), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
                        PiIcon(PiIcons.Lightbulb, tint = palette.accent)
                        Column(Modifier.weight(1f, fill = false)) {
                            Text(tr("知识","Knowledge"), style = PiType.rowTitle, fontWeight = FontWeight.SemiBold,
                                color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (unread.isEmpty() || expanded) "Mac Studio" else tr("${unread.size} 条简报","${unread.size} briefings"),
                                style = PiType.label, color = palette.muted, maxLines = 1)
                        }
                        if (unread.isNotEmpty()) PiIcon(if (expanded) PiIcons.ExpandLess else PiIcons.ExpandMore,
                            tint = palette.muted, size = PiIconSize.Inline, contentDescription = tr("简报","Briefings"))
                    }
                }
            }
            StudioModeControl(reader = true)
            FloatingTopCapsule(scrolled) {
                Row(Modifier.heightIn(min = 42.dp).padding(horizontal = PiSpacing.composerChipGap),
                    verticalAlignment = Alignment.CenterVertically) {
                    PiIconSquareButton(PiIcons.Add, tr("新对话","New chat"), { model.newThread() }, enabled = canStart)
                    app.pi.studio.StudioTarget(compact = true)
                    PiIconSquareButton(PiIcons.Refresh, tr("刷新简报","Refresh briefings"), model::refresh, enabled = s.ready)
                }
            }
        }
        if (expanded && !WindowInsets.isImeVisible && s.draft.isEmpty() && (unread.isNotEmpty() || s.feedError || s.unavailable.isNotEmpty())) {
            Briefings(model, s, unread, canStart)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (s.messages.isEmpty() && s.partial.isEmpty()) {
                if (s.ready) ChatEmptyWelcome() else PiSpinner()
            } else {
                LaunchedEffect(s.messages.size) {
                    if (s.messages.isNotEmpty()) list.scrollToItem(s.messages.lastIndex)
                }
                LazyColumn(Modifier.widthIn(max = PiMeasure.sheet).fillMaxSize(), state = list,
                    verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
                    contentPadding = PaddingValues(PiSpacing.pageHorizontal)) {
                    itemsIndexed(s.messages) { index, line ->
                        if (line.role == "user") {
                            UserMessageBlock(UserMessage("knowledge-$index", 0L, line.text))
                        } else render(line.text)
                    }
                    if (s.partial.isNotEmpty()) item { render(s.partial) }
                }
            }
        }
        ReaderComposer(model, s, sources, onProject)
    }
}

@Composable
private fun Briefings(model: KnowledgeModel, state: KnowledgeState, cards: List<JsonObject>, canStart: Boolean) {
    var highOnly by rememberSaveable { mutableStateOf(false) }
    val palette = PiTheme.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = PiSpacing.pageHorizontal)) {
        if (state.feedError || state.unavailable.isNotEmpty()) {
            Text(if (state.feedError) tr("无法加载简报","Briefings unavailable")
                else tr("无法连接 · ","Unavailable · ") + state.unavailable.joinToString(),
                style = PiType.caption, color = palette.muted)
        }
        if (cards.isEmpty()) return@Column
        PiSectionHeader(tr("简报","Briefings"), count = if (highOnly) "${cards.count { it.str("priority") == "high" }}/${cards.size}" else cards.size.toString(), aside = {
            PiChip(tr("高优先级","High priority"), { highOnly = !highOnly }, selected = highOnly, leadingIcon = PiIcons.Flag)
        })
        val visible = cards.filter { !highOnly || it.str("priority") == "high" }
        if (visible.isEmpty()) Text(tr("没有高优先级简报","No high-priority briefings"), style = PiType.body, color = palette.muted)
        val wide = LocalConfiguration.current.screenWidthDp >= 700
        val fraction = when {
            wide && visible.size > 2 -> .47f
            wide && visible.size == 2 -> .49f
            visible.size > 1 -> .91f
            else -> 1f
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap),
            contentPadding = PaddingValues(vertical = PiSpacing.blockGap)) {
            items(visible, key = { it.str("id") }) { card ->
                PiCard(if (wide && visible.size == 1) Modifier.width(PiMeasure.caption) else Modifier.fillParentMaxWidth(fraction),
                    contentPadding = PaddingValues(PiSpacing.cardPadding)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PiIcon(when (card.str("category")) {
                            "repo" -> PiIcons.Tree
                            "calendar" -> PiIcons.Schedule
                            "research" -> PiIcons.FileText
                            else -> PiIcons.Announcement
                        }, tint = palette.accent)
                        Text(card.str("title"), Modifier.weight(1f).padding(horizontal = PiSpacing.blockGap),
                            style = PiType.rowTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        PiIconSquareButton(PiIcons.Close, tr("忽略","Dismiss"), { model.dismiss(card) }, enabled = !state.loading)
                    }
                    Text(card.str("summary"), style = PiType.body, color = palette.text,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    PiTextAction(tr("在新对话中打开","Open in new chat"), { model.newThread(card) },
                        enabled = canStart, leadingIcon = PiIcons.ArrowForward)
                }
            }
        }
    }
}

@Composable
private fun ReaderComposer(
    model: KnowledgeModel, s: KnowledgeState, sources: () -> Unit,
    onProject: (String, (Boolean) -> Unit) -> Unit,
) {
    val palette = PiTheme.palette
    var thinking by remember { mutableStateOf(false) }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(PiSpacing.composerRadius)
    Column(Modifier.fillMaxWidth().padding(horizontal = PiSpacing.composerPageMargin, vertical = PiSpacing.composerBottomGap)
        .piFloatingCapsuleShadow(shape, PiTheme.isDark)
        .piCeramicSurface(shape = shape, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        .padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.blockGap),
        verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                PiChip(s.level.ifBlank { tr("思考","Thinking") }, { thinking = true }, leadingIcon = PiIcons.Brain,
                    enabled = s.ready && s.levels.isNotEmpty() && !s.running)
                PiMenu(thinking, { thinking = false }, s.levels.map { level ->
                    PiMenuItem(level, symbol = if (level == s.level) "✓" else null) { model.level(level) }
                }, PiMenuPlacement.Above)
            }
            Spacer(Modifier.weight(1f))
            if (s.loading) PiSpinner()
            if (s.ready && !s.running && s.messages.isNotEmpty()) Promotion(model, onProject)
        }
        BasicTextField(s.draft, model::draft, Modifier.fillMaxWidth().padding(horizontal = PiSpacing.composerChipGap),
            textStyle = PiType.prose.copy(color = palette.text), maxLines = 5, cursorBrush = SolidColor(palette.accent),
            decorationBox = { input ->
                Box {
                    if (s.draft.isEmpty()) Text(tr("向知识助手提问","Ask Knowledge"), color = palette.muted, style = PiType.prose)
                    input()
                }
            })
        Row(verticalAlignment = Alignment.CenterVertically) {
            PiTextAction(tr("来源","Sources"), sources, enabled = s.ready, leadingIcon = PiIcons.Layers, tone = palette.muted)
            Spacer(Modifier.weight(1f))
            if (s.running) {
                PiTextAction(tr("引导","Steer"), model::send, enabled = s.ready && !s.loading && s.draft.isNotBlank())
                PiIconSquareButton(PiIcons.Stop, tr("停止","Stop"), model::stop)
            } else ComposerSendButton(s.ready && !s.loading && s.draft.isNotBlank(), model::send)
        }
    }
}

@Composable
private fun Sources(model: KnowledgeModel, s: KnowledgeState, back: () -> Unit) {
    val palette = PiTheme.palette
    val choices = listOf("notes" to "Obsidian", "mail" to "Fastmail", "calendar" to tr("日历","Calendar"),
        "exa" to tr("网页 · Exa","Web · Exa"), "web" to tr("本地搜索","Local search"))
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = PiMeasure.sheet).fillMaxSize(),
            contentPadding = PaddingValues(PiSpacing.pageHorizontal), verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
                    FloatingTopCapsule(false) { FloatingCapsuleIcon(back, tr("返回对话","Back to chat"), PiIcons.ArrowBack) }
                    Text(tr("搜索来源","Search sources"), Modifier.weight(1f), style = PiType.topBarTitle, color = palette.text)
                    StudioModeControl(reader = true)
                }
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
                    choices.forEach { (key, title) ->
                        PiChip(title, { model.source(key) }, selected = key == s.source, enabled = !s.loading)
                    }
                }
            }
            item {
                PiCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(PiSpacing.cardPadding)) {
                    val web = s.source == "exa"
                    val calendar = s.source == "calendar"
                    if (web) Text(tr("仅将输入的搜索词发送到 Exa。","Only the search terms you enter go to Exa."),
                        Modifier.padding(bottom = PiSpacing.blockGap), style = PiType.caption, color = palette.muted)
                    if (!calendar) {
                        PiTextField(s.query, model::query, Modifier.fillMaxWidth(), enabled = !s.loading,
                            placeholder = tr("输入搜索词","Enter search terms"))
                        Spacer(Modifier.height(PiSpacing.blockGap))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (calendar) Text(tr("未来七天","Next 7 days"), style = PiType.body, color = palette.text)
                        Spacer(Modifier.weight(1f))
                        if (s.loading) PiSpinner(Modifier.padding(end = PiSpacing.blockGap))
                        PiPrimaryButton(when {
                            calendar -> tr("读取日历","Read calendar")
                            web -> tr("使用 Exa 搜索","Search with Exa")
                            else -> tr("搜索","Search")
                        }, model::search, enabled = s.ready && !s.loading && (s.query.isNotBlank() || calendar),
                            compact = true, leadingIcon = if (calendar) PiIcons.Schedule else PiIcons.Search)
                    }
                }
            }
            if(s.emptySearch)item{ Text(tr("未找到匹配项。","No matches.")) }
            s.searchProblem?.let { problem ->
                item {
                    val message=when(problem){
                        StudioSourceProblem.MAIL_AUTH -> tr("Fastmail 拒绝了 Mac 上的邮件登录。请检查 Fastmail MCP。",
                            "Fastmail rejected the Mac’s mail sign-in. Check Fastmail MCP on the Mac.")
                        StudioSourceProblem.CALENDAR_SETUP -> tr("Mac 上的 Fastmail MCP 尚未配置 CalDAV。",
                            "Check the Fastmail calendar connection on the Mac.")
                        StudioSourceProblem.CALENDAR_AUTH -> tr("Fastmail 拒绝了 Mac 上的日历登录。请检查 CalDAV 设置。",
                            "Fastmail rejected the Mac’s calendar sign-in. Check Fastmail MCP on the Mac.")
                        StudioSourceProblem.UNAVAILABLE -> tr("目前无法访问此来源。","This source is unavailable.")
                    }
                    Text(message,color=palette.error)
                }
            }
            items(s.results) { row ->
                val citation = row.str("citation")
                val excerpt = row.str("text")
                val snippet = remember(excerpt) { sourceSnippet(excerpt) }
                var expanded by remember(row) { mutableStateOf(false) }
                PiCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(PiSpacing.cardPadding)) {
                    Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
                        Text(row.str("title"), style = PiType.rowTitle, color = palette.text, fontWeight = FontWeight.SemiBold)
                        SelectionContainer {
                            Text(if (expanded) excerpt else snippet, style = PiType.body, color = palette.text)
                        }
                        SelectionContainer {
                            Text(citation, style = PiType.caption, color = palette.muted)
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (snippet != excerpt) PiTextAction(
                                if (expanded) tr("收起","Show less") else tr("查看原文","View excerpt"),
                                { expanded = !expanded }, tone = palette.muted,
                            )
                            Spacer(Modifier.weight(1f))
                            PiTextAction(tr("添加到草稿","Add to draft"), {
                                model.draft((s.draft + "\n\nSource: " + citation + "\n" + row.str("title") + "\n" + excerpt).trim())
                                back()
                            }, leadingIcon = PiIcons.Add)
                        }
                    }
                }
            }
        }
    }
}

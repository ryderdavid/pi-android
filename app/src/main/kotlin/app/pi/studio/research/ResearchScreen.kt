package app.pi.studio.research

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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.pi.di.SessionPlace
import app.pi.i18n.PiLocale
import app.pi.i18n.tr
import app.pi.studio.LocalEngineHost
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.agent.OnTabAgain
import app.pi.studio.agent.PlaceHeader
import app.pi.studio.chat.openFreshStudioSession
import app.pi.studio.chat.openSessionRow
import app.pi.studio.chat.studioTransport
import app.pi.studio.isScratchSessionFile
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.PiSessionViewModel
import app.pi.ui.StartChoice
import app.pi.ui.applyLatestHostState
import app.pi.ui.call
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiFloatingPage
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiMenuItem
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
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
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
    CompositionLocalProvider(LocalEngineHost provides session.host) {
        var open by rememberSaveable { mutableStateOf(false) }
        var ask by remember { mutableIntStateOf(0) }
        val facts by remember(session) {
            session.state.map { s -> ResearchFacts(s.meta.sessionFile, s.meta.messageCount, s.streaming, s.meta.model?.provider, s.meta.model?.id, s.meta.thinkingLevel, s.meta.model?.name, s.meta.sessionId) }.distinctUntilChanged()
        }.collectAsStateWithLifecycle(ResearchFacts(null, 0, false, null, null, null, null, null))
        val transport = session.studioTransport().takeIf { facts.live != null }
        LaunchedEffect(transport?.sessionId) { transport?.sessionId?.let { ResearchStore.readLevels(it) } }
        LaunchedEffect(Unit) { ResearchStore.fresh = false }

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

        ResearchList(session, contentPadding, facts, ask, covered = covered || open, onOpen = { open = true })
        AnimatedVisibility(open, enter = slideInHorizontally(PiMotion.standard()) { it / 5 } + fadeIn(PiMotion.quick()), exit = slideOutHorizontally(PiMotion.standard()) { it / 5 } + fadeOut(PiMotion.quick())) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { ResearchChat(session, contentPadding, facts, onBack = { open = false }) }
        }
    }
}

@Composable
private fun ResearchChat(session: PiSessionViewModel, contentPadding: PaddingValues, facts: ResearchFacts, onBack: () -> Unit) {
    val context = LocalContext.current
    val services = ResearchStore.services
    val now = levelNow(services, facts.provider, facts.model, facts.effort, ResearchStore.choice)
    val key = facts.chat?.let(::sessionRecordKey)
    val pinned = key != null && PinnedSessionsStore.keys.any { sessionRecordKey(it) == key }
    val latestNow by rememberUpdatedState(now)
    val latestFacts by rememberUpdatedState(facts)
    val chrome = remember(session, pinned, context) {
        ChatChrome(
            greeting = tr("想知道什么？", "What do you want to know?"),
            menu = { all ->
                listOfNotNull(
                    session.activeSessionPinKey()?.let { own -> PiMenuItem(if (pinned) tr("取消置顶", "Unpin") else tr("置顶", "Pin to top"), icon = if (pinned) PiIcons.PinOff else PiIcons.Pin, tag = "research-pin") { PinnedSessionsStore.toggle(context, own) } },
                    PiMenuItem(tr("所有对话工具", "All chat tools"), icon = PiIcons.Tune, dividerBefore = true, tag = "research-all-tools") { all() },
                )
            },
            box = { box ->
                val services = ResearchStore.services
                ResearchBox(box, tr("继续追问", "Ask a follow-up"), services, latestNow, latestFacts.modelName ?: latestFacts.model, onLevel = { s, l -> session.think(s, l) })
            },
        )
    }
    CompositionLocalProvider(LocalChatChrome provides chrome) {
        ChatScreen(contentPadding = contentPadding, session = session, onOpenSessions = onBack, onOpenWorkspace = { session.requestNav(app.pi.ui.NavRequest.Settings) }, onOpenSettings = { session.requestNav(app.pi.ui.NavRequest.Settings) })
    }
}

/** Sets a level in the open conversation, from the next question on, and for the next new one. */
internal fun PiSessionViewModel.think(service: ResearchService, level: ResearchLevel) {
    val model = level.model ?: return
    ResearchStore.choose(service, level)
    call(tr("更换思考方式", "Change how hard it thinks")) { api ->
        api.setModel(model.provider, model.id, persist = false)
        api.setThinkingLevel(level.effort, false)
        applyLatestHostState()
    }
}

@Composable
private fun ResearchList(session: PiSessionViewModel, contentPadding: PaddingValues, facts: ResearchFacts, ask: Int, covered: Boolean, onOpen: () -> Unit) {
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
    val groups = remember(chats, PinnedSessionsStore.keys, ArchivedSessionsStore.archivedSessionKeys, running, ResearchStore.conclusions, now) {
        researchGroups(chats, PinnedSessionsStore.keys, ArchivedSessionsStore.archivedSessionKeys, running, ResearchStore.conclusions, now)
    }
    var older by rememberSaveable { mutableStateOf(false) }
    val below = spaceBelowPage()
    PiFloatingPage(
        under = below + PiSpacing.composerBottomGap,
        top = { PlaceHeader(tr("研究", "Research"), null) },
        dock = { StartBox(session, ask, Modifier.piDockBox().padding(horizontal = PiSpacing.composerPageMargin).padding(bottom = below + PiSpacing.composerBottomGap)) },
    ) { space ->
        val state = rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize().testTag("research-list"), state, contentPadding = space) {
            for (group in groups) {
                val folded = group.day == ResearchDay.Older && !older
                if (group.day == ResearchDay.Older) item(key = "older", contentType = "older") {
                    app.pi.ui.screens.ArchivedFooterRow(
                        label = if (older) tr("收起一周前的", "Fold what is older than a week") else tr("一周前的 ${group.rows.size} 个", "${group.rows.size} older than a week"),
                        onClick = { older = !older }, modifier = Modifier.testTag("research-older"),
                    )
                } else item(key = "day:" + group.day.name, contentType = "day") {
                    Text(dayName(group.day), Modifier.padding(start = PiSpacing.unit, top = if (group === groups.first()) 0.dp else PiSpacing.unit, bottom = PiSpacing.gutter).semantics { heading() }, style = PiType.caption, color = PiTheme.palette.muted)
                }
                if (!folded) items(group.rows.size, key = { group.rows[it].key }, contentType = { "row" }) { i ->
                    val row = group.rows[i]
                    SlimSessionRow(
                        title = row.chat.displayName, ageText = if (group.day == ResearchDay.Pinned) "" else slimAgeLabel(now - row.chat.lastActivityAt, PiLocale.isZh), countText = "", chips = emptyList(),
                        trailing = SlimRowTrailing.More, onOpen = { session.openSessionRow(row.chat, SCRATCH_WORKSPACE, row.current, onOpen) }, onLongPress = null, onTrailing = { }, named = true,
                        modifier = Modifier.padding(horizontal = PiSpacing.pageHorizontal), position = PiCardGroupPosition.of(i, group.rows.size),
                        line = { Conclusion(row) },
                    )
                }
            }
            item(key = "end") { Spacer(Modifier.height(PiSpacing.unit)) }
        }
    }
}

@Composable
private fun Conclusion(row: ResearchRow) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.gutter)) {
    val palette = PiTheme.palette
    if (row.running) Box(Modifier.size(PiSpacing.gutter).clip(CircleShape).background(palette.success))
    Text(if (row.running) tr("正在查找", "Still looking") else row.conclusion ?: tr("还没有回答", "No answer yet"), Modifier.fillMaxWidth().testTag("research-conclusion"),
        style = PiType.caption, color = if (row.running) palette.success else palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private fun dayName(day: ResearchDay) = when (day) {
    ResearchDay.Pinned -> tr("已置顶", "Pinned"); ResearchDay.Today -> tr("今天", "Today"); ResearchDay.Week -> tr("本周", "This week"); ResearchDay.Older -> tr("更早", "Older")
}

/** The message box under the list: what is sent there begins a question of its own. */
@Composable
private fun StartBox(session: PiSessionViewModel, ask: Int, modifier: Modifier) {
    var text by session.startDraft.text
    val services = ResearchStore.services
    val now = chosen(services, ResearchStore.choice)
    LaunchedEffect(session) { if (session.state.value.models.isEmpty()) session.refreshModels() }
    fun send() {
        val question = text.trim()
        if (question.isEmpty()) return
        val level = now?.second
        val model = level?.model?.let { m -> session.state.value.models.firstOrNull { it.provider == m.provider && it.id == m.id } }
        if (session.startChatWith(question, session.startDraft.attachments.value, StartChoice(model = model, effort = level?.effort), SCRATCH_WORKSPACE) { session.openFreshStudioSession(SCRATCH_WORKSPACE) }) session.startDraft.clear()
    }
    ResearchBox(
        ChatBox(text, { text = it }, ready = text.isNotBlank(), working = false, focusRevision = ask, onAttach = { }, onSend = ::send, onStop = { }, onModels = { }),
        tr("查点什么", "Look something up"), services, now, other = null, onLevel = { s, l -> ResearchStore.choose(s, l) }, modifier = modifier,
    )
}

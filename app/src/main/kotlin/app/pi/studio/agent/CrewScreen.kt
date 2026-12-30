package app.pi.studio.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiComposerField
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiComposerStopButton
import app.pi.ui.components.PiDockScrim
import app.pi.ui.components.PiChatEdge
import app.pi.ui.components.PiIcons
import app.pi.ui.components.piComposerCrown
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.launch

/**
 * A side conversation of one of his specialists (openspec assistant-crew D8), made of the parts of his own chat. It fills what
 * it is given: the whole screen over his chat, or the pane beside it.
 */
@Composable
internal fun CrewScreen(id: String, covered: Boolean, onClose: () -> Unit) = key(id) {
    val context = LocalContext.current
    val chat = remember(AgentStore.artworkSource()) { CrewChat.of(context, id) }
    if (chat != null) CrewConversation(chat, covered, onClose)
}

@Composable
private fun CrewConversation(chat: CrewChat, covered: Boolean, onClose: () -> Unit) {
    DisposableEffect(chat) { chat.enter(); onDispose { chat.leave() } }
    val view = chat.view; val history = chat.history; val about = chat.about
    val unsent = remember(chat.outbox, history) { AgentRules.unsent(chat.outbox, history.messages) }
    val items = remember(history, chat.writing, unsent) { itemsOf(history.messages, emptyList(), chat.writing, unsent).asReversed() }
    val list = rememberLazyListState()
    var follow by rememberSaveable { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0 && !covered
    val density = LocalDensity.current
    val name = chat.name.orEmpty()
    // In the crew's list the state is there before the conversation is.
    val state = view?.thread?.state ?: about.state
    val plate = AgentRules.plate(name, view?.copy(mood = if (state == "running") "working" else view.mood), chat.heard)
    val pose = when { !chat.heard -> AgentPose.Sad; view?.waiting?.isNotEmpty() == true -> AgentPose.Ask; else -> crewPose(state) }
    var boxHeight by remember { mutableStateOf(80.dp) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("crew-screen")) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime)) {
            AgentCards(chat) {
                Feed(items, list, Modifier.fillMaxSize(), boxHeight, follow, { follow = it }, top = if (typing) feedTop(true) else feedTop(false) + 20.dp,
                    reachable = chat.heard, onPi = true, openRakazo = { }, openComputer = null, of = chat)
            }
            val under = PiSpacing.composerBottomGap + if (app.pi.ui.navigation.LocalTabBar.current) 0.dp else with(density) { WindowInsets.navigationBars.exclude(WindowInsets.ime).getBottom(density).toDp() }
            // ui-check: allow scrim: the lower edge of a chat, whose list is no PiFloatingPage
            PiDockScrim(fade = boxHeight - under, solid = under, color = MaterialTheme.colorScheme.background, modifier = Modifier.align(Alignment.BottomCenter))
            Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { boxHeight = with(density) { it.height.toDp() } }.windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime))) {
                CrewMessageBox(chat, name) { follow = true; scope.launch { list.scrollToItem(0) } }
            }
        }
        var headerTall by remember { mutableStateOf(0.dp) }
        PiChatEdge(headerTall, MaterialTheme.colorScheme.background)
        Box(Modifier.onSizeChanged { headerTall = with(density) { it.height.toDp() } }) {
            Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = PiSpacing.pageHorizontal, end = PiSpacing.pageHorizontal, top = PiSpacing.tiny, bottom = if (typing) 20.dp else 30.dp), verticalAlignment = Alignment.Top) {
                RoundButton(PiIcons.ArrowBack, tr("返回对话", "Back to chat"), onClick = onClose)
                Box(Modifier.weight(1f).padding(horizontal = PiSpacing.small), contentAlignment = Alignment.TopCenter) {
                    val trouble = plate.tone == AgentPlate.Tone.Trouble
                    if (typing) AgentPill(plate, pose, trouble, who = about.who)
                    // While it works the plate says what it does, and so its name goes to the second line.
                    else StandingOnPlate(plate, pose, trouble, who = about.who, about = (if (plate.tone == AgentPlate.Tone.Name) about.title else "$name · ${about.title}").ifBlank { null })
                }
                Spacer(Modifier.size(PiSpacing.tapTarget))
            }
        }
    }
}

/** The message box of his chat, without a choice of model and without voice. */
@Composable
private fun CrewMessageBox(chat: CrewChat, name: String, onSent: () -> Unit) {
    val view = chat.view
    val working = view?.mood == "working" && chat.heard
    val stoppable = (working || view?.waiting?.isNotEmpty() == true) && chat.heard
    var focused by remember { mutableStateOf(false) }
    val hint = tr("给${name}发消息", "Message $name")
    PiComposerShell(focused = focused, busy = working, modifier = Modifier.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap)) {
        Column(Modifier.piComposerCrown(focused = focused)) {
            PiComposerField(chat.draft, chat::edit, hint, Modifier.testTag("crew-input").semantics { contentDescription = hint }, onFocus = { focused = it }) {
                if (stoppable && chat.draft.isBlank()) PiComposerStopButton(tr("停止", "Stop"), ringColor = PiTheme.palette.accent, onStop = chat::stop, modifier = Modifier.testTag("crew-stop"), enabled = view?.stopping != true)
                else PiComposerSendButton(ready = chat.draft.isNotBlank(), label = tr("发送", "Send"), onSend = { chat.send(); onSent() }, modifier = Modifier.testTag("crew-send"))
            }
        }
    }
}

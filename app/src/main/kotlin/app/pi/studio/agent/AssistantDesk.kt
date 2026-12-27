package app.pi.studio.agent

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.protocol.ToolCall
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.studio.activeStudio
import app.pi.studio.chat.openStudioConversation
import app.pi.studio.chat.studioTransport
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSheetActionBar
import app.pi.ui.theme.PiSpacing
import app.pi.ui.components.PiType
import app.pi.ui.extension.ExtensionAnswer
import app.pi.ui.extension.ExtensionDialog
import app.pi.ui.extension.ExtensionDialogMethod
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The owner's assistant is a Pi chat with this workspace (openspec run-assistant-on-pi D12). */
internal const val ASSISTANT_WORKSPACE = "assistant"

/** True when the chat on screen is the assistant's. */
@Composable
internal fun inAssistantChat(): Boolean = activeStudio()?.workspace == ASSISTANT_WORKSPACE

/** Opens the assistant's chat like any other Pi chat. False when the Mac has none, or it is already the one attached. */
internal fun PiSessionViewModel.openAssistant(): Boolean {
    val chat = AgentStore.summary?.chat ?: return false
    if (studioTransport()?.workspace != chat.workspaceId || state.value.fresh != null)
        openStudioConversation(chat.workspaceId, chat.sessionId, sessionFile = null)
    return true
}

/** His computer beside his chat: what he does on it, and what he asks the owner to do there. */
internal object AssistantDesk {
    /** The screen covers the chat. */
    var open by mutableStateOf(false)
    /** The request the owner has put away for now. It still waits. */
    var later by mutableStateOf<String?>(null)

    // What the package pi-computer asks with (`ask_for_help`).
    private const val ASKS = "Help on his screen: "
    private const val DONE = "I'm done"
    private const val SKIP = "Skip"
    fun request(dialog: ExtensionDialog?): ComputerRequest? = dialog
        ?.takeIf { it.method == ExtensionDialogMethod.Select && it.title.startsWith(ASKS) && it.options == listOf(DONE, SKIP) }
        ?.let { ComputerRequest(it.id, it.title.removePrefix(ASKS)) }
    fun answer(done: Boolean): ExtensionAnswer = ExtensionAnswer.Value(if (done) DONE else SKIP)

    /** Whether he uses his screen in the turn that runs now. */
    fun drives(transcript: List<TranscriptItem>, streaming: Boolean): Boolean {
        if (!streaming) return false
        for (item in transcript.asReversed()) when (item) {
            is UserMessage -> return false
            is ToolCall -> if (item.toolName.startsWith("browser_") || item.toolName.startsWith("computer_") || item.toolName == "ask_for_help") return true
            else -> Unit
        }
        return false
    }
}

/** His screen in small above the message box while he uses it, as in `live-view-in-chat`. */
@Composable
internal fun AssistantLiveStrip(session: PiSessionViewModel, typing: Boolean) {
    if (!inAssistantChat() || AgentStore.summary?.screen != true || AssistantDesk.open) return
    val drives by remember(session) {
        session.state.map { AssistantDesk.drives(it.transcript, it.streaming) || AssistantDesk.request(it.extensionDialog) != null }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    if (!drives) return
    val computer = AgentStore.computer() ?: return
    var unfolded by rememberSaveable { mutableStateOf(false) }
    val low = LocalConfiguration.current.screenHeightDp < 480
    val focus = LocalFocusManager.current
    AgentLiveStrip(
        computer, AgentStore.summary?.name.orEmpty(), working = true, unfolded = unfolded && !typing && !low,
        onFold = { when { low -> AssistantDesk.open = true; typing -> { focus.clearFocus(); unfolded = true }; else -> unfolded = !unfolded } },
        onOpen = { AssistantDesk.open = true },
        Modifier.padding(horizontal = PiSpacing.composerPageMargin).padding(bottom = PiSpacing.blockGap),
    )
}

/** His screen over the whole app. An answer to his request goes back to the chat it came from. */
@Composable
internal fun AssistantDeskLayer(session: PiSessionViewModel, covered: Boolean) {
    val here = inAssistantChat()
    LaunchedEffect(here) { if (!here) AssistantDesk.open = false }
    if (!AssistantDesk.open || !here) return
    val computer = AgentStore.computer() ?: return
    val dialog by remember(session) { session.state.map { it.extensionDialog }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = session.state.value.extensionDialog)
    DisposableEffect(session) {
        AgentStore.onHelped = { id, done -> session.answerDialog(id, AssistantDesk.answer(done)) }
        onDispose { AgentStore.onHelped = null }
    }
    AgentComputerLayer(computer, remember(dialog) { AssistantDesk.request(dialog) }, covered, onClose = {
        // Closed without an answer: the request waits, and is not put in front of him again at once.
        AssistantDesk.later = AssistantDesk.request(session.state.value.extensionDialog)?.run
        AssistantDesk.open = false
    })
}

/** What he asks for, with the way to his screen. Swiping it away answers nothing. */
@Composable
internal fun AssistantHelpSheet(request: ComputerRequest, onAnswer: (String, ExtensionAnswer) -> Unit) {
    if (AssistantDesk.open || AssistantDesk.later == request.run) return
    PiSheet(onDismiss = { AssistantDesk.later = request.run }, resetKey = request.run) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).testTag("assistant-help"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("他需要你操作他的电脑", "He needs you on his computer"), style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface)
            Text(request.reason, style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
            PiSheetActionBar {
                PiSecondaryButton(tr("跳过", "Skip"), { onAnswer(request.run, AssistantDesk.answer(done = false)) }, Modifier.weight(1f).testTag("assistant-help-skip"))
                PiPrimaryButton(tr("打开他的画面", "Open his screen"), { AssistantDesk.open = true }, Modifier.weight(1f).testTag("assistant-help-open"))
            }
        }
    }
}

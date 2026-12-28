package app.pi.studio.chat

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.pi.i18n.tr
import app.pi.remote.RemoteTailscaleTransport
import app.pi.remote.StudioHttpException
import app.pi.studio.bench.BenchChats
import app.pi.studio.bench.SpecChat
import app.pi.ui.PiSessionViewModel
import app.pi.ui.extension.StatusStripPill
import app.pi.ui.genui.GenWorker
import app.pi.ui.theme.PiTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** How a chat of a handoff is doing (openspec link-handoff-chats D4). */
internal enum class HandoffChatState { New, Working, Waiting, Idle }

/** One end of a handoff. [brief] is the fingerprint of the card a worker was set up from. */
internal data class HandoffChat(val chat: SpecChat, val state: HandoffChatState, val brief: String?) {
    val name: String get() = chat.row().displayName
    fun status(): String = when (state) {
        HandoffChatState.New -> tr("尚未开始", "not started")
        HandoffChatState.Working -> tr("进行中", "working")
        HandoffChatState.Waiting -> tr("等你处理", "waiting for you")
        HandoffChatState.Idle -> tr("空闲", "idle")
    }
}

/** Where the open chat came from, and the chats that work for it, newest first. */
internal data class HandoffLinks(val source: HandoffChat? = null, val workers: List<HandoffChat> = emptyList()) {
    val any: Boolean get() = source != null || workers.isNotEmpty()
    fun workerFor(brief: String): HandoffChat? = workers.firstOrNull { it.brief == brief }

    companion object {
        fun parse(obj: JsonObject) = HandoffLinks(
            source = obj["source"]?.let(::end),
            workers = (obj["workers"] as? JsonArray).orEmpty().mapNotNull(::end),
        )

        private fun end(e: JsonElement): HandoffChat? {
            val chat = BenchChats.chat(e) ?: return null
            fun text(key: String) = ((e as JsonObject)[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            val state = when (text("state")) {
                "new" -> HandoffChatState.New
                "working" -> HandoffChatState.Working
                "waiting" -> HandoffChatState.Waiting
                else -> HandoffChatState.Idle
            }
            return HandoffChat(chat, state, text("brief"))
        }
    }
}

internal val LocalHandoffLinks = staticCompositionLocalOf<State<HandoffLinks>?> { null }

private const val READ_AGAIN_MS = 10_000L

/** The links of the open conversation. Read when it opens and when a turn begins or ends, and again while there is a worker. */
@Composable
internal fun rememberHandoffLinks(session: PiSessionViewModel, transport: RemoteTailscaleTransport?): State<HandoffLinks> {
    val moment by remember(session) { session.state.map { it.meta.sessionId to it.streaming }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(session.state.value.let { it.meta.sessionId to it.streaming })
    val links = remember(transport, moment.first) { mutableStateOf(HandoffLinks()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(transport, moment, lifecycle) {
        if (transport == null || moment.first == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val read = runCatching { withContext(Dispatchers.IO) { HandoffLinks.parse(transport.api.handoffs(transport.sessionId)) } }
                read.onSuccess { links.value = it }
                // An older Mac service has no such route.
                if ((read.exceptionOrNull() as? StudioHttpException)?.status == 404) awaitCancellation()
                if (read.isSuccess && links.value.workers.isEmpty()) awaitCancellation()
                delay(READ_AGAIN_MS)
            }
        }
    }
    return links
}

/** Opens exactly this chat, by the drawer's own way: a running turn is not disturbed. */
internal fun PiSessionViewModel.openHandoffChat(end: HandoffChat) {
    val file = sessionLibrary.hostFileOf(end.chat.file) ?: File(end.chat.file)
    openSessionRow(end.chat.row(file), end.chat.workspaceId, isActive = false, onOpened = {})
}

/** What the card of a brief shows of its worker. */
internal fun HandoffChat.forCard(open: () -> Unit) = GenWorker(name, status(), working = state == HandoffChatState.Working, open = open)

/** Both directions in the status strip below the composer (D5). */
@Composable
internal fun HandoffPills(links: HandoffLinks, onOpen: (HandoffChat) -> Unit) {
    links.source?.let { source ->
        HandoffPill(tr("来自：${source.name}", "From: ${source.name}"), tr("打开原来的对话", "Open the original chat")) { onOpen(source) }
    }
    links.workers.forEach { worker ->
        HandoffPill(
            // The state first: a long name is cut off, and it must not take the state with it.
            tr("执行 · ${worker.status()}：${worker.name}", "Worker · ${worker.status()}: ${worker.name}"),
            tr("打开执行对话", "Open the worker chat"),
        ) { onOpen(worker) }
    }
}

@Composable
private fun HandoffPill(text: String, label: String, onClick: () -> Unit) = StatusStripPill(label, onClick) {
    Text(text, Modifier.widthIn(max = 280.dp), style = PiTheme.text.monoSmall, color = PiTheme.palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

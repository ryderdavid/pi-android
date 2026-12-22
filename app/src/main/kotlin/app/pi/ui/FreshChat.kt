package app.pi.ui

import app.pi.host.ExtStatus
import app.pi.host.ExtUiState
import app.pi.host.IDEA_STATUS_KEY
import app.pi.protocol.PiImage
import app.pi.protocol.UserMessage
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.ui.PiSessionViewModel.EngineMeta
import app.pi.ui.PiSessionViewModel.UiState
import kotlinx.coroutines.flow.update

/**
 * A new chat that is already on screen while its session still opens (openspec instant-new-chat).
 * [meta] and [idea] are what the composer showed when it was requested, so its controls do not blink
 * while the engine is swapped. [workspaceId] is the computer folder, null when Pi runs on the phone.
 */
data class FreshChat(
    val id: Long,
    val workspaceId: String?,
    val meta: EngineMeta,
    val idea: Boolean?,
    val sent: List<UserMessage> = emptyList(),
)

/** What the chat screen draws: the new empty chat while one is opening, otherwise the state itself. */
internal fun UiState.withFreshChat(): UiState {
    val chat = fresh ?: return this
    val base = if (meta.model != null) meta else chat.meta
    return copy(
        boot = if (boot is Boot.Working || boot is Boot.Idle) Boot.Ready else boot,
        transcript = chat.sent,
        streaming = false,
        busy = null,
        bash = null,
        nowMs = null,
        stats = null,
        tree = null,
        history = null,
        entries = emptyList(),
        queueSteering = 0,
        queueFollowUp = 0,
        queueSteeringTexts = emptyList(),
        queueFollowUpTexts = emptyList(),
        meta = base.copy(
            sessionName = null, sessionId = null, sessionFile = null, messageCount = 0,
            compacting = false, retrying = false, retryAttempt = 0, bashRunning = false,
        ),
        ext = ExtUiState(
            statuses = chat.idea?.let { listOf(ExtStatus(IDEA_STATUS_KEY, if (it) "on" else "off")) }.orEmpty(),
        ),
    )
}

/** What was used in a fresh chat before its session was ready, in order. Main thread only. */
internal class FreshChatHold {
    private val actions = mutableListOf<() -> Unit>()
    private val texts = mutableListOf<String>()
    private val images = mutableListOf<PiImage>()

    fun hold(action: () -> Unit) { actions += action }

    fun holdMessage(text: String, pictures: List<PiImage>, action: () -> Unit) {
        actions += action
        if (text.isNotBlank()) texts += text
        images += pictures
    }

    /** Empties the hold, then runs what was in it: an action may hold again. */
    fun deliver() {
        val queued = actions.toList()
        clear()
        queued.forEach { it() }
    }

    /** Empties the hold and hands the unsent messages back, ahead of what was typed since. */
    fun giveBack(draft: String, attached: List<PiImage>): Pair<String, List<PiImage>> {
        val back = (texts + draft).filter { it.isNotBlank() }.joinToString("\n\n") to images + attached
        clear()
        return back
    }

    private fun clear() { actions.clear(); texts.clear(); images.clear() }
}

/** Shows an empty chat now. Returns its id for [endFreshChat], or null when one is already opening. */
internal fun PiSessionViewModel.beginFreshChat(workspaceId: String?): Long? {
    val now = _state.value
    if (now.fresh != null) return null
    val id = android.os.SystemClock.elapsedRealtimeNanos()
    val idea = now.ext.ideaMode?.let { workspaceId == SCRATCH_WORKSPACE }
    _state.update { it.copy(fresh = FreshChat(id, workspaceId, now.meta, idea)) }
    requestNav(NavRequest.Chat)
    return id
}

/**
 * The session behind the fresh chat [id] is ready ([opened]) or will not be. Held input goes to the
 * new session or back to the composer, never to the session that was open before. A no-op when [id]
 * is no longer the chat on screen.
 */
internal fun PiSessionViewModel.endFreshChat(id: Long?, opened: Boolean) {
    val chat = _state.value.fresh ?: return
    if (chat.id != id) return
    _state.update { it.copy(fresh = null) }
    android.util.Log.i("PiStudio", "fresh chat opened=" + opened + " +" +
        (android.os.SystemClock.elapsedRealtimeNanos() - chat.id) / 1_000_000 + "ms")
    if (opened) {
        freshHold.deliver()
    } else {
        val (text, images) = freshHold.giveBack(composerDraft.text.value, composerDraft.attachments.value)
        composerDraft.text.value = text
        composerDraft.attachments.value = images
    }
}

/** True when a fresh chat is opening, in which case [action] runs once its session is ready. */
internal fun PiSessionViewModel.holdForFreshChat(action: () -> Unit): Boolean {
    if (_state.value.fresh == null) return false
    freshHold.hold(action)
    return true
}

/** [holdForFreshChat] for a message, which is also shown in the fresh chat at once. */
internal fun PiSessionViewModel.holdMessageForFreshChat(text: String, images: List<PiImage>, action: () -> Unit): Boolean {
    val chat = _state.value.fresh ?: return false
    if (text.isBlank() && images.isEmpty()) return true
    freshHold.holdMessage(text, images, action)
    val row = UserMessage("fresh:${chat.id}:${chat.sent.size}", System.currentTimeMillis(), text.trim(), images)
    _state.update { s -> s.copy(fresh = s.fresh?.let { it.copy(sent = it.sent + row) }) }
    return true
}

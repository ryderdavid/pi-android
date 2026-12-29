package app.pi.ui

import app.pi.host.ExtStatus
import app.pi.host.ExtUiState
import app.pi.host.IDEA_STATUS_KEY
import app.pi.i18n.tr
import app.pi.protocol.PiImage
import app.pi.protocol.PiResponses
import app.pi.protocol.TranscriptItem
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
    /** Set when this is an existing conversation being opened, not a new chat (openspec fast-session-switch). */
    val existing: Existing? = null,
    /** What was chosen in the start bar, shown until the session has it. */
    val chosen: StartChoice? = null,
) {
    /** [rows] are the last ones the phone showed for it, empty when it has none. */
    data class Existing(val title: String?, val file: String?, val rows: List<TranscriptItem> = emptyList())
}

/** What the chat screen draws: the new empty chat while one is opening, otherwise the state itself. */
internal fun UiState.withFreshChat(): UiState {
    val chat = fresh ?: return this
    // An existing conversation keeps its own model on screen, not that of the one being left.
    val base = if (chat.existing != null || meta.model == null) chat.meta else meta
    return copy(
        boot = if (boot is Boot.Working || boot is Boot.Idle) Boot.Ready else boot,
        transcript = chat.existing?.rows.orEmpty() + chat.sent,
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
            model = chat.chosen?.model ?: base.model, thinkingLevel = chat.chosen?.effort ?: base.thinkingLevel,
            sessionName = chat.existing?.title, sessionId = null, sessionFile = chat.existing?.file, messageCount = 0,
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
    val opening = _state.value.fresh
    if (opening != null) {
        if (opening.existing == null) return null
        endFreshChat(opening.id, opened = false)
    }
    sessionOpenGeneration++ // whatever was being opened must not arrive over this chat
    rememberRows()
    val now = _state.value
    val id = android.os.SystemClock.elapsedRealtimeNanos()
    val idea = now.ext.ideaMode?.let { workspaceId == SCRATCH_WORKSPACE }
    _state.update { it.copy(fresh = FreshChat(id, workspaceId, now.meta, idea)) }
    requestDraftFocus()
    requestNav(NavRequest.Chat)
    return id
}

/** A one-shot request, including when the drawer still covers the composer. */
internal fun PiSessionViewModel.requestDraftFocus() {
    _state.update { it.copy(focusDraft = true) }
}

/**
 * Shows an existing conversation now, while it is opened behind the screen. Replaces whatever else was
 * opening. Returns its id for [endFreshChat].
 */
internal fun PiSessionViewModel.beginOpening(workspaceId: String?, title: String?, file: String?): Long {
    endFreshChat(_state.value.fresh?.id, opened = false)
    rememberRows()
    val now = _state.value
    val id = android.os.SystemClock.elapsedRealtimeNanos()
    val known = RecentRows.of(file)
    val chat = FreshChat(id, workspaceId, known?.meta ?: now.meta, now.ext.ideaMode,
        existing = FreshChat.Existing(title, file, known?.rows.orEmpty()))
    _state.update { it.copy(fresh = chat) }
    requestNav(NavRequest.Chat)
    return id
}

/** Keeps the rows on screen for the next time their conversation is opened. */
private fun PiSessionViewModel.rememberRows() {
    val now = _state.value
    if (now.fresh == null) RecentRows.keep(now.meta.sessionFile, now.transcript, now.meta)
}

/** The last rows of the conversations shown most recently, by file name. Memory only, main thread only. */
internal object RecentRows {
    class Known(val rows: List<TranscriptItem>, val meta: EngineMeta)
    private const val CONVERSATIONS = 4
    private const val ROWS = 80
    private val known = LinkedHashMap<String, Known>()

    fun keep(file: String?, rows: List<TranscriptItem>, meta: EngineMeta) {
        val key = file?.substringAfterLast('/') ?: return
        if (rows.isEmpty()) return
        known.remove(key)
        known[key] = Known(rows.takeLast(ROWS), meta)
        if (known.size > CONVERSATIONS) known.remove(known.keys.first())
    }

    fun of(file: String?): Known? = file?.let { known[it.substringAfterLast('/')] }
    fun clear() = known.clear()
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
    android.util.Log.i("PiStudio", (if (chat.existing == null) "fresh chat" else "conversation") + " opened=" + opened + " +" +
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

/** What the owner chose for a new chat before it exists. Null is Pi's own default. */
data class StartChoice(
    val model: PiResponses.ModelInfo? = null,
    val keepModel: Boolean = false,
    val effort: String? = null,
    val keepEffort: Boolean = false,
    val idea: Boolean? = null,
)

/**
 * Begins a new chat by [open] and gives it [text] and [images] as its first message, after [choice] is set in it (openspec
 * app-tabs D7, start-bar D2). False when the chat on screen is not a new one in [workspaceId]: then nothing was sent, and
 * nothing went to another chat.
 */
internal fun PiSessionViewModel.startChatWith(text: String, images: List<PiImage>, choice: StartChoice, workspaceId: String?, open: () -> Unit): Boolean {
    if (text.isBlank() && images.isEmpty()) return false
    open()
    val chat = _state.value.fresh?.takeIf { it.existing == null && (workspaceId == null || it.workspaceId == workspaceId) } ?: return false
    if (!holdMessageForFreshChat(text, images) { sendAfter(choice, text, images) }) return false
    // It has its message, so nobody has to type.
    _state.update { s -> if (s.fresh?.id == chat.id) s.copy(focusDraft = false, fresh = s.fresh.copy(chosen = choice, idea = choice.idea ?: s.fresh.idea)) else s }
    return true
}

private fun PiSessionViewModel.sendAfter(choice: StartChoice, text: String, images: List<PiImage>) {
    choice.idea?.let { if (it != state.value.ext.ideaMode) setIdeaMode(it) }
    val provider = choice.model?.provider
    if (provider == null && choice.effort == null) return send(text, images)
    // The message goes out also when this fails; the failure is said.
    call(tr("设置新对话", "Set up the new chat"), onSettled = { send(text, images) }) { api ->
        if (provider != null) api.setModel(provider, choice.model.id, persist = choice.keepModel)
        if (choice.effort != null) api.setThinkingLevel(choice.effort, choice.keepEffort)
        applyLatestHostState()
    }
}

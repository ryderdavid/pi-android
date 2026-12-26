package app.pi.studio.goal

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import app.pi.engine.PiEngineSession
import app.pi.host.HostException
import app.pi.i18n.tr
import app.pi.ui.PiSessionViewModel
import app.pi.ui.chat.ChatAction
import app.pi.ui.chat.PiCommandSource
import app.pi.ui.chat.PiSlashCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What the goal cards of a chat can do; null where a chat has no goals. */
internal val LocalGoals = compositionLocalOf<GoalStore?> { null }

/**
 * The goal of the chat on screen (openspec goal-card). The extension owns it; this keeps what is drawn and
 * whether its sheet is open. Main thread only.
 */
@Stable
internal class GoalStore(private val vm: PiSessionViewModel) {
    enum class Page { Goal, Form }

    /** Null without a goal, and when nobody could say what the goal is. */
    var view by mutableStateOf<GoalView?>(null)
        private set
    var facts by mutableStateOf<Map<String, GoalFacts>>(emptyMap())
        private set
    var pausedKey by mutableStateOf<String?>(null)
        private set
    /** The extension's line when the phone connected, until it sends a newer one. */
    var line by mutableStateOf<String?>(null)
        private set
    /** Pi is in a turn, so a paused goal is already being carried on. */
    var working by mutableStateOf(false)
        private set
    /** The open page of the sheet. */
    var page by mutableStateOf<Page?>(null)
        private set

    /** What is being written in the form. It survives closing the sheet, but not another chat. */
    var draft by mutableStateOf("")
    var maxCost by mutableStateOf<Double?>(null)
    var maxTime by mutableStateOf<Long?>(null)

    private data class Chat(val engine: PiEngineSession?, val sessionId: String?)
    private data class Seen(val chat: Chat, val scan: GoalScan, val widget: Boolean)

    private var chat = Chat(null, null)
    private var carrying: Job? = null
    /** The host that said it has no `goal.get` (D2). */
    private var withoutGoals: PiEngineSession? = null

    init {
        vm.viewModelScope.launch {
            val scans = vm.state.map { it.transcript }.distinctUntilChanged { a, b -> a === b }.conflate()
                .map(GoalRules::scan).distinctUntilChanged().flowOn(Dispatchers.Default)
            val chats = combine(vm.host.session, vm.state) { engine, ui -> Chat(engine, ui.meta.sessionId) }.distinctUntilChanged()
            val widgets = vm.state.map { ui -> ui.ext.widgets.any { it.key == GoalRules.TYPE } }.distinctUntilChanged()
            combine(chats, scans, widgets, ::Seen).collectLatest(::follow)
        }
        vm.viewModelScope.launch { vm.state.map { it.streaming }.distinctUntilChanged().collect { working = it } }
    }

    private suspend fun follow(seen: Seen) {
        if (seen.chat != chat) {
            chat = seen.chat
            view = null; line = null; page = null; draft = ""; maxCost = null; maxTime = null
        }
        facts = seen.scan.facts
        pausedKey = seen.scan.pausedKey
        val loaded = GoalRules.view(seen.scan.records)
        // Met, stopped or cleared: the chat says so itself.
        val over = seen.scan.records.lastOrNull { it is GoalRecord.Saved }?.let { (it as GoalRecord.Saved).goal == null } == true
        if (over) take(null)
        else {
            if (view == null) take(loaded)
            ask(seen, loaded)
        }
    }

    private fun take(next: GoalView?) {
        carrying?.cancel()
        view = next
        if (next == null && page == Page.Goal) page = null
    }

    /**
     * The goal as the host knows it, from the whole chat (D2). Asked for every chat: one that is joined later
     * does not say whether it has a goal, because the extension's line is not sent again.
     */
    private suspend fun ask(seen: Seen, loaded: GoalView?) {
        val engine = seen.chat.engine ?: return
        if (seen.chat.sessionId == null) return
        if (engine === withoutGoals) return take(loaded)
        // The first screen of a chat comes first.
        if (loaded == null) delay(ASK_AFTER_MS)
        repeat(ASK_TRIES) {
            try {
                val reply = engine.commands.call("goal.get").data
                line = (reply["line"] as? JsonPrimitive)?.contentOrNull
                return take(GoalRules.view(GoalRules.records(reply)))
            } catch (e: HostException) {
                if (e.code == "unknown_cmd") withoutGoals = engine
                if (e.code == "unknown_cmd" || e.code == HostException.CLOSED) return take(loaded)
            }
            delay(ASK_AGAIN_MS)
        }
    }

    /** `/goal`, or a tap on the line. */
    fun show() { page = if (view != null) Page.Goal else Page.Form }
    fun close() { page = null }
    fun back() { page = if (view != null) Page.Goal else null }

    fun edit() {
        val goal = view?.goal ?: return
        draft = goal.text; maxCost = goal.maxCost; maxTime = goal.maxTime
        page = Page.Form
    }

    fun start() {
        val text = draft.trim().ifEmpty { return }
        run(GoalRules.arguments(text, maxCost, maxTime, view?.goal?.maxTurns ?: GoalRules.DEFAULT_CHECKS))
        draft = ""; maxCost = null; maxTime = null
        close()
    }

    fun stop() { run("clear"); close() }

    /** Once: the message is on its way until Pi starts, or a moment has passed without it. */
    fun carryOn() {
        val waiting = view ?: return
        if (working || carrying?.isActive == true) return
        close()
        view = waiting.copy(paused = false)
        carrying = vm.viewModelScope.launch {
            delay(CARRY_MS)
            if (!working && view?.goal == waiting.goal) view = waiting
        }
        vm.send(tr("继续完成目标。", "Carry on with the goal."))
    }

    private fun run(arguments: String) {
        val command = vm.state.value.commands.firstOrNull { it.name == GoalRules.TYPE && it.source == PiCommandSource.Extension }
            ?: PiSlashCommand(GoalRules.TYPE, null, PiCommandSource.Extension, null, ChatAction.Prompt)
        vm.runPromptCommand(command, arguments)
    }

    private companion object {
        const val ASK_AFTER_MS = 600L
        const val ASK_AGAIN_MS = 1_500L
        const val ASK_TRIES = 8
        const val CARRY_MS = 6_000L
    }
}

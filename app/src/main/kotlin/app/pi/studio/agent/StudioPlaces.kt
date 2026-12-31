package app.pi.studio.agent

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.protocol.Notice
import app.pi.remote.StudioHttpException
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.studio.attention.StudioAttention
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.PiSessionViewModel
import app.pi.studio.changes.ChangeNavigation
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

/** Where something of a coding session is, as the Mac says it. */
@Serializable internal data class StudioPlace(val kind: String = "", val label: String = "", val workspaceId: String = "", val sessionFile: String = "", val board: String = "",
    /** A checklist's card; null: the latest one in the chat. */ val surface: String? = null)

/**
 * Ways from the assistant's chat to a place in a coding session, and back (openspec coding-sessions-card D8, D9). The list
 * in Coding has the same ways; from there Back is that of any chat (openspec coding-updates-in-coding D6). Opening
 * one shows something and does nothing else. State is touched on the main thread only.
 */
internal object StudioPlaces {
    const val SESSION = "session"
    const val DRAWINGS = "drawings"
    const val CHECKLIST = "checklist"
    const val APPROVAL = "approval"
    /** Cards may only name web addresses. This one can never be a real one: the name is reserved for that. */
    private const val HOST = "https://studio.invalid/"
    private val REFERENCE = Regex("""https://studio\.invalid/session/(cs-[0-9a-f]{1,16})/(session|drawings|checklist|approval)/?""")

    /** What was on screen when he left: the lines with their offsets, and whether it followed the newest one. */
    data class Return(val lines: List<Pair<String, Int>>, val follow: Boolean)

    /** Asks the assistant's chat where it stands now. */
    var standing: (() -> Return)? = null
    /** The place that is being looked up, as "id/kind". */
    var asking by mutableStateOf<String?>(null); private set
    /** What to tell the owner when there is nothing to open. */
    var notice by mutableStateOf<String?>(null)
    /** What to show in the chat once it is open. */
    var arriving by mutableStateOf<StudioPlace?>(null)
    /** The chat that was opened from there, by its record key. */
    var from by mutableStateOf<String?>(null); private set
    var returning by mutableStateOf(false); private set
    private var stood: Return? = null

    /** The session and kind of an address in a card, or null when it names no place. */
    fun parse(url: String): Pair<String, String>? = REFERENCE.matchEntire(url.trim())?.let { it.groupValues[1] to it.groupValues[2] }

    /** Follows an address of this app. Any other is somebody else's: false. */
    fun follow(url: String): Boolean {
        if (!url.trim().startsWith(HOST, ignoreCase = true)) return false
        val place = parse(url)
        if (place == null) notice = gone("") else open(place.first, place.second)
        return true
    }

    /** [comesBack]: Back leads to where the assistant's chat stands now. */
    fun open(session: String, kind: String, comesBack: Boolean = true) {
        val name = "$session/$kind"
        if (asking == name) return
        asking = name
        AgentStore.place(session, kind) { result ->
            // He has tapped another one meanwhile.
            if (asking != name) return@place
            asking = null
            result.onSuccess { if (it == null) notice = gone(kind) else show(it, comesBack) }.onFailure {
                notice = if ((it as? StudioHttpException)?.status == 404) tr("你的 Mac 需要更新，才能打开这里。", "Your Mac needs an update before this can be opened.")
                else tr("无法连接电脑。", "Couldn't reach your computer.")
            }
        }
    }

    internal fun show(place: StudioPlace, comesBack: Boolean = true) {
        val chat = sessionRecordKey(place.sessionFile)
        forget()
        app.pi.studio.chat.ChatJumps.forget()
        if (comesBack) { stood = standing?.invoke(); from = chat }
        arriving = place.takeIf { it.kind == DRAWINGS || it.kind == CHECKLIST }
        StudioAttention.opening = ChatAttention(chat, AttentionKind.Done, System.currentTimeMillis(), place.label, "", place.workspaceId, place.sessionFile)
    }

    fun gone(kind: String) = when (kind) {
        SESSION -> tr("这个会话已经不在了。", "This session isn’t there any more.")
        DRAWINGS -> tr("这些设计稿已经不在了。", "These drawings aren’t there any more.")
        CHECKLIST -> tr("这份清单已经不再等待。", "This checklist isn’t open any more.")
        APPROVAL -> tr("这项批准已经不再等待。", "This approval isn’t waiting any more.")
        else -> tr("这个位置已经不在了。", "This place isn’t there any more.")
    }

    fun goBack() { if (from != null) returning = true }
    /** He went elsewhere, so Back no longer means the assistant's chat. */
    fun forget() { from = null; stood = null; arriving = null; returning = false }
    /** Where the assistant's chat stood, once, if he comes back to it from the place. */
    fun takeReturn(): Return? = stood.takeIf { returning }.also { forget() }
}

/** The way from the feed to a chat that is known by its id, or null while it is not in the list (openspec assistant-team D7). */
@Composable
internal fun chatOpener(session: PiSessionViewModel): (String) -> (() -> Unit)? {
    val list by session.sessionList.collectAsStateWithLifecycle()
    val index = app.pi.ui.screens.rememberStudioWorkspaceIndex(app.pi.studio.activeStudio())
    LaunchedEffect(session) { session.ensureSessionList() }
    return open@{ id ->
        val row = list.rows.firstOrNull { it.file.name.contains(id) } ?: return@open null
        val workspace = index?.workspaceFor(row.cwd, scratchFile = app.pi.studio.isScratchSessionFile(row.file)) ?: return@open null
        { StudioPlaces.show(StudioPlace(StudioPlaces.SESSION, row.name ?: row.firstMessage, workspace, row.file.absolutePath)) }
    }
}

/** Back from a chat that the assistant's chat has opened, and the word that there is nothing to open. */
@Composable
internal fun StudioPlacesEffects(session: PiSessionViewModel, chatShown: Boolean, onOpenAgent: () -> Unit) {
    val notice = StudioPlaces.notice
    LaunchedEffect(notice) { if (notice != null) { session.pushNotice(notice, Notice.Tone.Info); StudioPlaces.notice = null } }
    val shown by remember(session) { session.state.map { s -> if (s.fresh != null) null else s.meta.sessionFile?.let(::sessionRecordKey) }.distinctUntilChanged() }.collectAsStateWithLifecycle(initialValue = null)
    val from = StudioPlaces.from
    // While the chat is still opening there is nothing else on screen that Back could mean.
    BackHandler(enabled = chatShown && from != null && (shown == null || shown == from || StudioAttention.opening != null)) { StudioPlaces.goBack() }
    app.pi.studio.chat.ChatJumpEffects(chatShown, shown)
    val changeChat = ChangeNavigation.from
    BackHandler(enabled = chatShown && changeChat != null && changeChat == shown) {
        ChangeNavigation.returning = ChangeNavigation.saved
        ChangeNavigation.leave()
        session.requestNav(app.pi.ui.NavRequest.SessionList)
    }
    val returning = StudioPlaces.returning
    LaunchedEffect(returning) { if (returning) onOpenAgent() }
}

/** Calls [onArrive] once the chat of the place that is wanted shows, until it says that it has found it. [content]: what it looks through. */
@Composable
internal fun StudioPlaceArrival(session: PiSessionViewModel, kind: String, content: Any? = null, onArrive: (StudioPlace) -> Boolean) {
    val place = StudioPlaces.arriving?.takeIf { it.kind == kind } ?: return
    val shown by remember(session) { session.state.map { s -> if (s.fresh != null) null else s.meta.sessionFile?.let(::sessionRecordKey) }.distinctUntilChanged() }.collectAsStateWithLifecycle(initialValue = null)
    val arrive by rememberUpdatedState(onArrive)
    LaunchedEffect(place, shown, content, StudioAttention.opening) {
        if (shown == sessionRecordKey(place.sessionFile) && StudioAttention.opening == null && arrive(place)) StudioPlaces.arriving = null
    }
}

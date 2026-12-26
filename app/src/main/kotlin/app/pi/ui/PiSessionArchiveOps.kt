package app.pi.ui

import androidx.lifecycle.viewModelScope
import app.pi.i18n.tr
import app.pi.protocol.Notice
import app.pi.studio.library.ARCHIVE_UNDO_MS
import app.pi.studio.library.LeavingChat
import app.pi.studio.library.SessionLibrarySync
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.screens.ArchivedSessionsStore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** `{op, id}` from the Mac's `archive_chat` tool once the reply has ended (`archive-chat.ts`). */
internal data class ArchiveChatStatus(val op: String, val id: String)

internal fun decodeArchiveChatStatus(raw: String?): ArchiveChatStatus? = runCatching {
    val o = Json.parseToJsonElement(raw ?: return null).jsonObject
    ArchiveChatStatus(o.getValue("op").jsonPrimitive.content, o.getValue("id").jsonPrimitive.content)
}.getOrNull()

/** Leaves the open chat when the agent archived it with the owner's approval (openspec archive-on-mac D6). */
internal fun PiSessionViewModel.watchArchiveChat() {
    viewModelScope.launch {
        state.map { it.ext.archiveChat to it.meta.sessionId }.distinctUntilChanged().collect { (raw, open) ->
            val asked = decodeArchiveChatStatus(raw) ?: return@collect
            if (asked.id != open || !SessionLibrarySync.claimLeave(getApplication(), asked.op)) return@collect
            // Taken back elsewhere before this phone reconnected: stay.
            if (SessionLibrarySync.sync(getApplication()) && SessionLibrarySync.record?.sessions?.containsKey(asked.id) == false) return@collect
            leaveArchivedChat(asked.id)
        }
    }
}

/** Archive in the chat menu and on a finished report: records the archive with time for Undo, then leaves the chat. */
internal fun PiSessionViewModel.archiveOpenChat() {
    val key = activeSessionPinKey()?.let(::sessionRecordKey) ?: return
    if (isTurnRunning()) {
        pushNotice(tr("Pi 正在回复。请等它结束后再归档。", "Pi is still replying. Wait for it to finish, then archive."), Notice.Tone.Warning)
        return
    }
    ArchivedSessionsStore.archiveSession(getApplication(), key, undoable = true)
    viewModelScope.launch { leaveArchivedChat(key) }
}

/** Opens a new chat with the drawer and Undo on top. If that fails, the archive is taken back (D7). */
private suspend fun PiSessionViewModel.leaveArchivedChat(key: String) {
    val before = state.value.meta.sessionId
    val title = state.value.meta.sessionName?.takeIf { it.isNotBlank() }
        ?: _sessionList.value.rows.firstOrNull { sessionRecordKey(it.file.absolutePath) == key }?.displayName
        ?: tr("会话", "Chat")
    newSession()
    if (state.value.fresh != null) {
        val now = System.currentTimeMillis()
        // The recorded time, so the countdown ends when the archive takes effect.
        val until = SessionLibrarySync.record?.sessions?.get(key)?.takeIf { it > now } ?: (now + ARCHIVE_UNDO_MS)
        SessionLibrarySync.leaving = LeavingChat(key, title, until)
        requestNav(NavRequest.SessionList)
    }
    val left = withTimeoutOrNull(45_000L) {
        state.first { it.fresh == null }
        // The new chat's id can land just after the fresh page closes.
        withTimeoutOrNull(3_000L) { state.first { it.meta.sessionId != null && it.meta.sessionId != before } } != null
    } == true
    if (left) return
    SessionLibrarySync.leaving = null
    ArchivedSessionsStore.unarchiveSession(getApplication(), key)
    // Back to the chat, where the reason below can be read.
    requestNav(NavRequest.Chat)
    pushNotice(tr("无法离开这个会话，所以没有归档。", "Couldn't leave this chat, so it wasn't archived."), Notice.Tone.Warning)
}

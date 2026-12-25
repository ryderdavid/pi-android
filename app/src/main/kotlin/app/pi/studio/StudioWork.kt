package app.pi.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.remote.StudioApi
import app.pi.studio.library.sessionRecordKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What a chat is on (openspec show-session-work D1, D2): an open change, a bead it claimed, or both. */
internal data class ChatWork(val change: String?, val issue: String?, val issueTitle: String?) {
    /** The change says it best; a bead without one goes by its title. */
    val label: String get() = change ?: issueTitle ?: issue.orEmpty()
}

/** What the Mac's chats are on, by record key. Kept between openings of the drawer, so rows do not grow late. */
internal object StudioWork {
    var byChat by mutableStateOf<Map<String, ChatWork>>(emptyMap())
        private set
    private var host: String? = null

    /** Reads it again. An older Mac service has no such route: nothing is shown. A failure keeps what is known. */
    suspend fun refresh(api: StudioApi?) {
        if (api?.host != host) { byChat = emptyMap(); host = api?.host }
        if (api == null) return
        val read = withContext(Dispatchers.IO) { runCatching { parse(api.work()) }.getOrNull() } ?: return
        if (api.host == host && read != byChat) byChat = read
    }

    fun parse(obj: JsonObject): Map<String, ChatWork> = (obj["chats"] as? JsonObject).orEmpty().entries.mapNotNull { (file, e) ->
        val o = e as? JsonObject ?: return@mapNotNull null
        fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
        val issue = o["issue"] as? JsonObject
        val work = ChatWork(o.text("change"), issue?.text("id"), issue?.text("title"))
        if (work.change == null && work.issue == null) null else sessionRecordKey(file) to work
    }.toMap()
}

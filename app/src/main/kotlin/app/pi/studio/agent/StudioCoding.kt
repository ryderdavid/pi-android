package app.pi.studio.agent

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.remote.StudioApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/** The sessions that the assistant opened, for the list in Coding (openspec coding-updates-in-coding). They come with the attention list. */
internal object StudioCoding {
    /** Those that wait for the owner first. Empty with a Mac from before this. */
    var rows by mutableStateOf<List<CodingRow>>(emptyList())
        private set
    /** The owner unfolded the card while nothing waited. */
    var unfolded by mutableStateOf(false)
    /** The owner unfolded its line of finished ones. */
    var doneShown by mutableStateOf(false)
    private var host: String? = null

    fun connect(next: StudioApi?) {
        if (next == null || host != next.host) rows = emptyList()
        host = next?.host
    }

    fun take(list: JsonObject) { rows = parse(list) }

    /** A row that cannot be read is left out, and the others stay. */
    fun parse(list: JsonObject): List<CodingRow> = (list["coding"] as? JsonArray).orEmpty()
        .mapNotNull { runCatching { AgentJson.decodeFromJsonElement<CodingRow>(it) }.getOrNull() }.filter { it.id.isNotEmpty() }

    /** The chats whose row on the card is in sight, so that the list need not name them again. */
    fun inSight(rows: List<CodingRow>, unfolded: Boolean, doneShown: Boolean): Set<String> {
        val open = unfolded || rows.any { it.waits }
        return rows.filter { it.waits || open && (it.status != "done" || doneShown) }.mapTo(HashSet()) { it.chat }
    }

    /** [project]: the folder of a project, or null for all. */
    fun of(rows: List<CodingRow>, project: String?): List<CodingRow> = if (project == null) rows else rows.filter { it.project == project.trimEnd('/').substringAfterLast('/') }
}

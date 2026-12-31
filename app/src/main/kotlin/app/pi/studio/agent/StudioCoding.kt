package app.pi.studio.agent

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.remote.StudioApi
import app.pi.studio.attention.AttentionKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/** The sessions that the assistant opened, for the list in Coding (openspec coding-updates-in-coding). They come with the attention list. */
internal object StudioCoding {
    /** Those that wait for the owner first. Empty with a Mac from before this. */
    var rows by mutableStateOf<List<CodingRow>>(emptyList())
        private set
    val byChat by androidx.compose.runtime.derivedStateOf { rows.filter { it.chat.isNotBlank() }.associateBy { it.chat } }
    private var host: String? = null

    fun connect(next: StudioApi?) {
        if (next == null || host != next.host) rows = emptyList()
        host = next?.host
    }

    fun take(list: JsonObject) { rows = parse(list) }

    /** A row that cannot be read is left out, and the others stay. */
    fun parse(list: JsonObject): List<CodingRow> = (list["coding"] as? JsonArray).orEmpty()
        .mapNotNull { runCatching { AgentJson.decodeFromJsonElement<CodingRow>(it) }.getOrNull() }.filter { it.id.isNotEmpty() }

    fun inline(attention: AttentionKind?, coding: CodingRow?): AttentionKind? = when {
        attention?.needsOwner == true -> attention
        coding?.waits == true -> AttentionKind.Answer
        coding?.status == "failed" -> AttentionKind.Failed
        else -> attention
    }
}

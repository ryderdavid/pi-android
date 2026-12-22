package app.pi.studio.board

import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** One thing the owner wants changed, waiting to be sent. */
@Immutable
internal data class BoardNote(
    val kind: Kind,
    val direction: String,
    /** Null for a slider, which belongs to the whole direction. */
    val screen: String? = null,
    /** Element id for a part of a screen, CSS variable for a slider, null for the whole screen. */
    val target: String? = null,
    /** What the owner sees the target called. */
    val label: String = "",
    /** The comment, the new text, or the slider's new value. */
    val value: String,
    /** The old text or slider value. */
    val before: String? = null,
) {
    enum class Kind { Comment, Text, Tweak }

    /** Two notes with the same slot answer the same question, so the later one replaces the earlier. */
    fun sameSlot(other: BoardNote): Boolean = kind != Kind.Comment && kind == other.kind &&
        direction == other.direction && screen == other.screen && target == other.target
}

internal object BoardFeedback {
    const val MAX_NOTES = 60
    const val MAX_TEXT = 2000

    fun add(notes: List<BoardNote>, note: BoardNote): List<BoardNote> {
        val at = notes.indexOfFirst(note::sameSlot)
        return when {
            at >= 0 -> notes.toMutableList().also { it[at] = note.copy(before = notes[at].before) }
            notes.size >= MAX_NOTES -> notes
            else -> notes + note
        }
    }

    /** The message Pi receives. English on purpose: it names files and ids, and the skill reads it. */
    fun message(path: String, revision: Int, notes: List<BoardNote>): String = buildString {
        append("Design board feedback\nBoard: ").append(path).append(", revision ").append(revision).append('\n')
        notes.forEachIndexed { i, n ->
            append(i + 1).append(". ").append(n.direction)
            n.screen?.let { append('/').append(it) }
            when (n.kind) {
                BoardNote.Kind.Comment -> {
                    n.target?.let { append(" #").append(it) }
                    if (n.target != null && n.label.isNotBlank() && n.label != n.target) append(" (").append(quote(n.label)).append(')')
                    append(": ").append(n.value.trim().replace("\n", "\n   "))
                }
                BoardNote.Kind.Text -> append(" #").append(n.target).append(": change the text ")
                    .append(quote(n.before.orEmpty())).append(" to ").append(quote(n.value))
                BoardNote.Kind.Tweak -> {
                    append(": set ").append(n.target).append(" to ").append(n.value)
                    n.before?.let { append(" (was ").append(it).append(')') }
                }
            }
            append('\n')
        }
    }.trimEnd()

    private fun quote(s: String) = "\"" + s.replace(Regex("\\s+"), " ").trim().replace("\"", "'") + "\""

    fun encode(notes: List<BoardNote>): String = JsonArray(notes.map { n ->
        JsonObject(listOf("kind" to n.kind.name, "direction" to n.direction, "screen" to n.screen, "target" to n.target,
            "label" to n.label, "value" to n.value, "before" to n.before).mapNotNull { (k, v) -> v?.let { k to JsonPrimitive(it) } }.toMap())
    }).toString()

    fun decode(text: String?): List<BoardNote> = runCatching {
        (Json.parseToJsonElement(text ?: return emptyList()) as JsonArray).take(MAX_NOTES).map {
            val o = it as JsonObject
            fun s(key: String) = o[key]?.jsonPrimitive?.contentOrNull
            BoardNote(BoardNote.Kind.valueOf(s("kind")!!), s("direction")!!, s("screen"), s("target"), s("label").orEmpty(), s("value")!!, s("before"))
        }
    }.getOrDefault(emptyList())
}

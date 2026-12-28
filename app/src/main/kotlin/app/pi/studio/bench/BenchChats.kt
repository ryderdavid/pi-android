package app.pi.studio.bench

import app.pi.session.SessionSummary
import app.pi.studio.library.sessionRecordKey
import java.io.File
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** A chat that worked on a change, from `GET workspaces/:id/spec-chats` (openspec bench-jump-and-gutter D2). */
internal data class SpecChat(
    /** The conversation file as the Mac names it. */
    val file: String,
    val workspaceId: String,
    val cwd: String,
    val name: String?,
    val firstMessage: String,
    val workedAt: Long,
    val activeAt: Long,
    /** The change is its latest work. True from a Mac service that does not say. */
    val current: Boolean = true,
) {
    val key: String get() = sessionRecordKey(file)

    /** The same chat as a row of the Sessions drawer, so it is named, judged and opened by the same rules. */
    fun row(at: File = File(file)) = SessionSummary(
        file = at, id = key, cwd = cwd, cwdShort = cwd, pathShort = file, startedAt = workedAt,
        lastActivityAt = activeAt, name = name, firstMessage = firstMessage, messageCount = 0, parentSession = null,
    )
}

/** What the button on a change does (D4). */
internal sealed interface SpecJump {
    /** Not known yet, or a Mac service that cannot tell: no button. */
    data object Unknown : SpecJump
    /** The chat on screen is the last one that worked on it. */
    data object Here : SpecJump
    /** [running]: Pi is working on this in that chat now, not on something else. */
    data class Open(val chat: SpecChat, val running: Boolean) : SpecJump
    /** [archived]: there were chats, and all of them are archived. */
    data class New(val archived: Boolean) : SpecJump

    companion object {
        /** [chats] newest work first, or null when unknown. [current] is the open chat's record key. */
        fun of(chats: List<SpecChat>?, current: String?, running: Set<String>, archived: (SpecChat) -> Boolean): SpecJump {
            if (chats == null) return Unknown
            val chat = chats.firstOrNull { it.key == current || it.key in running || !archived(it) } ?: return New(chats.isNotEmpty())
            return if (chat.key == current) Here else Open(chat, chat.current && chat.key in running)
        }
    }
}

internal object BenchChats {
    fun parse(obj: JsonObject): Map<String, List<SpecChat>> = (obj["chats"] as? JsonObject).orEmpty().mapValues { (_, list) ->
        (list as? JsonArray).orEmpty().mapNotNull(::chat)
    }

    /** The chat that holds each claimed bead, or null from a Mac service that cannot say (openspec show-session-work D5). */
    fun claims(obj: JsonObject): Map<String, SpecChat>? =
        (obj["claims"] as? JsonObject)?.entries?.mapNotNull { (id, e) -> chat(e)?.let { id to it } }?.toMap()

    /** The other chat to name on the card of a change: unarchived, and still on it. */
    fun alsoOn(chats: List<SpecChat>?, current: String?, archived: (SpecChat) -> Boolean): SpecChat? =
        chats?.firstOrNull { it.current && it.key != current && !archived(it) }

    internal fun chat(e: JsonElement): SpecChat? {
        val o = e as? JsonObject ?: return null
        fun text(key: String) = (o[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
        fun time(key: String) = (o[key] as? JsonPrimitive)?.longOrNull ?: 0L
        return SpecChat(
            file = text("file") ?: return null,
            workspaceId = text("workspaceId") ?: return null,
            cwd = text("cwd").orEmpty(),
            name = text("name"),
            firstMessage = text("firstMessage").orEmpty(),
            workedAt = time("workedAt"),
            activeAt = time("activeAt"),
            current = (o["current"] as? JsonPrimitive)?.booleanOrNull != false,
        )
    }
}

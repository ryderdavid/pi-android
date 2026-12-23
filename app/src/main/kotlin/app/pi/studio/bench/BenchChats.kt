package app.pi.studio.bench

import app.pi.session.SessionSummary
import app.pi.studio.library.sessionRecordKey
import java.io.File
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
    data class Open(val chat: SpecChat, val running: Boolean) : SpecJump
    /** [archived]: there were chats, and all of them are archived. */
    data class New(val archived: Boolean) : SpecJump

    companion object {
        /** [chats] newest work first, or null when unknown. [current] is the open chat's record key. */
        fun of(chats: List<SpecChat>?, current: String?, running: Set<String>, archived: (SpecChat) -> Boolean): SpecJump {
            if (chats == null) return Unknown
            val chat = chats.firstOrNull { it.key == current || it.key in running || !archived(it) } ?: return New(chats.isNotEmpty())
            return if (chat.key == current) Here else Open(chat, chat.key in running)
        }
    }
}

internal object BenchChats {
    fun parse(obj: JsonObject): Map<String, List<SpecChat>> = (obj["chats"] as? JsonObject).orEmpty().mapValues { (_, list) ->
        (list as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            fun text(key: String) = (o[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
            fun time(key: String) = (o[key] as? JsonPrimitive)?.longOrNull ?: 0L
            SpecChat(
                file = text("file") ?: return@mapNotNull null,
                workspaceId = text("workspaceId") ?: return@mapNotNull null,
                cwd = text("cwd").orEmpty(),
                name = text("name"),
                firstMessage = text("firstMessage").orEmpty(),
                workedAt = time("workedAt"),
                activeAt = time("activeAt"),
            )
        }
    }
}

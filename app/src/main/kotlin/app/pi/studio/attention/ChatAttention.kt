package app.pi.studio.attention

import app.pi.session.SessionSummary
import app.pi.studio.agent.AgentSummary
import java.io.File
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** Why a chat needs the owner, most urgent first (openspec chat-attention D1). */
internal enum class AttentionKind(val wire: String) {
    /** A turn is stopped until the owner answers. */
    Question("question"),
    /** The turn ended by asking something. */
    Answer("answer"),
    Failed("failed"),
    /** A reply nobody has read. */
    Done("done");

    val needsOwner: Boolean get() = this == Question || this == Answer
}

/** Stands in for a workspace in the attention entry of the owner's agent. */
internal const val AGENT_WORKSPACE = "agent"
/** The Mac's own name for his session. It is no coding chat: his screen shows it. */
private const val HIS_SESSION = "assistant"

internal data class ChatAttention(
    /** The chat's record key, the same one archives and pins use. */
    val id: String,
    val kind: AttentionKind,
    /** On the Mac's clock. With [id] it names this occurrence. */
    val at: Long,
    val name: String?,
    val text: String,
    val workspaceId: String,
    /** The conversation file as the Mac names it. */
    val sessionFile: String,
    /** The owner's agent spoke without being asked (openspec add-agent-chat C8). */
    val unprompted: Boolean = false,
    /** A Pi package waits for the owner until this is settled: looking at the chat doesn't end it (openspec add-sign-off-card D3). */
    val held: Boolean = false,
    /** How many things are left, when it said so. */
    val left: Int? = null,
    /** The card in the assistant's chat speaks for it, so it is listed and not notified (openspec coding-sessions-card D7). */
    val quiet: Boolean = false,
) {
    val key: String get() = "$id:$at:${kind.wire}"
    /** This is the owner's agent, not a Pi chat: it has no session file and opens its own page. */
    val agent: Boolean get() = workspaceId == AGENT_WORKSPACE || workspaceId == HIS_SESSION
    /** Whether looking at the chat, or "Mark all read", puts it aside. */
    val clearable: Boolean get() = kind != AttentionKind.Question && !(held && kind == AttentionKind.Answer)

    /** A drawer row for a chat that is not in the session list yet. */
    fun row(file: File = File(sessionFile)) = SessionSummary(
        file = file, id = id, cwd = "", cwdShort = "", pathShort = sessionFile, startedAt = at, lastActivityAt = at,
        name = null, firstMessage = name.orEmpty(), messageCount = 0, parentSession = null,
    )
}

internal object AttentionRules {
    /** How many unread replies the drawer's top section lists; the rest are only marked on their rows. */
    const val SHOWN_REPLIES = 5
    /** What waited longer than this is shown in the drawer but no longer worth a notification. */
    const val NOTIFY_WITHIN_MS = 24L * 60 * 60 * 1000

    fun parse(list: JsonObject): List<ChatAttention> = (list["items"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        fun text(key: String) = (o[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        ChatAttention(
            id = text("id") ?: return@mapNotNull null,
            // A kind from a newer Mac is skipped rather than guessed at.
            kind = AttentionKind.entries.firstOrNull { it.wire == text("kind") } ?: return@mapNotNull null,
            at = (o["at"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null,
            name = text("name")?.takeIf { it.isNotBlank() },
            text = text("text").orEmpty(),
            // An older Mac lists him among the chats as well. His own entry says the same.
            workspaceId = text("workspaceId")?.takeIf { it != HIS_SESSION } ?: return@mapNotNull null,
            sessionFile = text("sessionFile") ?: return@mapNotNull null,
            held = o["hold"] is JsonObject,
            left = ((o["hold"] as? JsonObject)?.get("count") as? JsonPrimitive)?.longOrNull?.toInt()?.takeIf { it > 0 },
            quiet = (o["quiet"] as? JsonPrimitive)?.contentOrNull == "true",
        )
    }

    /** The agent's own entry (openspec add-agent-chat). The Mac sends it beside the list, where older apps ignore it. */
    fun ofAgent(agent: AgentSummary?): ChatAttention? {
        val wish = agent?.attention ?: return null
        return ChatAttention(
            id = agentKey(agent.id), kind = AttentionKind.entries.firstOrNull { it.wire == wish.kind } ?: return null, at = wish.at,
            name = agent.name, text = wish.text, workspaceId = AGENT_WORKSPACE, sessionFile = "", unprompted = wish.unprompted,
        )
    }
    fun agentKey(id: String) = "agent:$id"

    /** What is shown: not the chat on screen, archived chats only for a question (D9), most urgent first. */
    fun shown(items: List<ChatAttention>, onScreen: String?, archived: Set<String>): List<ChatAttention> = items
        .filter { it.id != onScreen && (it.kind == AttentionKind.Question || it.id !in archived) }
        .sortedWith(compareBy<ChatAttention> { it.kind }.thenByDescending { it.at })

    /** The drawer's top section: everything that needs the owner and the latest unread replies. */
    fun section(shown: List<ChatAttention>): List<ChatAttention> {
        // The agent has its own pill, which shows the same.
        val (replies, urgent) = shown.filterNot { it.agent }.partition { it.kind == AttentionKind.Done }
        return urgent + replies.take(SHOWN_REPLIES)
    }

    /** What to raise now (D7). [raised] holds the keys already dealt with. [now] is on the Mac's clock. */
    fun toNotify(shown: List<ChatAttention>, raised: Set<String>, foreground: Boolean, now: Long): List<ChatAttention> =
        shown.filter { !it.quiet && it.key !in raised && (it.kind != AttentionKind.Done || !foreground || it.unprompted) && now - it.at < NOTIFY_WITHIN_MS }
}

package app.pi.studio.agent

import app.pi.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement

// The owner's agent as the Mac describes it (openspec add-agent-chat): in Rakazo, or a Pi session of the Mac's own
// (openspec run-assistant-on-pi D12). Unknown fields and kinds from
// a newer Mac are ignored or shown as unsupported, never guessed at.
internal val AgentJson = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; encodeDefaults = true }

@Serializable internal data class AgentFact(val label: String = "", val value: String = "")
/** What "always allow" covers: "tool", "tools" of this card, reading one "site" (openspec always-allow-ordinary-tools), or coding sessions in one "project", named by [site] (openspec assistant-fixes-himself). */
@Serializable internal data class AgentStanding(val scope: String = "", val site: String = "") {
    /** A wider answer from a newer Mac is not offered, because the button could not say what it covers. */
    val known: Boolean get() = scope == "tool" || scope == "tools" || ((scope == "site" || scope == "project") && site.isNotBlank())
}
@Serializable internal data class AgentOption(val id: String = "", val label: String = "")

/** One coding session on the card (openspec coding-sessions-card). [status]: working, ok, try, drawings, answer, stopped or done. */
@Serializable internal data class CodingRow(
    val id: String = "", val name: String = "", val status: String = "",
    /** The owner has to do something. */
    val waits: Boolean = false,
    /** Where its button leads: session, drawings, checklist or approval. */
    val place: String = "session",
    val text: String = "", val command: String = "", @SerialName("try") val attempt: String = "", val tests: String = "", val untested: String = "", val left: String = "",
    val title: String = "", val project: String = "", val branch: String = "",
    /** Its chat, by its record key. */
    val chat: String = "",
    /** Its connection to the assistant: on, paused, off or limit; empty with an older Mac. [said]: how many messages went over it (openspec quiet-coding-handoffs D5). */
    val link: String = "", val said: Int = 0,
)

@Serializable internal data class AgentFoldedPart(val title: String = "", val hint: String = "", val text: String = "", val exact: Boolean = false, val open: Boolean = false)
@Serializable internal data class AgentFolded(val name: String = "", val place: String = "", val summary: String = "", val note: String = "", val parts: List<AgentFoldedPart> = emptyList())

/** One part of a message. Which fields are set depends on [kind]. */
@Serializable
internal data class AgentBlock(
    val kind: String = "",
    val text: String = "",
    val notes: List<String> = emptyList(),
    val runId: String = "",
    val effectId: String = "",
    val title: String = "",
    val facts: List<AgentFact> = emptyList(),
    val body: String = "",
    val detail: String = "",
    val code: Boolean = false,
    /** The same, short and to unfold (openspec short-handoff-card). An older Mac sends none. */
    val folded: AgentFolded? = null,
    /** What is asked, value by value, and how each request ended (openspec draw-readable-approvals). An older Mac sends none. */
    val request: app.pi.ui.components.PiRequest? = null,
    /** Only on the way to the Mac: the calls in [request] that the owner leaves out. */
    val left: List<String> = emptyList(),
    val options: List<AgentOption> = emptyList(),
    val state: String = "",
    val answer: String = "",
    val approveLabel: String = "",
    val denyLabel: String = "",
    /** Set when the Mac accepts "always" for this approval. Never for a payment. */
    val standing: AgentStanding? = null,
    /** The owner allowed it for good. */
    val always: Boolean = false,
    val type: String = "",
    val label: String = "",
    val waiting: Boolean = false,
    /** Where a coding session he opened is. */
    val workspaceId: String = "",
    val sessionFile: String = "",
    val note: String = "",
    /** Somebody else has the word from here on: why, and whether it can be taken back. */
    val thread: String = "", val why: String = "", val keep: String? = null,
    /** Addresses in [text] that a card may load without a tap. */
    val links: List<String> = emptyList(),
    /** A side conversation (openspec assistant-crew): its id, whose it is, and whether what follows came from there. */
    val id: String = "",
    val who: String = "",
    val report: Boolean = false,
    /** He goes on with it himself, so only that it came back is said. */
    val quiet: Boolean = false,
    /** What the owner attached: the Mac's name for it. [label] is its name, [detail] its size, [type] image or file (openspec assistant-attachments). */
    val file: String = "",
    /** Only from a Mac before coding-updates-in-coding: this block is its live card, which is not drawn any more. */
    val sessions: List<CodingRow> = emptyList(),
    /** The owner's answer to a card, for a receipt. */
    val card: JsonObject? = null,
) {
    val pending: Boolean get() = (kind == "question" || kind == "approval") && state == "pending"
}

@Serializable
internal data class AgentMessage(
    val id: String = "",
    /** Its place in the conversation. A line the Mac adds itself, such as "stopped", has a fraction. */
    val seq: Double = 0.0,
    val role: String = "agent",
    val at: Long = 0,
    val runId: String = "",
    val blocks: List<AgentBlock> = emptyList(),
    /** Set on what a specialist said, or the owner to it, in the shared thread. */
    val who: String = "",
) {
    val mine: Boolean get() = role == "user"
    val waits: Boolean get() = blocks.any { it.pending || it.waiting }
}

@Serializable internal data class AgentVersion(val name: String = "", val tested: Boolean = true)
@Serializable internal data class AgentWish(val kind: String = "", val at: Long = 0, val text: String = "", val unprompted: Boolean = false)

@Serializable internal data class AgentModelChoice(val id: String = "", val name: String = "", val by: String = "")
/** What he thinks with (openspec agent-mail-and-model): the model [here] on the Mac, or [now] a cloud one, for one reply if [once]. */
@Serializable internal data class AgentModel(val here: String = "", val now: AgentModelChoice? = null, val once: Boolean = false, val choices: List<AgentModelChoice> = emptyList(),
    /** What he goes back to after [once]. Only where there is no model on the Mac. */
    val usual: AgentModelChoice? = null) {
    /** He never thinks on the Mac, so there is nothing to go back to there. */
    val cloudOnly: Boolean get() = here.isEmpty() && now != null
    /** The cloud model he always uses, or null for the Mac. */
    val always: AgentModelChoice? get() = if (cloudOnly) usual ?: now else now.takeIf { !once }
}

/** One of his specialists (openspec assistant-crew). [artwork]: the version of its own character, if it has one. */
@Serializable internal data class CrewMember(val id: String = "", val name: String = "", val role: String = "", val artwork: String? = null, /** It gets no new work. */ val off: Boolean = false, /** he, she or they. Null: the Mac does not say. */ val pronouns: String? = null)
/** A side conversation as a row shows it. [state]: running, needs_owner, finished, failed or stopped. */
@Serializable internal data class CrewThread(val id: String = "", val who: String = "", val title: String = "", val state: String = "", val activity: String? = null, val at: Long = 0, /** Its result waits until the owner turns to it. */ val waits: Boolean = false)
@Serializable internal data class AgentCrew(val members: List<CrewMember> = emptyList(), val threads: List<CrewThread> = emptyList(), /** The owner can change the team from here. */ val team: Boolean = false) {
    fun member(id: String) = members.firstOrNull { it.id == id }
    fun thread(id: String) = threads.firstOrNull { it.id == id }
}
/** The conversation that has the word, and whose it is. Both empty: the assistant. */
@Serializable internal data class AgentRoom(val thread: String = "", val who: String = "")
/** Set on the view of a side conversation. */
@Serializable internal data class CrewAbout(val id: String = "", val who: String = "", val title: String = "", val state: String = "", val role: String = "", val captain: String = "")

/** What Sessions shows of the agent. It travels with the attention list. */
@Serializable
internal data class AgentSummary(
    val id: String = "", val name: String = "", val link: String = "", val mood: String = "", val preview: String = "",
    val at: Long = 0, val seq: Double = 0.0, val unread: Boolean = false, val artwork: String? = null, val attention: AgentWish? = null,
    val engine: String = "", val files: Boolean = false,
) { val onPi: Boolean get() = engine == "pi" }

@Serializable
internal data class AgentView(
    val now: Long = 0, val id: String = "", val name: String = "", val link: String = "connecting", val mood: String = "idle",
    val version: AgentVersion? = null, val openUrl: String = "", val activity: String? = null, val writing: String = "",
    val unread: Boolean = false, val unprompted: Boolean = false, val finishedLongAt: Long? = null, val stopping: Boolean = false,
    val messages: List<AgentMessage> = emptyList(), val waiting: List<AgentMessage> = emptyList(),
    val olderCursor: Long? = null, val artwork: String? = null,
    /** Whether the Mac can clear the conversation. An older one does not say. */
    val canClear: Boolean = false,
    /** Whether the Mac can show his screen (openspec agent-live-view). */
    val screen: Boolean = false,
    /** Whether he takes files with a message (openspec assistant-attachments D4). */
    val files: Boolean = false,
    /** Whether the Mac lists what he made (openspec made-things-gallery D4). */
    val made: Boolean = false,
    /** The run that is using his screen, or was just now (openspec live-view-in-chat). */
    val driving: String? = null,
    /** Null when there is nothing to choose: an older Mac, or an account that does not think on the Mac. */
    val model: AgentModel? = null,
    /** Messages by their names that have ended without being in the conversation, so that nobody waits for them. */
    val over: List<String> = emptyList(),
    val engine: String = "",
    /** Null from a Mac without them. */
    val crew: AgentCrew? = null,
    val thread: CrewAbout? = null,
    /** Who has the word (openspec one-room). Null from a Mac that does not know of it. */
    val room: AgentRoom? = null,
) {
    /** He is a Pi session on the Mac: nothing of him is in Rakazo. */
    val onPi: Boolean get() = engine == "pi"
}

// ---- the agent's page. A row the Mac could not read is null and shown as unavailable.

@Serializable internal data class AgentCheckIn(val name: String = "", val nextAt: Long? = null)
@Serializable internal data class AgentWork(val title: String = "", val notes: String = "", val parked: Boolean = false)
@Serializable internal data class AgentNote(val title: String = "", val content: String = "", val at: Long = 0)
@Serializable internal data class AgentFiles(val count: Int = 0, val more: Boolean = false)
@Serializable internal data class AgentHours(val from: String = "", val to: String = "")

internal data class AgentPage(
    val waiting: List<AgentMessage>, val checkIns: List<AgentCheckIn>?, val work: List<AgentWork>?, val notes: List<AgentNote>?,
    val files: AgentFiles?, val computer: String?, val approvals: String?, val hours: AgentHours?, val version: AgentVersion?, val about: Boolean = false,
) {
    companion object {
        fun parse(o: JsonObject) = AgentPage(
            waiting = o["waiting"]?.let { read<List<AgentMessage>>(it) }.orEmpty(),
            checkIns = o.row("checkIns"), work = o.row("work"), notes = o.row("notes"), files = o.row("files"),
            computer = (o["computer"] as? JsonPrimitive)?.contentOrNull, approvals = o.row("approvals"), hours = o.row("hours"),
            version = o["version"]?.let { read<AgentVersion>(it) }, about = (o["about"] as? JsonPrimitive)?.content == "true",
        )
        private inline fun <reified T> read(e: JsonElement): T? = runCatching { AgentJson.decodeFromJsonElement<T>(e) }.getOrNull()
        private inline fun <reified T> JsonObject.row(key: String): T? = (this[key] as? JsonObject)?.get("value")?.let { read<T>(it) }
    }
}

/** A message the owner wrote. It is kept on the phone until the conversation contains it. */
@Serializable
internal data class AgentOutgoing(
    /** Names this message to the Mac, which saves it once however often it is sent. */
    val id: String, val text: String, val at: Long,
    /** Its place in the conversation, once he has it. */
    val seq: Long? = null,
    /** It was turned down; sending it again would not help. */
    val refused: Boolean = false,
    /** The cloud model for this message, or null for the one he has. */
    val model: String? = null,
    /** The open field, by its message, that the owner typed this for. */
    val answers: String? = null,
    /** What goes with it. It is on the Mac already. */
    val files: List<AgentFile> = emptyList(),
    /** Where the conversation showed it before the Mac has answered for it (openspec show-sent-message-once). It may still be turned down. */
    val place: Long? = null,
    /** Who stood in the message box: a side conversation, or the assistant if empty. */
    val to: String? = null,
    /** A specialist has it, and it stands in the thread from here on. */
    val after: Double? = null,
)

/** One attached file. [id] is the Mac's name for it. */
@Serializable internal data class AgentFile(val id: String, val name: String, val size: String, val image: Boolean) {
    companion object { fun of(b: AgentBlock) = AgentFile(b.file, b.label, b.detail, b.type == "image") }
}

/** Where a file, a form or anything else the app cannot draw is named. */
internal fun unsupportedLabel(block: AgentBlock): String {
    val kind = when (block.type) {
        "image" -> tr("图片", "Picture")
        "file" -> tr("文件", "File")
        "page" -> tr("页面", "Page")
        "chart" -> tr("图表", "Chart")
        "secret" -> tr("需要密码或验证码", "Needs a password or code")
        "tool_question" -> tr("需要填写表单", "Needs a form filled in")
        "computer" -> tr("电脑画面", "Computer screen")
        "app_connect", "connect", "mcp_approval" -> tr("连接应用", "App connection")
        "voice_call", "call_request", "phone_call" -> tr("通话", "Call")
        else -> tr("此处无法显示的内容", "Content this app can't show")
    }
    return if (block.label.isBlank()) kind else kind + ": " + block.label
}

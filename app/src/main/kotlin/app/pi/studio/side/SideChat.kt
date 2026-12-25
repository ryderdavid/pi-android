package app.pi.studio.side

import app.pi.i18n.tr
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

private val SideJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }

/** The side chat as its host tells it (openspec btw-side-chat, docs/sdk-host/protocol.md). */
@Serializable
internal data class SideView(
    val sessionId: String? = null,
    val items: List<SideItem> = emptyList(),
    val running: Boolean = false,
    val writing: String = "",
    val doing: SideStep? = null,
    val unread: Boolean = false,
    val pins: SidePins = SidePins(),
) {
    /** The question that never got its answer: the host ended while it was being written. */
    val interrupted: Boolean get() = !running && items.lastOrNull()?.role == "owner"
    val lastAnswer: String? get() = items.lastOrNull()?.takeIf { it.role == "side" && it.text.isNotBlank() }?.id
    val hasAnswer: Boolean get() = items.any { it.role == "side" && it.text.isNotBlank() }
}

@Serializable
internal data class SideStep(val tool: String = "", val target: String = "")

@Serializable
internal data class SidePins(val available: Boolean = false, val board: String? = null)

@Serializable
internal data class SideItem(
    val id: String,
    val role: String,
    val text: String = "",
    val at: Long = 0,
    val error: String? = null,
    val stopped: Boolean = false,
    val pin: SidePin? = null,
)

/** An idea as this side chat pinned it. [state]: saved, choose, failed or undone. */
@Serializable
internal data class SidePin(
    val state: String = "",
    val title: String = "",
    val note: String = "",
    val issue: String? = null,
    val board: String? = null,
    val projects: List<String> = emptyList(),
    val error: String? = null,
)

/** An idea on the board, from this chat or another. */
@Serializable
internal data class PinnedIdea(val id: String, val title: String, val note: String = "", val at: Long = 0, val from: String? = null, val chat: String? = null)

internal object SideRules {
    fun view(data: JsonElement?): SideView? =
        (data as? JsonObject)?.let { runCatching { SideJson.decodeFromJsonElement<SideView>(it) }.getOrNull() }

    fun pins(data: JsonObject): List<PinnedIdea> =
        (data["pins"] as? JsonArray).orEmpty().mapNotNull { runCatching { SideJson.decodeFromJsonElement<PinnedIdea>(it) }.getOrNull() }

    /** `/btw` typed in the main message box: what follows it, or null when the text is something else. */
    fun command(draft: String): String? {
        val text = draft.trim()
        if (text != "/btw" && !(text.startsWith("/btw") && text[4].isWhitespace())) return null
        return text.drop(4).trim()
    }

    /** What the main chat receives. It says where it comes from, for the owner later as much as for Pi (D7). */
    fun broughtBack(text: String): String = tr("来自旁聊：", "From the side chat:") + "\n\n" + text.trim()

    /** The message that starts a pinned idea. It is a draft: the owner sends it (D12). */
    fun start(idea: PinnedIdea): String =
        tr("开始做 ${idea.id}：${idea.title}。它之前被搁置（deferred），请先把它认领过来。", "Start ${idea.id}: ${idea.title}. It was set aside (deferred), so claim it first.")

    fun step(step: SideStep?): String = when (step?.tool) {
        null -> tr("正在思考", "Thinking")
        "read" -> tr("正在读 ${name(step)}", "Reading ${name(step)}")
        "grep", "find" -> tr("正在搜索 ${step.target}", "Searching for ${step.target}")
        "ls" -> tr("正在查看文件夹", "Looking through the folders")
        "pin_idea" -> tr("正在保存想法", "Saving the idea")
        else -> tr("正在处理", "Working")
    }
    private fun name(step: SideStep) = step.target.trimEnd('/').substringAfterLast('/')
}

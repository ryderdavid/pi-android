package app.pi.ui.blocks

import app.pi.i18n.tr
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The research tool every Mac Studio session has (`pi-remote-daemon/src/idea-extension.mjs`). */
internal const val KNOWLEDGE_SEARCH_TOOL = "knowledge_search"

/**
 * How a `knowledge_search` call reads on its tool card (`C-Research`): a word for the
 * action, what was searched, and how many results came back.
 *
 * ```
 *   Search    notes "offline search"     5 notes
 *   Search    web "sqlite fts5 android"  6 results
 *   Search    mail "invoice"             2 messages
 *   Calendar  · next 7 days              4 events
 * ```
 */
internal data class KnowledgeSearchHeader(
    val title: String,
    val subject: String,
    /** The trailing reading once the call has settled ("5 notes"), or null. */
    val reading: String?,
)

/**
 * Reads the call's arguments (`{"source":"notes|web|mail|calendar","query":"…"}`) and, once
 * the call has [settled], its JSON result (`{"source":…,"items":[…]}`). Never throws; a
 * result that is not that JSON simply has no count.
 */
internal fun knowledgeSearchHeader(args: JsonObject?, output: String, settled: Boolean): KnowledgeSearchHeader {
    val source = (args?.get("source") as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.lowercase().orEmpty()
    val query = (args?.get("query") as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?.replace('\n', ' ')?.trim()?.take(QUERY_CHARS).orEmpty()
    val quoted = if (query.isEmpty()) "" else " \"$query\""
    val count = if (settled) knowledgeResultCount(output) else null
    val reading = count?.let { n ->
        when (source) {
            "notes" -> tr("$n 条笔记", if (n == 1) "1 note" else "$n notes")
            "mail" -> tr("$n 封邮件", if (n == 1) "1 message" else "$n messages")
            "calendar" -> tr("$n 个日程", if (n == 1) "1 event" else "$n events")
            else -> tr("$n 个结果", if (n == 1) "1 result" else "$n results")
        }
    }
    return when (source) {
        "calendar" -> KnowledgeSearchHeader(
            title = tr("日历", "Calendar"),
            subject = "· " + tr("未来 7 天", "next 7 days"),
            reading = reading,
        )
        "notes" -> KnowledgeSearchHeader(tr("搜索", "Search"), tr("笔记", "notes") + quoted, reading)
        "web" -> KnowledgeSearchHeader(tr("搜索", "Search"), tr("网页", "web") + quoted, reading)
        "mail" -> KnowledgeSearchHeader(tr("搜索", "Search"), tr("邮件", "mail") + quoted, reading)
        else -> KnowledgeSearchHeader(tr("搜索", "Search"), (source + quoted).trim(), reading)
    }
}

/** `items.length` of the daemon's `{"source":…,"items":[…]}` result, or null. */
internal fun knowledgeResultCount(output: String): Int? {
    val text = output.trim()
    if (!text.startsWith("{") || text.length > MAX_RESULT_CHARS) return null
    return try {
        ((Json.parseToJsonElement(text) as? JsonObject)?.get("items") as? JsonArray)?.size
    } catch (e: Exception) {
        null
    }
}

private const val QUERY_CHARS = 120
private const val MAX_RESULT_CHARS = 512 * 1024

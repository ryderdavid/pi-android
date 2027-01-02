package app.pi.studio.research

import app.pi.protocol.AssistantText
import app.pi.protocol.ThinkingBlock
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.session.SessionSummary
import app.pi.studio.library.sessionRecordKey
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Whether the Mac has Research (openspec add-research-tab D4), from its health answer. */
internal fun knowsResearch(health: JsonObject): Boolean =
    (((health["capabilities"] as? JsonObject)?.get("research")) as? JsonPrimitive)?.intOrNull.let { it != null && it >= 1 }

/** One earlier question in the list. */
internal data class ResearchRow(val chat: SessionSummary, val key: String, val conclusion: String?, val running: Boolean, val current: Boolean)
internal enum class ResearchDay { Pinned, Today, Week, Older }
internal data class ResearchGroup(val day: ResearchDay, val rows: List<ResearchRow>)

/**
 * The earlier questions as the list shows them: the pinned ones, those of today, and those of the last seven days. What is
 * older is behind one row. A chat that nobody wrote in is no question. Archived ones are only found by a search.
 */
internal fun researchGroups(
    chats: List<SessionSummary>,
    pinned: List<String>,
    archived: Set<String>,
    running: Set<String>,
    conclusions: Map<String, String>,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<ResearchGroup> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val pins = pinned.map(::sessionRecordKey).withIndex().associate { it.value to it.index }
    val hidden = archived.mapTo(HashSet(), ::sessionRecordKey)
    val rows = chats.filter { it.messageCount > 0 }.map { chat ->
        val key = sessionRecordKey(chat.file.path)
        ResearchRow(chat, key, conclusions[key], key in running, chat.isCurrent)
    }.filter { it.key !in hidden || it.current }.distinctBy { it.key }.sortedByDescending { it.chat.lastActivityAt }
    fun day(row: ResearchRow): ResearchDay {
        val on: LocalDate = Instant.ofEpochMilli(row.chat.lastActivityAt).atZone(zone).toLocalDate()
        return when {
            row.key in pins -> ResearchDay.Pinned
            // The clock of the Mac may be a little ahead.
            !on.isBefore(today) -> ResearchDay.Today
            on.isAfter(today.minusDays(7)) -> ResearchDay.Week
            else -> ResearchDay.Older
        }
    }
    val by = rows.groupBy(::day)
    return ResearchDay.entries.mapNotNull { d ->
        val own = by[d].orEmpty()
        if (own.isEmpty()) null else ResearchGroup(d, if (d == ResearchDay.Pinned) own.sortedBy { pins[it.key] } else own)
    }
}

/** What he has seen of a question: what its last answer said, and when he last looked. */
internal data class ResearchSeen(val said: Int, val at: Long)

/**
 * Whether the answer of [row] is one he has not opened. The time alone does not say so, because renaming a chat changes it; nor do
 * the words alone, because they come from the Mac a moment after the answer. [since]: what is older counts as seen.
 */
internal fun isNewAnswer(row: ResearchRow, seen: ResearchSeen?, since: Long): Boolean =
    !row.running && row.conclusion != null && row.chat.lastActivityAt > maxOf(since, seen?.at ?: 0L) && row.conclusion.hashCode() != seen?.said

/** How hard to think: a service, and one of its levels (D7). [model] is null when the Mac has none for it. */
internal data class ResearchModel(val provider: String, val id: String, val name: String)
internal data class ResearchLevel(val id: String, val name: String, val about: String, val called: String, val effort: String, val model: ResearchModel?)
internal data class ResearchService(val id: String, val name: String, val provider: String?, val levels: List<ResearchLevel>)
/** What the owner chose last, by name, so that it holds when a newer model takes a level over. */
internal data class ResearchChoice(val service: String, val level: String)

internal fun parseServices(answer: JsonObject): List<ResearchService> {
    fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    return (answer["services"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().mapNotNull { s ->
        val levels = (s["levels"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().mapNotNull { l ->
            val model = (l["model"].takeIf { it !is JsonNull } as? JsonObject)?.let { m ->
                ResearchModel(m.text("provider") ?: return@let null, m.text("id") ?: return@let null, m.text("name") ?: m.text("id")!!)
            }
            ResearchLevel(l.text("id") ?: return@mapNotNull null, l.text("name") ?: return@mapNotNull null, l.text("about").orEmpty(), l.text("called").orEmpty(), l.text("effort") ?: return@mapNotNull null, model)
        }
        if (levels.isEmpty()) null else ResearchService(s.text("id") ?: return@mapNotNull null, s.text("name") ?: return@mapNotNull null, levels.firstNotNullOfOrNull { it.model?.provider }, levels)
    }
}

/**
 * What the pill shows. The session's own model and effort count, because they are what answers; [choice] only where they fit
 * no level, or before there is a session. Null: another model was chosen from the whole list.
 */
internal fun levelNow(services: List<ResearchService>, provider: String?, model: String?, effort: String?, choice: ResearchChoice?): Pair<ResearchService, ResearchLevel>? {
    val fits = services.flatMap { s -> s.levels.map { s to it } }.filter { (_, l) -> l.model != null && l.model.provider == provider && l.model.id == model && l.effort == effort }
    return fits.firstOrNull { (s, l) -> s.id == choice?.service && l.id == choice.level } ?: fits.firstOrNull()
        ?: if (model == null) chosen(services, choice) else null
}
internal fun chosen(services: List<ResearchService>, choice: ResearchChoice?): Pair<ResearchService, ResearchLevel>? =
    services.firstOrNull { it.id == choice?.service }?.let { s -> s.levels.firstOrNull { it.id == choice?.level }?.let { s to it } }

/** One level up in the same service, for a deeper look. Null at the highest, or where the Mac has no model for more. */
internal fun deeper(service: ResearchService, level: ResearchLevel): ResearchLevel? =
    service.levels.drop(service.levels.indexOfFirst { it.id == level.id } + 1).firstOrNull { it.model != null }

/** What a script handed to a tool: Pi keeps it as text. */
private fun inputOf(call: JsonObject): JsonObject? = when (val input = call["args"] ?: call["arguments"] ?: call["input"]) {
    is JsonObject -> input
    is JsonPrimitive -> runCatching { Json.parseToJsonElement(input.content) as? JsonObject }.getOrNull()
    else -> null
}

/** The name of a file is taken from its address, where some letters are written as %C2%BA. */
private fun readableName(title: String): String = if ('%' !in title) title else runCatching { java.net.URLDecoder.decode(title.replace("+", "%2B"), "UTF-8") }.getOrDefault(title)

/** A page or a note that was read: what it is called, if that is known, and where it is. */
internal data class ResearchRead(val title: String?, val place: String, val note: Boolean = false)

/** What was read, in that order and each once; a page that could not be opened is none. The page tool tells the title of a single page when it has read it. */
internal fun researchReads(items: List<TranscriptItem>): List<ResearchRead> {
    val found = LinkedHashMap<String, ResearchRead>()
    fun JsonObject.text(vararg names: String) = names.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull?.takeIf(String::isNotBlank) }
    fun take(name: String, args: JsonObject?, title: String?, output: String = "", failed: Boolean = false) {
        val tool = name.substringAfterLast('.').lowercase()
        val urls = (listOfNotNull(args?.text("url")) + (args?.get("urls") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }).distinct()
        // Of several it lists each one, and those that did not open by their address.
        for (url in urls) if (!failed && "- $url: Error" !in output && found[url]?.title == null) found[url] = ResearchRead(title?.takeIf { urls.size == 1 && it != url }?.let(::readableName), url.substringAfter("://").substringBefore('/').removePrefix("www."))
        if (urls.isEmpty() && (tool == "knowledge_open" || tool == "notes" || tool == "read" && args?.text("path", "file_path")?.endsWith(".md") == true))
            args?.text("ref", "path", "file_path", "id")?.let { ref -> found[ref] = ResearchRead(ref.substringAfterLast('/').removeSuffix(".md"), ref, note = true) }
    }
    for (item in items) if (item is ToolCall) {
        val said = (item.details ?: item.liveDetails) as? JsonObject
        val inner = said?.get("calls") as? JsonArray
        if (inner != null) inner.filterIsInstance<JsonObject>().forEach { c -> c.text("name", "tool")?.let { take(it, inputOf(c), null) } }
        else take(item.toolName, item.args, said?.text("title"), item.output, item.isError || item.status == ToolStatus.Error)
        // Several pages are fetched at once and then looked at one by one, which tells their names.
        val url = said?.text("url"); val title = said?.text("title")
        if (url != null && title != null && found[url]?.title == null) found[url]?.let { found[url] = it.copy(title = readableName(title)) }
    }
    return found.values.toList()
}

/** What an answer rests on, told by the steps before it. */
internal data class ResearchReading(val pages: Int, val notes: Int, val searches: Int, val calculated: Boolean, /** What is being done right now. */ val doing: ResearchDoing?)
internal sealed interface ResearchDoing {
    data class Page(val site: String) : ResearchDoing
    /** [where]: web, notes, mail or calendar. */
    data class Search(val where: String) : ResearchDoing
    data object Calculating : ResearchDoing
    data object Thinking : ResearchDoing
}

internal fun researchReading(items: List<TranscriptItem>): ResearchReading {
    val read = researchReads(items); var searches = 0; var calculated = false
    var doing: ResearchDoing? = null
    fun JsonObject.text(vararg names: String) = names.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull?.takeIf(String::isNotBlank) }
    fun take(name: String, args: JsonObject?): ResearchDoing? {
        val tool = name.substringAfterLast('.').lowercase()
        val urls = listOfNotNull(args?.text("url")) + (args?.get("urls") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        return when {
            "search" in tool && urls.isEmpty() && "content" !in tool -> { searches++; ResearchDoing.Search(args?.text("source") ?: if ("mail" in tool) "mail" else "web") }
            urls.isNotEmpty() -> ResearchDoing.Page(urls.last().substringAfter("://").substringBefore('/').removePrefix("www."))
            tool == "knowledge_open" || tool == "notes" || tool == "read" && args?.text("path", "file_path")?.endsWith(".md") == true ->
                args?.text("ref", "path", "file_path", "id")?.let { ResearchDoing.Search("notes") }
            tool == "bash" -> { calculated = true; ResearchDoing.Calculating }
            else -> null
        }
    }
    for (item in items) when (item) {
        is ToolCall -> {
            // A script calls tools of its own, which are the ones that count.
            val inner = ((item.details ?: item.liveDetails) as? JsonObject)?.get("calls") as? JsonArray
            val last = if (inner != null) inner.filterIsInstance<JsonObject>().mapNotNull { c -> c.text("name", "tool")?.let { take(it, inputOf(c)) } }.lastOrNull() else take(item.toolName, item.args)
            if (item.status == ToolStatus.Pending) doing = last ?: ResearchDoing.Thinking
        }
        is ThinkingBlock -> if (item.streaming) doing = ResearchDoing.Thinking
        else -> Unit
    }
    return ResearchReading(read.count { !it.note }, read.count { it.note }, searches, calculated, doing)
}

/** The picture that an answer waits for. [step] as in pi-remote-daemon/src/plate-tools.ts. [waits]: it is being collected now. [alone]: nothing else was done in these steps. */
internal data class ResearchPlate(val step: String, val file: String?, val shape: Float, val refused: Boolean, val waits: Boolean, val alone: Boolean, /** What is written of a page so far, and the tool call that has it made. */ val html: String? = null, val call: String = "")

/** The tools that make what stands under the short answer. */
private val PICTURES = setOf("plate", "page", "chart")

/** Null: these steps collect no picture. An order that goes on while he reads is none yet. */
internal fun researchPlate(items: List<TranscriptItem>): ResearchPlate? {
    val calls = items.filterIsInstance<ToolCall>()
    val plate = calls.lastOrNull { it.toolName in PICTURES } ?: return null
    // While the call itself is being written there is nothing else of it (openspec graphics-library D21).
    val writing = plate.writing?.let { CallWriting.of(plate.toolName, it) }
    if (plate.toolName == "chart") return chartPlate(calls, plate, writing)
    val said = (if (plate.status == ToolStatus.Pending) plate.liveDetails ?: plate.details else plate.details) as? JsonObject
    fun JsonObject?.text(name: String) = (this?.get(name) as? JsonPrimitive)?.contentOrNull
    val waits = plate.status == ToolStatus.Pending
    // A page or a chart that is made stands in the answer itself, and its step says nothing of its own.
    val step = if (!waits && plate.toolName != "plate" && plate.status == ToolStatus.Success) "made" else said.text("step") ?: if (waits) (if (plate.toolName == "plate") "painting" else "drawing") else return null
    val picture = said?.get("picture") as? JsonObject
    // The painter comes only close to the shape that was ordered.
    val sides = (picture?.let { listOf(it.text("width"), it.text("height")) } ?: said.text("shape").orEmpty().split(':')).mapNotNull { it?.toFloatOrNull()?.takeIf { n -> n > 0 } }
    return ResearchPlate(step, picture.text("file"), if (sides.size == 2) sides[0] / sides[1] else 4f / 3f, step == "none" && said.text("reason") == "refused", waits, calls.all { it.toolName in PICTURES }, said.text("html"), plate.toolCallId)
}

/**
 * A chart from its first value on. When the model has looked at it and writes it again, the one that stands goes on standing until
 * the new one is complete, and is then changed in its place.
 */
private fun chartPlate(calls: List<ToolCall>, last: ToolCall, writing: CallWriting?): ResearchPlate {
    fun whole(c: ToolCall): String? = listOf(c.details, c.liveDetails).firstNotNullOfOrNull { ((it as? JsonObject)?.get("html") as? JsonPrimitive)?.contentOrNull } ?: (c.args as? JsonObject)?.let(CallWriting::chart)
    val charts = calls.filter { it.toolName == "chart" }
    val earlier = charts.dropLast(1).asReversed().firstNotNullOfOrNull(::whole)
    val now = whole(last)
    val step = when {
        last.status == ToolStatus.Success -> "made"
        last.status != ToolStatus.Pending || earlier != null -> "again"
        now != null -> "checking"
        else -> "drawing"
    }
    return ResearchPlate(step, null, 4f / 3f, false, last.status == ToolStatus.Pending, calls.all { it.toolName in PICTURES }, now ?: earlier ?: writing?.html, charts.first().toolCallId)
}

/**
 * The short answer is part of the call that has the picture made. While that is written it stands before the call, as the message
 * does that the Mac makes of it afterwards (pi-remote-daemon/src/page-place.ts), so nothing changes its place then.
 */
internal fun answerFirst(items: List<TranscriptItem>): List<TranscriptItem> {
    val at = items.indexOfLast { it is ToolCall }
    val call = (items.getOrNull(at) as? ToolCall)?.takeIf { it.toolName in PICTURES && it.status == ToolStatus.Pending } ?: return items
    val answer = (call.writing?.let { CallWriting.of(call.toolName, it).answer } ?: ((call.args as? JsonObject)?.get("answer") as? JsonPrimitive)?.contentOrNull)?.trim()?.takeIf { it.isNotEmpty() } ?: return items
    val told = items.subList(0, at).takeLastWhile { it !is UserMessage }.any { it is AssistantText && it.text.trim().let { t -> t.length >= 60 || t.startsWith(answer.take(30)) } }
    return if (told) items else items.subList(0, at) + AssistantText(call.toolCallId + "/answer", call.ts, answer, streaming = call.writing != null) + items.subList(at, items.size)
}

/**
 * Whether the page that is being drawn still stands by itself. The answer comes first with only the mark of its page, and
 * gets the page a moment later: not before then is it put away, or there would be none at all for that moment.
 */
internal fun standsAlone(plate: ResearchPlate, next: TranscriptItem?, live: Boolean): Boolean =
    plate.html != null && live && (next == null || next is AssistantText && "```page" !in next.text)

/** A service that does not answer because its allowance is used up. [again]: when it does, if it said so. */
internal data class ResearchLimit(val again: Long?)

private val LIMIT = Regex("usage limit|usage_limit|quota|allowance reached|exceed your account's rate limit|out of (?:extra )?usage|limit reached", RegexOption.IGNORE_CASE)
private val IN_MINUTES = Regex("try again in ~?(\\d{1,6}) ?min", RegexOption.IGNORE_CASE)
private val AT_SECONDS = Regex("\\|(\\d{10})\\b")

/** Null: another kind of error. [at]: when it was said, on this phone's clock. A short pause because of many requests is no limit. */
internal fun researchLimit(message: String, at: Long): ResearchLimit? {
    if (!LIMIT.containsMatchIn(message)) return null
    val again = IN_MINUTES.find(message)?.groupValues?.get(1)?.toLongOrNull()?.let { at + it * 60_000 } ?: AT_SECONDS.find(message)?.groupValues?.get(1)?.toLongOrNull()?.let { it * 1000 }
    return ResearchLimit(again?.takeIf { it > at - 60_000 })
}

/** The other services that can take the question: at the same level, or the nearest lower one that the Mac has. */
internal fun elsewhere(services: List<ResearchService>, service: String?, level: String?): List<Pair<ResearchService, ResearchLevel>> = services.filter { it.id != service }.mapNotNull { s ->
    val at = s.levels.indexOfFirst { it.id == level }.let { if (it < 0) minOf(1, s.levels.lastIndex) else it }
    (s.levels.take(at + 1).lastOrNull { it.model != null } ?: s.levels.firstOrNull { it.model != null })?.let { s to it }
}

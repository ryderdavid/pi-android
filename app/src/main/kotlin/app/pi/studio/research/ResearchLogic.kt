package app.pi.studio.research

import app.pi.session.SessionSummary
import app.pi.studio.library.sessionRecordKey
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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

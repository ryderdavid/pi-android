package app.pi.studio.library

import app.pi.runtime.WorkspaceChoice
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** How long the owner can take back an archive (`UNDO_MS` in the daemon). */
internal const val ARCHIVE_UNDO_MS = 10_000L

/** Whole seconds left to take an archive back, counting 10 down to 1, then 0 once [until] has passed. */
internal fun undoSecondsLeft(until: Long, now: Long): Int = ((until - now + 999L) / 1_000L).toInt().coerceAtLeast(0)
private const val MAX_PINS = 24
private val SESSION_ID = Regex("[A-Za-z0-9_-]{1,128}")
private val SESSION_FILE = Regex("[^/]*_([A-Za-z0-9-]{8,128})\\.jsonl")

/**
 * The key a chat is archived and pinned under: its session ID, taken from the file name
 * `<time>_<id>.jsonl` (openspec archive-on-mac D2). The phone and the Mac see the same file under
 * different paths, so a path cannot be the key. Anything else is returned unchanged.
 */
internal fun sessionRecordKey(pathOrId: String): String {
    val clean = pathOrId.trim()
    return SESSION_FILE.matchEntire(clean.substringAfterLast('/'))?.groupValues?.get(1) ?: clean
}

/** The Mac's record of archived and pinned chats, with times on this phone's clock. */
internal data class LibraryRecord(
    /** Session ID to the time it is archived from. A future time is an archive that can still be undone. */
    val sessions: Map<String, Long> = emptyMap(),
    val projects: Set<String> = emptySet(),
    val pins: List<String> = emptyList(),
    val policyDays: Int? = null,
    val keepNamed: Boolean = true,
) {
    fun archivedAt(now: Long): Set<String> = sessions.filterValues { it <= now }.keys
    /** When [archivedAt] next changes by itself, or null. */
    fun nextChange(now: Long): Long? = sessions.values.filter { it > now }.minOrNull()
}

/** Reads `GET /api/v1/library`. The daemon sends its own clock, so a phone with a wrong one still agrees. */
internal fun decodeLibrary(json: JsonObject, receivedAt: Long): LibraryRecord {
    val skew = receivedAt - (json["now"]?.jsonPrimitive?.longOrNull ?: receivedAt)
    val policy = json["policy"] as? JsonObject
    return LibraryRecord(
        sessions = json["sessions"]?.jsonObject.orEmpty().mapValues { (_, v) -> (v.jsonObject["at"]?.jsonPrimitive?.longOrNull ?: 0L) + skew },
        projects = json["projects"]?.jsonObject.orEmpty().keys.mapTo(LinkedHashSet(), WorkspaceChoice::canonicalSessionCwd),
        pins = json["pins"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull },
        policyDays = policy?.get("days")?.jsonPrimitive?.intOrNull,
        keepNamed = policy?.get("keepNamed")?.jsonPrimitive?.booleanOrNull ?: true,
    )
}

/** One change waiting to reach the Mac. [at] is when the owner made it, on this phone. */
internal data class LibraryChange(val body: JsonObject, val at: Long) {
    val op: String get() = body.getValue("op").jsonPrimitive.content
}

/** Builds changes; null for a key the Mac would refuse, such as a chat that was never saved. */
internal object LibraryChanges {
    private fun of(op: String, kind: String, at: Long, more: Map<String, JsonElement>) =
        LibraryChange(JsonObject(mapOf("op" to JsonPrimitive(op), "kind" to JsonPrimitive(kind)) + more), at)

    fun session(op: String, kind: String, key: String, at: Long, delayMs: Long = 0L): LibraryChange? {
        val id = sessionRecordKey(key)
        if (!SESSION_ID.matches(id)) return null
        val more = mapOf<String, JsonElement>("id" to JsonPrimitive(id))
        return of(op, kind, at, if (delayMs > 0) more + ("delayMs" to JsonPrimitive(delayMs)) else more)
    }

    fun project(op: String, kind: String, cwd: String, at: Long): LibraryChange? {
        val clean = WorkspaceChoice.canonicalSessionCwd(cwd)
        return if (clean.startsWith("/")) of(op, kind, at, mapOf("cwd" to JsonPrimitive(clean))) else null
    }

    fun policy(op: String, days: Int, keepNamed: Boolean, at: Long, onlyIfUnset: Boolean = false): LibraryChange {
        val more = mapOf<String, JsonElement>("days" to JsonPrimitive(days), "keepNamed" to JsonPrimitive(keepNamed))
        return of(op, "policy", at, if (onlyIfUnset) more + ("onlyIfUnset" to JsonPrimitive(true)) else more)
    }

    /**
     * What this phone recorded before the Mac kept the record (D8). Op IDs are fixed per install, so
     * a copy retried after a lost reply applies once. Folders inside this app are not on the Mac.
     */
    fun migration(install: String, archived: Set<String>, projects: Set<String>, pins: List<String>, days: Int, keepNamed: Boolean, at: Long): List<LibraryChange> {
        val id = { what: String -> "copy-$install-" + Integer.toHexString(what.hashCode()) + "-" + what.takeLast(60) }
        return buildList {
            if (days > 0) add(policy(id("policy"), days, keepNamed, at, onlyIfUnset = true))
            archived.forEach { key -> session(id("a$key"), "archive", key, at)?.let(::add) }
            projects.filterNot { it.startsWith("/data/") }.forEach { cwd -> project(id("p$cwd"), "archiveProject", cwd, at)?.let(::add) }
            // Each pin goes to the front, so the newest is sent last.
            pins.asReversed().forEach { key -> session(id("n$key"), "pin", key, at)?.let(::add) }
        }
    }
}

/** The record as it will be once [changes] arrive, mirroring `apply` in the daemon's `library-state.ts`. */
internal fun LibraryRecord.with(changes: List<LibraryChange>): LibraryRecord = changes.fold(this) { r, change ->
    val b = change.body
    val id = b["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val cwd = b["cwd"]?.jsonPrimitive?.contentOrNull.orEmpty()
    when (b["kind"]?.jsonPrimitive?.contentOrNull) {
        "archive" -> r.copy(sessions = r.sessions + (id to change.at + (b["delayMs"]?.jsonPrimitive?.longOrNull ?: 0L)))
        "unarchive" -> r.copy(sessions = r.sessions - id)
        "archiveProject" -> r.copy(projects = r.projects + cwd)
        "unarchiveProject" -> r.copy(projects = r.projects - cwd)
        "pin" -> if (id in r.pins) r else r.copy(pins = (listOf(id) + r.pins).take(MAX_PINS))
        "unpin" -> r.copy(pins = r.pins - id)
        "policy" -> if (b["onlyIfUnset"] != null && r.policyDays != null) r else r.copy(
            policyDays = b["days"]?.jsonPrimitive?.intOrNull, keepNamed = b["keepNamed"]?.jsonPrimitive?.booleanOrNull ?: true)
        else -> r
    }
}

internal fun encodeChanges(changes: List<LibraryChange>): String =
    JsonArray(changes.map { c -> buildJsonObject { put("at", c.at); put("body", c.body) } }).toString()

internal fun decodeChanges(raw: String?): List<LibraryChange> = runCatching {
    kotlinx.serialization.json.Json.parseToJsonElement(raw ?: return emptyList()).jsonArray.map {
        LibraryChange(it.jsonObject.getValue("body").jsonObject, it.jsonObject.getValue("at").jsonPrimitive.longOrNull ?: 0L)
    }
}.getOrDefault(emptyList())

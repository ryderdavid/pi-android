package app.pi.studio.goal

import app.pi.protocol.ExtensionEntry
import app.pi.protocol.HookMessage
import app.pi.protocol.TranscriptItem
import java.time.Instant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** The goal as `pi-goal-loop` saves it. Times in ms; a limit that is not set is null. */
internal data class Goal(
    val text: String,
    /** Checks that found it unmet and sent Pi back to work. */
    val turns: Int = 0,
    val maxTurns: Int = GoalRules.DEFAULT_CHECKS,
    val cost: Double = 0.0,
    val maxCost: Double? = null,
    val since: Long = 0,
    val maxTime: Long? = null,
)

/** What a message of the extension says. */
internal enum class GoalNews { Set, Unmet, Near, Paused, Stopped, Met }

/** [text] is what the owner should read: the goal, the check's reason, or which limit was reached. */
internal data class GoalMessage(val news: GoalNews, val text: String)

internal sealed interface GoalRecord {
    val at: Long

    /** [goal] is null when it was met, stopped or cleared. */
    data class Saved(override val at: Long, val goal: Goal?) : GoalRecord
    data class Said(override val at: Long, val message: GoalMessage) : GoalRecord
}

/** Where the goal stands. */
internal data class GoalView(
    val goal: Goal,
    /** The last message about a check since the goal was set: [GoalNews.Unmet] or [GoalNews.Paused]. */
    val lastCheck: GoalRecord.Said? = null,
    val lastCheckCost: Double? = null,
    val paused: Boolean = false,
)

/** What a card in the chat knows beyond its own message. */
internal data class GoalFacts(val goal: String, val tookMs: Long, val checks: Int)

/** What only the extension's line above the input says: the cost up to now, and that a check is running. */
internal data class GoalLive(val cost: Double? = null, val checking: Boolean = false)

internal enum class GoalPhase { Working, Checking, Paused, Waiting }

internal data class GoalScan(
    val records: List<GoalRecord> = emptyList(),
    val facts: Map<String, GoalFacts> = emptyMap(),
    /** The newest message, when it says that the goal paused. */
    val pausedKey: String? = null,
)

/**
 * What the entries, messages and terminal line of `pi-goal-loop` mean (openspec goal-card D1). Its wording is
 * known here and nowhere else. A message that is not understood gives null and keeps the ordinary card.
 */
internal object GoalRules {
    const val TYPE = "goal"
    /** `MAX_TURNS` of the extension. */
    const val DEFAULT_CHECKS = 20

    private const val AGAIN = "\nKeep working toward the goal:"
    private const val REPLY = "Reply to carry on, or /goal clear to drop it."
    private val NEAR = Regex("""^Goal near its (?:cost|time) limit \((.*?)\)""")
    private val STOPPED = Regex("""^Goal stopped at (.+?) \((.*?)\) without being met""")
    private val USAGE = Regex("""·\s*\$([\d.]+)(?:/\$[\d.]+)?\s*·\s*[\dhm]+(?:/[\dhm]+)?\s*$""")

    fun message(kind: String?, text: String): GoalMessage? = when (kind) {
        "set" -> GoalMessage(GoalNews.Set, text.removePrefix("Goal:").trim())
        "met" -> GoalMessage(GoalNews.Met, text.removePrefix("Goal met:").trim())
        "continue" -> NEAR.find(text)?.let { GoalMessage(GoalNews.Near, it.groupValues[1]) }
            ?: GoalMessage(GoalNews.Unmet, text.removePrefix("Goal not met yet:").substringBefore(AGAIN).trim())
        "stopped" -> if (text.startsWith("Goal paused")) {
            GoalMessage(GoalNews.Paused, text.removePrefix("Goal paused:").trim().removeSuffix(REPLY).trim())
        } else {
            val hit = STOPPED.find(text)
            GoalMessage(GoalNews.Stopped, if (hit != null) "${hit.groupValues[1]} (${hit.groupValues[2]})" else text)
        }
        else -> null
    }

    fun message(item: HookMessage): GoalMessage? =
        if (item.customType == TYPE) message((item.details as? JsonObject).text("kind"), item.markdown) else null

    fun goal(data: JsonElement?): Goal? {
        val o = data as? JsonObject ?: return null
        return Goal(
            text = o.text("condition").orEmpty().trim(),
            turns = o.number("turns")?.toInt() ?: 0,
            maxTurns = o.number("maxTurns")?.toInt() ?: DEFAULT_CHECKS,
            cost = o.number("cost") ?: 0.0,
            maxCost = o.number("maxCost"),
            since = (o["since"] as? JsonPrimitive)?.longOrNull ?: 0,
            maxTime = o.number("maxTime")?.toLong(),
        )
    }

    /** The answer of `goal.get`. */
    fun records(reply: JsonObject): List<GoalRecord> = (reply["records"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val at = runCatching { Instant.parse(o.text("timestamp")).toEpochMilli() }.getOrDefault(0)
        when (o.text("type")) {
            "custom" -> saved(at, o["data"])
            "custom_message" -> message((o["details"] as? JsonObject).text("kind"), content(o["content"]))?.let { GoalRecord.Said(at, it) }
            else -> null
        }
    }

    private fun saved(at: Long, data: JsonElement?): GoalRecord.Saved? =
        if (data == null || data is JsonNull) GoalRecord.Saved(at, null) else goal(data)?.let { GoalRecord.Saved(at, it) }

    private fun content(e: JsonElement?): String = when (e) {
        is JsonPrimitive -> e.contentOrNull.orEmpty()
        is JsonArray -> e.mapNotNull { (it as? JsonObject).text("text") }.joinToString("\n")
        else -> ""
    }

    /** The goal records in the loaded part of a chat, and what its cards need from what came before them. */
    fun scan(transcript: List<TranscriptItem>): GoalScan {
        var records: ArrayList<GoalRecord>? = null
        val facts = HashMap<String, GoalFacts>()
        var last: Goal? = null
        var pausedKey: String? = null
        for (item in transcript) {
            if (item is ExtensionEntry && item.customType == TYPE) {
                val saved = saved(item.ts, item.data) ?: continue
                (records ?: ArrayList<GoalRecord>().also { records = it }) += saved
                if (saved.goal != null) last = saved.goal else pausedKey = null
            } else if (item is HookMessage && item.customType == TYPE) {
                val message = message(item) ?: continue
                (records ?: ArrayList<GoalRecord>().also { records = it }) += GoalRecord.Said(item.ts, message)
                pausedKey = item.key.takeIf { message.news == GoalNews.Paused }
                val goal = last ?: continue
                // The check that found it met is not among the counted ones.
                val checks = goal.turns + if (message.news == GoalNews.Met) 1 else 0
                facts[item.key] = GoalFacts(goal.text, (item.ts - goal.since).coerceAtLeast(0), checks)
            }
        }
        return GoalScan(records.orEmpty(), facts, pausedKey)
    }

    /** Null when no goal is set, as far as [records] say. */
    fun view(records: List<GoalRecord>): GoalView? {
        val goal = (records.lastOrNull { it is GoalRecord.Saved } as? GoalRecord.Saved)?.goal ?: return null
        val start = records.indexOfLast { it is GoalRecord.Said && it.message.news == GoalNews.Set }.coerceAtLeast(0)
        val since = records.subList(start, records.size)
        val check = since.indexOfLast { it is GoalRecord.Said && (it.message.news == GoalNews.Unmet || it.message.news == GoalNews.Paused) }
        val saves = if (check < 0) emptyList() else since.subList(0, check).filterIsInstance<GoalRecord.Saved>().mapNotNull { it.goal }
        // Saved when the run ended and again after its check (D4).
        val price = if (saves.size >= 2) saves[saves.size - 1].cost - saves[saves.size - 2].cost else 0.0
        val lastSaid = since.lastOrNull { it is GoalRecord.Said } as? GoalRecord.Said
        return GoalView(
            goal = goal,
            lastCheck = since.getOrNull(check) as? GoalRecord.Said,
            lastCheckCost = price.takeIf { it > 0 },
            paused = lastSaid?.message?.news == GoalNews.Paused,
        )
    }

    /** Reads the extension's line, without its colours (D3). */
    fun live(line: String?): GoalLive {
        val text = line?.trim() ?: return GoalLive()
        return GoalLive(USAGE.find(text)?.groupValues?.get(1)?.toDoubleOrNull(), text.endsWith("· checking…"))
    }

    fun phase(view: GoalView, live: GoalLive, streaming: Boolean): GoalPhase = when {
        streaming -> GoalPhase.Working
        live.checking -> GoalPhase.Checking
        view.paused -> GoalPhase.Paused
        else -> GoalPhase.Waiting
    }

    /** The arguments of `/goal` that set [text] with its limits. The number of checks travels only when it was changed. */
    fun arguments(text: String, maxCost: Double?, maxTime: Long?, maxTurns: Int = DEFAULT_CHECKS): String = buildString {
        if (maxCost != null) append("--cost ").append(plain(maxCost)).append(' ')
        if (maxTime != null) append("--time ").append(if (maxTime % HOUR == 0L) "${maxTime / HOUR}h" else "${maxTime / MINUTE}m").append(' ')
        if (maxTurns != DEFAULT_CHECKS) append("--turns ").append(maxTurns).append(' ')
        // `/goal clear` drops the goal; as a goal the word needs something after it.
        append(text.trim().let { if (it == "clear") "clear." else it })
    }

    fun plain(n: Double): String = if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()
    fun dollars(n: Double): String = "$" + if (n < 10) String.format(java.util.Locale.ROOT, "%.2f", n) else Math.round(n).toString()

    const val MINUTE = 60_000L
    const val HOUR = 3_600_000L

    private fun JsonObject?.text(key: String): String? = (this?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
}

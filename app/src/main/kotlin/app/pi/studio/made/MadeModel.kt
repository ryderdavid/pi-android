package app.pi.studio.made

import app.pi.i18n.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.Serializable

/** Something the assistant or a specialist made (openspec made-things-gallery). [rev] names its present state, [message] where it came up in the present conversation. */
@Serializable
internal data class MadeThing(
    val key: String = "", val type: String = "", val name: String = "", val title: String = "", val by: String = "",
    val made: Long = 0, val changed: Long = 0, val rev: String = "", val pinned: Boolean = false, val archived: Boolean = false, val message: String? = null,
) {
    /** The name that `pi-spaces` knows it by. */
    val space: String? get() = key.removePrefix("space:").takeIf { type == "space" }
}

internal enum class MadeSince { Any, Today, Week, Month }
internal enum class MadeSort { Changed, Made, Name }
internal enum class MadeGroup { Date, Type, Who, None }

/** How the owner looks at them. [type] and [by] null: all. */
internal data class MadeLook(
    val type: String? = null, val since: MadeSince = MadeSince.Any, val by: String? = null, val archived: Boolean = false,
    val sort: MadeSort = MadeSort.Changed, val group: MadeGroup = MadeGroup.Date,
) { val narrowed: Boolean get() = type != null || since != MadeSince.Any || by != null || archived }

internal data class MadeSection(val title: String, val items: List<MadeThing>)

/** What is shown and in which order, without drawing. */
internal object MadeRules {
    /** The things that have every word of [words] in their name or title. The Mac looks inside. */
    fun named(all: List<MadeThing>, words: String): Set<String> {
        val each = words.trim().split(Regex("\\s+"))
        return all.filter { t -> each.all { t.title.contains(it, true) || t.name.contains(it, true) } }.mapTo(HashSet()) { it.key }
    }

    val TYPES = listOf("space", "report", "card")

    fun typeName(type: String, many: Boolean) = when (type) {
        "space" -> if (many) tr("小应用", "Spaces") else tr("小应用", "Space")
        "report" -> if (many) tr("报告", "Reports") else tr("报告", "Report")
        else -> if (many) tr("卡片", "Cards") else tr("卡片", "Card")
    }

    /** Only what would find something is offered. */
    fun types(all: List<MadeThing>) = TYPES.filter { t -> all.any { it.type == t && !it.archived } }
    fun people(all: List<MadeThing>) = all.filterNot { it.archived }.groupingBy { it.by }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    fun start(since: MadeSince, now: Instant, zone: ZoneId): Instant = now.atZone(zone).toLocalDate().let { today ->
        when (since) {
            MadeSince.Any -> LocalDate.EPOCH
            MadeSince.Today -> today
            // Counted back: on a Monday or a first, "this week" would leave out yesterday.
            MadeSince.Week -> today.minusDays(6)
            MadeSince.Month -> today.minusDays(29)
        }
    }.atStartOfDay(zone).toInstant()

    /** [found]: the owner is searching, so what he sees is a list of results. */
    fun sections(all: List<MadeThing>, look: MadeLook, found: Boolean, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): List<MadeSection> {
        val from = start(look.since, now, zone).toEpochMilli()
        fun MadeThing.at() = if (look.sort == MadeSort.Made) made else changed
        val shown = all.filter { it.archived == look.archived && (look.type == null || it.type == look.type) && (look.by == null || it.by == look.by) && (look.since == MadeSince.Any || it.at() >= from) }
            .let { list -> if (look.sort == MadeSort.Name) list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }) else list.sortedByDescending { it.at() } }
        if (shown.isEmpty()) return emptyList()
        if (found) return listOf(MadeSection(if (shown.size == 1) tr("1 个结果", "1 result") else tr("${shown.size} 个结果", "${shown.size} results"), shown))
        if (look.narrowed) return listOf(MadeSection(heading(shown.size, look), shown))
        val pinned = shown.filter { it.pinned }; val rest = shown.filterNot { it.pinned }
        return listOfNotNull(MadeSection(tr("置顶", "Pinned"), pinned).takeIf { pinned.isNotEmpty() }) + when {
            rest.isEmpty() -> emptyList()
            // Dates say nothing in an alphabetical list.
            look.group == MadeGroup.None || (look.group == MadeGroup.Date && look.sort == MadeSort.Name) -> listOf(MadeSection(order(look.sort), rest))
            look.group == MadeGroup.Type -> TYPES.mapNotNull { t -> rest.filter { it.type == t }.takeIf { it.isNotEmpty() }?.let { MadeSection(typeName(t, true), it) } }
            look.group == MadeGroup.Who -> people(rest).map { who -> MadeSection(who, rest.filter { it.by == who }) }
            else -> rest.groupBy { day(it.at(), now, zone) }.map { (title, items) -> MadeSection(title, items) }
        }
    }

    private fun order(sort: MadeSort) = when (sort) {
        MadeSort.Changed -> tr("最近改动在前", "Last changed first")
        MadeSort.Made -> tr("最新制作在前", "Newest first")
        MadeSort.Name -> tr("按名称", "By name")
    }
    private fun heading(n: Int, look: MadeLook): String {
        val what = when { look.archived -> tr("已归档", "archived"); look.type != null -> typeName(look.type, n != 1).lowercase(); else -> if (n == 1) tr("项", "thing") else tr("项", "things") }
        val time = when (look.since) { MadeSince.Any -> ""; MadeSince.Today -> tr("今天", " today"); MadeSince.Week -> tr("近 7 天", " in the past 7 days"); MadeSince.Month -> tr("近 30 天", " in the past 30 days") }
        val who = look.by?.let { tr("，$it", " by $it") }.orEmpty()
        return tr("$time$n 个$what$who，${order(look.sort)}", "$n $what$time$who, ${order(look.sort).replaceFirstChar { it.lowercase() }}")
    }
    /** Today, Yesterday, Past 7 days, Earlier in December, November, November 2025. */
    fun day(at: Long, now: Instant, zone: ZoneId): String {
        val that = Instant.ofEpochMilli(at).atZone(zone).toLocalDate(); val today = now.atZone(zone).toLocalDate()
        fun month(d: LocalDate) = d.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
        return when {
            that >= today -> tr("今天", "Today")
            that == today.minusDays(1) -> tr("昨天", "Yesterday")
            that >= today.minusDays(6) -> tr("近 7 天", "Past 7 days")
            that.year == today.year && that.month == today.month -> tr("本月早些时候", "Earlier in ${month(that)}")
            that.year == today.year -> month(that)
            else -> "${month(that)} ${that.year}"
        }
    }
    /** "today", "Friday", "December 3" after the word changed. */
    fun changed(at: Long, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        val that = Instant.ofEpochMilli(at).atZone(zone).toLocalDate(); val days = now.atZone(zone).toLocalDate().toEpochDay() - that.toEpochDay()
        val locale = Locale.getDefault()
        return when {
            days <= 0 -> tr("今天", "today")
            days == 1L -> tr("昨天", "yesterday")
            days < 7 -> that.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            else -> java.time.format.DateTimeFormatter.ofPattern(tr("M月d日", "MMMM d"), locale).format(that)
        }
    }
}

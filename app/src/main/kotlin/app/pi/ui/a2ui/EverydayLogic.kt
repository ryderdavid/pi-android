package app.pi.ui.a2ui

import app.pi.ui.map.MapPlace
import app.pi.ui.map.PiMapMath
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** What the everyday cards work out for themselves, so that an old card stays true (openspec agent-everyday-cards D9). */
internal object EverydayLogic {
    const val MAX_PLACES = 30

    fun double(o: JsonObject, key: String): Double? = (o[key] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }?.takeIf { it.isFinite() }
    fun strings(o: JsonObject, key: String): List<String> = (o[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }.orEmpty()

    /** Numbered in the order given. A position that cannot be real is dropped, the place is not. */
    fun places(items: List<JsonObject>): List<MapPlace> = items.filter { !it.str("name").isNullOrBlank() }.take(MAX_PLACES).mapIndexed { i, o ->
        val lat = double(o, "lat"); val lng = double(o, "lng") ?: double(o, "lon")
        val real = PiMapMath.valid(lat, lng)
        MapPlace(
            id = o.str("id") ?: "${i + 1}", number = i + 1, name = o.str("name")!!.trim(), lat = lat.takeIf { real }, lng = lng.takeIf { real },
            hours = o.str("hours"), caution = o.bool("caution") == true, detail = o.str("detail"), source = o.str("source"), address = o.str("address"), tags = strings(o, "tags"),
        )
    }

    // ------------------------------------------------------------------ clocks and days

    /** Minutes after midnight, from "16:30", "9" or "4:30 PM". */
    fun minutes(s: String?): Int? {
        val m = Regex("""\s*(\d{1,2})(?::(\d{2}))?\s*([AaPp])?\.?[Mm]?\.?\s*""").matchEntire(s ?: return null) ?: return null
        var h = m.groupValues[1].toInt(); val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        when (m.groupValues[3].lowercase()) { "p" -> if (h < 12) h += 12; "a" -> if (h == 12) h = 0 }
        return (h * 60 + min).takeIf { it in 0..1440 && min < 60 }
    }

    fun clock(minutes: Int, is24: Boolean): String {
        val h = minutes / 60 % 24; val m = minutes % 60
        return when {
            is24 -> "%02d:%02d".format(Locale.ROOT, h, m)
            else -> (if (h % 12 == 0) 12 else h % 12).toString() + (if (m == 0) "" else ":%02d".format(Locale.ROOT, m)) + if (h < 12) " AM" else " PM"
        }
    }

    fun date(s: String?): LocalDate? = s?.trim()?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun dateTime(s: String?): LocalDateTime? = date(s)?.let { d -> LocalDateTime.of(d, s!!.substringAfter('T', "").take(5).let { t -> runCatching { LocalTime.parse(t) }.getOrNull() } ?: LocalTime.MAX) }
    fun hasTime(s: String?) = s != null && 'T' in s
    fun format(d: LocalDate, pattern: String): String = d.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

    /** Whole days until [due]; null once it has passed. */
    fun daysLeft(due: LocalDateTime, now: LocalDateTime): Int? = if (due.isBefore(now)) null else ChronoUnit.DAYS.between(now.toLocalDate(), due.toLocalDate()).toInt()
    fun daysSince(since: LocalDate, today: LocalDate): Int = ChronoUnit.DAYS.between(since, today).toInt().coerceAtLeast(0)

    /** The day a trip opens on: today during it, otherwise its first day, or its last once it is over. */
    fun openOn(days: List<LocalDate>, today: LocalDate): Int = days.indexOf(today).takeIf { it >= 0 } ?: if (days.isNotEmpty() && today.isAfter(days.last())) days.lastIndex else 0

    // ------------------------------------------------------------------ mail that needs him

    const val MAX_MAILS = 8
    data class Mail(
        val id: String, val ask: String, val from: String?, val due: LocalDate?, val quote: String?, val quoteBy: String?, val url: String?,
        val options: List<Step>,
    )
    /** A next step the agent wrote: [text] is a message he can change first, [url] a page to open. The app adds none and knows no kinds. */
    data class Step(val label: String, val text: String?, val url: String?)
    const val MAX_STEPS = 5
    /** A bare word is a step as well. Two with one label could not be told apart in the answer. */
    fun steps(o: JsonObject, key: String = "options"): List<Step> = steps(o[key] as? JsonArray)
    fun steps(a: List<JsonElement>?): List<Step> = a.orEmpty().mapNotNull { e ->
        when (e) {
            is JsonPrimitive -> e.contentOrNull?.trim()?.ifEmpty { null }?.let { Step(it, null, null) }
            is JsonObject -> e.str("label")?.trim()?.ifEmpty { null }?.let { Step(it, e.str("text")?.trim()?.ifEmpty { null }, e.str("url")?.takeIf { u -> u.startsWith("https://") }) }
            else -> null
        }
    }.distinctBy { it.label }.take(MAX_STEPS)
    /** Only what says what to do is shown. Two mails with one name could not be answered apart, so the later one is dropped. */
    fun mails(items: List<JsonObject>): List<Mail> = items.filter { !it.str("ask").isNullOrBlank() }.take(MAX_MAILS).mapIndexed { i, o ->
        fun link(key: String) = o.str(key)?.takeIf { it.startsWith("https://") }
        Mail(o.str("id") ?: "${i + 1}", o.str("ask")!!.trim(), o.str("from"), date(o.str("due")), o.str("quote")?.trim()?.trim('"', '“', '”'), o.str("quoteBy"),
            link("url"), steps(o))
    }.distinctBy { it.id }

    /** The one that is open: what he picked, or else the first he has not decided. Empty: he closed it. */
    fun openMail(mails: List<Mail>, decided: Set<String>, picked: String?): String? =
        (picked ?: mails.firstOrNull { it.id !in decided }?.id)?.takeIf { it.isNotEmpty() && it !in decided }

    enum class Due { None, Passed, Today, Tomorrow, Week, Later }
    fun due(day: LocalDate?, today: LocalDate): Due = when (day?.let { ChronoUnit.DAYS.between(today, it) }) {
        null -> Due.None; in Long.MIN_VALUE..-1L -> Due.Passed; 0L -> Due.Today; 1L -> Due.Tomorrow; in 2L..6L -> Due.Week; else -> Due.Later
    }

    // ------------------------------------------------------------------ a day out

    data class Stop(val id: String, val name: String, val note: String?, val open: Int?, val close: Int?, val from: Int?, val to: Int?, val place: MapPlace) {
        /** The visit does not fit into the opening hours. */
        val clash: Boolean get() = (from != null && open != null && from < open) || (close != null && ((to ?: from) ?: 0) > close)
    }

    fun stops(items: List<JsonObject>): List<Stop> = places(items).zip(items.filter { !it.str("name").isNullOrBlank() }).map { (p, o) ->
        Stop(p.id, p.name, o.str("note"), minutes(o.str("open")), minutes(o.str("close")), minutes(o.str("from")), minutes(o.str("to")), p)
    }

    /** The hours the bars run over: whole hours, one before the first visit and one after the last. */
    fun span(stops: List<Stop>): IntRange {
        val visits = stops.flatMap { listOfNotNull(it.from, it.to) }.ifEmpty { stops.flatMap { listOfNotNull(it.open, it.close) } }
        val lo = (((visits.minOrNull() ?: (10 * 60)) - 60).coerceAtLeast(0)) / 60 * 60
        val hi = ((visits.maxOrNull() ?: (16 * 60)) + 60 + 59) / 60 * 60
        return lo..maxOf(hi, lo + 240).coerceAtMost(1440)
    }

    // ------------------------------------------------------------------ money

    /** Added in cents: 0.1 + 0.2 has to be 0.30. */
    fun total(amounts: List<Double>): Double = amounts.sumOf { (it * 100).roundToLong() } / 100.0

    fun money(value: Double, unit: String?): String {
        val n = "%,.2f".format(Locale.getDefault(), abs(value))
        val sign = if (value < 0) "−" else ""
        val u = unit?.trim().orEmpty()
        return when {
            u.isEmpty() -> sign + n
            u.length == 1 && Character.getType(u[0]) == Character.CURRENCY_SYMBOL.toInt() -> sign + u + n
            else -> "$sign$n $u"
        }
    }

    /** A price without needless cents: $95, $95.50. */
    fun price(value: Double, unit: String?): String = if (value % 1.0 == 0.0) money(value, unit).replace(Regex("""[.,]00(?=\D*$)"""), "") else money(value, unit)

    /** Where [value] lies between [low] and [high], with a little room at both ends. */
    fun along(value: Double, low: Double, high: Double): Float = if (high <= low) 0.5f else (0.08 + 0.84 * ((value - low) / (high - low))).coerceIn(0.03, 0.97).toFloat()
}

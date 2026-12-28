package app.pi.ui.a2ui

import app.pi.i18n.tr
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Times on the assistant's cards. pi-elements writes the other words of the same card with a 12-hour clock, so these
 * have one too, whatever the phone's own clock looks like.
 */
internal object ElementTime {
    /** [day]: a date alone, which is a whole day. */
    data class At(val time: ZonedDateTime, val day: Boolean)

    fun zone(name: String?): ZoneId = name?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

    fun read(text: String?, zone: ZoneId): At? = text?.let { t ->
        runCatching {
            when {
                'T' !in t -> At(LocalDate.parse(t).atStartOfDay(zone), true)
                t.endsWith("Z") || Regex(".*[+-]\\d{2}:\\d{2}").matches(t.substringAfter('T')) -> At(OffsetDateTime.parse(t).atZoneSameInstant(zone), false)
                else -> At(LocalDateTime.parse(t).atZone(zone), false)
            }
        }.getOrNull()
    }

    private fun form(at: ZonedDateTime, pattern: String) = at.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    fun clock(at: ZonedDateTime): String = form(at, "h:mm a").replace('\u202f', ' ')
    fun hour(h: Int): String { val n = h % 24; return "${if (n % 12 == 0) 12 else n % 12} ${if (n < 12) "AM" else "PM"}" }

    fun words(show: String?, at: At, to: At?, now: Instant): String = when (show) {
        "clock" -> if (at.day) tr("全天", "All day") else clock(at.time)
        "weekday" -> form(at.time, "EEEE")
        "date" -> form(at.time, tr("M月d日", "MMM d"))
        "span" -> span(at, to)
        else -> until(at, to, now)
    }

    private fun span(at: At, to: At?): String = when {
        at.day -> if (to != null && to.time.toLocalDate() != at.time.toLocalDate()) "${words("date", at, null, Instant.EPOCH)} – ${words("date", to, null, Instant.EPOCH)}" else tr("全天", "All day")
        to == null -> clock(at.time)
        else -> tr("${clock(at.time)}至${clock(to.time)}", "${clock(at.time)} to ${clock(to.time)}")
    }

    /** How long until then. It is worked out again each minute, so an old card says that it is over. */
    fun until(at: At, to: At?, now: Instant): String {
        val here = now.atZone(at.time.zone)
        if (at.day) {
            val days = ChronoUnit.DAYS.between(here.toLocalDate(), at.time.toLocalDate())
            val last = (to ?: at).time.toLocalDate()
            return when { days > 1 -> tr("还有 $days 天", "in $days days"); days == 1L -> tr("明天", "tomorrow"); !here.toLocalDate().isAfter(last) -> tr("今天", "today"); else -> tr("已过去", "over") }
        }
        val left = ChronoUnit.SECONDS.between(now, at.time.toInstant()).let { if (it > 0) (it + 59) / 60 else 0 }
        return when {
            left <= 0 -> if (now.isBefore((to ?: At(at.time.plusMinutes(1), false)).time.toInstant())) tr("现在", "now") else tr("已过去", "over")
            left < 60 -> tr("还有 $left 分钟", "in $left min")
            left < 24 * 60 -> { val h = left / 60; val m = left % 60; if (m == 0L) tr("还有 $h 小时", "in $h h") else tr("还有 $h 小时 $m 分钟", "in $h h $m min") }
            else -> { val d = ChronoUnit.DAYS.between(here.toLocalDate(), at.time.toLocalDate()); if (d == 1L) tr("明天", "tomorrow") else tr("还有 $d 天", "in $d days") }
        }
    }

    /** [at] in hours after the midnight that [day] began with. */
    fun hours(at: ZonedDateTime, day: LocalDate): Float {
        val days = ChronoUnit.DAYS.between(day, at.toLocalDate())
        return (days.coerceIn(-9, 9) * 24 + at.hour + at.minute / 60.0).toFloat()
    }
}

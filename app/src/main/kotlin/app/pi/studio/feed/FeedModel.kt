package app.pi.studio.feed

import app.pi.i18n.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.Serializable

/** What the assistant's process answers to every call of the feed (openspec add-feed D2; `page.ts` of pi-feed). */
@Serializable
internal data class FeedState(
    val items: List<FeedItem> = emptyList(), val brief: String = "", val on: Boolean = true, val confirmed: Boolean = false,
    val interests: List<FeedInterest> = emptyList(), val reads: FeedReads = FeedReads(), val filled: String? = null,
    val error: String? = null, val working: String? = null, val next: String? = null,
)

@Serializable
internal data class FeedItem(
    val id: String, val kind: String = "", val title: String = "", val body: String = "", val why: String? = null, val url: String? = null,
    val state: String = "open", val added: String = "", val key: String? = null, val picture: String? = null, val interest: String? = null,
) {
    val news get() = kind == "read"
    val saved get() = state == "saved"
    val doing get() = state == "doing"
    val at: Long get() = FeedRules.millis(added)
    /** Only plain web addresses are opened or loaded. */
    val link get() = url?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    val image get() = picture?.takeIf { it.startsWith("https://") }
    val site get() = link?.substringAfter("://")?.substringBefore('/')?.substringBefore(':')?.removePrefix("www.")
    /** The coding chat whose release checklist this is. */
    val session get() = key?.takeIf { it.startsWith("signoff:") }?.removePrefix("signoff:")
}

@Serializable
internal data class FeedInterest(val id: String, val name: String = "", val from: String = "", val on: Boolean = false)

@Serializable
internal data class FeedReads(val projects: Boolean = true, val notes: Boolean = true, val calendar: Boolean = true)

internal enum class FeedFilter {
    All, ForYou, News, Saved;

    val label get() = when (this) {
        All -> tr("全部", "All")
        ForYou -> tr("与你有关", "For you")
        News -> tr("新闻", "News")
        Saved -> tr("已保存", "Saved")
    }
    fun takes(item: FeedItem) = when (this) {
        All -> true
        ForYou -> !item.news
        News -> item.news
        Saved -> item.saved
    }
}

internal object FeedRules {
    fun millis(iso: String?): Long = iso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L

    /** Something came after what he saw last. What he already deals with is not new. */
    fun fresh(state: FeedState?, seen: Long): Boolean = state?.items.orEmpty().any { it.at > seen && it.state == "open" }

    fun ago(at: Long, now: Long): String {
        val minutes = ((now - at) / 60_000).coerceAtLeast(0)
        return when {
            minutes < 1 -> tr("刚刚", "now")
            minutes < 60 -> tr("$minutes 分钟", "$minutes min")
            minutes < 24 * 60 -> tr("${minutes / 60} 小时", "${minutes / 60} h")
            else -> tr("${minutes / 1440} 天", "${minutes / 1440} d")
        }
    }
    /** When the next fill is due: a time today or tomorrow. */
    fun clock(iso: String?, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): String? {
        val at = millis(iso).takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: return null
        val time = at.format(DateTimeFormatter.ofPattern("H:mm", Locale.ROOT))
        return if (at.toLocalDate() == today) time else tr("明天 $time", "tomorrow at $time")
    }

    /** The message that starts an idea. It asks for a beginning and permits nothing else. */
    fun start(item: FeedItem) = tr("请开始做信息流里的这个想法：", "Please start on this idea from my feed: ") + item.title + "\n\n" + item.body +
        "\n\n" + tr("（信息流条目 ${item.id}，完成后请把它标记为完成。）", "(Feed item ${item.id}. Settle it as done when it is finished.)")
    /** What Discuss puts into the message box, behind what is there already. */
    fun discuss(item: FeedItem, draft: String): String {
        val about = tr("关于信息流里的「${item.title}」", "About “${item.title}” from my feed") + (item.link?.let { " ($it)" } ?: "") + tr("：", ": ")
        return if (draft.isBlank()) about else draft.trimEnd() + "\n\n" + about
    }

    fun with(state: FeedState, id: String, to: String) = state.copy(
        items = if (to == "dismissed" || to == "done") state.items.filterNot { it.id == id } else state.items.map { if (it.id == id) it.copy(state = to) else it },
    )
}

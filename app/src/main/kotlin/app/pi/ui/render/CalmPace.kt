package app.pi.ui.render

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * How far a reply is shown while it is written (openspec calm-streaming-text, D1).
 *
 * What arrives waits here and comes out at a steady pace: [TOP] letters a second at most, given up gradually once
 * the text is [EASY_BEHIND] to [FAR_BEHIND] seconds behind. Offsets are places in the message's source. No Android here.
 */
internal class CalmPace(text: String = "", shown: Int = 0) {
    var text: String = text; private set
    var writing: Boolean = true; private set
    /** The visible edge: what is before it has begun to appear. */
    val front: Int get() = floor(at + 1e-6).toInt()
    /** What the renderer lays out: whole words, a little past [front], so that a word never moves to the next line halfway. */
    var laidOut: Int = shown; private set
    /** Milliseconds between two layouts. The renderer raises it when a long reply costs more. */
    @Volatile var layoutEveryMs: Long = MIN_LAYOUT_MS

    var speed: Double = 0.0; private set
    var nowMs: Double = 0.0; private set
    private var at: Double = shown.toDouble()
    private var rate: Double = 0.0
    private var counted: Int = shown
    private var lastArrival: Double = 0.0
    private var lastLayout: Double = -1e9

    private class Mark(val to: Int, val ms: Double)
    /** When text arrived, and when it became visible; the first entries are dropped when nothing needs them. */
    private val arrivals = ArrayDeque<Mark>()
    private val births = ArrayDeque<Mark>()
    private var litTo: Int = shown

    /** What nobody reads, passed over at once: a card's source, a link's address. */
    private class Pass(val hold: Int, val from: Int, val to: Int)
    private class Fence(val from: Int, var to: Int, val card: Boolean)
    private val links = ArrayList<Pass>()
    private val fences = ArrayList<Fence>()
    private var lineFrom = 0
    private var linkFrom = 0
    private var openMark: String? = null

    init { scan() }

    val behindMs: Double get() = if (front >= text.length) 0.0 else max(0.0, nowMs - arrivedAt(front))
    val finished: Boolean get() = !writing && front >= text.length && litTo >= text.length
    val needsFrames: Boolean get() = !finished && (front < text.length || litTo < front || laidOut < text.length || counted < text.length || !writing)

    fun offer(next: String, writing: Boolean) {
        this.writing = writing
        if (next == text) return
        // The finished message may lack the blank end of what was written.
        val kept = text.trimEnd()
        val grows = next.startsWith(text) || (next.length < text.length && next == kept)
        text = next
        if (grows && at > next.length) { at = next.length.toDouble() }
        if (grows) { laidOut = min(laidOut, next.length); litTo = min(litTo, next.length); counted = min(counted, next.length) }
        if (!grows) { // Rewritten: show it as it is.
            links.clear(); fences.clear(); lineFrom = 0; linkFrom = 0; openMark = null
            scan(); showAll()
        } else scan()
    }

    fun showAll() {
        at = text.length.toDouble(); laidOut = text.length; litTo = text.length; counted = text.length
        arrivals.clear(); births.clear()
    }

    fun step(now: Double) {
        val passed = if (nowMs == 0.0) FRAME_MS else max(0.0, now - nowMs)
        nowMs = now
        // The app was away, or the chat caught up with a long reply at once: what came meanwhile is not news.
        if ((passed > AWAY_MS && text.length - front > TOP) || text.length - front > REST && !cardAhead()) { showAll(); return }
        val s = max(passed, 1.0) / 1000.0
        val move = min(passed, MAX_STEP_MS) / 1000.0
        val got = text.length
        val fresh = got - counted
        if (fresh > 0) { arrivals.addLast(Mark(got, now)); lastArrival = now; counted = got }
        rate += (fresh / s - rate) * (1 - exp(-s / 0.8))

        val back = (got - at).coerceAtLeast(0.0)
        val behind = behindMs / 1000.0
        val x = ((behind - EASY_BEHIND) / (FAR_BEHIND - EASY_BEHIND)).coerceIn(0.0, 1.0)
        val give = x * x * (3 - 2 * x)
        val steady = rate + (back - rate * BUFFER) / 0.35
        val keepUp = max(rate + (back - rate * 0.9) / 0.8, if (writing) 0.0 else back / 0.7)
        var want = min(steady, TOP) + max(0.0, keepUp - TOP) * give
        if (!writing) want = max(want, max(speed, END_SPEED))
        if (back > 0) want = max(want, LEAST) else want = 0.0
        speed += (want - speed) * (1 - exp(-move / 0.3))

        val limit = wordsUpTo(got)
        if (at < limit) at = min(limit.toDouble(), at + speed * move)
        passOver()
        births.lastOrNull().let { if (it == null || it.to < front) births.addLast(Mark(front, now)) }
        while (births.isNotEmpty() && now - births.first().ms >= FADE_MS) litTo = max(litTo, births.removeFirst().to)
        while (arrivals.size > 1 && arrivals.first().to <= front) arrivals.removeFirst()

        val ahead = wordEnd(min(limit, front + (speed * (layoutEveryMs + 80) / 1000.0).toInt()), limit)
        if (ahead > laidOut && (now - lastLayout >= layoutEveryMs || front > laidOut)) { laidOut = ahead; lastLayout = now }
    }

    /** 0 to 1 for the letter at [offset]. */
    fun alphaAt(offset: Int): Float {
        if (offset < litTo) return 1f
        if (offset >= front) return 0f
        val mark = births.firstOrNull { it.to > offset } ?: return 1f
        return ((nowMs - mark.ms + FRAME_MS) / FADE_MS).coerceIn(0.0, 1.0).toFloat()
    }

    /** A card's source is long and passed over anyway. */
    private fun cardAhead() = fences.any { it.card && it.to > front }

    /** Everything before it is fully there. */
    val lit: Int get() = litTo

    fun inCode(offset: Int): Boolean = fences.any { !it.card && offset > it.from && offset <= it.to }

    private fun arrivedAt(offset: Int): Double = arrivals.firstOrNull { it.to > offset }?.ms ?: nowMs

    private fun passOver() {
        val edge = front
        fences.firstOrNull { it.card && edge >= it.from && edge < it.to }?.let { at = it.to.toDouble() }
        links.firstOrNull { edge >= it.from && edge < it.to }?.let { at = it.to.toDouble() }
        while (links.isNotEmpty() && links.first().to <= min(front, laidOut)) links.removeAt(0)
    }

    /** The last place up to [got] where a word ends. After a pause, or when it is finished, all of it. */
    private fun wordsUpTo(got: Int): Int {
        if (!writing || nowMs - lastArrival >= PAUSE_MS) return whole(got)
        var i = got
        while (i > front && !breaksAt(i)) i--
        return i
    }

    private fun wordEnd(from: Int, limit: Int): Int {
        var i = max(from, 0)
        if (i == 0) return 0
        while (i < limit && !breaksAt(i)) i++
        links.firstOrNull { i > it.hold && i < it.to }?.let { i = min(it.to, limit) }
        fences.firstOrNull { it.card && i > it.from && i < it.to }?.let { i = min(it.to, limit) }
        return whole(i)
    }

    private fun breaksAt(i: Int): Boolean {
        if (i <= 0 || i >= text.length) return i <= 0 || text[i - 1].isWhitespace()
        val before = text[i - 1]; val after = text[i]
        if (before.isWhitespace()) return true
        // Chinese, Japanese and Korean have no spaces; any place between two characters will do.
        return (before.code in WIDE || after.code in WIDE) && whole(i) == i
    }

    /** Never between the halves of an emoji. */
    private fun whole(i: Int): Int {
        var k = i
        while (k in 1 until text.length && (text[k].isLowSurrogate() || text[k].code in JOINS || text[k - 1].code == 0x200D)) k--
        return max(k, front)
    }

    private fun scan() {
        // Lines, for the fences.
        while (true) {
            val end = text.indexOf('\n', lineFrom)
            val line = text.substring(lineFrom, if (end < 0) text.length else end)
            val body = line.trimStart()
            val open = openMark
            if (open != null) {
                fences.last().to = if (end < 0) text.length else end + 1
                if (end >= 0 && body.trimEnd().let { it.length >= open.length && it.all { c -> c == open[0] } }) openMark = null
            } else if (line.length - body.length <= 3 && (body.startsWith("```") || body.startsWith("~~~"))) {
                // Its kind is known when the line is complete.
                if (end >= 0) {
                    val mark = body.takeWhile { it == body[0] }
                    openMark = mark
                    fences += Fence(lineFrom, end + 1, body.drop(mark.length).trim().substringBefore(' ').lowercase() in CARDS)
                }
            }
            if (end < 0) break
            lineFrom = end + 1
        }
        // Links, once the address is complete.
        while (true) {
            val mid = text.indexOf("](", linkFrom)
            if (mid < 0) { linkFrom = max(linkFrom, text.length - 1); break }
            val end = (mid until text.length).firstOrNull { text[it] == ')' || text[it] == '\n' } ?: break
            linkFrom = end + 1
            if (text[end] == ')') links += Pass(max(0, text.lastIndexOf('[', mid)), mid, end + 1)
        }
    }

    companion object {
        const val TOP = 200.0
        const val FADE_MS = 220.0
        const val MIN_LAYOUT_MS = 33L
        private const val BUFFER = 0.24
        private const val EASY_BEHIND = 0.45
        private const val FAR_BEHIND = 1.0
        private const val END_SPEED = 90.0
        private const val LEAST = 14.0
        private const val PAUSE_MS = 250.0
        private const val FRAME_MS = 8.0
        private const val MAX_STEP_MS = 50.0
        private const val AWAY_MS = 1000.0
        private const val REST = 2500
        private val CARDS = setOf("pi-ui", "a2ui", "mermaid", "page")
        private val WIDE = 0x2E80..0x9FFF
        private val JOINS = setOf(0x200D, 0xFE0F, 0x20E3)
    }
}

/** Bold or code that has begun and not ended yet, ended here: the marks themselves are never seen. */
internal fun closeOpenMarks(text: String): String {
    val from = text.lastIndexOf('\n') + 1
    var bold = false; var code = false; var i = from; var opened = -1
    while (i < text.length) {
        when {
            text[i] == '\\' -> i++
            text[i] == '`' -> { code = !code; if (code) opened = i }
            !code && text.startsWith("**", i) -> { bold = !bold; if (bold) opened = i; i++ }
        }
        i++
    }
    if (!bold && !code) return text
    val body = text.trimEnd()
    if (code) return if (opened >= body.length - 1) text else "$body`" + if (bold) "**" else ""
    return if (opened >= body.length - 2) text else "$body**"
}

/** For each shown letter, its place in [source]. Marks in between are stepped over. Never decreases. */
internal fun placesInSource(shown: CharSequence, source: String): IntArray {
    val out = IntArray(shown.length)
    var at = 0
    for (i in shown.indices) {
        val end = min(source.length, at + 400)
        var k = at
        while (k < end && source[k] != shown[i]) k++
        if (k < end) { out[i] = k; at = k + 1 } else out[i] = min(at, max(0, source.length - 1))
    }
    return out
}

package app.pi.ui.a2ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What the strip has to say about drawing a graphic again. */
internal enum class Redraw { None, Offered, Stopped, Busy, /** The new one is here, but not to be seen yet. */ Arriving, Failed, Done }

/**
 * All versions of one graphic (openspec redraw-with-note). The answer has the first; the Mac keeps the others and draws new ones
 * with his note. [root]: the key of the first. Main thread only.
 */
@Stable
internal class GraphicHistory(val root: String, first: String, private val scope: CoroutineScope, private val every: Long = ASK_MS, private val call: suspend (String, JsonObject) -> A2uiSessionStore.CallOutcome) {
    /** [html]: null until it has been fetched. [words]: the note that led to it. */
    class Version(val key: String, val words: String, val html: String?)

    var versions by mutableStateOf(listOf(Version(root, "", first))); private set
    /** Which one he sees, from 0. */
    var at by mutableIntStateOf(0); private set
    val shown: Version get() = versions[at]
    val behind: Boolean get() = at < versions.lastIndex
    var redraw by mutableStateOf(Redraw.None); private set
    /** The Mac can draw it again. */
    var known by mutableStateOf(false); private set
    /** The one that has just come is uncovered from the top, once. */
    var fresh: String? = null; private set
    /** The last one he saw, until the next one can be seen in its place. */
    var still: ImageBitmap? = null; private set

    private var words = ""
    private var from = root
    private var loading = false
    private var watch: Job? = null
    /** Counts what he asked for, so that a late answer to something earlier is passed over. */
    private var turn = 0

    suspend fun load() {
        if (known || loading) return
        loading = true
        val out = try { ask("graphicVersions") } finally { loading = false }
        // A Mac from before this, or none at all: there is nothing to offer.
        if (out == null || redraw == Redraw.Busy) return
        known = true
        if (!take(out)) { known = false; return }
        at = versions.lastIndex
        if (out.str("state") == "busy") { redraw = Redraw.Busy; follow() }
    }

    fun see(index: Int, still: ImageBitmap?) {
        if (index !in versions.indices || index == at) return
        this.still = still
        fresh = null
        at = index
        if (redraw != Redraw.Busy) redraw = Redraw.None
    }
    fun uncovered() { fresh = null }
    /** What he sees is drawn. */
    fun arrived() { if (redraw == Redraw.Arriving) redraw = Redraw.Done }

    /** He has said what he does not like about the one he sees. */
    fun offer(said: String) { if (!known || said.isBlank() || redraw == Redraw.Busy) return; words = said; from = shown.key; redraw = Redraw.Offered }
    fun settle() { if (redraw != Redraw.Busy) redraw = Redraw.None }

    /** Draws it again with [said], or with the note that was offered. */
    fun again(said: String? = null) {
        if (!known || redraw == Redraw.Busy) return
        if (said != null) { words = said.trim(); from = shown.key }
        if (words.isEmpty()) return
        redraw = Redraw.Busy
        val mine = ++turn
        watch?.cancel()
        scope.launch {
            val out = ask("graphicRedraw", "from" to JsonPrimitive(from), "words" to JsonPrimitive(words.take(GraphicVerdicts.WORDS)))
            if (mine != turn) return@launch
            if (out == null) redraw = Redraw.Failed else follow()
        }
    }

    fun stop() {
        turn++
        watch?.cancel()
        redraw = if (words.isEmpty()) Redraw.None else Redraw.Stopped
        scope.launch { ask("graphicRedraw", "stop" to JsonPrimitive(true)) }
    }

    /** Asks until it is done. Without a connection it goes on asking: the Mac draws meanwhile. */
    private fun follow() {
        val mine = turn
        val before = versions.size
        watch?.cancel()
        watch = scope.launch {
            var silent = 0
            while (true) {
                delay(every)
                val out = ask("graphicVersions")
                if (mine != turn) return@launch
                if (out == null) { if (++silent > SILENT) { redraw = Redraw.Failed; return@launch }; continue }
                silent = 0
                if (out.str("state") == "busy") continue
                val got = take(out)
                if (mine != turn) return@launch
                // Nothing new: it failed, or its chat ended on the Mac meanwhile.
                if (!got || versions.size <= before) { redraw = if (words.isEmpty()) Redraw.None else Redraw.Failed; return@launch }
                still = onLeave()
                fresh = versions.last().key
                at = versions.lastIndex
                redraw = Redraw.Arriving
                return@launch
            }
        }
    }
    /** A picture of what he sees now. Set by who shows it. */
    var onLeave: () -> ImageBitmap? = { null }

    /** Takes over the list, with the text of each version that is not here yet. False: one did not come, and nothing has changed. */
    private suspend fun take(out: JsonObject): Boolean {
        val have = versions.associateBy { it.key }
        val list = (out["versions"] as? JsonArray).orEmpty().mapNotNull { v -> (v as? JsonObject)?.let { o -> o.str("key")?.let { it to o.str("words").orEmpty() } } }.filter { it.first != root }
        val next = list.map { (key, said) -> Version(key, said, have[key]?.html ?: page(key) ?: return false) }
        versions = versions.take(1) + next
        if (at > versions.lastIndex) at = versions.lastIndex
        return true
    }
    private suspend fun page(key: String): String? = ((call("graphicPage", JsonObject(mapOf("key" to JsonPrimitive(key)))) as? A2uiSessionStore.CallOutcome.Value)?.value as? JsonObject).str("html")
    private suspend fun ask(name: String, vararg more: Pair<String, JsonPrimitive>): JsonObject? =
        (call(name, JsonObject(mapOf("key" to JsonPrimitive(root)) + more)) as? A2uiSessionStore.CallOutcome.Value)?.value as? JsonObject

    private companion object {
        const val ASK_MS = 2000L
        /** Without any answer for about three minutes it counts as failed. */
        const val SILENT = 90
    }
}

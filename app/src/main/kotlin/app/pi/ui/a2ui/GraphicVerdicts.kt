package app.pi.ui.a2ui

import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What the owner said about one graphic. */
@Stable
internal class GraphicMark {
    /** True: he likes it. Null: he has not said. */
    var liked by mutableStateOf<Boolean?>(null); internal set
    var words by mutableStateOf(""); internal set
    /** The Mac keeps verdicts and has said how this one stands. Before that there are no thumbs. */
    var known by mutableStateOf(false); internal set
}

/**
 * His verdicts on the graphics of a chat (openspec graphics-library D2 to D4). They are kept on the Mac, which finds the graphic
 * by its name in the chat. Main thread only.
 */
internal class GraphicVerdicts(private var call: suspend (name: String, args: JsonObject) -> A2uiSessionStore.CallOutcome) {
    private val marks = HashMap<String, GraphicMark>()
    /** One tap after the other, so that the last one counts. */
    private val turn = Mutex()

    fun of(key: String): GraphicMark = marks.getOrPut(key) { GraphicMark() }

    /** For a screen that is tried without a Mac. */
    @VisibleForTesting fun answerForTest(call: suspend (String, JsonObject) -> A2uiSessionStore.CallOutcome) { this.call = call }

    /** [look]: how this phone draws a page, so that the next one is made for it. */
    suspend fun load(key: String, look: JsonObject?) {
        val mark = of(key)
        if (mark.known) return
        val out = call("graphicLoad", JsonObject(listOfNotNull("key" to JsonPrimitive(key), look?.let { "look" to it }).toMap()))
        // A Mac from before the library, or none at all: the thumbs stay away.
        if (out is A2uiSessionStore.CallOutcome.Value) { take(mark, out); mark.known = true }
    }

    /** Marks it at once. False: the Mac did not keep it, and the mark is as it was. [words] null: what he wrote before stays. */
    suspend fun rate(key: String, liked: Boolean?, words: String? = null): Boolean = turn.withLock {
        val mark = of(key)
        val before = mark.liked to mark.words
        mark.liked = liked
        val verdict = when (liked) { true -> "liked"; false -> "disliked"; null -> "none" }
        val out = call("graphicRate", JsonObject(listOfNotNull("key" to JsonPrimitive(key), "verdict" to JsonPrimitive(verdict), words?.let { "words" to JsonPrimitive(it.take(WORDS)) }).toMap()))
        if (out is A2uiSessionStore.CallOutcome.Value) { take(mark, out); true } else { mark.liked = before.first; mark.words = before.second; false }
    }

    private fun take(mark: GraphicMark, out: A2uiSessionStore.CallOutcome.Value) {
        mark.liked = when (out.value.str("verdict")) { "liked" -> true; "disliked" -> false; else -> null }
        mark.words = out.value.str("words").orEmpty()
    }

    companion object {
        const val WORDS = 400
        /** As graphicKey in pi-remote-daemon/src/graphics-library.ts. */
        fun key(graphic: String): String = MessageDigest.getInstance("SHA-256").digest(graphic.trim().toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    }
}

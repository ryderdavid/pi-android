package app.pi.ui.chat

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

/**
 * A finger that begins on something that takes touches itself, such as a page or a small app, moves the chat through it
 * (openspec research-pages D2). The list does not count that as being scrolled, and [TailFollow] would take the chat back to its
 * end at once.
 */
internal class HandedScroll(private val now: () -> Long = SystemClock::uptimeMillis) {
    /** The chat is being moved that way, by the finger or by what follows a flick. */
    var active by mutableStateOf(false); private set
    private var at = 0L
    private val begun = Channel<Unit>(Channel.CONFLATED)

    fun moved() {
        at = now()
        if (!active) { active = true; begun.trySend(Unit) }
    }

    /** Ends a movement by the time since its last step: a row that leaves the screen never says that the finger is up. */
    suspend fun run() {
        for (x in begun) {
            while (now() - at < REST_MS) delay(REST_MS)
            active = false
        }
    }

    private companion object { const val REST_MS = 150L }
}

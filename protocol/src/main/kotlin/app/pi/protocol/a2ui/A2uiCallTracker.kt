package app.pi.protocol.a2ui

import kotlinx.serialization.json.JsonElement

/**
 * One agent-function picker's request state (D11), as a pure state machine over a clock
 * the caller passes in. The app drives it from a coroutine; the tests drive it by hand.
 *
 * - Typing is debounced by [debounceMs]; a newer query cancels the older call.
 * - While a call is pending the picker draws the shimmer; after [slowMs] it adds a quiet
 *   "Still searching…" caption. There is no short timeout.
 * - Only a real failure shows "unavailable" with Retry: the source returned an error, the
 *   transport dropped, or [failMs] passed. Retry reruns the same query.
 * - The last results stay visible, dimmed, until new ones arrive. Nothing is invented.
 */
class A2uiCallTracker(
    private val debounceMs: Long = 250,
    private val slowMs: Long = 10_000,
    private val failMs: Long = 60_000,
    private val newId: () -> String,
) {
    sealed interface Phase {
        data object Idle : Phase
        data class Waiting(val query: String) : Phase
        data class Pending(val query: String, val callId: String, val slow: Boolean) : Phase
        data class Done(val query: String) : Phase
        data class Unavailable(val query: String, val reason: Reason) : Phase
    }

    enum class Reason { Error, Disconnected, Timeout }

    /** What the caller must do now. */
    data class Effects(val send: Send? = null, val cancel: String? = null)
    data class Send(val callId: String, val query: String)

    var phase: Phase = Phase.Idle
        private set

    /** The latest results, kept (and drawn dimmed) while a newer query is in flight. */
    var results: JsonElement? = null
        private set

    private var typedAt = 0L
    private var sentAt = 0L

    /** The owner typed [query]. Cancels an in-flight call for an older query. */
    fun type(query: String, now: Long): Effects {
        val cancel = (phase as? Phase.Pending)?.callId
        typedAt = now
        phase = if (query.isBlank()) Phase.Idle else Phase.Waiting(query)
        return Effects(cancel = cancel)
    }

    /** Called on every tick; sends the call once the debounce has passed, and times out. */
    fun tick(now: Long): Effects {
        when (val p = phase) {
            is Phase.Waiting -> if (now - typedAt >= debounceMs) return send(p.query, now)
            is Phase.Pending -> {
                if (now - sentAt >= failMs) {
                    phase = Phase.Unavailable(p.query, Reason.Timeout)
                    return Effects(cancel = p.callId)
                }
                if (!p.slow && now - sentAt >= slowMs) phase = p.copy(slow = true)
            }
            else -> Unit
        }
        return Effects()
    }

    /** When the caller should tick next, or null when nothing is scheduled. */
    fun nextTickAt(): Long? = when (val p = phase) {
        is Phase.Waiting -> typedAt + debounceMs
        is Phase.Pending -> if (p.slow) sentAt + failMs else sentAt + slowMs
        else -> null
    }

    fun result(callId: String, value: JsonElement): Boolean {
        val p = phase as? Phase.Pending ?: return false
        if (p.callId != callId) return false
        results = value
        phase = Phase.Done(p.query)
        return true
    }

    fun error(callId: String): Boolean {
        val p = phase as? Phase.Pending ?: return false
        if (p.callId != callId) return false
        phase = Phase.Unavailable(p.query, Reason.Error)
        return true
    }

    /** The transport dropped: an in-flight call can no longer be answered. */
    fun disconnected(): Boolean {
        val p = phase as? Phase.Pending ?: return false
        phase = Phase.Unavailable(p.query, Reason.Disconnected)
        return true
    }

    /** Retry reruns the same query, at once. */
    fun retry(now: Long): Effects {
        val p = phase as? Phase.Unavailable ?: return Effects()
        return send(p.query, now)
    }

    /** True while older results are shown under a newer, unanswered query. */
    val dimmed: Boolean get() = results != null && (phase is Phase.Waiting || phase is Phase.Pending)

    private fun send(query: String, now: Long): Effects {
        val id = newId()
        sentAt = now
        phase = Phase.Pending(query, id, slow = false)
        return Effects(send = Send(id, query))
    }
}

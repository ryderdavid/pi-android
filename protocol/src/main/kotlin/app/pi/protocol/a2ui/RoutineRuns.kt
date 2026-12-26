package app.pi.protocol.a2ui

import app.pi.protocol.AssistantText
import app.pi.protocol.HookMessage
import app.pi.protocol.ThinkingBlock
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolDiff
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * Runs of `pi-routines` in a transcript (openspec draw-assistant-packages D8). A run goes from its `routine` message to
 * the next message of the owner, of an extension, or of another run. When it reported that nothing changed, the chat
 * leaves it out: the card of the routine is up to date, and the session tree still has everything.
 */
data class RoutineRuns(
    /** Keys of the rows the chat leaves out. */
    val quiet: Set<String>,
    /** How many runs reported. A card reads its routine again when this grows. */
    val finished: Int,
) {
    companion object {
        const val TYPE = "routine"
        val NONE = RoutineRuns(emptySet(), 0)

        fun of(items: List<TranscriptItem>): RoutineRuns {
            if (items.none { it is HookMessage && it.customType == TYPE }) return NONE
            val quiet = HashSet<String>()
            var finished = 0
            var run: ArrayList<String>? = null
            var unchanged = false
            fun close() {
                if (unchanged) run?.let { quiet += it }
                run = null
                unchanged = false
            }
            for (item in items) {
                when (item) {
                    is HookMessage -> {
                        close()
                        if (item.customType == TYPE) run = arrayListOf(item.key)
                    }
                    is UserMessage -> close()
                    // Errors and notices are always shown.
                    is AssistantText, is ThinkingBlock, is ToolDiff -> run?.add(item.key)
                    is ToolCall -> run?.let { keys ->
                        keys += item.key
                        if (item.toolName == TYPE && item.args.text("action") == "result" && item.status == ToolStatus.Success) {
                            finished++
                            unchanged = (item.args?.get("changed") as? JsonPrimitive)?.booleanOrNull == false
                        }
                    }
                    else -> Unit
                }
            }
            close()
            return RoutineRuns(quiet, finished)
        }

        private fun JsonObject?.text(key: String) = (this?.get(key) as? JsonPrimitive)?.contentOrNull
    }
}

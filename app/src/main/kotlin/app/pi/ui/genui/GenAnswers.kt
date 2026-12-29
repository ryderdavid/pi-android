package app.pi.ui.genui

import app.pi.studio.chat.StudioSourceScan

/** One message of a conversation, as far as answers to choice blocks are concerned. */
internal data class GenTurn(val fromOwner: Boolean, val text: String)

/**
 * The choice blocks the owner has replied to, with the first message that followed each one (openspec
 * yes-no-card D3). A question asked again is open again, because its latest copy has no reply yet.
 */
internal fun answeredChoices(turns: Sequence<GenTurn>): Map<GenBlock.Choice, String> {
    val answered = HashMap<GenBlock.Choice, String>()
    val open = LinkedHashSet<GenBlock.Choice>()
    for (turn in turns) {
        if (turn.fromOwner) {
            open.forEach { answered[it] = turn.text.trim() }
            open.clear()
        } else if (GEN_UI_FENCE_LANGUAGE in turn.text && "\"choice\"" in turn.text) {
            for (body in StudioSourceScan.closedGenFences(turn.text)) {
                val block = (parseGenBlock(body, closed = true) as? GenParse.Ok)?.block as? GenBlock.Choice ?: continue
                answered -= block
                open += block
            }
        }
    }
    return answered
}

/**
 * Which options [reply] names, as Send writes them: their labels in order, joined with ", ". Empty when he wrote
 * something else, so that the card stays open.
 */
internal fun GenBlock.Choice.pickedIn(reply: String): Set<Int> {
    fun from(rest: String, first: Int): Set<Int>? {
        for (i in first until options.size) {
            val label = options[i].label.trim()
            if (label.isEmpty() || !rest.startsWith(label)) continue
            val left = rest.substring(label.length)
            if (left.isEmpty()) return setOf(i)
            if (multi && left.startsWith(", ")) from(left.substring(2), i + 1)?.let { return it + i }
        }
        return null
    }
    return from(reply.trim(), 0).orEmpty()
}

package app.pi.ui.genui

import app.pi.studio.chat.StudioSourceScan

/** One message of a conversation, as far as answers to choice blocks are concerned. */
internal data class GenTurn(val fromOwner: Boolean, val text: String)

/**
 * The yes or no blocks the owner has replied to, with the first message that followed each one (openspec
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
                if (!block.yesNo) continue
                answered -= block
                open += block
            }
        }
    }
    return answered
}

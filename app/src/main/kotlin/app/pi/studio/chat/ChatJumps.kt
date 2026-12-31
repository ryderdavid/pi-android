package app.pi.studio.chat

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.studio.agent.StudioPlace
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.studio.attention.StudioAttention
import app.pi.studio.library.sessionRecordKey
import kotlinx.coroutines.delay

/**
 * From a card in one coding chat to another chat, and back (openspec chat-cards D4). The assistant's chat has its own way,
 * [app.pi.studio.agent.StudioPlaces]; both can hold at once. State is touched on the main thread only.
 */
internal object ChatJumps {
    /** Where the row with the card stood: its distance from the top, and what the list was doing. */
    data class Spot(val surface: String, val offset: Int, val rowsAfter: Int, val follow: Boolean)
    /** One jump: the chat that was left, and the one it led to, by its record key. */
    data class Step(val from: StudioPlace, val spot: Spot?, val to: String) {
        val origin: String get() = sessionRecordKey(from.sessionFile)
    }

    /** Asks the chat on screen which one it is and where the row with a card stands. */
    var standing: ((surface: String) -> Pair<StudioPlace, Spot?>?)? = null
    var trail by mutableStateOf<List<Step>>(emptyList()); private set
    /** The step he is coming back by, until his place is found again. */
    var returning by mutableStateOf<Step?>(null)

    fun open(place: StudioPlace, surface: String) {
        val to = sessionRecordKey(place.sessionFile)
        val here = standing?.invoke(surface)
        // A card can name the chat it is in, once it has been copied or branched.
        if (here != null && sessionRecordKey(here.first.sessionFile) == to) return
        returning = null
        trail = if (here == null) emptyList() else trail + Step(here.first, here.second, to)
        show(place)
    }

    fun goBack() {
        val step = trail.lastOrNull() ?: return
        trail = trail.dropLast(1)
        returning = step
        show(step.from)
    }

    fun forget() { trail = emptyList(); returning = null }

    private fun show(place: StudioPlace) {
        StudioAttention.opening = ChatAttention(sessionRecordKey(place.sessionFile), AttentionKind.Done, System.currentTimeMillis(), place.label, "", place.workspaceId, place.sessionFile)
    }
}

/** Back from a chat that a card has opened. [shown]: the chat on screen, or null while one is being opened. */
@Composable
internal fun ChatJumpEffects(chatShown: Boolean, shown: String?) {
    val step = ChatJumps.trail.lastOrNull()
    val opening = StudioAttention.opening
    BackHandler(enabled = chatShown && step != null && (shown == null || shown == step.to || opening?.id == step.to)) { ChatJumps.goBack() }
    // He went elsewhere, or the chat could not be opened. The page tells a moment later than [opening] does.
    LaunchedEffect(step, shown, opening) {
        if (step == null || shown == null || opening != null || shown == step.to) return@LaunchedEffect
        delay(SETTLE_MS)
        ChatJumps.forget()
    }
}

private const val SETTLE_MS = 600L

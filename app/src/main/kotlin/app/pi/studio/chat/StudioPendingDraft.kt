package app.pi.studio.chat

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Text waiting to be placed in the composer once the chat screen is showing, for example
 * the seed of a "For you" briefing or a starter chip. The composer takes it (sets its draft,
 * then resets this to null); it is never sent automatically.
 */
internal object StudioPendingDraft {
    val text = MutableStateFlow<String?>(null)
}

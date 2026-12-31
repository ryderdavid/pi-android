package app.pi.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import app.pi.ui.components.PiMenuItem

/**
 * What another part of the app puts around a chat (openspec add-research-tab): the menu in the place of the tools at the top, and
 * its own message box. The conversation between them is the same as everywhere. Null: a coding chat.
 */
internal class ChatChrome(
    val greeting: String,
    /** The rows of the `…` menu. The last one can open everything a chat has. */
    val menu: (all: () -> Unit) -> List<PiMenuItem>,
    val box: @Composable (ChatBox) -> Unit,
)

/** What a message box needs of the chat it belongs to. */
internal class ChatBox(
    val text: String,
    val onText: (String) -> Unit,
    /** There is something to send. */
    val ready: Boolean,
    val working: Boolean,
    /** Counts the times the chat asks for the keyboard. */
    val focusRevision: Int,
    val onAttach: () -> Unit,
    val onSend: () -> Unit,
    val onStop: () -> Unit,
    val onModels: () -> Unit,
)

internal val LocalChatChrome = staticCompositionLocalOf<ChatChrome?> { null }

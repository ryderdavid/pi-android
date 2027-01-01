package app.pi.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import app.pi.protocol.ErrorText
import app.pi.protocol.ModelChange
import app.pi.protocol.TranscriptItem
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
    /** A run of steps in one line. [before]: the model that did them, in a chat read from the Mac. [latest]: they belong to the last question. [next]: what stands under them. [live]: the answer is still being written. [all]: every step, as a coding chat shows them. */
    val steps: @Composable (items: List<TranscriptItem>, running: Boolean, before: ModelChange?, latest: Boolean, next: TranscriptItem?, live: Boolean, all: @Composable () -> Unit) -> Unit,
    /** In the place of an error that this knows better, or null for the usual one. */
    val failure: (error: ErrorText, last: Boolean) -> (@Composable () -> Unit)?,
    /** Under the last answer, once it is there. [copy] puts it on the clipboard. */
    val after: @Composable (copy: () -> Unit) -> Unit,
    /** Before the title, such as the button for the list beside it. */
    val lead: (@Composable () -> Unit)? = null,
    /** Who answers here, for the full screen of a page. */
    val voice: () -> String? = { null },
    /** What is shown of a conversation that is going on, in its order. */
    val arrange: (List<TranscriptItem>) -> List<TranscriptItem> = { it },
)

/** The text of such a chat is no wider than this, in the middle of a wide page. */
internal val CHAT_WIDEST = 640.dp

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

/** How much of a chat's list lies under its message box, in px, with the keyboard too. What he writes in a row has to stand above it. */
internal val LocalChatUnder = staticCompositionLocalOf<() -> Int> { { 0 } }

/** The line of a card in which he can say why he likes it: shut, open, or being written in. */
internal enum class CardLine { Shut, Open, Writing }

/** Told how the line of a card stands. The chat makes room for it: the round buttons step aside, and the message box gets small. */
internal val LocalCardLine = staticCompositionLocalOf<(CardLine) -> Unit> { { } }

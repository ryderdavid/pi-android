package app.pi.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * A session's name that starts with its word in capitals, as `pi-session-naming` on the Mac writes it
 * (openspec word-before-name, board topic-word): the word is bold, the rest is lighter and gives way first.
 */
object PiWordTitle {
    private const val MIN_LETTERS = 3

    /** Where the word at the start of [name] ends; 0 when it has none. */
    fun wordEnd(name: String): Int {
        val end = name.indexOf(' ')
        if (end < MIN_LETTERS || name.substring(end).isBlank()) return 0
        val word = name.substring(0, end)
        return if (word.all { it.isUpperCase() || it.isDigit() } && word.count { it.isUpperCase() } >= MIN_LETTERS) end else 0
    }

    fun text(name: String): AnnotatedString {
        val end = wordEnd(name)
        if (end == 0) return AnnotatedString(name)
        return buildAnnotatedString {
            append(name)
            addStyle(SpanStyle(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp), 0, end)
            addStyle(SpanStyle(letterSpacing = 2.sp), end, end + 1)
        }
    }

    /** [style] as it is for a name without a word; lighter for the rest of one that has it. */
    fun style(name: String, style: TextStyle): TextStyle = if (wordEnd(name) == 0) style else style.copy(fontWeight = FontWeight.Normal)
}

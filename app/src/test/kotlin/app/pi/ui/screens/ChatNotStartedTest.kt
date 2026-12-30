package app.pi.ui.screens

import app.pi.protocol.AssistantText
import app.pi.protocol.DateSeparator
import app.pi.protocol.Notice
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.ui.chat.activity.ChatRow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec notices-keep-the-welcome D1. */
class ChatNotStartedTest {
    private val day = DateSeparator("d", 0, "Today")
    private val note = Notice("n", 0, "Beads is available but not initialized in this project.")
    private val asked = UserMessage("u", 0, "Hello")
    private fun notStarted(vararg items: TranscriptItem, working: Boolean = false) = chatNotStarted(items.map { ChatRow.Single(it) }, working)

    @Test fun notesAndDatesAreNotConversation() {
        assertTrue(notStarted())
        assertTrue(notStarted(day))
        assertTrue(notStarted(note))
        assertTrue(notStarted(day, note, note.copy(key = "e", tone = Notice.Tone.Error)))
    }

    @Test fun aMessageStartsIt() {
        assertFalse(notStarted(note, asked))
        assertFalse(notStarted(asked))
        assertFalse(notStarted(day, AssistantText("a", 0, "Hi")))
    }

    @Test fun workBesideANoteShowsTheList() {
        assertFalse(notStarted(note, working = true))
        assertTrue("as before without a note", notStarted(day, working = true))
    }
}

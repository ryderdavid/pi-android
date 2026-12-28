package app.pi.ui.a2ui

import java.time.DayOfWeek
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** openspec assistant-fixes-himself D10: the schedule as pi-routines writes and reads it. */
class RoutineWhenTest {
    @Test fun `every form is read and written the same`() {
        for (text in listOf("every 1 hours", "every 45 minutes", "daily 07:30", "weekly friday 17:00", "2026-12-28T16:05")) assertEquals(text, RoutineWhen.read(text).write())
        assertEquals(DayOfWeek.FRIDAY, RoutineWhen.read("weekly friday 17:00").day)
    }
    @Test fun `what is not complete cannot be saved`() {
        assertNull(RoutineWhen("every", count = "").write()); assertNull(RoutineWhen("every", count = "0").write()); assertNull(RoutineWhen("once").write())
    }
    @Test fun `the card knows whether it can be edited`() {
        fun view(edit: String) = A2uiWatching.view(Json.parseToJsonElement("""{"title":"Inbox","state":"active"$edit}"""))!!.edit
        assertNull(view(""))
        assertEquals(RoutineEdit("Tell me", "every 1 hours", "", true), view(""","edit":{"instruction":"Tell me","when":"every 1 hours","until":"","endless":true}"""))
        assertEquals(false, view(""","edit":{"instruction":"Look","when":"daily 07:30","until":"2027-01-15"}""")!!.endless)
    }
}

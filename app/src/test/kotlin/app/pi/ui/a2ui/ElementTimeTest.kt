package app.pi.ui.a2ui

import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ElementTimeTest {
    private val before = Locale.getDefault()
    @Before fun english() = Locale.setDefault(Locale.US)
    @After fun back() = Locale.setDefault(before)

    private val denver = ElementTime.zone("America/Denver")
    private fun at(s: String) = ElementTime.read(s, denver)!!
    private fun until(now: String, start: String, end: String? = null) = ElementTime.until(at(start), end?.let(::at), Instant.parse(now))

    @Test fun `a time is shown in the zone of the card`() {
        assertEquals("2:30 PM", ElementTime.clock(at("2027-01-05T21:30:00Z").time))
        assertEquals("2:30 PM to 3:15 PM", ElementTime.words("span", at("2027-01-05T14:30"), at("2027-01-05T15:15"), Instant.EPOCH))
        assertNull(ElementTime.read("soon", denver))
    }

    @Test fun `time until moves on and ends`() {
        val s = "2027-01-05T14:30:00-07:00"; val e = "2027-01-05T15:15:00-07:00"
        assertEquals("in 3 h 10 min", until("2027-01-05T18:20:00Z", s, e))
        assertEquals("in 1 min", until("2027-01-05T21:29:30Z", s, e))
        assertEquals("now", until("2027-01-05T21:30:00Z", s, e))
        assertEquals("over", until("2027-01-05T22:15:00Z", s, e))
        assertEquals("tomorrow", until("2027-01-04T20:00:00Z", s, e))
        assertEquals("in 3 days", until("2027-01-02T20:00:00Z", s, e))
        assertEquals("today", until("2027-01-05T18:20:00Z", "2027-01-05"))
    }

    @Test fun `hours are counted from the day of the track`() {
        val day = LocalDate.of(2027, 1, 5)
        assertEquals(14.5f, ElementTime.hours(at("2027-01-05T14:30").time, day))
        assertEquals("past midnight goes on", 25f, ElementTime.hours(at("2027-01-06T01:00").time, day))
        assertEquals(-1f, ElementTime.hours(at("2027-01-04T23:00").time, day))
        assertEquals(listOf("12 AM", "6 AM", "12 PM", "10 PM", "12 AM"), listOf(0, 6, 12, 22, 24).map(ElementTime::hour))
    }
}

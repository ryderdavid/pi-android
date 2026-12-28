package app.pi.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PiScrollRowTest {
    private fun goal(start: Int, end: Int, now: Int = 0) = scrollToShow(start, end, now, room = 400, max = 600, margin = 48)

    @Test fun `what is in sight stays`() = assertEquals(100, goal(200, 300, now = 100))
    @Test fun `an item beyond the end is brought clear of the arrow`() = assertEquals(548 - 400, goal(400, 500))
    @Test fun `the last item goes to the very end`() = assertEquals(600, goal(800, 1000))
    @Test fun `an item before the start is brought clear of the arrow`() = assertEquals(152, goal(200, 300, now = 500))
    @Test fun `the first item goes to the very start`() = assertEquals(0, goal(0, 100, now = 500))
    @Test fun `of an item wider than its place the start is shown`() = assertEquals(52, goal(100, 700))
}

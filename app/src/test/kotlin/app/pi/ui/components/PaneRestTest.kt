package app.pi.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PaneRestTest {
    @Test fun `the list hides, is at least 280, and leaves the answer its room`() {
        assertEquals(0f, paneRest(189f, 470f), 0f)
        assertEquals(280f, paneRest(190f, 470f), 0f)
        assertEquals(333f, paneRest(333f, 470f), 0f)
        assertEquals(470f, paneRest(600f, 470f), 0f)
    }
}

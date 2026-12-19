package app.pi.ui.a2ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class A2uiTimerTest {
    @Test fun countdownFormats() {
        assertEquals("0:05", timerCountdown(5))
        assertEquals("9:30", timerCountdown(570))
        assertEquals("1:00:00", timerCountdown(3600))
        assertEquals("2:05:09", timerCountdown(7509))
        assertEquals("23:59:59", timerCountdown(86_399))
        assertNull("a day or more shows the end time", timerCountdown(86_400))
    }
}

package app.pi.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatTextMarginsTest {
    @Test fun defaultsToStandardPageMargin() {
        assertEquals(14, ChatTextMargins.marginDpIntOf(null))
        assertEquals(14, ChatTextMargins.marginDpIntOf(""))
        assertEquals(14, ChatTextMargins.marginDpIntOf("   "))
        assertEquals(14.dp, ChatTextMargins.marginDpOf(null))
    }

    @Test fun acceptsEveryConfiguredStop() {
        for (stop in ChatTextMargins.STOPS_DP) {
            assertEquals(stop, ChatTextMargins.marginDpIntOf(stop.toString()))
            assertEquals(stop, ChatTextMargins.marginDpIntOf(" $stop "))
            assertEquals(stop.dp, ChatTextMargins.marginDpOf(stop.toString()))
        }
    }

    @Test fun rejectsUnknownOrNonNumericValuesBackToDefault() {
        assertEquals(14, ChatTextMargins.marginDpIntOf("wide"))
        assertEquals(14, ChatTextMargins.marginDpIntOf("0"))
        assertEquals(14, ChatTextMargins.marginDpIntOf("15"))
        assertEquals(14, ChatTextMargins.marginDpIntOf("-8"))
        assertEquals(14, ChatTextMargins.marginDpIntOf("99"))
    }
}

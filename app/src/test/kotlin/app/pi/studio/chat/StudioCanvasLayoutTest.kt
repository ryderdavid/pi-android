package app.pi.studio.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioCanvasLayoutTest {
    /** Fold 8: cover 392 dp keeps the sheets, unfolded 756 dp gets the pane, Code never does. */
    @Test fun paneOnlyWhenUnfoldedInChat() {
        assertFalse(StudioCanvasLayout.wide(392, chat = true))
        assertFalse(StudioCanvasLayout.wide(600, chat = true))
        assertTrue(StudioCanvasLayout.wide(640, chat = true))
        assertTrue(StudioCanvasLayout.wide(756, chat = true))
        assertFalse(StudioCanvasLayout.wide(756, chat = false))
    }

    /** `O-Canvas`: 756 wide leaves the 378 conversation column and a 366 pane after its 12 gap. */
    @Test fun paneWidthMatchesBoardAndIsClamped() {
        assertEquals(366, StudioCanvasLayout.paneWidthDp(756))
        assertEquals(320, StudioCanvasLayout.paneWidthDp(640))
        assertEquals(420, StudioCanvasLayout.paneWidthDp(1280))
    }

    @Test fun oneThingAtATimeBriefThenSourcesThenExpanded() {
        assertEquals(StudioCanvasView.Brief, studioCanvasView(brief = true, sources = true, expanded = true))
        assertEquals(StudioCanvasView.Sources, studioCanvasView(brief = false, sources = true, expanded = true))
        assertEquals(StudioCanvasView.Expanded, studioCanvasView(brief = false, sources = false, expanded = true))
        assertNull(studioCanvasView(brief = false, sources = false, expanded = false))
    }
}

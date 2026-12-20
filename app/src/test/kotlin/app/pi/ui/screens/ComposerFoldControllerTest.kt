package app.pi.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerFoldControllerTest {
    @Test fun foldsOnceUserDragCrossesThresholdInEitherDirection() {
        val ctl = ComposerFoldController(thresholdPx = 48f)
        assertFalse(ctl.folded)
        assertFalse(ctl.onUserScroll(-20f, canFold = true))
        assertFalse(ctl.onUserScroll(-20f, canFold = true))
        assertTrue(ctl.onUserScroll(-10f, canFold = true))
        assertTrue(ctl.folded)

        // Tap re-expands; scrolling downward also folds once threshold is crossed.
        assertFalse(ctl.expand())
        assertFalse(ctl.folded)
        assertTrue(ctl.onUserScroll(50f, canFold = true))
        assertTrue(ctl.folded)
    }

    @Test fun gestureEndResetsPartialDragBelowThreshold() {
        val ctl = ComposerFoldController(thresholdPx = 48f)
        assertFalse(ctl.onUserScroll(-30f, canFold = true))
        ctl.onScrollGestureEnd()
        assertFalse(ctl.onUserScroll(-30f, canFold = true))
        assertFalse(ctl.folded)
    }

    @Test fun doesNotFoldWhenImePaletteOrEmptyTranscriptBlocksFolding() {
        val ctl = ComposerFoldController(thresholdPx = 48f)
        assertFalse(ctl.onUserScroll(-120f, canFold = false))
        assertFalse(ctl.folded)
        // Partial accumulation did not carry over from blocked drags.
        assertFalse(ctl.onUserScroll(-24f, canFold = true))
        assertFalse(ctl.folded)
    }

    @Test fun staysFoldedOnFurtherScrollUntilExplicitExpand() {
        val ctl = ComposerFoldController(thresholdPx = 48f)
        assertTrue(ctl.onUserScroll(-60f, canFold = true))
        assertTrue(ctl.onUserScroll(200f, canFold = true))
        assertTrue(ctl.folded)
        assertFalse(ctl.expand())
        assertFalse(ctl.folded)
    }
}

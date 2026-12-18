package app.pi.ui.extension

import org.junit.Assert.*
import org.junit.Test

class ViewportOverflowTest {
    @Test fun measuredHeightUsesTwoPixelTolerance() {
        assertFalse(viewportOverflows(10,5,true,98,10f))
        assertTrue(viewportOverflows(10,10,false,97,10f))
    }
    @Test fun unmeasuredHeightUsesRowLimits() {
        assertFalse(viewportOverflows(20,20,true,0,11f))
        assertTrue(viewportOverflows(21,20,true,0,11f))
        assertFalse(viewportOverflows(24,7,false,0,11f))
        assertTrue(viewportOverflows(25,40,false,0,11f))
    }
}

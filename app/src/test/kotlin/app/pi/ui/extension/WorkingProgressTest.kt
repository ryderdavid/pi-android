package app.pi.ui.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkingProgressTest {
    @Test fun parsesIntegerModelLoadPercentage() {
        val parsed = parseWorkingProgress("Loading Qwen3.6 35B A3B… 48%")
        assertEquals(WorkingProgress(0.48f, "48%", "Loading Qwen3.6 35B A3B…"), parsed)
    }

    @Test fun parsesDecimalPrefillPercentageWithTokenSuffix() {
        val parsed = parseWorkingProgress("Prefilling prompt… 64.5% (3.2k cached · 950 new)")
        assertEquals(WorkingProgress(0.645f, "65%", "Prefilling prompt… (3.2k cached · 950 new)"), parsed)
    }

    @Test fun stripsParenthesizedPercentageCleanly() {
        val parsed = parseWorkingProgress("Loading weights (75%)")
        assertEquals(WorkingProgress(0.75f, "75%", "Loading weights"), parsed)
    }

    @Test fun clampsBoundaryAndOutOfRangeValues() {
        assertEquals(WorkingProgress(0f, "0%", "Starting"), parseWorkingProgress("Starting 0%"))
        assertEquals(WorkingProgress(1f, "100%", "Done"), parseWorkingProgress("Done 100%"))
        assertEquals(WorkingProgress(1f, "100%", "Overflow"), parseWorkingProgress("Overflow 142%"))
    }

    @Test fun returnsNullForPlainIndeterminateMessages() {
        assertNull(parseWorkingProgress(null))
        assertNull(parseWorkingProgress("   "))
        assertNull(parseWorkingProgress("Loading Qwen3.6 35B…"))
        assertNull(parseWorkingProgress("Indexing 3/12"))
    }
}

package app.pi.service

import app.pi.di.SessionPlace.Coding
import app.pi.di.SessionPlace.Research
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Two sessions and one service (openspec add-research-tab D3). */
class EngineNeedsTest {
    private val needs = EngineNeeds<app.pi.di.SessionPlace, String>("idle")

    @Test fun `it stays until the last one leaves`() {
        needs.wants(Coding); needs.wants(Research)
        needs.leaves(Research)
        assertTrue(needs.foreground)
        needs.leaves(Coding)
        assertFalse(needs.foreground)
    }

    @Test fun `one that rests does not let the CPU sleep under the other`() {
        needs.reports(Coding, true, "tool"); needs.reports(Research, true, "thinking")
        needs.reports(Research, false, "idle")
        assertTrue(needs.works)
        assertEquals("tool", needs.status)
        needs.reports(Coding, false, "idle")
        assertFalse(needs.works)
    }

    @Test fun `it says what the one at work does, not the one that spoke last`() {
        needs.reports(Research, true, "replying"); needs.reports(Coding, false, "idle")
        assertEquals("replying", needs.status)
    }

    @Test fun `a report does not ask for the service, and does not give it up`() {
        needs.reports(Coding, false, "idle")
        assertFalse(needs.foreground)
        needs.wants(Coding); needs.reports(Coding, false, "idle")
        assertTrue(needs.foreground)
    }

    @Test fun `stop reaches both, and one that has gone is not called`() {
        val stopped = mutableListOf<String>()
        val coding = { stopped += "coding" }; val research = { stopped += "research" }
        PiEngineController.registerStopHandler(coding); PiEngineController.registerStopHandler(research)
        PiEngineController.stop()
        assertEquals(setOf("coding", "research"), stopped.toSet())
        stopped.clear()
        PiEngineController.unregisterStopHandler(research); PiEngineController.stop()
        assertEquals(listOf("coding"), stopped)
        PiEngineController.unregisterStopHandler(coding)
    }
}

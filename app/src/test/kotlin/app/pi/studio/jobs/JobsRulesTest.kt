package app.pi.studio.jobs

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** openspec jobs-card D1. The lines are those that packages/pi-jobs/README.md in pi-studio-extensions describes. */
class JobsRulesTest {
    @Test fun theLinesOfThePackageAreRead() {
        val all = JobsRules.read(listOf("▸ Testing · both · 2:20", "   2/4 building the test app", "▸ Installing · 0:18", "   Performing Streamed Install", "✗ Merging · failed (exit 1), 0:42", "✓ Tests · is done, 3:07"))!!
        assertEquals(listOf(JobLine("Testing · both", "2:20", "building the test app", 2, 4), JobLine("Installing", "0:18", "Performing Streamed Install"), JobLine("Merging", "", "failed (exit 1), 0:42", ok = false), JobLine("Tests", "", "is done, 3:07", ok = true)), all)
        assertEquals(listOf("Step 2 of 4, building the test app", "Performing Streamed Install", "Took 0:42", "Took 3:07"), all.map(JobsRules::says))
        assertEquals(listOf("Merging failed", "Tests is done", "X was stopped"), listOf(JobsRules.ended(all[2]), JobsRules.ended(all[3]), JobsRules.ended(JobLine("X", "", "was stopped, 0:05", ok = false))))
    }
    @Test fun anythingElseStaysAsItIs() { assertNull(JobsRules.read(listOf("a table"))); assertNull(JobsRules.read(emptyList())); assertNull(JobsRules.read(listOf("   2/4 without a job"))) }
    @Test fun theAnswerMayHoldMoreThanIsKnown() {
        val a = JobsRules.answer(Json.parseToJsonElement("""{"now":9000,"new":1,"jobs":[{"id":"j-1","title":"T","at":1000,"until":61000,"steps":[{"n":1,"of":2,"text":"a","at":1000}],"output":["x"],"end":{"code":1,"at":5000,"words":"failed (exit 1)"}}]}"""))!!
        assertEquals(1, a.jobs.single().end!!.code); assertNull(JobsRules.answer(Json.parseToJsonElement("[]"))); assertEquals("1 h 1 min", JobsRules.clock(3_660_000))
    }
}

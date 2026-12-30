package app.pi.studio.jobs

import app.pi.protocol.HookMessage
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** openspec jobs-card D1. The lines are those that packages/pi-jobs/README.md in pi-studio-extensions describes. */
class JobsRulesTest {
    @Test fun theLinesOfThePackageAreRead() {
        val all = JobsRules.read(listOf("▸ Testing · both · 2:20", "   2/4 building the test app", "▸ Installing · 0:18", "   Performing Streamed Install", "✗ Merging · failed (exit 1), 0:42", "✓ Tests · is done, 3:07"))!!
        assertEquals(listOf(JobLine("Testing · both", "2:20", "building the test app", 2, 4), JobLine("Installing", "0:18", "Performing Streamed Install"), JobLine("Merging", "", "failed (exit 1), 0:42", ok = false), JobLine("Tests", "", "is done, 3:07", ok = true)), all)
        assertEquals(listOf("Step 2 of 4, building the test app", "Performing Streamed Install", "Failed after 0:42", "Done, took 3:07"), all.map(JobsRules::says))
        assertEquals("Stopped after 0:05", JobsRules.says(JobLine("X", "", "was stopped, 0:05", ok = false))); assertEquals(listOf("20 min", "1:30"), listOf(1_200_000L, 90_000L).map(JobsRules::span))
    }
    @Test fun anythingElseStaysAsItIs() { assertNull(JobsRules.read(listOf("a table"))); assertNull(JobsRules.read(emptyList())); assertNull(JobsRules.read(listOf("   2/4 without a job"))) }
    @Test fun theAnswerMayHoldMoreThanIsKnown() {
        val a = JobsRules.answer(Json.parseToJsonElement("""{"now":9000,"new":1,"jobs":[{"id":"j-1","title":"T","at":1000,"until":61000,"steps":[{"n":1,"of":2,"text":"a","at":1000}],"output":["x"],"end":{"code":1,"at":5000,"words":"failed (exit 1)"}}]}"""))!!
        assertEquals(1, a.jobs.single().end!!.code); assertNull(JobsRules.answer(Json.parseToJsonElement("[]"))); assertEquals("1 h 1 min", JobsRules.clock(3_660_000))
    }
    @Test fun oneOfThemHasTheLine() {
        val failed = JobLine("A", "", "failed (exit 1), 0:20", ok = false); val done = JobLine("B", "", "is done, 0:25", ok = true); val runs = JobLine("C", "0:04")
        assertEquals(runs, JobsRules.now(listOf(runs, failed, done))); assertEquals(done, JobsRules.now(listOf(failed, done))); assertEquals(failed, JobsRules.now(listOf(done, failed))); assertNull(JobsRules.now(emptyList()))
    }
    @Test fun theRecentOnesHoldAllThatWasCounted() {
        val answer = JobsAnswer(100_000, listOf(JobInfo("j-1", "Old", 0, 1, end = JobEnd(1, 20_000, "failed (exit 1)")), JobInfo("j-2", "New", 40_000, 1, listOf(JobStep(2, 4, "building", 50_000)))))
        val all = JobsRules.recent(answer, listOf(JobLine("New", "0:59"), JobLine("Unnamed", "", "is done, 0:05", ok = true)))
        assertEquals(listOf("New", "Old", "Unnamed"), all.map { it.title }); assertEquals(listOf("j-2", "j-1", null), all.map { it.id })
        assertEquals(listOf("Step 2 of 4, building", "Failed after 0:20", "Done, took 0:05"), all.map { JobsRules.says(it.line!!) }); assertEquals("1:00", all[0].line!!.time)
        assertEquals("what runs is first", listOf("R", "B", "A"), JobsRules.recent(null, listOf(JobLine("R", "0:09"), JobLine("A", "", "is done, 0:01", ok = true), JobLine("B", "", "is done, 0:01", ok = true))).map { it.title })
        assertEquals(listOf("A"), JobsRules.recent(null, listOf(JobLine("A", "0:01"))).map { it.title })
    }
    /** The words are those of packages/pi-jobs/extensions/index.ts. */
    @Test fun theNoteOfItsEnd() {
        fun note(words: String, code: Int, why: String? = null, type: String = "job.ended") = JobsRules.ended(HookMessage("k", 1, type, "The job j-ebf60e, \"Comparing after 9:99\", $words. This comes from pi-jobs, not from the owner. Go on.\n\nafter 7:77", Json.parseToJsonElement("""{"id":"j-ebf60e","title":"Comparing after 9:99","code":$code${if (why == null) "" else ""","why":"$why""""}}""")))
        val failed = note("failed (exit 1) after 0:25", 1)!!
        assertEquals("j-ebf60e", failed.id); assertEquals("Failed after 0:25", JobsRules.says(failed.line!!)); assertEquals("failed", JobsRules.outcome(failed.line!!))
        assertEquals("Done, took 1 h 2 min", JobsRules.says(note("is done after 1 h 2 min", 0)!!.line!!)); assertEquals("stopped", JobsRules.outcome(note("was stopped after 0:05", 143, "stopped")!!.line!!))
        assertEquals("Failed", JobsRules.says(note("in other words", 1)!!.line!!))
        assertNull(note("is done after 0:01", 0, type = "other")); assertNull(JobsRules.ended(HookMessage("k", 1, "job.ended", "x")))
    }
}

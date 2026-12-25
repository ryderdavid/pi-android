package app.pi.studio.bench

import app.pi.protocol.ToolCall
import app.pi.protocol.ToolDiff
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec add-live-bench: what the bench shows and when. */
class LiveBenchTest {
    private var n = 0
    private fun call(tool: String, status: ToolStatus = ToolStatus.Success, vararg args: Pair<String, String>) =
        ToolCall("k${++n}", n.toLong(), "c$n", tool, JsonObject(args.toMap().mapValues { JsonPrimitive(it.value) }), status)
    private fun bash(command: String, status: ToolStatus = ToolStatus.Success) = call("bash", status, "command" to command)
    private fun diff(path: String, added: Int, removed: Int) = ToolDiff("d${++n}", n.toLong(), path, "", added, removed, toolName = "edit")
    private fun facts(vararg items: TranscriptItem, streaming: Boolean = false) = LiveBench.facts(items.toList(), streaming)

    private val plan = BenchPlan.parse(Json.parseToJsonElement("""{"openspec":true,"beads":true,"changes":[
      {"name":"add-store","completedTasks":1,"totalTasks":3,"openIssues":2,"issues":["demo-1.1","demo-1.2"],"disagreement":null,"sections":[
        {"title":"Store","tasks":[{"text":"Add it","done":true}],"issues":["demo-1.1"]},
        {"title":"Screen","tasks":[{"text":"Draw it","done":false}],"issues":["demo-1.2"]},
        {"title":"Checks","tasks":[{"text":"Test it","done":false}],"issues":[]}]},
      {"name":"fix-dock","completedTasks":2,"totalTasks":2,"openIssues":0,"issues":["demo-2"],"disagreement":null,"sections":[]},
      {"name":"old-work","completedTasks":1,"totalTasks":4,"openIssues":0,"issues":["demo-3"],"disagreement":"tasks_open","sections":[]}],
      "issues":[{"id":"demo-1.1","title":"a","status":"closed","priority":2},{"id":"demo-1.2","title":"b","status":"in_progress","priority":2}],
      "ready":[{"id":"demo-9","title":"Next","status":"open","priority":1}],"readyTotal":1}""").jsonObject)!!

    private fun wanted(f: BenchFacts, p: BenchPlan? = plan, surfaces: List<BenchSurface> = emptyList(), pinned: Set<String> = emptySet(), streaming: Boolean = false, workspace: String? = "repo:demo") =
        LiveBench.wanted(f, p, workspace, surfaces, pinned, streaming)

    @Test fun `short answers and a lone command leave the chat its width`() {
        assertTrue(wanted(facts(UserMessage("u", 0, "hi"))).isEmpty())
        assertTrue(wanted(facts(bash("ls", ToolStatus.Pending), streaming = true), streaming = true).isEmpty())
        assertTrue(wanted(facts(call("fetch_content", args = arrayOf("url" to "https://a.pt/x")))).isEmpty())
    }

    @Test fun `changed files open it and add up per file, newest first`() {
        val f = facts(diff("/r/A.kt", 3, 1), diff("/r/B.kt", 1, 0), diff("/r/A.kt", 2, 2), call("write", args = arrayOf("path" to "/r/C.kt", "content" to "a\nb\n")),
            call("write", ToolStatus.Error, "path" to "/r/D.kt", "content" to "x"))
        assertEquals(listOf(BenchFile("/r/C.kt", 2, 0), BenchFile("/r/A.kt", 5, 3), BenchFile("/r/B.kt", 1, 0)), f.files)
        assertEquals(listOf(BenchCard.Files), wanted(f))
        assertEquals(listOf(BenchCard.Running, BenchCard.Files), wanted(f, streaming = true))
    }

    @Test fun `three pages are research`() {
        val pages = (1..3).map { call("fetch_content", args = arrayOf("url" to "https://www.site$it.pt/a/b?q=1")) }
        val f = LiveBench.facts(pages, false)
        assertEquals(listOf(BenchCard.Pages), wanted(f))
        assertEquals("site1.pt" to "a/b", f.pages.first().let { it.host to it.path })
    }

    @Test fun `the active change is the last one written or claimed`() {
        fun active(vararg i: TranscriptItem, workspace: String? = null) = LiveBench.activeChange(facts(*i), plan, workspace)?.name
        assertEquals("add-store", active(bash("bd update demo-1.2 --claim")))
        assertEquals("fix-dock", active(bash("bd update demo-1.2 --claim"), call("edit", args = arrayOf("path" to "openspec/changes/fix-dock/tasks.md"))))
        assertEquals("old-work", active(bash("sed -i '' 's/a/b/' openspec/changes/old-work/tasks.md")))
        assertEquals("add-store", active(bash("ls"), workspace = "worktree:demo:add-store"))
        // The reason may name another issue; only what is closed counts.
        assertEquals("add-store", active(bash("bd close demo-1.2 --reason=\"replaces demo-2\"")))
    }

    @Test fun `a change that was only read counts when it is the only one`() {
        fun active(vararg i: TranscriptItem) = LiveBench.activeChange(facts(*i), plan, null)?.name
        assertEquals("add-store", active(call("read", args = arrayOf("path" to "/r/openspec/changes/add-store/design.md"))))
        assertEquals("add-store", active(bash("cat openspec/changes/add-store/tasks.md 2>/dev/null")))
        assertNull(active(bash("cat openspec/changes/add-store/tasks.md openspec/changes/fix-dock/tasks.md")))
        assertNull(active(call("read", args = arrayOf("path" to "openspec/changes/archive/2026-01-01-x/tasks.md"))))
        assertNull(active(call("edit", args = arrayOf("path" to "openspec/changes/not-there/tasks.md"))))
    }

    @Test fun `one command over several changes or their issues is no work on any`() {
        fun active(vararg i: TranscriptItem) = LiveBench.activeChange(facts(*i), plan, null)?.name
        assertNull(active(bash("python3 x > /tmp/y; cat openspec/changes/add-store/tasks.md openspec/changes/fix-dock/tasks.md")))
        assertNull(active(bash("bd close demo-1.2 demo-2")))
        assertEquals("add-store", active(bash("bd close demo-1.1 demo-1.2")))
    }

    @Test fun `the strip sums the bench up in name and value pills`() {
        fun pills(f: BenchFacts, cards: List<BenchCard>, s: List<BenchSurface> = emptyList(), t: BenchTests? = null, time: String? = null) =
            LiveBench.pills(cards, f, plan.change("add-store"), plan, s, t, time)
        val gradle = facts(bash("./gradlew test", ToolStatus.Pending), diff("/r/A.kt", 1, 0), streaming = true)
        val run = BenchTests(":a:test", 40, 1, 0, 63, false, 5)
        val cards = listOf(BenchCard.Change("add-store"), BenchCard.Running, BenchCard.Files)
        assertEquals(listOf("spec: 1/3", "tests: 41/63, 1 failed", "files: 1"), pills(gradle, cards, t = run))
        assertEquals(listOf("spec: 1/3", "command: 48s", "files: 1"), pills(gradle, cards, time = "48s"))
        assertEquals("a finished run is not this command's", "command", pills(gradle, listOf(BenchCard.Running), t = run.copy(finished = true)).single())
        assertEquals(listOf("specs: 2 open", "ready: 1"), pills(facts(), listOf(BenchCard.Next)))
        val s = listOf(BenchSurface("a", true, false, true), BenchSurface("b", false, true, false))
        assertEquals(listOf("questions: 1"), pills(facts(), s.map { BenchCard.Surface(it.id) }, s))
        assertEquals(listOf("live: 1"), pills(facts(), listOf(BenchCard.Surface("b")), s))
    }

    @Test fun `the current section follows the claimed issue`() {
        val change = plan.change("add-store")!!
        assertEquals(1, LiveBench.currentSection(change, facts(bash("bd update demo-1.2 --claim")), plan))
        assertEquals(1, LiveBench.currentSection(change, facts(), plan))
        assertEquals(1, LiveBench.currentSection(change, facts(bash("bd close demo-1.1")), plan))
    }

    @Test fun `what is next shows once the session looked and nothing is active`() {
        assertTrue(wanted(facts()).isEmpty())
        assertEquals(listOf(BenchCard.Next), wanted(facts(bash("bd ready --json"))))
        assertEquals(listOf(BenchCard.Change("add-store")), wanted(facts(bash("openspec list"), bash("bd update demo-1.2 --claim"))))
        assertTrue(wanted(facts(bash("bd ready")), p = null).isEmpty())
    }

    // openspec show-session-work D5.
    @Test fun `a claimed bead is listed under its open change, else alone`() {
        val p = BenchPlan.parse(Json.parseToJsonElement("""{"openspec":true,"beads":true,"changes":[
          {"name":"add-store","completedTasks":0,"totalTasks":1,"issues":["demo-1"]},{"name":"done","completedTasks":1,"totalTasks":1,"issues":["demo-2"]}],
          "claimed":[{"id":"demo-1","title":"a","status":"in_progress","claimedAt":5},{"id":"demo-2","title":"b","status":"in_progress"}]}""").jsonObject)!!
        assertEquals(listOf("add-store", null, null), listOf("demo-1", "demo-2", "demo-3").map(p::openChangeOf))
        assertEquals(listOf(5L, null), p.claimed.map { it.claimedAt })
        assertEquals(listOf(BenchCard.Next), wanted(facts(bash("bd list")), p.copy(changes = emptyList())))
        assertTrue(plan.claimed.isEmpty())
    }

    @Test fun `open questions and live surfaces move, display and answered ones stay`() {
        val s = listOf(BenchSurface("old", question = true, live = false, latest = false), BenchSurface("steps", false, true, false),
            BenchSurface("shown", false, false, true), BenchSurface("ask", true, false, true))
        assertEquals(listOf("ask", "steps"), wanted(facts(), surfaces = s).map { (it as BenchCard.Surface).id })
        assertEquals(listOf("shown", "ask", "steps"), wanted(facts(), surfaces = s, pinned = setOf("shown")).map { (it as BenchCard.Surface).id })
        val many = (1..5).map { BenchSurface("s$it", true, false, true) }
        assertEquals(LiveBench.MAX_SURFACES, wanted(facts(), surfaces = many).size)
    }

    @Test fun `cards hold still while Pi works and join only between steps`() {
        val shown = listOf(BenchCard.Change("add-store"), BenchCard.Surface("a"))
        val next = listOf(BenchCard.Files, BenchCard.Surface("b"))
        assertEquals(shown, LiveBench.commit(shown, next, settle = false, between = false, gone = emptySet()))
        assertEquals(shown + next, LiveBench.commit(shown, next, settle = false, between = true, gone = emptySet()))
        assertEquals(listOf(BenchCard.Change("add-store")), LiveBench.commit(shown, next, settle = false, between = false, gone = setOf("a")))
        assertEquals(listOf(BenchCard.Change("fix-dock"), BenchCard.Surface("a")),
            LiveBench.commit(shown, listOf(BenchCard.Change("fix-dock")), settle = false, between = false, gone = emptySet()))
        assertEquals(next, LiveBench.commit(shown, next, settle = true, between = false, gone = emptySet()))
    }

    @Test fun `the plan is read again only after calls that may have moved it`() {
        assertEquals(0, facts(bash("ls"), bash("bd ready", ToolStatus.Pending)).planTouches)
        assertEquals(3, facts(bash("bd close demo-2"), call("edit", args = arrayOf("path" to "openspec/changes/add-store/tasks.md")), bash("sed -i '' x openspec/changes/add-store/tasks.md")).planTouches)
    }

    @Test fun `a plan with neither tool is no plan and test totals that are too small are dropped`() {
        assertNull(BenchPlan.parse(Json.parseToJsonElement("""{"openspec":false,"beads":false}""").jsonObject))
        val t = BenchTests.parse(Json.parseToJsonElement("""{"run":{"task":":a:test","passed":41,"failed":0,"skipped":0,"total":63,"finished":false,"startedMsAgo":5}}""").jsonObject)!!
        assertEquals(63, t.knownTotal)
        assertNull(t.copy(passed = 64).knownTotal)
        assertNull(BenchTests.parse(Json.parseToJsonElement("""{"run":null}""").jsonObject))
        assertTrue(facts(bash("cd x && ./gradlew :a:test", ToolStatus.Pending), streaming = true).running!!.gradle)
    }
}

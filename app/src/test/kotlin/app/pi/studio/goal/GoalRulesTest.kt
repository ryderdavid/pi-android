package app.pi.studio.goal

import app.pi.protocol.AssistantText
import app.pi.protocol.ExtensionEntry
import app.pi.protocol.HookMessage
import app.pi.protocol.TranscriptItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The texts are those of pi-goal-loop 0.2.7. */
class GoalRulesTest {
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject
    private var n = 0
    private fun saved(turns: Int, cost: Double, at: Long = 0) = ExtensionEntry(
        "e${n++}", at, "goal", json("""{"condition":"Search works offline","turns":$turns,"maxTurns":20,"cost":$cost,"since":1000}"""),
    )
    private fun cleared() = ExtensionEntry("e${n++}", 0, "goal", JsonNull)
    private fun said(kind: String, text: String, at: Long = 0, key: String = "m${n++}") = HookMessage(key, at, "goal", text, json("""{"kind":"$kind"}"""))
    private fun view(vararg items: TranscriptItem) = GoalRules.view(GoalRules.scan(items.toList()).records)

    @Test fun messagesLoseWhatIsMeantForPi() {
        fun read(kind: String, text: String) = GoalRules.message(kind, text)!!
        assertEquals(GoalMessage(GoalNews.Set, "Search works offline"), read("set", "Goal: Search works offline"))
        assertEquals(
            GoalMessage(GoalNews.Unmet, "Highlights are missing."),
            read("continue", "Goal not met yet: Highlights are missing.\nKeep working toward the goal: Search works offline\nin two lines"),
        )
        assertEquals(
            GoalMessage(GoalNews.Paused, "The user needs to open the app."),
            read("stopped", "Goal paused: The user needs to open the app. Reply to carry on, or /goal clear to drop it."),
        )
        assertEquals(GoalMessage(GoalNews.Met, "All found."), read("met", "Goal met: All found."))
        assertEquals(
            GoalMessage(GoalNews.Near, "\$9.12/\$10 · 1h5m"),
            read("continue", "Goal near its cost limit (\$9.12/\$10 · 1h5m): wrap up. Commit the work and write down the results."),
        )
        assertEquals(
            GoalMessage(GoalNews.Stopped, "20 checks (\$9.12 · 1h5m)"),
            read("stopped", "Goal stopped at 20 checks (\$9.12 · 1h5m) without being met: Search works offline"),
        )
    }

    @Test fun otherWordingIsShownWholeAndAnUnknownKindIsLeftAlone() {
        assertEquals(GoalMessage(GoalNews.Stopped, "Gave up."), GoalRules.message("stopped", "Gave up."))
        assertNull(GoalRules.message("later", "Goal: x"))
        assertNull(GoalRules.message(HookMessage("k", 0, "other", "Goal: x", json("""{"kind":"set"}"""))))
        assertNull(GoalRules.message(HookMessage("k", 0, "goal", "Goal: x")))
    }

    @Test fun aFreshGoalHasNoCheck() {
        val v = view(saved(0, 0.0), said("set", "Goal: Search works offline"))!!
        assertEquals("Search works offline", v.goal.text)
        assertNull(v.lastCheck)
        assertFalse(v.paused)
    }

    @Test fun theLastCheckAndItsPrice() {
        val v = view(
            saved(0, 0.0), said("set", "Goal: x"), saved(0, 3.0), saved(1, 3.5), said("continue", "Goal not met yet: first"),
            AssistantText(key = "a", ts = 0, text = "on it"), saved(1, 6.0), saved(2, 6.75), said("continue", "Goal not met yet: second", at = 9), saved(2, 8.0),
        )!!
        assertEquals("second", v.lastCheck!!.message.text)
        assertEquals(9, v.lastCheck!!.at)
        assertEquals(0.75, v.lastCheckCost!!, 1e-9)
        assertEquals(8.0, v.goal.cost, 1e-9)
    }

    @Test fun aNewGoalForgetsTheChecksOfTheOldOne() {
        val v = view(saved(1, 1.0), said("continue", "Goal not met yet: old"), saved(0, 0.0), said("set", "Goal: x"))!!
        assertNull(v.lastCheck)
    }

    @Test fun pausedUntilTheExtensionSaysSomethingElse() {
        val pause = arrayOf<TranscriptItem>(
            saved(0, 0.0), said("set", "Goal: x"), saved(0, 3.0), saved(0, 6.0), said("stopped", "Goal paused: You must look.", key = "p"),
        )
        assertTrue(view(*pause)!!.paused)
        assertEquals("p", GoalRules.scan(pause.toList()).pausedKey)
        assertFalse(view(*pause, saved(1, 7.0), said("continue", "Goal not met yet: y"))!!.paused)
        val stopped = pause.toList() + cleared()
        assertNull(GoalRules.view(GoalRules.scan(stopped).records))
        assertNull(GoalRules.scan(stopped).pausedKey)
    }

    @Test fun aMetGoalKnowsItsTimeAndChecks() {
        val scan = GoalRules.scan(
            listOf(saved(0, 0.0), said("set", "Goal: x"), saved(1, 2.0), saved(1, 2.5), cleared(), said("met", "Goal met: yes", at = 61_000, key = "met")),
        )
        assertNull(GoalRules.view(scan.records))
        assertEquals(GoalFacts("Search works offline", 60_000, 2), scan.facts["met"])
    }

    @Test fun theHostsRecordsReadLikeTheChat() {
        val records = GoalRules.records(json("""{"records":[
            {"type":"custom","customType":"goal","timestamp":"2026-12-24T12:00:00.000Z","data":{"turns":0,"maxTurns":20,"cost":1,"since":5}},
            {"type":"custom","customType":"goal","timestamp":"2026-12-24T12:00:01.000Z","data":{"condition":"g","turns":1,"maxTurns":30,"cost":1.5,"since":5,"maxCost":10,"maxTime":28800000}},
            {"type":"custom_message","customType":"goal","timestamp":"2026-12-24T12:00:02.000Z","content":"Goal not met yet: r","details":{"kind":"continue"}},
            {"type":"later"},7]}"""))
        val v = GoalRules.view(records)!!
        assertEquals(Goal("g", 1, 30, 1.5, 10.0, 5, 28_800_000), v.goal)
        assertEquals("r", v.lastCheck!!.message.text)
        assertEquals(0.5, v.lastCheckCost!!, 1e-9)
        assertTrue(GoalRules.records(json("{}")).isEmpty())
        assertNull(GoalRules.view(GoalRules.records(json("""{"records":[{"type":"custom","customType":"goal","data":null}]}"""))))
    }

    @Test fun theTerminalLineGivesTheRunningCost() {
        assertEquals(GoalLive(0.55), GoalRules.live("▸ Goal explore costs \$3 · 5m and more ... · \$0.55 · 6m"))
        assertEquals(GoalLive(9.12), GoalRules.live("▾ Goal · \$9.12/\$10 · 1h5m/8h"))
        assertEquals(GoalLive(null, checking = true), GoalRules.live("▸ Goal x · checking…"))
        assertEquals(GoalLive(), GoalRules.live("▸ Goal x · 6m"))
        assertEquals(GoalLive(), GoalRules.live(null))
    }

    @Test fun whatPiIsDoingComesBeforeWhatWasSaid() {
        val paused = GoalView(Goal("g"), paused = true)
        assertEquals(GoalPhase.Working, GoalRules.phase(paused, GoalLive(), streaming = true))
        assertEquals(GoalPhase.Checking, GoalRules.phase(paused, GoalLive(checking = true), streaming = false))
        assertEquals(GoalPhase.Paused, GoalRules.phase(paused, GoalLive(), streaming = false))
        assertEquals(GoalPhase.Waiting, GoalRules.phase(GoalView(Goal("g")), GoalLive(), streaming = false))
    }

    @Test fun limitsBecomeFlags() {
        assertEquals("a goal", GoalRules.arguments(" a goal ", null, null))
        assertEquals("--cost 10 --time 4h a\nb", GoalRules.arguments("a\nb", 10.0, 4 * GoalRules.HOUR))
        assertEquals("--cost 2.5 --time 90m --turns 50 g", GoalRules.arguments("g", 2.5, 90 * GoalRules.MINUTE, 50))
        assertEquals("clear.", GoalRules.arguments("clear", null, null))
    }
}

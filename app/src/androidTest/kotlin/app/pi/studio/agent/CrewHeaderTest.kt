package app.pi.studio.agent

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * openspec crew-in-the-row, on his real screen. The characters are private: they are drawn if somebody put them into the
 * app's cache as version "t1", else neutral icons stand there. Pictures are left in the app's files.
 */
@RunWith(AndroidJUnit4::class)
class CrewHeaderTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private var dark by mutableStateOf(true); private var scale by mutableStateOf(1f)

    private fun crew(vararg states: Pair<String, String>, mood: String = "idle", link: String = "live", room: String = "", more: String = "", waits: String = "") {
        val now = System.currentTimeMillis()
        val names = listOf("shellington" to "Shellington", "peso" to "Peso", "tweak" to "Tweak", "inkling" to "Professor Inkling", "finances" to "Dashi")
        val members = names.joinToString { (id, name) -> """{"id":"$id","name":"$name","role":"Work","artwork":"t1"}""" }
        val threads = states.reversed().joinToString { (who, state) -> """{"id":"cr-$who","who":"$who","title":"Work of $who","state":"$state","activity":"Reading","at":${now - 1000}${if (who == waits) ""","waits":true""" else ""}}""" }
        val rows = states.joinToString("") { (who, state) -> """,{"kind":"crew","id":"cr-$who","who":"$who","label":"Work of $who","state":"$state"}""" }
        val view = """{"kind":"agent","engine":"pi","now":$now,"id":"assistant","name":"Cpt. Barnacles","link":"$link","mood":"$mood","version":null,"openUrl":"","activity":null,"writing":"","unread":false,"unprompted":false,"finishedLongAt":null,"stopping":false,
            "messages":[{"id":"m1","seq":1,"role":"user","at":$now,"blocks":[{"kind":"text","text":"Is Saturday good for the lake, with the telescope?"}]},{"id":"m2","seq":2,"role":"agent","at":$now,"runId":"r","blocks":[{"kind":"text","text":"They are looking into it."}$rows]}$more],
            "waiting":[],"olderCursor":null,"artwork":"t1","driving":null,"model":null,$room"crew":{"team":true,"members":[$members],"threads":[$threads]}}"""
        on.runOnMainSync { AgentStore.receive(Json.parseToJsonElement(view).jsonObject) }
    }
    private fun start(vararg states: Pair<String, String>) {
        on.runOnMainSync { AgentStore.resetForTest(on.targetContext) }
        crew(*states)
        rule.setContent { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) { PiTheme(dark = dark) { InTabs() } } }
        rule.waitForIdle()
    }
    private fun picture(name: String) {
        rule.waitForIdle(); Thread.sleep(900); rule.waitForIdle(); val wide = on.targetContext.resources.configuration.screenWidthDp
        File(File(on.targetContext.filesDir, "crew-row").apply { mkdirs() }, "$name-$wide.png").outputStream().use { on.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun middle(tag: String) = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().let { (it.left.value + it.right.value) / 2 }
    private fun there(who: String) = rule.onAllNodesWithTag("crew-spot:$who").fetchSemanticsNodes().isNotEmpty()

    @Test fun theyStandAtEqualDistancesAndTeamStaysWhereItIs() {
        start(); picture("nobody"); val team = middle("agent-team"); val alone = middle("agent-who")
        for (n in 1..5) {
            val who = listOf("tweak", "peso", "shellington", "finances", "inkling").take(n)
            crew(*who.map { it to "running" }.toTypedArray()); rule.waitForIdle(); picture("at-work-$n")
            val places = listOf(middle("agent-who")) + who.take(4).map { middle("crew-spot:$it") }
            val steps = places.zipWithNext { a, b -> b - a }
            assertTrue("$places", steps.all { kotlin.math.abs(it - steps[0]) < 1f })
            if (n < 4) assertEquals("centred with $n", alone, (places.first() + places.last()) / 2, 1f)
            assertEquals(team, middle("agent-team"), 0.5f); assertTrue("$places $team", team - places.last() > steps[0] - 1f)
        }
        assertTrue(rule.onNodeWithTag("agent-team").fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription).toString().contains("1"))
        crew(); rule.waitForIdle(); Thread.sleep(500); rule.waitForIdle()
        assertTrue(!there("tweak")); assertEquals(alone, middle("agent-who"), 1f)
    }
    @Test fun marksLightLargeTextAndTrouble() {
        dark = false; start("tweak" to "running", "peso" to "needs_owner", "shellington" to "finished"); picture("marks-light")
        assertTrue("one that needs him is first", middle("crew-spot:peso") < middle("crew-spot:tweak"))
        rule.runOnIdle { scale = 1.5f }; picture("marks-large"); rule.runOnIdle { scale = 1f }
        crew("tweak" to "running", mood = "working"); rule.waitForIdle(); picture("he-works-too")
        crew("tweak" to "running", link = "unreachable"); rule.waitForIdle(); Thread.sleep(500); rule.waitForIdle()
        assertTrue("trouble comes first", !there("tweak")); rule.onNodeWithTag("agent-plate", useUnmergedTree = true).assertExists(); picture("trouble")
    }
    /** openspec one-room: who has the word is seen in the row, the thread and the message box. */
    @Test fun whoeverHasTheWordIsSeenEverywhereAndATapGivesIt() {
        val now = System.currentTimeMillis()
        fun said(id: String, seq: Double, role: String, who: String, block: String) = """,{"id":"$id","seq":$seq,"role":"$role","who":"$who","at":$now,"blocks":[$block]}"""
        fun words(t: String) = """{"kind":"text","text":"$t"}"""
        val tweak = said("turn:1", 2.60001, "agent", "", """{"kind":"turn","who":"tweak","thread":"cr-tweak","why":"answered"}""") + said("cr-tweak/1", 2.60002, "user", "tweak", words("Does it drain by itself?")) + said("cr-tweak/2", 2.60003, "agent", "tweak", words("Yes, with a hose."))
        val peso = tweak + said("turn:2", 2.60004, "agent", "", """{"kind":"turn","who":"peso","thread":"cr-peso","why":"took","keep":"cr-tweak"}""") + said("cr-peso/1", 2.60005, "user", "peso", words("And Saturday?")) + said("cr-peso/2", 2.60006, "agent", "peso", words("The lake. Leave at 9."))
        dark = false; start("tweak" to "finished", "peso" to "finished", "shellington" to "finished")
        crew("tweak" to "finished", "peso" to "finished", "shellington" to "finished", room = """"room":{"thread":"cr-tweak","who":"tweak"},""", more = tweak, waits = "shellington"); rule.waitForIdle(); picture("word-tweak")
        rule.onNodeWithTag("writes-to:tweak", useUnmergedTree = true).assertExists(); rule.onNodeWithTag("waits").assertExists(); rule.onNodeWithTag("turn:answered").assertExists()
        fun chosen(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected)
        assertEquals(true, chosen("crew-spot:tweak")); assertEquals(false, chosen("agent-who"))
        // Begun for Tweak: it stays his, although Peso has the word by now.
        rule.runOnIdle { AgentStore.edit("How lou") }
        crew("tweak" to "finished", "peso" to "finished", room = """"room":{"thread":"cr-peso","who":"peso"},""", more = peso); rule.waitForIdle(); picture("word-while-writing")
        rule.onNodeWithTag("writes-to:tweak", useUnmergedTree = true).assertExists(); assertEquals("cr-tweak", AgentStore.room?.thread); assertEquals("the row and the box agree", true, chosen("crew-spot:tweak"))
        rule.runOnIdle { AgentStore.edit("") }; rule.waitForIdle(); rule.onNodeWithTag("writes-to:peso", useUnmergedTree = true).assertExists(); rule.onNodeWithTag("turn:took-action").assertExists(); dark = true; picture("word-peso")
    }
    @Test fun aTapOpensTheConversation() {
        start("tweak" to "running"); rule.onNodeWithTag("crew-spot:tweak").performClick(); rule.waitForIdle(); picture("opened")
        assertTrue("his header is gone", rule.onAllNodesWithTag("agent-team").fetchSemanticsNodes().isEmpty() || on.targetContext.resources.configuration.screenWidthDp > 600)
    }
}

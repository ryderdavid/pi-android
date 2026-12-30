package app.pi.studio.agent

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The top of the assistant's chat on his real screen (openspec mocks-are-specs): the words and states of the signed-off board
 * `team-stack`. Each picture is left with the places of its parts under the board's names, for `design_board` compare. The
 * characters are private: they are drawn if somebody put them into the app's cache as version "t1", else neutral icons stand there.
 */
@RunWith(AndroidJUnit4::class)
class AgentTopTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private var dark by mutableStateOf(true)
    private val names = listOf("tweak" to "Tweak", "peso" to "Peso", "shellington" to "Shellington")
    private val jobs = mapOf("tweak" to "Quiet dehumidifier", "peso" to "Saturday at the lake", "shellington" to "Sky on Saturday")
    private val long = "Yes, Saturday is good for it. The sky clears around 8 and stays clear until about 2 in the morning, with little wind. It gets cold quickly by the water, so take the thick jackets.\\n\\nThis is the order I would go in:\\n\\n" +
        "- **9:00 PM, the Pleiades.** High in the south and easy with binoculars, so everybody sees something at once.\\n- **9:40 PM, Jupiter.** Two dark bands and all four large moons. Use the 10 mm eyepiece and wait a moment until it settles.\\n" +
        "- **10:40 PM, the Moon sets.** From here on it is really dark, and the faint ones are worth it.\\n- **11:00 PM, the Orion Nebula.** Start with the 25 mm eyepiece. The kids will see the four stars in the middle first.\\n\\n" +
        "Put the telescope outside at 8:15, so that it has cooled down when you begin. The east side of the lake has the darker sky, but the trees there hide everything below 20 degrees.\\n\\nIf clouds come in after all, Sunday is almost as good until midnight."

    /** [states]: running, needs_owner, finished, or waits for a result that he has not seen. [with]: who has the word. */
    private fun show(states: Map<String, String>, with: String = "", asked: Boolean = true) {
        val now = System.currentTimeMillis(); val then = now - 5 * 3600_000L
        val members = names.joinToString { (id, name) -> """{"id":"$id","name":"$name","role":"Work","artwork":"t1","pronouns":"${if (id == "tweak") "she" else "he"}"}""" }
        fun state(s: String) = if (s == "waits") "finished" else s
        val threads = names.filter { it.first in states }.asReversed().joinToString { (id, _) -> """{"id":"cr-$id","who":"$id","title":"${jobs[id]}","state":"${state(states.getValue(id))}","activity":"calendar","at":${now - 90_000}${if (states[id] == "waits") ""","waits":true""" else ""}}""" }
        fun text(t: String) = """{"kind":"text","text":"$t"}"""
        fun row(id: String, more: String = "") = """{"kind":"crew","id":"cr-$id","who":"$id","label":"${jobs[id]}","state":"${state(states[id] ?: "finished")}"$more}"""
        var seq = 0
        fun said(role: String, blocks: String, at: Long) = """{"id":"m${++seq}","seq":$seq,"role":"$role","at":$at,"runId":"r$seq","blocks":[$blocks]}"""
        val messages = buildList {
            add(said("user", text("And is the sky any good this weekend?"), then)); add(said("agent", text(long), then))
            if (asked) {
                add(said("user", text("Find me a quiet dehumidifier. And what could we do on Saturday, with the telescope?"), now))
                add(said("agent", text("Tweak looks for one, Peso plans the day, and Shellington checks the sky.") + states.keys.joinToString("") { "," + row(it) }, now))
            }
            if (with == "tweak") {
                add(said("agent", """{"kind":"turn","who":"tweak","thread":"cr-tweak","why":"answered"}""", now))
                add(said("agent", row("tweak", ""","report":true""") + "," + text("Two fit under the stairs. I’d take the 22-pint one: 42 dB, $189. The other is $30 cheaper, and you would hear it upstairs."), now))
            }
        }.joinToString()
        val room = if (with.isEmpty()) """{"thread":"","who":""}""" else """{"thread":"cr-$with","who":"$with"}"""
        val view = """{"kind":"agent","engine":"pi","now":$now,"id":"assistant","name":"Cpt. Barnacles","link":"live","mood":"idle","version":null,"openUrl":"","activity":null,"writing":"","unread":false,"unprompted":false,"finishedLongAt":null,"stopping":false,
            "messages":[$messages],"waiting":[],"olderCursor":null,"artwork":"t1","driving":null,"room":$room,"model":{"here":"Local","choices":[]},"crew":{"team":true,"members":[$members],"threads":[$threads]}}"""
        on.runOnMainSync { AgentStore.receive(Json.parseToJsonElement(view).jsonObject) }; rule.waitForIdle()
    }
    private fun start() {
        on.runOnMainSync { AgentStore.resetForTest(on.targetContext) }
        rule.setContent {
            // As on the owner's phone: Solarized, and Android's text one step smaller.
            val solarized = PiThemeStudio.masterPresets.first { it.id == "solarized" }; val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, 0.875f)) { PiTheme(dark = dark, palette = PiThemeStudio.synthesize(solarized.canvasFor(dark), solarized.accentHue)) { InTabs() } }
        }
    }
    private fun nodes(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    private fun box(tag: String): Rect? = nodes(tag).firstOrNull()?.boundsInWindow
    private val density get() = on.targetContext.resources.displayMetrics.density

    private fun keep(name: String) {
        rule.waitForIdle(); Thread.sleep(900); rule.waitForIdle()
        val dir = File(on.targetContext.filesDir, "team-stack").apply { mkdirs() }; val wide = on.targetContext.resources.configuration.screenWidthDp
        val shot = on.uiAutomation.takeScreenshot(); File(dir, "$name-$wide.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val feed = box("agent-feed"); val parts = LinkedHashMap<String, Rect>()
        fun put(id: String, r: Rect?) { if (r != null) parts[id] = r }
        put("chat", feed)
        // The board draws a line over the whole width of the conversation.
        for (n in nodes("agent-message:m4")) for ((who, _) in names) box("crew-row:cr-$who")?.let { put("line-$who", Rect(n.boundsInWindow.left, it.top, n.boundsInWindow.right, it.bottom)) }
        put("now-tweak", box("turn:answered"))
        val plate = box("agent-plate"); val disc = nodes("agent-disc").map { it.boundsInWindow }.filter { plate != null && it.top < plate.top && kotlin.math.abs(it.center.x - plate.center.x) < 3 * density }.minByOrNull { it.top }
        if (plate != null && disc != null) put("figure-" + (AgentStore.room?.who?.ifEmpty { null } ?: "captain"), Rect(plate.center.x - 95 * density, disc.top, plate.center.x + 95 * density, plate.bottom))
        put("team", box("agent-team")); put("waiting", box("crew-news")); put("composer", box("agent-box")); put("message", box("agent-input")); put("send", box("agent-send") ?: box("voice-talk"))
        for ((who, id) in listOf("assistant" to "menu-captain", "team" to "menu-team") + names.map { it.first to "menu-" + it.first }) put(id, box("team-menu:$who"))
        put("plate", plate); put("disc", disc)
        File(dir, "$name-$wide.json").writeText("""{"width":${shot.width / density},"height":${shot.height / density},"parts":[""" + parts.entries.joinToString(",") { (id, r) -> """{"id":"$id","x":${r.left / density},"y":${r.top / density},"w":${r.width / density},"h":${r.height / density}}""" } + "]}")
    }
    private fun chosen(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Selected) == true

    @Test fun theScreensOfTheBoard() {
        val one = mapOf("tweak" to "finished", "peso" to "running", "shellington" to "waits"); val many = mapOf("tweak" to "waits", "peso" to "needs_owner", "shellington" to "waits")
        start(); show(emptyMap(), asked = false); keep("alone"); assertTrue(nodes("crew-news").isEmpty())
        show(one, "tweak"); keep("one"); assertEquals("she is at the top, he came out", 1, nodes("crew-news:shellington").size); assertTrue(nodes("crew-news:tweak").isEmpty()); assertEquals(1, nodes("crew-busy").size)
        assertTrue("the line says it, and no heading does", nodes("crew-row:cr-tweak").size == 1)
        rule.onNodeWithTag("agent-team").performClick(); keep("menu"); assertTrue(chosen(rule.onNodeWithTag("team-menu:tweak").fetchSemanticsNode())); assertTrue(box("team-menu:shellington")!!.top < box("team-menu:tweak")!!.top)
        rule.onNodeWithTag("team-menu:assistant").performClick(); rule.waitForIdle(); assertEquals("", AgentStore.room?.who)
        show(many); keep("many"); val out = listOf("tweak", "shellington", "peso").map { box("crew-news:$it")!!.left }; assertEquals("who asks is next to the icon", out.sorted(), out)
        assertTrue("they stay clear of the figure", out[0] > box("agent-plate")!!.center.x + 28 * density)
        rule.onNodeWithTag("crew-news").performClick(); rule.waitForIdle(); rule.onNodeWithTag("team-menu:peso").performClick(); rule.waitForIdle(); assertEquals("peso", AgentStore.room?.who)
        dark = false; show(many); keep("light"); show(one, "tweak"); rule.onNodeWithTag("agent-team").performClick(); keep("lightmenu"); rule.onNodeWithTag("team-menu:tweak").performClick()
    }
    @Test fun theConversationRunsUpBehindTheHeader() {
        start(); show(mapOf("tweak" to "finished", "peso" to "running", "shellington" to "waits"), "tweak")
        rule.onNodeWithTag("agent-feed").performTouchInput { swipeDown(startY = height * 0.4f, endY = height * 0.75f, durationMillis = 400) }
        keep("scrolled"); assertEquals("nothing is cut off below the top of the screen", 0f, box("agent-feed")!!.top, 1f)
        rule.onNodeWithTag("crew-news").performClick(); rule.waitForIdle(); assertEquals("one alone comes at once", "shellington", AgentStore.room?.who)
    }
}

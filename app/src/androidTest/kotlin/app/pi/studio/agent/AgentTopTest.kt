package app.pi.studio.agent

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.studio.team.NameSheet
import app.pi.studio.team.TeamMember
import app.pi.studio.team.TeamState
import app.pi.studio.team.TeamStore
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import app.pi.ui.theme.PiTypographyProfile
import app.pi.ui.theme.PiUiScale
import app.pi.ui.theme.applyPiSystemBars
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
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
        val threads = names.filter { it.first in states }.asReversed().joinToString { (id, _) -> """{"id":"cr-$id","who":"$id","title":"${jobs[id]}","state":"${state(states.getValue(id))}","activity":"Reading the calendar","at":${now - 90_000}${if (states[id] == "waits") ""","waits":true""" else ""}}""" }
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
            "messages":[$messages],"waiting":[],"olderCursor":null,"artwork":"t1","driving":null,"room":$room,"files":true,"model":{"here":"","now":{"id":"c/o","name":"Opus 5.6"},"choices":[]},"made":true,"crew":{"team":true,"members":[$members],"threads":[$threads]}}"""
        on.runOnMainSync { AgentStore.receive(Json.parseToJsonElement(view).jsonObject) }; rule.waitForIdle()
    }
    /** As on the owner's phone: Solarized, Roboto, the app at its full size, and his system bars. */
    @androidx.compose.runtime.Composable private fun AsOnHisPhone(content: @androidx.compose.runtime.Composable () -> Unit) {
        val solarized = PiThemeStudio.masterPresets.first { it.id == "solarized" }
        PiTheme(dark = dark, palette = PiThemeStudio.synthesize(solarized.canvasFor(dark), solarized.accentHue), typographyProfile = PiTypographyProfile.build(proseFont = PiTypographyProfile.FONT_SYSTEM), content = content)
    }
    /** `-e phone owner`: an emulator with the size of the owner's phone also gets the height of its bars. Any other phone is taken as it is. */
    private val his = InstrumentationRegistry.getArguments().getString("phone") == "owner"
    @Before fun hisPhone() {
        was = PiUiScale.scalePercent; on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, PiUiScale.NATIVE_PERCENT) }
        rule.runOnUiThread {
            applyPiSystemBars(rule.activity.window, dark = true)
            // The bare window of a test is white, and would show between two parts.
            rule.activity.window.decorView.setBackgroundColor(0xFF002B36.toInt())
            val bars = WindowInsetsCompat.Type.systemBars()
            if (his) ViewCompat.setOnApplyWindowInsetsListener(rule.activity.findViewById(android.R.id.content)) { _, insets ->
                WindowInsetsCompat.Builder(insets).setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (39.5f * density).toInt(), 0, 0)).setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.NONE)
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, if (insets.getInsets(bars).bottom > 0) (47 * density).toInt() else 0)).build()
            }
        }
    }
    @After fun back() = on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, was) }
    private var was = PiUiScale.NATIVE_PERCENT
    private fun press(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun start() {
        on.runOnMainSync { AgentStore.resetForTest(on.targetContext) }
        rule.setContent { AsOnHisPhone { InTabs() } }
    }
    private fun nodes(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    /** On the screen, because a menu and a sheet are windows of their own. */
    private fun at(n: SemanticsNode) = n.positionOnScreen.let { Rect(it.x, it.y, it.x + n.size.width, it.y + n.size.height) }
    private fun box(tag: String): Rect? = nodes(tag).firstOrNull()?.let(::at)
    private val density get() = on.targetContext.resources.displayMetrics.density

    private fun keep(name: String) {
        rule.waitForIdle(); Thread.sleep(900); rule.waitForIdle()
        val dir = File(on.targetContext.filesDir, "team-stack").apply { mkdirs() }; val wide = on.targetContext.resources.configuration.screenWidthDp
        val shot = on.uiAutomation.takeScreenshot(); File(dir, "$name-$wide.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val feed = box("agent-feed"); val parts = LinkedHashMap<String, Rect>()
        fun put(id: String, r: Rect?) { if (r != null) parts[id] = r }
        put("chat", feed)
        // The board draws a line over the whole width of the conversation.
        for (n in nodes("agent-message:m4")) for ((who, _) in names) box("crew-row:cr-$who")?.let { put("line-$who", Rect(at(n).left, it.top, at(n).right, it.bottom)) }
        put("now-tweak", box("turn:answered"))
        // Its words stand 14 and 4 inside of it.
        val plate = box("agent-plate")?.let { Rect(it.left - 14 * density, it.top - 4 * density, it.right + 14 * density, it.bottom + 4 * density) }; val disc = nodes("agent-disc").map(::at).filter { plate != null && it.top < plate.top && kotlin.math.abs(it.center.x - plate.center.x) < 3 * density }.minByOrNull { it.top }
        if (plate != null && disc != null) put("figure-" + (AgentStore.room?.who?.ifEmpty { null } ?: "captain"), Rect(plate.center.x - 95 * density, disc.top, plate.center.x + 95 * density, plate.bottom))
        // The board gives him 60 from his chevron on; what can be pressed begins at the edge of the screen.
        box("back-to-assistant")?.let { put("figure-captain", Rect(it.left + 12 * density, it.top, it.right, it.bottom)) }
        put("team", box("agent-team")); put("waiting", box("crew-news")); put("composer", box("agent-box")); 
        // The board has what can be pressed, 48 high; the app draws the button in the middle of that.
        fun pressed(r: Rect?, wide: Boolean = false) = r?.let { val h = 24 * density; if (wide) Rect(it.left, it.center.y - h, it.right, it.center.y + h) else Rect(it.center.x - h, it.center.y - h, it.center.x + h, it.center.y + h) }
        put("message", pressed(box("agent-input"), wide = true)); put("send", pressed(box("agent-send") ?: box("voice-talk")))
        for ((who, id) in listOf("assistant" to "menu-captain", "team" to "menu-team") + names.map { it.first to "menu-" + it.first }) put(id, box("team-menu:$who"))
        put("plate", plate); put("disc", disc)
        val bars = androidx.core.view.ViewCompat.getRootWindowInsets(rule.activity.window.decorView)!!.getInsets(WindowInsetsCompat.Type.systemBars())
        File(dir, "$name-$wide.json").writeText("""{"width":${shot.width / density},"height":${shot.height / density},"top":${if (his) 39.5f else bars.top / density},"bottom":${if (his) 47f else bars.bottom / density},"fontScale":${on.targetContext.resources.configuration.fontScale},"parts":[""" + parts.entries.joinToString(",") { (id, r) -> """{"id":"$id","x":${r.left / density},"y":${r.top / density},"w":${r.width / density},"h":${r.height / density}}""" } + "]}")
    }
    private fun chosen(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Selected) == true

    @Test fun theScreensOfTheBoard() {
        val one = mapOf("tweak" to "finished", "peso" to "running", "shellington" to "waits"); val many = mapOf("tweak" to "waits", "peso" to "needs_owner", "shellington" to "waits")
        start(); show(emptyMap(), asked = false); keep("alone"); assertTrue(nodes("crew-news").isEmpty())
        show(one, "tweak"); keep("one"); assertEquals("she is at the top, he came out", 1, nodes("crew-news:shellington").size); assertTrue(nodes("crew-news:tweak").isEmpty()); assertEquals(1, nodes("crew-busy").size)
        assertTrue("the line says it, and no heading does", nodes("crew-row:cr-tweak").size == 1)
        press("agent-team"); keep("menu"); assertTrue(chosen(rule.onNodeWithTag("team-menu:tweak").fetchSemanticsNode())); assertTrue(box("team-menu:shellington")!!.top < box("team-menu:tweak")!!.top)
        press("team-menu:tweak")
        show(many); keep("many"); val out = listOf("tweak", "shellington", "peso").map { box("crew-news:$it")!!.left }; assertEquals("who asks is next to the icon", out.sorted(), out)
        assertTrue("they stay clear of the figure", out[0] > box("agent-plate")!!.center.x + 28 * density)
        dark = false; show(many); keep("light"); show(one, "tweak"); press("agent-team"); keep("lightmenu"); press("team-menu:tweak")
    }
    @Test fun theConversationRunsUpBehindTheHeader() {
        start(); show(mapOf("tweak" to "finished", "peso" to "running", "shellington" to "waits"), "tweak")
        rule.onNodeWithTag("agent-feed").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 330f * density) }; rule.waitForIdle()
        keep("scrolled"); assertEquals("nothing is cut off below the top of the screen", 0f, box("agent-feed")!!.top, 1f); assertTrue("it can be scrolled", nodes("agent-message:m3").first().let(::at).top > 0)
    }
    @Test fun aTapGivesTheWord() {
        val members = names.map { (id, name) -> CrewMember(id, name, "Work", "t1") }; val asked = mutableListOf<String>()
        fun t(who: String, state: String, waits: Boolean = false) = CrewThread("cr-$who", who, "Work", state, at = System.currentTimeMillis(), waits = waits)
        var crew by mutableStateOf(AgentCrew(members, listOf(t("shellington", "finished", true), t("tweak", "finished")), team = true)); var room by mutableStateOf<AgentRoom?>(AgentRoom("cr-tweak", "tweak")); var team = 0; val opened = mutableListOf<String>()
        rule.setContent { AsOnHisPhone { AgentTop(AgentPlate("Cpt. Barnacles", AgentPlate.Tone.Name), "Cpt. Barnacles", AgentPose.Idle, small = false, crew = crew, room = room, onHim = { opened += "him" }, onOpen = { opened += it }, onTeam = { team++ }, onTurn = { asked += it }) } }
        press("crew-news"); assertEquals("one alone comes at once", listOf("cr-shellington"), asked)
        press("agent-team"); press("team-menu:tweak"); assertEquals("he is with her already", 1, asked.size)
        press("agent-team"); press("team-menu:assistant"); press("agent-team"); press("team-menu:peso"); assertEquals(listOf("cr-shellington", "", "peso"), asked)
        press("agent-team"); press("team-menu:team"); assertEquals(1, team); press("agent-who"); assertEquals(listOf("cr-tweak"), opened)
        rule.runOnIdle { crew = crew.copy(threads = crew.threads + t("peso", "needs_owner")) }; rule.waitForIdle(); press("crew-news"); assertEquals("several open the list", 3, asked.size); press("team-menu:peso"); assertEquals("cr-peso", asked.last())
        // A Mac that cannot do this yet: the team as before, and a conversation of his own.
        rule.runOnIdle { room = null; crew = crew.copy(threads = listOf(t("peso", "needs_owner"))) }; rule.waitForIdle(); press("agent-team"); assertEquals(2, team); press("crew-news"); assertEquals("cr-peso", opened.last()); press("agent-who"); assertEquals("him", opened.last())
    }
    /** The board `captain-top-left`, direction c. */
    @Test fun theAssistantWaitsAtTheTopLeft() {
        val two = mapOf("tweak" to "finished", "peso" to "needs_owner", "shellington" to "waits")
        start(); show(emptyMap(), asked = false); assertTrue("he stands in the middle", nodes("back-to-assistant").isEmpty())
        show(mapOf("tweak" to "finished", "peso" to "running", "shellington" to "waits"), "tweak"); keep("back-one"); assertEquals(1, nodes("back-to-assistant").size)
        show(two, "tweak"); keep("back-two"); dark = false; keep("back-light")
    }
    /** On the way he is one figure: it begins where he stands in the middle, and ends at the top left. */
    @Test fun heWalksThereAndBack() {
        val crew = AgentCrew(names.map { (id, name) -> CrewMember(id, name, "Work", "t1") }, listOf(CrewThread("cr-tweak", "tweak", "Work", "finished", at = 1)), team = true)
        on.runOnMainSync { AgentStore.resetForTest(on.targetContext) }; start(); show(emptyMap(), asked = false)
        var room by mutableStateOf(AgentRoom()); var small by mutableStateOf(false); var mood by mutableStateOf("idle"); val asked = mutableListOf<String>()
        rule.runOnUiThread { rule.activity.setContent { AsOnHisPhone { AgentTop(AgentPlate("Cpt. Barnacles", AgentPlate.Tone.Name), "Cpt. Barnacles", AgentPose.Idle, small = small, crew = crew, room = room, onHim = { }, onOpen = { }, onTeam = { }, onTurn = { asked += it; room = AgentRoom() }, own = mood) } } }
        rule.waitForIdle()
        /** His circle, or his picture where he has none. The one that walks is the last. */
        fun middle(tag: String) = nodes(tag).last().boundsInRoot
        for (typing in listOf(false, true)) {
            rule.runOnIdle { small = typing }; rule.waitForIdle()
            val what = if (typing) "agent-character" else "agent-disc"
            fun find(n: SemanticsNode): SemanticsNode? {
                if (n.config.getOrNull(SemanticsProperties.TestTag) == what) return n
                for (c in n.children) find(c)?.let { return it }
                return null
            }
            fun him() = find(nodes("back-to-assistant").single())!!.boundsInRoot
            val stood = middle(what)
            rule.mainClock.autoAdvance = false
            rule.runOnUiThread { room = AgentRoom("cr-tweak", "tweak") }; rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame()
            val begins = him(); val xs = mutableListOf(begins.center.x)
            repeat(30) { rule.mainClock.advanceTimeByFrame(); xs += him().center.x }
            rule.mainClock.autoAdvance = true; rule.waitForIdle()
            assertEquals("he begins where he stood", stood.center.x, begins.center.x, 14 * density); assertEquals(stood.center.y, begins.center.y, 3 * density); assertEquals(stood.width, begins.width, 4 * density)
            assertEquals("and only goes to the left", xs.sortedDescending(), xs); val top = nodes("back-to-assistant").single().boundsInRoot
            assertEquals(50 * density, him().center.x - top.left, 1.5f * density); if (!typing) assertEquals(44 * density, him().width, 1.5f * density)
            assertTrue("large enough to press", top.width >= 48 * density && top.height >= 47.5f * density)
            assertTrue(nodes("assistant-busy").isEmpty()); rule.runOnIdle { mood = "working" }; rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(100); assertEquals("he works", 1, nodes("assistant-busy").size); rule.runOnUiThread { mood = "idle" }; rule.mainClock.advanceTimeBy(100); rule.mainClock.autoAdvance = true
            // The ring is not on the board, so there is a picture of it.
            rule.runOnIdle { mood = "working" }; keep(if (typing) "back-typing" else "back-ring"); rule.runOnIdle { mood = "idle" }
            press("back-to-assistant"); assertEquals("", asked.last()); rule.waitForIdle(); assertTrue("he is in the middle again", nodes("back-to-assistant").isEmpty())
            assertEquals(stood.center.x, middle(what).center.x, 1f)
        }
    }
    /** The board `pronouns`: one more row in the sheet that is there. */
    @Test fun pronounsStandInNameAndRole() {
        val she = TeamMember(id = "tweak", name = "Tweak", role = "House and workshop", `when` = "Repairs", text = "Measures first.", base = "b", artwork = "t1", pronouns = "she")
        on.runOnMainSync { AgentStore.resetForTest(on.targetContext); TeamStore.showForTest(TeamState(members = listOf(she))) }
        var shown by mutableStateOf(she)
        rule.setContent {
            AsOnHisPhone { androidx.compose.runtime.key(shown) { NameSheet(shown) { } } }
        }
        fun measure(name: String) {
            rule.waitForIdle(); Thread.sleep(2500); rule.waitForIdle(); val wide = on.targetContext.resources.configuration.screenWidthDp; val dir = File(on.targetContext.filesDir, "team-stack").apply { mkdirs() }
            val shot = on.uiAutomation.takeScreenshot(); File(dir, "$name-$wide.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
            fun field(tag: String) = box(tag)!!.let { Rect(it.left, it.bottom - 44 * density, it.right, it.bottom) }
            val row = box("team-pronouns")!!; val label = rule.onAllNodesWithText("Pronouns", useUnmergedTree = true).fetchSemanticsNodes().single().let(::at)
            val parts = mapOf("name" to field("team-name"), "role" to field("team-role"), "pronouns" to Rect(row.left, label.top, row.right, row.bottom), "save" to box("team-save")!!)
            File(dir, "$name-$wide.json").writeText("""{"width":${shot.width / density},"parts":[""" + parts.entries.joinToString(",") { (id, r) -> """{"id":"$id","x":${r.left / density},"y":${r.top / density},"w":${r.width / density},"h":${r.height / density}}""" } + "]}")
        }
        measure("sheet"); fun saves() = rule.onNodeWithTag("team-save").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Disabled) == null
        assertTrue("nothing is changed yet", !saves()); rule.onNodeWithText("They / them").performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle(); assertTrue(saves()); rule.onNodeWithText("She / her").performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle(); assertTrue(!saves())
        dark = false; measure("sheetlight")
        rule.runOnIdle { shown = she.copy(pronouns = null) }; rule.waitForIdle(); assertTrue("a Mac that cannot keep it", nodes("team-pronouns").isEmpty())
    }
}

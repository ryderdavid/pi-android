package app.pi.studio

import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.agent.AgentPose
import app.pi.studio.agent.AgentRules
import app.pi.studio.agent.AgentStore
import app.pi.ui.NavRequest
import app.pi.ui.PiSessionViewModel
import org.json.JSONObject
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performTextClearance
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * openspec add-agent-chat with real taps, against `LAB_AGENT=1 node pi-remote-daemon/scripts/idea-lab.ts 4299`.
 * Opt-in (`-e agentLab yes`), after pairing with StudioPairingTest. `adb reverse` ports 4299 and 4300.
 */
@RunWith(AndroidJUnit4::class)
class AgentLiveTest {
    @get:Rule val compose = createEmptyComposeRule()
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var vm: PiSessionViewModel
    private val target get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun lab(word: String): JSONObject {
        val c = URL("http://127.0.0.1:4300/$word").openConnection() as HttpURLConnection
        return c.inputStream.bufferedReader().readText().let { JSONObject(it) }.also { c.disconnect() }
    }
    private fun until(what: String, ms: Long = 20_000, test: () -> Boolean) = try {
        compose.waitUntil(ms) { test() }
    } catch (e: Throwable) {
        shot("agent-failed"); throw AssertionError("Never: $what. view=${AgentStore.view} outbox=${AgentStore.outbox}", e)
    }
    private fun there(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun says(text: String) = compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun plate() = compose.onAllNodes(hasTestTag("agent-plate"), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        ?.children?.firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
    private fun pose() = AgentRules.pose(AgentStore.view, AgentStore.heard)
    private fun input() = compose.onNodeWithTag("agent-input")
    private fun shot(name: String) {
        repeat(4) { compose.waitForIdle(); Thread.sleep(200) } // Compose draws only while the test waits for it.
        val i = InstrumentationRegistry.getInstrumentation()
        File(i.targetContext.filesDir, "$name.png").outputStream().use { i.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun back() { InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK) }
    /** The keyboard has stopped moving, so that a tap lands on what it was meant for. */
    private fun settled() {
        fun at() = compose.onNodeWithTag("agent-send").fetchSemanticsNode().boundsInRoot
        var last = at(); var still = 0
        while (still < 4) { Thread.sleep(100); compose.waitForIdle(); val now = at(); still = if (now == last) still + 1 else 0; last = now }
    }
    private fun hideKeyboard() {
        scenario.onActivity { androidx.core.view.WindowCompat.getInsetsController(it.window, it.window.decorView).hide(androidx.core.view.WindowInsetsCompat.Type.ime()) }
        Thread.sleep(500); compose.waitForIdle()
    }
    private fun sessions() { scenario.onActivity { vm.requestNav(NavRequest.SessionList) }; until("agent in Sessions") { there("agent-session") } }
    private fun open() { sessions(); compose.onNodeWithTag("agent-session").performClick(); until("agent chat") { there("agent-screen") && AgentStore.view?.link == "live" } }
    private fun notices() = target.getSystemService(NotificationManager::class.java).activeNotifications.filter { it.tag?.startsWith("chat:agent:") == true }

    @Before fun start() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("agentLab") == "yes")
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(target.packageName, "android.permission.POST_NOTIFICATIONS")
        lab("reset")
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
        until("the agent is known", 90_000) { AgentStore.summary?.link == "live" }
        // What an earlier test left is brought back once the Mac is known, as it should be.
        scenario.onActivity { AgentStore.edit(""); AgentStore.outbox.forEach { o -> AgentStore.discard(o.id) } }
    }
    @After fun end() { if (::scenario.isInitialized) { lab("reset"); runCatching { scenario.close() } } } // A tapped notification brings the activity forward itself, which the scenario does not expect.

    @Test fun heSpeaksFirst_isAnnouncedOnce_andReadingClearsIt() {
        lab("greet")
        until("one notification") { notices().size == 1 }
        sessions()
        compose.onNodeWithTag("agent-session").assertTextContains("Test Agent")
        assertTrue(says("A seat opened up"))
        shot("agent-sessions")
        compose.onNodeWithTag("agent-session").performClick()
        until("message") { there("agent-screen") && says("A seat opened up") }
        until("read here") { notices().isEmpty() && AgentStore.summary?.attention == null }
        assertFalse("read in Rakazo", lab("state").getBoolean("unread"))
        lab("ask")
        until("options") { there("agent-option:c1") }
        assertEquals(AgentPose.Ask, pose())
        Thread.sleep(1500)
        assertEquals("nothing is announced for what is on screen", 0, notices().size)
        shot("agent-chat")
        // A waiting card stays wanted after its chat was read.
        scenario.onActivity { vm.requestNav(NavRequest.Chat) }
        until("still wanted") { !there("agent-screen") && AgentStore.summary?.attention?.kind == "question" }
        assertEquals("seen once is not announced again", 0, notices().size)
        lab("approve")
        until("the next one is announced") { notices().size == 1 }
        // Tapping the notification opens his chat.
        notices().single().notification.contentIntent.send()
        until("opened from the notification") { there("agent-screen") }
    }

    @Test fun aChoiceIsRecordedOnce() {
        open(); lab("ask")
        until("options") { there("agent-option:c2") }
        compose.onNodeWithTag("agent-option:c2").performClick()
        until("recorded") { lab("state").getJSONArray("applied").length() == 1 && AgentStore.view?.mood != "needs_you" }
        for (option in listOf("c1", "c2", "c3")) compose.onNodeWithTag("agent-option:$option").assertIsNotEnabled()
        shot("agent-answered")
    }

    /** openspec agent-rich-replies. */
    @Test fun aCardIsAnswered_becomesAReceipt_andStaysAnswered() {
        open(); lab("card")
        until("card") { there("agent-card") && says("Pine Lodge") && says("Dark sky") }
        assertFalse("never its source", says("createSurface"))
        assertTrue(says("The lodge is the quieter one"))
        shot("agent-card")
        compose.onNodeWithText("Old Mill", useUnmergedTree = true).performClick()
        until("chosen") { says("Use Old Mill") }
        compose.onNodeWithText("Use Old Mill", useUnmergedTree = true).performClick()
        until("he has the answer") { lab("state").getJSONArray("sent").length() == 1 }
        val sent = lab("state").getJSONArray("sent").getString(0)
        assertTrue(sent, sent.startsWith("A2UI action: ") && "shortlist.submit" in sent && "stay1" in sent && "Old Mill" in sent)
        until("receipt") { AgentStore.history.messages.lastOrNull()?.blocks?.singleOrNull()?.kind == "receipt" && !says("A2UI action") }
        shot("agent-card-answered")
        scenario.recreate(); open()
        until("still answered") { says("Old Mill") && !says("Use ") }
        assertEquals("once", 1, lab("state").getJSONArray("sent").length())
        shot("agent-card-reopened")
        // Another answer replaces the first one and says so.
        compose.onNodeWithText("Change", useUnmergedTree = true).performClick()
        until("open again") { says("Use Old Mill") }
        compose.onNodeWithText("Pine Lodge", useUnmergedTree = true).performClick()
        until("chosen") { says("Use Pine Lodge") }
        compose.onNodeWithText("Use Pine Lodge", useUnmergedTree = true).performClick()
        until("replaced") { lab("state").getJSONArray("sent").let { it.length() == 2 && "\"replaces\":" in it.getString(1) && "Pine Lodge" in it.getString(1) } }
        until("both receipts") { AgentStore.history.messages.count { it.blocks.singleOrNull()?.kind == "receipt" } == 2 }
        shot("agent-card-changed")
    }

    @Test fun aPickIsHisNextMessage_andABrokenCardWaitsForTheOwner() {
        open(); lab("pick")
        until("options") { says("Saturday") }
        shot("agent-pick")
        compose.onNodeWithText("Saturday", useUnmergedTree = true).performClick()
        until("can be sent") { says("Sends as your reply") }
        compose.onNodeWithText("Send", useUnmergedTree = true).performClick()
        until("sent") { lab("state").getJSONArray("sent").let { it.length() == 1 && "Saturday" in it.getString(0) } }
        shot("agent-picked")
        lab("broken")
        until("told") { AgentStore.history.messages.lastOrNull()?.mine == false }
        Thread.sleep(2500); shot("agent-broken")
        assertEquals("nothing is sent by itself", 1, lab("state").getJSONArray("sent").length())
        compose.onNodeWithText("Try again", useUnmergedTree = true).performClick()
        until("asked again") { lab("state").getJSONArray("sent").let { it.length() == 2 && it.getString(1).startsWith("A2UI error: ") } }
        until("no source in the chat") { !says("A2UI error") }
    }

    /** Pin 8 of the example as a share of the screen: the same arithmetic the map uses, with the panel measured. */
    private val pin8: Pair<Float, Float> get() {
        val d = target.resources.displayMetrics.density
        val screen = compose.onNodeWithTag("map-screen").fetchSemanticsNode().size
        val top = compose.onNodeWithTag("map-panel").fetchSemanticsNode().layoutInfo.density.density * 104f / d; val bottom = screen.height / d - compose.onNodeWithTag("map-panel").fetchSemanticsNode().positionInRoot.y / d
        val w = screen.width / d; val h = screen.height / d - top - bottom
        val all = AgentStore.history.messages.last().blocks.first { "places1" in it.text }.text.lines().first { it.startsWith("{") }
        val list = JSONObject(all).getJSONObject("createSurface").getJSONObject("dataModel").getJSONArray("places")
        val places = app.pi.ui.a2ui.EverydayLogic.places(List(list.length()) { kotlinx.serialization.json.Json.parseToJsonElement(list.getJSONObject(it).toString()) as kotlinx.serialization.json.JsonObject })
        val p = places[7]; val (x, y) = app.pi.ui.map.PiMapMath.project(p.lat!!, p.lng!!, app.pi.ui.map.PiMapMath.fit(places, w, h, 36f)!!, w, h)
        return x / w to (y + top) * d / screen.height
    }
    private fun sent(): List<String> = lab("state").getJSONArray("sent").let { a -> List(a.length()) { a.getString(it) } }
    private fun tap(tag: String) { runCatching { compose.onNodeWithTag(tag).performScrollTo() }; compose.onNodeWithTag(tag).performClick() }

    /** openspec agent-everyday-cards: a real map from the real source. */
    @Test fun aMapOpens_aPinIsChosen_andAQuestionReachesHim() {
        open(); lab("everyday-places")
        until("card") { there("map-picture") && says("Arizona Science Center") }
        assertTrue("the source is credited", says("OpenStreetMap"))
        Thread.sleep(6000); shot("every-places")
        assertFalse("the picture arrived", says("didn’t load"))
        compose.onNodeWithTag("map-picture").performClick()
        until("map") { there("map-screen") && says("Live bat feeding") }
        Thread.sleep(6000); shot("every-map")
        compose.onNodeWithTag("map-add").performClick()
        compose.onNodeWithText("Free").performClick()
        until("filtered to two") { (says("1 of 2") || says("2 places")) && says("Rio Salado trails") }
        Thread.sleep(2500); shot("every-map-free")
        compose.onNodeWithText("Free").performClick()
        until("all again, on the same place") { (says("5 of 10") || !says("2 places") && there("place:9")) && says("Flat, easy trails") }
        // A pin on the map itself: 8 lies alone. Beside the list, its row is tapped instead.
        if (!there("map-panel")) compose.onNodeWithTag("place:8").performClick()
        else compose.onNodeWithTag("map-screen").performTouchInput { click(androidx.compose.ui.geometry.Offset(pin8.first * width, pin8.second * height)) }
        until("the pin is chosen") { says("rides are") }
        Thread.sleep(1500); shot("every-map-pin")
        compose.onNodeWithTag("map-ask").performTextInput("Is there parking?")
        shot("every-map-ask")
        compose.onNodeWithTag("map-send").performClick()
        until("asked about that place, and back in the chat") { !there("map-screen") && sent().singleOrNull()?.endsWith(": Is there parking?") == true }
        tap("places-plan")
        until("planned with the added one") { sent().size == 2 && "places.plan" in sent()[1] && "\"sci\"" in sent()[1] }
        assertTrue("the map stays", there("map-picture"))
    }

    @Test fun withoutNetwork_theListStays_andTheMapCanBeTriedAgain() {
        val shell = { c: String -> InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(c).close() }
        // Samsung puts a page of its settings in front when the network goes.
        fun front() { shell("am start --activity-reorder-to-front -n ${target.packageName}/app.pi.MainActivity"); Thread.sleep(1500) }
        target.filesDir.listFiles()?.filter { it.name.startsWith("mbgl-offline") }?.forEach { it.delete() }
        app.pi.ui.map.PiMapPictures.clear()
        try {
            shell("svc wifi disable"); shell("svc data disable"); Thread.sleep(3000)
            front()
            open(); lab("everyday-places")
            until("says so", 40_000) { says("didn’t load") }
            shot("every-offline")
            assertTrue(says("Arizona Science Center"))
        } finally { shell("svc wifi enable"); shell("svc data enable") }
        Thread.sleep(6000); front()
        compose.onNodeWithText("didn’t load", substring = true).performClick()
        until("loaded", 40_000) { !says("didn’t load") }
        Thread.sleep(3000); shot("every-online")
    }

    @Test fun waiting_eachRowIsAnswered_andRemembersIt() {
        open(); lab("everyday-waiting")
        until("card") { there("waiting-nudge") }
        shot("every-waiting"); tap("waiting-nudge")
        until("noted in the row") { sent().size == 1 && says("Draft asked for") }
        assertTrue("\"act\":\"nudge\"" in sent()[0] && "\"id\":\"quote\"" in sent()[0])
        tap("waiting:ship")
        until("on hold offers no nudge") { there("waiting-drop") && !there("waiting-nudge") }
        tap("waiting-drop")
        until("second") { sent().size == 2 && says("Dropped") }
        scenario.recreate(); open()
        until("still there after a restart") { says("Draft asked for") && says("Dropped") && says("2 open") }
        shot("every-waiting-done")
    }

    @Test fun theOtherCards_sendWhatTheyShow() {
        open()
        fun card(name: String, shown: String, act: () -> Unit, vararg expect: String) {
            lab("everyday-$name"); until(name) { says(shown) }; hideKeyboard()
            shot("every-$name"); val before = sent().size; act()
            until("$name sent") { sent().size == before + 1 }
            for (e in expect) assertTrue("$name: ${sent().last()}", e in sent().last())
            lab("reset"); until("cleared") { AgentStore.history.messages.isEmpty() }
        }
        card("buy", "You’d pay", {
            compose.onNodeWithTag("buy-total").assertTextContains("$70.20")
            compose.onNodeWithText("Open studio until 6 PM", substring = true).performClick()
            compose.onNodeWithTag("buy-total").assertTextContains("$105.20")
            tap("buy-next")
        }, "\"total\":105.2", "after")
        card("offers", "Mini PC", { compose.onNodeWithText("Casey").performClick(); tap("offers-reply") }, "\"id\":\"c\"")
        card("week", "Parade", {
            tap("day:2026-12-31"); compose.onNodeWithText("Taylor").performClick()
            until("two left") { says("2 days open") }; shot("every-week-picked"); tap("week-use")
        }, "\"2026-12-31\":\"Taylor\"", "\"open\":[\"2026-12-28\",\"2026-12-29\"]")
        card("deadline", "Renew the garden plot", { tap("deadline-lapse") }, "deadline.lapse")
        card("watch", "Footbridge", { compose.onNodeWithText("Daily").performClick(); compose.onNodeWithText("The plan is approved").performClick(); tap("watch-start") }, "\"every\":\"daily\"", "\"triggers\":[\"hearing\"]")
        card("watch-hit", "February 9", { tap("watch-stop") }, "watch.stop")
        card("proof", "seen it at your bank", { tap("proof-check") }, "proof.check")
        card("trip", "Lisbon", { tap("trip-fix") }, "\"id\":\"ride\"")
        card("dayout", "Hole-in-the-Rock", { tap("day-use") }, "\"rio\"")
    }

    @Test fun anApprovalAppliesOnlyToWhatIsShown() {
        open(); lab("approve")
        until("card") { there("agent-approve") }
        assertTrue(says("ana@example.test") && says("January planning"))
        assertFalse("nothing reaches past this action", says("Always"))
        shot("agent-ask")
        lab("change") // The phone still shows the earlier one.
        compose.onNodeWithTag("agent-approve").performClick()
        until("told that it changed or shown the new one") { lab("state").getJSONArray("applied").length() == 0 && there("agent-approve") }
        Thread.sleep(800)
        assertEquals(0, lab("state").getJSONArray("applied").length())
        compose.onNodeWithTag("agent-refuse").performClick()
        until("refused") { says("Nothing was done") }
        assertEquals("deny", lab("state").getJSONArray("applied").getJSONObject(0).getString("answer"))
        assertFalse(there("agent-approve"))
    }

    @Test fun anOrdinaryToolCanBeAllowedForGood() {
        open(); lab("tool")
        until("card") { there("agent-always") }
        shot("agent-always")
        compose.onNodeWithTag("agent-always").performClick()
        until("said so") { says("This tool is always allowed now.") }
        assertEquals("always", lab("state").getJSONArray("applied").getJSONObject(0).getString("answer"))
        assertFalse(there("agent-approve"))
    }

    @Test fun aMessageWrittenOfflineIsSentOnceWhenTheConnectionReturns() {
        open(); lab("down")
        until("trouble in words") { plate()?.startsWith("Can’t reach") == true }
        assertEquals(AgentPose.Sad, pose())
        input().performTextInput("Tell her yes, 6 to midnight")
        settled()
        compose.onNodeWithTag("agent-send").performClick()
        until("marked as not sent") { there("agent-unsent") }
        hideKeyboard()
        shot("agent-offline")
        assertEquals(0, lab("state").getJSONArray("sent").length())
        // It survives the app going away.
        scenario.recreate()
        until("still there") { there("agent-unsent") }
        lab("up")
        until("sent", 40_000) { lab("state").getJSONArray("sent").length() == 1 && !there("agent-outgoing") }
        assertEquals("Tell her yes, 6 to midnight", lab("state").getJSONArray("sent").getString(0))
        lab("reply"); until("answered") { says("Dropped it") }
    }

    @Test fun workIsVisibleAndCanBeStopped() {
        open()
        input().performTextInput("Is anything in the way on Sunday?")
        shot("agent-typing")
        compose.onNodeWithTag("agent-send").performClick()
        until("sent") { lab("state").getJSONArray("sent").length() == 1 }
        hideKeyboard()
        lab("work"); until("in words") { plate() == "Checking three calendars" }
        assertEquals(AgentPose.Work, pose())
        lab("say"); until("as it is written") { says("and the forecast.") }
        shot("agent-working")
        compose.onNodeWithTag("agent-stop").performClick()
        until("says it stopped") { there("agent-note:stopped") }
        assertEquals("cancelled", lab("state").getJSONArray("runs").getString(0))
        lab("long"); until("long work") { pose() == AgentPose.Work }
        lab("finish"); until("celebrates") { pose() == AgentPose.Done && says("Nothing is in the way") }
        lab("fail"); until("failure") { there("agent-note:failed") }
    }

    @Test fun hisPageOpensAndTheConversationComesBackAsItWas() {
        lab("many"); open()
        until("history") { says("Earlier message 120") }; val page = AgentStore.history.messages.size
        repeat(12) { compose.onNodeWithTag("agent-feed").performTouchInput { swipeDown(startY = centerY * 0.8f, endY = bottom - 10f) } }
        until("older pages") { AgentStore.history.messages.size > page + 20 }
        val order = AgentStore.history.messages.map { it.seq }
        assertEquals(order.sorted().distinct(), order)
        compose.waitForIdle()
        fun visible() = compose.onAllNodes(SemanticsMatcher("message") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("agent-message:") == true }).fetchSemanticsNodes()
            .associate { it.config[SemanticsProperties.TestTag] to it.boundsInRoot.top }
        input().performTextInput("a draft")
        hideKeyboard(); Thread.sleep(800)
        val before = visible(); assertTrue(before.isNotEmpty())
        lab("approve")
        Thread.sleep(1200)
        assertEquals("a new message does not move what is being read", before, visible().filterKeys { it in before })
        compose.onNodeWithTag("agent-who").performClick()
        until("page") { there("agent-need") && says("What he knows") && says("1 note") }
        for (row in listOf("check-ins", "work", "notes", "files", "computer", "approvals", "hours")) assertTrue(row, there("agent-row:$row"))
        assertTrue(says("1 thing") && says("1 file") && says("Asleep") && says("Always asks") && says("9:00 AM to 9:30 PM") && says("doesn’t enforce"))
        assertFalse(there("agent-untested"))
        shot("agent-page")
        back()
        until("back") { !there("agent-page") }
        compose.waitForIdle()
        assertEquals(before, visible().filterKeys { it in before })
        input().assertTextContains("a draft")
        // From his page straight to the card that waits.
        compose.onNodeWithTag("agent-who").performClick(); until("page") { there("agent-need") }
        compose.onNodeWithTag("agent-need").performClick(); until("card") { !there("agent-page") && there("agent-approve") }
        compose.onNodeWithTag("agent-who").performClick(); until("page") { there("agent-row:notes") }
        compose.onNodeWithTag("agent-row:notes").performClick(); until("notes") { says("Likes quiet ones") }
        shot("agent-notes")
        back()
        lab("untested"); until("untested version is named", 40_000) { AgentStore.page?.version?.name == "ffff0000aaaa" || AgentStore.view?.version?.name == "ffff0000aaaa" }
        until("said") { there("agent-untested") }
    }

    @Test fun foldingKeepsTheDraftAndTheReadingPosition() {
        fun window(size: String) { InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("wm size $size").close(); Thread.sleep(2500); compose.waitForIdle() }
        fun reading() = compose.onAllNodes(SemanticsMatcher("message") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("agent-message:") == true }).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.TestTag] }.toSet()
        try {
            window("1102x1741"); lab("many"); open()
            until("history") { says("Earlier message 120") }; val page = AgentStore.history.messages.size
            repeat(5) { compose.onNodeWithTag("agent-feed").performTouchInput { swipeDown(startY = centerY * 0.9f, endY = bottom - 10f) } }
            input().performTextInput("half a thought"); hideKeyboard()
            val before = reading(); assertFalse("agent-message:" + AgentStore.history.messages.last().id in before)
            window("2126x1606"); until("page beside") { there("agent-row:rakazo") && there("agent-feed") }
            assertTrue("$before then ${reading()}", reading().intersect(before).isNotEmpty())
            input().assertTextContains("half a thought")
            window("1102x1741"); until("one pane") { !there("agent-row:rakazo") }
            assertTrue("$before then ${reading()}", reading().intersect(before).isNotEmpty())
            input().assertTextContains("half a thought")
            // Folding with his page open shows it again when folded back.
            compose.onNodeWithTag("agent-who").performClick(); until("page") { there("agent-page") }
            window("2126x1606"); until("beside") { there("agent-row:rakazo") }
            window("1102x1741"); until("still his page") { there("agent-page") && !there("agent-row:rakazo") }
        } finally { window("reset") }
    }

    /** openspec agent-text-behind-composer. */
    @Test fun theConversationPassesBehindTheMessageBox() {
        lab("many"); lab("greet"); open(); until("newest") { says("A seat opened up") }
        fun box(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        fun newest() = compose.onAllNodesWithText("A seat opened up", substring = true, useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("behind it", box("agent-feed").bottom > box("agent-input").bottom)
        assertTrue("the newest rests above it", newest() < box("agent-input").top)
        input().performClick(); input().performTextInput("one\ntwo\nthree\nfour")
        until("above the taller box and the keyboard") { newest() < box("agent-input").top }
        input().performTextClearance(); hideKeyboard()
    }

    /** openspec agent-pill-alignment. */
    @Test fun whileWritingHisPillIsLevelWithTheSessionsButton() {
        fun middle(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot.center.y
        lab("greet"); open(); until("message") { says("A seat opened up") }
        shot("agent-header-large")
        input().performClick()
        until("level") { kotlin.math.abs(middle("agent-plate") - middle("agent-round-button")) <= 2f }
        shot("agent-header-small")
        input().performTextInput("Is the small room free?"); shot("agent-writing"); input().performTextClearance()
        lab("work"); until("busy") { plate() != "Test Agent" }; shot("agent-header-busy")
        assertTrue(kotlin.math.abs(middle("agent-plate") - middle("agent-round-button")) <= 2f)
        lab("finish"); hideKeyboard()
    }

    private fun screen() = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)

    /** openspec agent-pill-becomes-composer. A finger holds the drawer part way, so that the way can be looked at. */
    @Test fun thePillAndTheMessageBoxAreOneThing() {
        lab("greet"); sessions(); until("his words") { says("A seat opened up") }
        val pill = compose.onNodeWithTag("agent-session").fetchSemanticsNode().boundsInRoot
        shot("morph-0-pill")
        compose.onNodeWithTag("agent-session").performClick()
        until("his chat") { there("agent-screen") && !there("agent-session") && app.pi.studio.agent.AgentMorph.box != null }
        compose.waitForIdle()
        val box = app.pi.studio.agent.AgentMorph.box!!
        for ((a, b) in listOf(pill.left to box.left, pill.top to box.top, pill.right to box.right, pill.bottom to box.bottom)) assertEquals("$pill is $box", a, b, 1.5f)
        until("read") { AgentStore.summary?.unread == false }
        repeat(5) { compose.waitForIdle(); Thread.sleep(150) }
        val rest = screen(); shot("morph-4-chat")

        val chat = compose.onNodeWithTag("agent-screen")
        chat.performTouchInput { down(Offset(width * 0.2f, height * 0.35f)); moveBy(Offset(viewConfiguration.touchSlop + 3f, 0f)) }
        until("the way has begun") { app.pi.studio.agent.AgentMorph.running }
        repeat(3) { compose.waitForIdle(); Thread.sleep(150) }
        // The first step away from the message box looks like the message box.
        val near = screen(); var worst = 0
        for (y in box.top.toInt() + 2 until box.bottom.toInt() - 2 step 3) for (x in box.left.toInt() + 40 until box.right.toInt() - 4 step 5) {
            val a = rest.getPixel(x, y); val b = near.getPixel(x, y)
            worst = maxOf(worst, kotlin.math.abs((a shr 16 and 255) - (b shr 16 and 255)), kotlin.math.abs((a shr 8 and 255) - (b shr 8 and 255)), kotlin.math.abs((a and 255) - (b and 255)))
        }
        assertTrue("nothing jumps: $worst", worst <= 24)
        chat.performTouchInput { moveBy(Offset(width * 0.28f, 0f)) }; shot("morph-3-late")
        chat.performTouchInput { moveBy(Offset(width * 0.40f, 0f)) }; shot("morph-1-early")
        chat.performTouchInput { moveBy(Offset(-width * 0.66f, 0f)); up() }
        until("back in his chat") { !app.pi.studio.agent.AgentMorph.running && !there("agent-session") }
        assertTrue(there("agent-input"))
    }

    /** openspec sessions-controls-on-top. */
    @Test fun heHasTheBottomToHimselfAndSearchIsOnTop() {
        lab("greet"); sessions()
        until("his words") { says("A seat opened up") }; shot("quiet-new")
        lab("ask"); until("asks") { AgentStore.summary?.attention?.kind == "question" }; shot("quiet-asks")
        compose.onNodeWithTag("sessions-view").performClick()
        until("the menu") { there("sessions-view-menu") }; shot("quiet-view")
        compose.onNodeWithText("Named only").performClick(); back()
        until("a chip") { there("sessions-filters") && !there("sessions-view-menu") }; shot("quiet-filtered")
        compose.onNodeWithText("Named only").performClick(); until("no chip") { !there("sessions-filters") }

        compose.onNodeWithTag("sessions-search-open").performClick()
        until("the field") { there("sessions-search") && !there("agent-session") }
        val field = compose.onNode(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("sessions-search")), useUnmergedTree = true)
        until("ready to type") { field.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true }
        field.performTextInput("share")
        until("hits") { there("sessions-filters") && there("slim-row-title") }; shot("quiet-search")
        hideKeyboard(); back()
        until("back closes the search, not the drawer") { !there("sessions-search") && there("agent-session") && there("sessions-new") }

        lab("reset"); lab("work"); until("what he does") { AgentStore.summary?.mood == "working" && says("Checking") }; shot("quiet-working")
        lab("finish"); lab("down"); until("trouble") { AgentStore.summary?.link == "unreachable" && says("Can’t reach Rakazo") }; shot("quiet-offline")
    }

    /** openspec agent-beside-search, D4: the same swipe as in every other chat. */
    @Test fun aSwipeInHisChatPullsSessionsIn() {
        lab("greet"); open(); until("message") { says("A seat opened up") }
        assertFalse(there("sessions-view"))
        compose.onNodeWithTag("agent-screen").performTouchInput { swipe(Offset(width * 0.3f, centerY), Offset(width * 0.9f, centerY), 250) }
        until("Sessions") { there("sessions-view") }
        shot("agent-swiped")
        compose.onNodeWithTag("agent-session").performClick()
        until("his chat again") { !there("sessions-view") && there("agent-screen") }
        compose.onNodeWithTag("agent-screen").performTouchInput { swipe(Offset(centerX, height * 0.4f), Offset(centerX, height * 0.7f), 250) }
        compose.waitForIdle()
        assertFalse("reading does not open it", there("sessions-view"))
    }

    /** openspec sessions-drawer-pinned-card, on the lab's own chats. */
    @Test fun aPinnedChatMovesUpAndIsListedOnce() {
        lab("ask"); sessions(); until("chats are listed") { there("slim-row-title") }
        // Whichever is listed first, so that it is on screen however many there are.
        val title = compose.onAllNodesWithTag("slim-row-title", useUnmergedTree = true)[0].fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
        fun rows() = compose.onAllNodes(hasTestTag("slim-row-title") and androidx.compose.ui.test.hasText(title), useUnmergedTree = true)
        until("the chat is listed once") { rows().fetchSemanticsNodes().size == 1 && !there("pinned-card") }
        rows()[0].performTouchInput { longClick() }
        until("its menu") { says("Pin to top") }
        compose.onNodeWithText("Pin to top", useUnmergedTree = true).performClick()
        until("pinned") { there("pinned-card") && !says("Pin to top") }
        assertEquals("nowhere else", 1, rows().fetchSemanticsNodes().size)
        compose.onNodeWithTag("pinned-card").assertIsDisplayed()
        shot("pinned-open")
        compose.onAllNodesWithTag("sessions-list")[0].performScrollToIndex(compose.onAllNodesWithTag("sessions-list")[0].fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].rowCount.coerceAtLeast(1) - 1)
        shot("pinned-end")
        compose.onAllNodesWithTag("sessions-list")[0].performScrollToIndex(0)
        compose.onNodeWithTag("pinned-header", useUnmergedTree = true).performClick()
        until("folded") { rows().fetchSemanticsNodes().isEmpty() }
        shot("pinned-folded")
        compose.onNodeWithTag("pinned-header", useUnmergedTree = true).performClick()
        until("unfolded") { there("slim-row-unpin") }
        compose.onAllNodesWithTag("slim-row-unpin", useUnmergedTree = true)[0].performClick()
        until("back in its project") { !there("pinned-card") && rows().fetchSemanticsNodes().size == 1 }
    }

    /** Every screen of the board, for looking at: `-e tour <prefix>`. Needs a wide window for the last one. */
    @Test fun tour() {
        val prefix = InstrumentationRegistry.getArguments().getString("tour"); assumeTrue(prefix != null)
        fun take(name: String) = shot("agent-tour-$prefix-$name")
        val wide = target.resources.configuration.screenWidthDp >= 600
        lab("greet"); sessions(); take("sessions")
        open(); lab("ask"); until("options") { there("agent-option:c1") }; take("chat")
        if (wide) { until("beside") { there("agent-row:rakazo") }; take("open") }
        lab("reset"); until("empty") { AgentStore.view?.messages?.isEmpty() == true }
        input().performTextInput("Nudge Ana about the quote"); compose.onNodeWithTag("agent-send").performClick(); until("sent") { !there("agent-outgoing") && says("Nudge Ana") }
        hideKeyboard(); lab("approve"); until("card") { there("agent-approve") }; take("ask")
        if (!wide) { compose.onNodeWithTag("agent-who").performClick(); until("page") { says("1 thing") }; take("page"); back(); until("back") { !there("agent-page") } }
        compose.onNodeWithTag("agent-refuse").performClick(); until("refused") { says("Nothing was done") }
        input().performTextInput("Is anything in the way of a hike on Sunday? Same place as last time"); take("typing")
        compose.onNodeWithTag("agent-send").performClick(); hideKeyboard(); until("sent") { !there("agent-outgoing") }
        lab("work"); lab("say"); until("writing") { says("and the forecast.") }; take("working")
        lab("finish"); until("done") { says("Nothing is in the way") }; take("done")
        lab("down"); until("trouble") { plate()?.startsWith("Can’t") == true }
        input().performTextInput("Tell her yes, 6 to midnight"); compose.onNodeWithTag("agent-send").performClick(); hideKeyboard(); until("unsent") { there("agent-unsent") }; take("offline")
    }

    @Test fun anExpiredSignInIsSaidAndHistoryStays() {
        lab("greet"); open(); until("message") { says("A seat opened up") }
        lab("signout")
        until("in words") { plate() == "Sign in again on the Mac" }
        assertTrue(says("A seat opened up"))
        shot("agent-signed-out")
        lab("signin"); until("back") { AgentStore.view?.link == "live" }
    }

    @Test fun whatCannotBeDrawnIsNamed_andOnlyHisControlsAreThere() {
        open(); lab("secret")
        until("named") { there("agent-unsupported") && says("Library sign-in") }
        for (word in listOf("model", "context", "tool", "attach", "Talk")) assertEquals(word, 0, compose.onAllNodes(hasContentDescription(word, substring = true, ignoreCase = true)).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodes(hasText("Idea", substring = true)).fetchSemanticsNodes().size)
        shot("agent-secret")
    }

    // ---- openspec agent-mail-and-model

    @Test fun importantMail_theStepsAreHis_eachIsDecided_andItStaysDecided() {
        fun type(words: String) { compose.onNode(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("mail-text")), useUnmergedTree = true).performTextInput(words) }
        open(); lab("everyday-mail")
        until("a renewal offers what a renewal needs") { says("New Songs renews for $50") && says("Cancel it") && says("Let it renew") && says("Show me what I read") }
        for (fixed in listOf("draft", "Not important", "Tomorrow")) assertFalse("nothing from the app: $fixed", compose.onAllNodesWithText(fixed, substring = true, useUnmergedTree = true).fetchSemanticsNodes().any { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("mail-") == true })
        hideKeyboard(); shot("mail-card")
        compose.onNodeWithText("Cancel it").performClick()
        until("told, and the next is open") { sent().size == 1 && there("mail:roof") && says("Thursday at 1") }
        assertTrue(sent()[0], "\"choice\":\"Cancel it\"" in sent()[0] && "\"id\":\"band\"" in sent()[0] && "\"text\"" !in sent()[0])
        // A step with words of its own can be changed first.
        compose.onNodeWithText("Thursday at 1").performClick(); until("his words, with only this mail there") { there("mail-text") && !there("mail:bill") }
        type("P.S. The dog is friendly. "); until("typed") { says("The dog is friendly") }
        shot("mail-write"); hideKeyboard(); tap("mail-tell")
        until("second") { sent().size == 2 && says("Check that autopay is on") }
        assertTrue(sent()[1], "\"choice\":\"Thursday at 1\"" in sent()[1] && "The dog is friendly" in sent()[1] && "open the side gate" in sent()[1])
        shot("mail-bill")
        // None fits: his own words.
        tap("mail-own"); until("empty") { there("mail-text") }; compose.onNodeWithTag("mail-tell").assertIsNotEnabled()
        type("Move it to the joint account"); hideKeyboard(); tap("mail-tell")
        until("third") { sent().size == 3 && says("Move it to the joint account") && there("mail-ask") }
        assertTrue(sent()[2], "\"choice\"" !in sent()[2] && "\"id\":\"bill\"" in sent()[2])
        // He wrote no steps: the card asks instead of guessing.
        tap("mail-ask"); until("asked") { sent().size == 4 && says("All decided") }
        tap("mail-left"); until("left out, with his steps") { says("Newsletters and shops") && says("Unsubscribe from the shops") }
        compose.onNodeWithText("Unsubscribe from the shops").performScrollTo().performClick()
        until("the rest") { sent().size == 5 && "\"id\"" !in sent()[4].substringAfter("\"context\"") }
        shot("mail-decided")
        scenario.recreate(); open()
        until("still decided, in the same words") { says("All decided") && says("Cancel it") && says("Move it to the joint account") && !there("mail-own") }
        lab("reset"); lab("everyday-mail-quiet")
        until("nothing") { says("Nothing needs you") && says("Not sure about these") && says("Go through them with me") }
        hideKeyboard(); shot("mail-quiet")
    }

    private fun model() = lab("state").getString("model")
    private fun used() = lab("state").getJSONArray("used").let { a -> List(a.length()) { a.getString(it) } }

    @Test fun aCloudModelAnswersOneMessage_andTheMacTheNext() {
        lab("answers"); open()
        until("mark") { there("agent-model-mark") }
        shot("model-mark")
        input().performClick(); input().performTextInput("What should I ask before we sign?"); settled()
        val typing = compose.onNodeWithTag("agent-send").fetchSemanticsNode().boundsInRoot
        shot("model-typing")
        compose.onNodeWithTag("agent-model-mark").performClick()
        until("picker") { there("agent-model-picker") && says("Opus 5.6") && says("What you write stays here") }
        settled(); shot("model-picker")
        input().assertTextContains("What should I ask before we sign?")
        compose.onNodeWithTag("agent-model:anthropic/claude-opus-5-6").performClick()
        until("line") { there("agent-cloud-line") && says("for this reply") && !there("agent-model-picker") && !there("agent-model-mark") }
        settled(); shot("model-line")
        assertEquals("the keyboard is back where it was", typing.bottom, compose.onNodeWithTag("agent-send").fetchSemanticsNode().boundsInRoot.bottom, 2f)
        assertEquals("nothing was changed yet", "", model())
        // He changes his mind, twice.
        compose.onNodeWithTag("agent-back-to-mac").performClick(); until("mark again") { there("agent-model-mark") && !there("agent-cloud-line") }
        compose.onNodeWithTag("agent-model-mark").performClick(); until("picker") { there("agent-model-picker") }
        compose.onNodeWithTag("agent-model:anthropic/claude-opus-5-6").performClick(); until("line") { there("agent-back-to-mac") && !there("agent-model-picker") }
        settled(); compose.onNodeWithTag("agent-send").performClick()
        until("answering") { model() == "claude-opus-5-6" && says("is answering") && !there("agent-back-to-mac") }
        hideKeyboard(); shot("model-answering")
        // A message now would join that reply.
        compose.onNodeWithText("is answering", substring = true, useUnmergedTree = true).performClick()
        until("told") { says("joins the reply") }; compose.onNodeWithTag("agent-model:openai-codex/gpt-6.2-sol").assertIsNotEnabled()
        shot("model-busy"); back(); until("closed") { !there("agent-model-picker") }
        lab("done"); until("back on the Mac") { model() == "" && there("agent-model-mark") && !there("agent-cloud-line") }
        input().performTextInput("Thanks"); settled(); compose.onNodeWithTag("agent-send").performClick()
        until("the next is the Mac's") { used() == listOf("claude-opus-5-6", "") }
        lab("done"); until("idle") { AgentStore.view?.mood == "idle" }
        // A check-in starts between the choice and Send: the message joins it, and the box says so.
        input().performTextInput("And the deposit?"); compose.onNodeWithTag("agent-model-mark").performClick(); until("picker") { there("agent-model-picker") }
        compose.onNodeWithTag("agent-model:anthropic/claude-opus-5-6").performClick(); until("line") { there("agent-back-to-mac") && !there("agent-model-picker") }
        lab("long"); until("busy") { AgentStore.view?.mood == "working" }
        settled(); compose.onNodeWithTag("agent-send").performClick()
        until("told") { says("wasn’t used") && model() == "" }
        hideKeyboard(); shot("model-missed")
        input().performTextInput("ok"); until("gone") { !there("agent-cloud-line") && there("agent-model-mark") }
        lab("done")
    }

    @Test fun aLastingChoiceOnHisPage_showsACloudAndNoBar_andIsTakenBack() {
        fun send(text: String) { val n = used().size; input().performTextInput(text); settled(); compose.onNodeWithTag("agent-send").performClick(); until("sent $text") { used().size == n + 1 }
            assertFalse("no bar while he answers", there("agent-cloud-line")); lab("done"); until("idle") { AgentStore.view?.mood == "idle" } }
        fun cloud() = compose.onAllNodes(hasContentDescription("Thinks with GPT-6.2 Sol, in the cloud. Change")).fetchSemanticsNodes().isNotEmpty()
        lab("answers"); open()
        until("laptop") { there("agent-model-mark") && !cloud() }
        compose.onNodeWithTag("agent-who").performClick(); until("page") { there("agent-row:model") && says("Qwen 4, this Mac") }
        compose.onNodeWithTag("agent-row:model").performScrollTo().performClick()
        until("setting") { there("agent-model-sheet") && says("check-ins too") }
        shot("always-sheet")
        // Out of reach: nothing changes and it says so.
        lab("down"); compose.onNodeWithTag("agent-model:openai-codex/gpt-6.2-sol").performClick()
        until("not changed") { says("Nothing was changed") && there("agent-model-sheet") }
        lab("up"); until("back in reach", 40_000) { AgentStore.view?.link == "live" }
        if (!there("agent-model-sheet")) { until("row") { there("agent-row:model") }; compose.onNodeWithTag("agent-row:model").performScrollTo().performClick(); until("setting") { there("agent-model-sheet") } }
        compose.onNodeWithTag("agent-model:openai-codex/gpt-6.2-sol").performClick()
        until("set, and closed") { model() == "gpt-6.2-sol" && !there("agent-model-sheet") && says("GPT-6.2 Sol, cloud") }
        shot("always-page"); back(); until("chat") { !there("agent-page") && cloud() && !there("agent-cloud-line") }
        send("Question 1"); send("Question 2")
        assertEquals(listOf("gpt-6.2-sol", "gpt-6.2-sol"), used())
        hideKeyboard(); shot("always-chat")
        scenario.recreate(); open(); until("still set") { cloud() && !there("agent-cloud-line") }
        // The mark leads back as well.
        compose.onNodeWithTag("agent-model-mark").performClick(); until("picker") { there("agent-model-picker") && says("until you change it") && !there("agent-model-stay") }
        settled(); shot("always-picker")
        compose.onNodeWithTag("agent-model:here").performClick()
        until("the Mac") { model() == "" && !cloud() && there("agent-model-mark") }
        // Staying, asked for in the message box, is the same setting.
        compose.onNodeWithTag("agent-model-mark").performClick(); until("picker") { there("agent-model-stay") }
        compose.onNodeWithTag("agent-model-stay").performClick(); compose.onNodeWithTag("agent-model:openai-codex/gpt-6.2-sol").performClick()
        until("set") { model() == "gpt-6.2-sol" && cloud() && !there("agent-cloud-line") }
        compose.onNodeWithTag("agent-model-mark").performClick(); until("picker") { there("agent-model-picker") }
        back(); until("back closes only the picker") { !there("agent-model-picker") && there("agent-screen") }
    }
}

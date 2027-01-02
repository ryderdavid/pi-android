package app.pi.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.agent.AgentStore
import app.pi.studio.chat.engineLive
import app.pi.ui.navigation.AppTabs
import java.io.File
import androidx.lifecycle.viewModelScope
import app.pi.ui.screens.takeAttachments
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app's bar in the whole app (openspec app-tabs): `scripts/crew-lab.ts`, and the app paired to it first
 * (StudioPairingTest). Needs `-e wholeApp yes`. Pictures are left as crew-tabs-*.png.
 */
@RunWith(AndroidJUnit4::class)
class AppTabsLiveTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val wide get() = instrumentation.targetContext.resources.configuration.screenWidthDp >= 600
    private lateinit var vm: PiSessionViewModel
    private lateinit var scenario: ActivityScenario<MainActivity>

    // Under a test the app draws only when its clock is moved.
    private fun frames(ms: Long) { rule.mainClock.advanceTimeBy(ms); Thread.sleep(ms) }
    private fun shot(name: String) {
        repeat(12) { frames(100) }
        File(instrumentation.targetContext.filesDir, "crew-tabs-$name.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun until(what: String, seconds: Int = 40, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; frames(100) }
        shot("failed"); throw AssertionError("timed out: $what; place ${AppTabs.place}, offered ${AppTabs.offered}, overlay ${vm.overlay.value}")
    }
    private fun there(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun on(tab: String) = rule.onNodeWithTag("tab:$tab").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == true
    private fun tap(tab: String) { rule.onNodeWithTag("tab:$tab").performClick(); until("$tab is open") { on(tab) }; repeat(4) { frames(100) } }
    private fun back() { instrumentation.uiAutomation.executeShellCommand("input keyevent BACK").close(); repeat(6) { frames(100) } }
    /** Where the keyboard begins, or null. */
    private fun keyboardTop(): Int? {
        var top: Int? = null
        scenario.onActivity { a -> val root = a.window.decorView; androidx.core.view.ViewCompat.getRootWindowInsets(root)?.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())?.bottom?.takeIf { it > 0 }?.let { top = root.height - it } }
        return top
    }
    /** Back closes the keyboard first, as everywhere. */
    private fun leave() { if (keyboardTop() != null) { back(); until("no keyboard") { keyboardTop() == null } }; back() }
    /** On the phrase: the project's name is in the middle of the line. */
    private fun openBar() { rule.onNodeWithTag("sessions-entry-field").performTouchInput { click(Offset(24f, centerY)) } }
    private fun list() = there("sessions-search-open")
    private fun older() { rule.onNodeWithTag("sessions-list").performScrollToNode(hasTestTag("sessions-older")); repeat(4) { frames(100) } }
    private fun fresh() { instrumentation.runOnMainSync { vm.newSession() }; until("a chat") { chat() && (wide || !list()) }
        // It opens the keyboard by itself, a little later.
        runCatching { until("the keyboard", 4) { keyboardTop() != null } }
    }
    private fun chat() = there("chat-title")

    private fun app(work: (ActivityScenario<MainActivity>) -> Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            this.scenario = scenario
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached", 90) { vm.state.value.engineLive() }
            until("he is known") { AgentStore.summary?.onPi == true && there("pi-tab-bar") }
            work(scenario)
        }
    }

    @Test fun everyTabKeepsItsPlaceAndBackLeadsHome() = app { scenario ->
        tap("agents"); until("his chat") { there("agent-screen") }; shot("1-agents")
        rule.onNodeWithTag("agent-team").performClick(); until("the list") { there("team-menu:team") }; rule.onNodeWithTag("team-menu:team").performClick(); until("the team") { there("team-row") }; shot("2-team")
        tap("artifacts"); until("artifacts") { there("made-screen") }; shot("3-artifacts")
        tap("feed"); until("the feed") { there("feed") }; shot("4-feed")
        tap("agents"); until("the team, as it was left") { there("team-row") }
        tap("agents"); until("his chat, tapped again") { !there("team-row") }

        tap("coding"); until("the list") { list() }; shot("5-list")
        if (wide) assertTrue("both are there", chat())
        fresh(); shot("6-chat")
        tap("feed"); tap("coding"); until("the same chat") { chat() && (wide || !list()) }
        if (!wide) {
            tap("coding"); until("the list, tapped again") { list() }
            fresh()
            leave(); until("back to the list") { list() }
            fresh()
            rule.onNodeWithTag("chat-title").performClick(); until("the list, from the chat") { list() }
        }
        leave(); until("the assistant") { on("agents") && there("agent-screen") }
        tap("artifacts"); back(); until("the assistant") { on("agents") }
        assertEquals(Lifecycle.State.RESUMED, scenario.state)
        back(); until("out of the app, which stays") { scenario.state < Lifecycle.State.RESUMED && scenario.state > Lifecycle.State.DESTROYED }
    }

    @Test fun whileTypingTheKeyboardCoversTheBar() = app { _ ->
        tap("coding"); if (!wide) { fresh() }
        val field = rule.onAllNodes(hasSetTextAction())[0]
        field.performClick(); repeat(12) { frames(100) }; shot("7-typing")
        until("the keyboard") { keyboardTop() != null }; repeat(5) { frames(100) }
        val keyboard = keyboardTop()!!
        val box = rule.onAllNodes(hasSetTextAction())[0].fetchSemanticsNode().boundsInWindow
        assertTrue("the box is above it: $box $keyboard", box.bottom <= keyboard)
        assertTrue("and close to it: $box $keyboard", keyboard - box.bottom < 110 * instrumentation.targetContext.resources.displayMetrics.density)
        back(); until("the bar is there again") { there("pi-tab-bar") }
        assertEquals(null, keyboardTop())

    }

    /** openspec app-tabs D7. */
    @Test fun aChatBeginsWithWhatIsWrittenInTheList() = app { _ ->
        tap("coding"); until("the list") { list() }
        if (wide) { assertFalse("the chat has its own field", there("sessions-entry")); rule.onNodeWithTag("sessions-new").performClick(); until("a chat") { chat() }; return@app }
        val before = vm.state.value.meta.sessionId
        openBar(); until("the keyboard") { keyboardTop() != null }
        rule.onNodeWithTag("sessions-entry-field").performTextInput("Which bird is that"); shot("9-entry")
        val box = rule.onNodeWithTag("sessions-entry").fetchSemanticsNode().boundsInWindow
        assertTrue("above the keyboard: $box", box.bottom <= keyboardTop()!!)
        rule.onNodeWithTag("sessions-entry-send").performClick()
        until("its chat") { chat() && !list() }; shot("10-begun")
        until("opened with the message") { vm.state.value.let { s -> s.fresh == null && s.meta.sessionId != before && s.transcript.filterIsInstance<app.pi.protocol.UserMessage>().map { it.text } == listOf("Which bird is that") } }
        until("no keyboard") { keyboardTop() == null }
        until("answered") { !vm.state.value.streaming && vm.state.value.transcript.size > 1 }; shot("11-answered")
        assertEquals("the field is empty again", "", vm.startDraft.text.value)
        tap("coding"); until("the list") { list() }; until("the chat is in it") { rule.onAllNodesWithTag("slim-row-title", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }; shot("12-list")
        rule.onNodeWithTag("sessions-search-open").performClick(); until("the search") { there("sessions-search") && there("sessions-view") && !there("sessions-entry") }; shot("13-search")
        back(); if (there("sessions-search")) back(); until("the list again") { there("sessions-entry") }
    }

    /** openspec start-bar. */
    @Test fun aChatBeginsWithAPhotoAFileAndAnEffort() = app { _ ->
        assumeTrue(!wide); tap("coding"); until("the list") { list() }; shot("40-rest")
        rule.onNodeWithTag("sessions-entry-project").performClick(); shot("41-projects")
        val menu = rule.onNodeWithTag("sessions-projects").fetchSemanticsNode().let { it.positionOnScreen.y + it.size.height }
        assertTrue("above the whole bar (openspec shared-menu)", menu < rule.onNodeWithTag("sessions-entry").fetchSemanticsNode().positionOnScreen.y)
        rule.onAllNodesWithText("Scratch").onLast().performClick(); repeat(4) { frames(100) }
        assertEquals("not opened by that", null, keyboardTop())
        openBar(); until("the keyboard") { keyboardTop() != null }; shot("42-open")
        rule.onNodeWithTag("sessions-entry-attach").performClick(); shot("43-attach"); back(); until("the keyboard again") { keyboardTop() != null }
        val context = instrumentation.targetContext
        val shared = File(context.cacheDir, "updates").apply { mkdirs() }
        val photo = File(shared, "bird.png").apply { outputStream().use { Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(180, 120, 40)) }.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val list = File(shared, "bird-list.txt").apply { writeText("warbler") }
        vm.viewModelScope.launch { vm.takeAttachments(context, listOf(photo, list).map { androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }, vm.startDraft, vm.startUploads, null) }
        until("both are there") { vm.startDraft.attachments.value.size == 1 && vm.startDraft.files.value.singleOrNull()?.stored != null }
        rule.onNodeWithTag("sessions-entry-field").performTextInput("Which bird is that"); shot("44-written")
        assertTrue("the open chat has none of it", vm.composerDraft.let { it.text.value.isEmpty() && it.attachments.value.isEmpty() && it.files.value.isEmpty() })
        instrumentation.runOnMainSync { vm.startChoice.value = StartChoice(effort = vm.state.value.meta.thinkingLevels.lastOrNull()) }
        val wanted = vm.startChoice.value.effort; val before = vm.state.value.meta.sessionId
        rule.onNodeWithTag("sessions-entry-send").performClick()
        for (i in 1..6) { rule.mainClock.advanceTimeBy(80); File(context.filesDir, "crew-tabs-45-move$i.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) } }
        until("its chat") { chat() && !list() && !app.pi.ui.screens.StartHandover.running }
        until("opened with one message") { vm.state.value.let { s -> s.fresh == null && s.meta.sessionId != before && s.transcript.filterIsInstance<app.pi.protocol.UserMessage>().size == 1 } }
        until("answered") { !vm.state.value.streaming && vm.state.value.transcript.size > 1 }; shot("46-chat")
        val message = vm.state.value.transcript.filterIsInstance<app.pi.protocol.UserMessage>().single()
        assertTrue("words and file: ${message.text}", "Which bird is that" in message.text && "bird-list" in message.text)
        assertEquals("the photo", 1, message.images.size)
        if (wanted != null) assertEquals("the effort", wanted, vm.state.value.meta.thinkingLevel)
        assertTrue("the bar is empty again", vm.startDraft.text.value.isEmpty() && vm.startDraft.files.value.isEmpty() && vm.startChoice.value == StartChoice())
    }

    /** openspec app-tabs D6, with LAB_CHATS. */
    @Test fun theListGoesByWhatIsHappeningAndByProject() = app { _ ->
        fun titles() = rule.onAllNodesWithTag("slim-row-title", useUnmergedTree = true).fetchSemanticsNodes().map { n -> n.config[SemanticsProperties.Text].joinToString("") { it.text } }
        tap("coding"); until("the list") { list() }
        assumeTrue(runCatching { until("the saved chats", 15) { titles().any { "Beds by season" in it } } }.isSuccess)
        shot("20-projects"); older()
        assertTrue("old ones are behind a line: ${titles()}", there("sessions-older") && titles().none { "Print the plan" in it }); shot("25-end")
        rule.onNodeWithTag("sessions-list").performScrollToIndex(0); repeat(4) { frames(100) }
        // Openspec floating-pages: the rows pass behind the filters and the field, as a conversation does in a chat.
        rule.onNodeWithTag("sessions-list").performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.45f, durationMillis = 600) }; shot("24-scrolled")
        rule.onNodeWithTag("sessions-list").performScrollToIndex(0); repeat(4) { frames(100) }
        rule.onNodeWithTag("project-filter").performClick(); rule.onNodeWithTag("project-filter:garden-planner").performClick()
        until("only its chats, the old one too") { titles().let { t -> t.any { "Print the plan" in it } && t.none { "Even gaps" in it || "keyboard lags" in it } } }; shot("21-one-project")
        if (!wide) {
            openBar(); rule.onNodeWithTag("sessions-entry-field").performTextInput("Please take your time"); rule.onNodeWithTag("sessions-entry-send").performClick()
            until("it is at work") { chat() && !list() && vm.state.value.let { it.fresh == null && it.streaming } }
            val project = (vm.host.session.value?.process as? app.pi.remote.RemoteTailscaleTransport)?.workspace
            assertTrue("in its project: $project", project.orEmpty().endsWith("garden-planner"))
            tap("coding"); until("the list") { list() }
            rule.onNodeWithTag("project-filter").performClick(); rule.onNodeWithTag("project-filter:all").performClick(); until("at work, above the others") { there("sessions-part:working") }; shot("22-working")
            until("then among the recent ones", 60) { !there("sessions-part:working") }
        } else { rule.onNodeWithTag("project-filter").performClick(); rule.onNodeWithTag("project-filter:all").performClick() }
        older(); rule.onNodeWithTag("sessions-older").performClick(); until("unfolded") { rule.onNodeWithTag("sessions-list").performTouchInput { swipeUp() }; titles().any { "Print the plan" in it || "Fewer stories" in it } }; shot("23-older")
        instrumentation.runOnMainSync { app.pi.ui.screens.SessionGroupCollapse.olderShown = false }
    }

    /** openspec app-tabs D2: `scripts/idea-lab.ts` alone, with `-e noAssistant yes`. */
    @Test fun withoutAnAssistantSessionsIsStillAPanel() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("noAssistant") == "yes")
        AppTabs.start(instrumentation.targetContext); AppTabs.know(instrumentation.targetContext, false)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            this.scenario = scenario
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached", 90) { vm.state.value.engineLive() }; repeat(10) { frames(100) }
            assertFalse(there("pi-tab-bar")); assertTrue(chat() && !list()); shot("30-no-bar")
            rule.onNodeWithTag("chat-title").performClick(); until("the panel") { list() }; shot("31-panel")
            back(); until("the chat, not out of the app") { !list() && chat() }
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    /** The Mac cannot be reached from the start: `-e offline yes`, paired before, with the lab ended. */
    @Test fun outOfReachTheBarStays() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("offline") == "yes")
        AppTabs.start(instrumentation.targetContext); AppTabs.know(instrumentation.targetContext, true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            this.scenario = scenario
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("the bar is there at once", 10) { there("pi-tab-bar") && on("agents") }
            repeat(30) { frames(1_000) }
            assertTrue("and stays", there("pi-tab-bar") && there("agent-screen")); shot("40-offline")
            tap("coding"); shot("41-offline-coding"); tap("agents")
            assertTrue("he is called by his name", AppTabs.name.isNotBlank())
            // What is written now is on disk, and there again when the app starts anew.
            instrumentation.runOnMainSync { AgentStore.say("Written on the road"); AgentStore.edit("and a draft") }
            until("it waits") { AgentStore.outbox.any { it.text == "Written on the road" } }; shot("42-offline-written")
            // Gone for good: the owner is not left on a page of his.
            instrumentation.runOnMainSync { AppTabs.know(instrumentation.targetContext, false) }
            until("no page of his, and no bar") { !there("pi-tab-bar") && !there("agent-screen") }; shot("43-gone")
            instrumentation.runOnMainSync { AppTabs.know(instrumentation.targetContext, true) }
        }
        instrumentation.runOnMainSync { AgentStore.resetForTest(null); AgentStore.prepare(instrumentation.targetContext) }
        assertEquals("and a draft", AgentStore.draft); assertEquals(listOf("Written on the road"), AgentStore.outbox.map { it.text }.takeLast(1))
        instrumentation.runOnMainSync { AgentStore.edit(""); AgentStore.outbox.forEach { AgentStore.discard(it.id) } }
    }

    /** Sessions and Changes are two sides of one toggle: there is a way back only from what is open. */
    @Test fun changesHasNoWayBackUntilSomethingIsOpen() = app { _ ->
        fun arrow() = rule.onAllNodesWithContentDescription("Back").fetchSemanticsNodes().isNotEmpty()
        tap("coding"); until("the list") { list() }; assertFalse(arrow())
        rule.onNodeWithText("Changes").performClick(); until("the changes") { there("changes-search") }; repeat(6) { frames(100) }
        assertFalse("nothing is open", arrow()); shot("26-changes")
        rule.onNodeWithTag("changes-search").performClick(); until("a way out of the search") { arrow() }; shot("27-changes-search")
        rule.onNodeWithContentDescription("Back").performClick(); until("closed") { !arrow() && there("changes-search") }
        rule.onNodeWithText("Sessions").performClick(); until("the list again") { list() }
    }

    @Test fun theSettingsStayWhereTheyWere() = app { _ ->
        tap("coding")
        instrumentation.runOnMainSync { vm.requestNav(NavRequest.Settings) }
        until("the settings") { !list() && !chat() }; shot("8-settings")
        tap("feed"); tap("coding"); until("still the settings") { !list() && !chat() }
        tap("coding"); until("the list") { list() }
    }
}

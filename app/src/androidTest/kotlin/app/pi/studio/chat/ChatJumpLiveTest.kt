package app.pi.studio.chat

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.agent.AgentStore
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.studio.attention.StudioAttention
import app.pi.studio.keepBoardPicture
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.PiSessionViewModel
import app.pi.ui.navigation.AppTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A card that opens another chat, in the whole app (openspec chat-cards). Needs `LAB_CHATS=1 LAB_CARDS=1 scripts/crew-lab.ts`, the app
 * paired to it (StudioPairingTest) and `-e wholeApp yes`. Leaves pictures for the board `chat-cards` in files/boards.
 */
@RunWith(AndroidJUnit4::class)
class ChatJumpLiveTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var vm: PiSessionViewModel
    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun frames(ms: Long) { rule.mainClock.advanceTimeBy(ms); Thread.sleep(ms) }
    private fun picture(name: String, vararg rows: String) {
        repeat(8) { frames(100) }
        var root: android.view.View? = null; scenario.onActivity { root = it.window.decorView }
        keepBoardPicture(rule, root!!, name, mapOf("slim-row" to rows.map { "go-$it" }, "chats-card" to listOf("chat-card"), "chats-gone" to listOf("gone")))
    }
    private fun until(what: String, seconds: Int = 30, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; frames(100) }
        runCatching { picture("failed") }
        throw AssertionError("timed out: $what; place ${AppTabs.place}, chat ${vm.state.value.meta.sessionFile}, fresh ${vm.state.value.fresh}, trail ${ChatJumps.trail}, returning ${ChatJumps.returning}, opening ${StudioAttention.opening}")
    }
    private fun nodes(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    private fun on(tab: String) = nodes("tab:$tab").firstOrNull()?.config?.getOrNull(SemanticsProperties.Selected) == true
    private fun says(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    /** The rows on cards. Unfolded, the list with its own rows stands beside the chat. */
    private val onCard = hasTestTag("slim-row") and hasAnyAncestor(hasTestTag("chats-card"))
    private fun titles() = rule.onAllNodes(hasTestTag("slim-row-title") and hasAnyAncestor(hasTestTag("chats-card")), useUnmergedTree = true).fetchSemanticsNodes().map { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty() }
    private fun back() { instrumentation.uiAutomation.executeShellCommand("input keyevent BACK").close(); repeat(4) { frames(100) } }
    private fun id(n: Int) = "00000000-0000-4000-8000-0000000000" + n.toString().padStart(2, '0')
    private fun inChat(n: Int) = on("coding") && vm.state.value.fresh == null && StudioAttention.opening == null && vm.state.value.meta.sessionFile?.let(::sessionRecordKey) == id(n)
    private fun cardTop() = nodes("chats-card").first().positionInRoot.y
    private fun press(row: Int) { rule.onAllNodes(onCard, useUnmergedTree = true)[row].performClick(); repeat(3) { frames(100) } }

    /** As a notification opens it: nothing here leads back anywhere. */
    private fun open(n: Int) {
        instrumentation.runOnMainSync { vm.ensureSessionList() }
        fun file() = vm.sessionList.value.rows.firstOrNull { id(n) in it.file.name }?.file?.absolutePath
        until("the list has it", 40) { file() != null }
        instrumentation.runOnMainSync { StudioAttention.opening = ChatAttention(id(n), AttentionKind.Done, 1, "", "", "repo:pi-android", file()!!) }
        until("chat $n") { inChat(n) }
    }
    private fun app(work: () -> Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            scenario = s
            s.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached", 90) { vm.state.value.engineLive() }
            until("he is known") { AgentStore.summary?.onPi == true && nodes("pi-tab-bar").isNotEmpty() }
            work()
        }
    }

    @Test fun theCardsOfTheBoard() = app {
        open(12); until("three") { titles().size == 3 }; picture("many", "start", "glow", "quotes")
        open(13); until("two and one that is gone") { titles().size == 2 && nodes("chats-gone").isNotEmpty() }; picture("gone", "tide", "old")
        assertTrue(says("Archived"))
        open(11); until("one") { titles() == listOf("Hide computer use session to button") }; picture("one", "hide")
    }

    @Test fun backLeadsToTheCardAlsoFarFromTheEnd() = app {
        open(14); until("the end of it") { says("Answer 19") }
        // Unfolded, the chat is the right half.
        val x = instrumentation.targetContext.resources.displayMetrics.let { if (it.widthPixels > 1500) it.widthPixels * 3 / 4 else it.widthPixels / 2 }
        for (n in 1..60) { if (nodes("chats-card").isNotEmpty() && cardTop() in 500f..1300f) break; instrumentation.uiAutomation.executeShellCommand("input swipe $x 900 $x 1300 400").close(); Thread.sleep(500); repeat(3) { frames(100) } }
        until("the card") { titles().isNotEmpty() }; repeat(10) { frames(100) }
        val was = cardTop()
        press(0); until("the chat of the card") { inChat(2) && says("Keep the project pill") }
        back(); until("the first chat") { inChat(14) }; until("its place") { nodes("chats-card").isNotEmpty() && kotlin.math.abs(cardTop() - was) < 3 }
        repeat(20) { frames(100) }
        assertEquals("and it stays there", was, cardTop(), 3f)
        assertTrue(ChatJumps.trail.isEmpty() && ChatJumps.returning == null)
    }

    @Test fun anArchivedChatOpensAndOneThatIsGoneDoesNot() = app {
        open(13); until("the cards") { titles().size == 2 }
        press(1); until("the archived one") { inChat(6) }; back(); until("back") { inChat(13) }; repeat(16) { frames(100) }
        // He goes elsewhere: Back is that of any chat again.
        press(0); until("the tide app") { inChat(5) }; open(12); until("no way back to the card") { ChatJumps.trail.isEmpty() && inChat(12) }
    }

    @Test fun theCardFollowsWhatTheChatDoes() = app {
        open(11); until("the card") { titles().size == 1 }; press(0); until("that chat") { inChat(1) }
        instrumentation.runOnMainSync { vm.send("carry on") }; until("it is at work") { vm.state.value.streaming }
        back(); until("the card says so") { inChat(11) && says("Working") }; picture("working", "hide")
        until("its reply", 40) { says("New reply") && says("It is on main now") }; picture("replied", "hide")
    }

    @Test fun anyChatFindsAnotherOne() = app {
        open(4); instrumentation.runOnMainSync { vm.send("where was the low water?") }
        until("found, with its card", 60) { titles() == listOf("Tide app: next low water") }; picture("found", "tide")
        press(0); until("it opens") { inChat(5) }; back(); until("back") { inChat(4) && titles().isNotEmpty() }
    }

    @Test fun fromTheAssistantAndBack() = app {
        rule.onAllNodesWithTag("tab:agents")[0].performClick(); until("his chat") { on("agents") }
        instrumentation.runOnMainSync { AgentStore.say("where was the low water?") }
        until("his card", 90) { titles().lastOrNull() == "Tide app: next low water" }; picture("assistant", "tide")
        press(titles().lastIndex); until("the chat, in Coding") { inChat(5) }
        back(); until("his chat again") { on("agents") && titles().lastOrNull() == "Tide app: next low water" }
    }
}

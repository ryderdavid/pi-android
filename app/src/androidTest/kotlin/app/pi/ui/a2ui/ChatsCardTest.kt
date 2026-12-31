package app.pi.ui.a2ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.studio.OwnersTheme
import app.pi.studio.agent.StudioPlace
import app.pi.studio.attention.AttentionKind
import app.pi.studio.keepBoardPicture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The card of chats at the owner's size and in his theme, against the board `chat-cards`, revision 2 (openspec chat-cards). */
@RunWith(AndroidJUnit4::class)
class ChatsCardTest {
    @get:Rule val rule = createComposeRule()
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private fun chat(id: String, name: String, project: String, age: Long, note: String, ask: AttentionKind? = null, working: Boolean = false) =
        A2uiChats.Chat(id, "/s/2026_$id.jsonl", project, "/code/x", name, "", now - age, working, ask, null, note)
    private val hide = chat("hide", "Hide computer use session to button", "knowledge", day / 24, "The changes are committed on tuck-agent-computer, not on main or installed on your phone.")
    private val start = chat("start", "Attachments button for the start field", "repo:pi-android", day, "Keep the project pill in its corner while you write?", AttentionKind.Answer)
    private val glow = chat("glow", "Composer without the glow, and why the text behind it looked darker than the rest of the page", "worktree:pi-android:composer-without-glow-and-a-long-branch-name", 6 * day, "The message box has no glow any more, and nothing darkens above it.")
    private val quotes = chat("quotes", "Quote a part of an answer", "repo:pi-android", 2 * day, "You can select several paragraphs and quote them into the message box.", AttentionKind.Done)

    private var dark by mutableStateOf(false)
    private var text by mutableStateOf(1f)
    private var chats by mutableStateOf<List<A2uiChats.Chat>?>(emptyList())
    private var ids by mutableStateOf(listOf("hide"))
    private var top by mutableStateOf(0f)
    private lateinit var window: android.view.View
    private val opened = mutableListOf<StudioPlace>()

    private fun start() = rule.setContent {
        window = LocalView.current
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, text)) {
            OwnersTheme(dark) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    // The conversation's margin on his phone.
                    ChatRows(ids, chats, "Looking up this chat…", now, Modifier.offset(y = top.dp).padding(horizontal = 26.dp)) { opened += it }
                }
            }
        }
    }
    private fun show(at: Float, name: String, vararg which: A2uiChats.Chat) {
        rule.runOnIdle { top = at; chats = which.toList(); ids = which.map { it.id } }
        keepBoardPicture(rule, window, name, mapOf("slim-row" to which.map { "go-${it.id}" }, "chats-card" to listOf("chat-card"), "chats-gone" to listOf("gone")))
    }

    @Test fun theCardsOfTheBoard() {
        start(); show(232f, "card-one", hide); show(159f, "card-many", start, glow, quotes)
        show(405f, "card-gone", A2uiChats.Chat("lost", null))
        dark = true; show(232f, "card-dark", hide)
    }

    @Test fun everyRowOpensItsOwnChatAndLargeTextStaysInside() {
        text = 1.6f; start(); show(20f, "card-large", start, glow, quotes, A2uiChats.Chat("lost", null))
        val rows = rule.onAllNodesWithTag("slim-row"); val card = rule.onAllNodesWithTag("chats-card")[0].getUnclippedBoundsInRoot()
        for (n in 0..2) { val b = rows[n].getUnclippedBoundsInRoot(); assertTrue(b.left >= card.left && b.right <= card.right); rows[n].performClick() }
        rule.onNodeWithText("This chat isn’t there any more.").performClick()
        assertEquals(listOf(start, glow, quotes).map { it.file to it.workspaceId }, opened.map { it.sessionFile to it.workspaceId })
        rule.runOnIdle { chats = null; ids = listOf("hide") }; rule.onNodeWithText("Looking up this chat…").assertExists()
    }

    @Test fun whatTheMacSays() {
        val said = A2uiChats.parse(kotlinx.serialization.json.Json.parseToJsonElement("""{"chats":[{"id":"a","file":"/s/x_a.jsonl","workspaceId":"repo:app","cwd":"/code/app","name":null,"firstMessage":"Hi","activeAt":1767225600123.45,
            "state":"working","attention":{"kind":"answer","left":2},"note":"Shall I?"},{"id":"b","gone":true}]}"""))!!
        assertEquals("Hi", said[0].row().displayName); assertEquals(1767225600123L, said[0].at); assertTrue(said[0].working)
        assertEquals(AttentionKind.Answer to 2, said[0].attention to said[0].left); assertEquals(null, said[1].file)
    }
}

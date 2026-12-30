package app.pi.studio

import android.graphics.Bitmap
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.host.ExtPanel
import app.pi.protocol.AssistantText
import app.pi.protocol.HookMessage
import app.pi.protocol.PiImage
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.session.SessionSummary
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.InTabs
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.StagedFile
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs
import app.pi.ui.navigation.ChatListPlace
import app.pi.ui.navigation.LocalChatListPlace
import app.pi.ui.screens.ChatScreen
import app.pi.ui.screens.SessionsScreen
import app.pi.ui.theme.PiUiScale
import app.pi.ui.theme.applyPiSystemBars
import java.io.ByteArrayOutputStream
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

/** The screens of the board `jobs-line-soft-fade` in the app itself, for `design_board` compare (openspec one-job-line). */
@RunWith(AndroidJUnit4::class)
class JobLineBoardTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val on = InstrumentationRegistry.getInstrumentation()
    private var dark by mutableStateOf(false); private var was = 100
    private lateinit var vm: PiSessionViewModel

    @Before fun ready() {
        was = PiUiScale.scalePercent
        on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, PiUiScale.NATIVE_PERCENT); AgentStore.resetForTest(on.targetContext) }
        rule.runOnUiThread {
            @Suppress("DEPRECATION") rule.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            applyPiSystemBars(rule.activity.window, dark = false); vm = PiSessionViewModel(rule.activity.application)
            // With an assistant the app has its tabs.
            AgentStore.receive(Json.parseToJsonElement(agent("")).jsonObject)
        }
    }
    private fun agent(messages: String) = """{"kind":"agent","engine":"pi","now":${System.currentTimeMillis()},"id":"assistant","name":"Cpt. Barnacles","link":"live","mood":"idle","version":null,"openUrl":"","activity":null,"writing":"","unread":false,"unprompted":false,"finishedLongAt":null,"stopping":false,
        "messages":[$messages],"waiting":[],"olderCursor":null,"artwork":"t1","driving":null,"files":true,"model":{"here":"","now":{"id":"c/o","name":"Opus 5.6"},"choices":[]},"made":true}"""
    /** The message box folds when he looks back, as on the board. */
    private fun fold() {
        rule.onRoot().performTouchInput { swipe(Offset(centerX, height * 0.35f), Offset(centerX, height * 0.55f), 400) }; rule.waitForIdle()
        waits { count("composer-folded-bar") == 1 }
    }
    @After fun back() = on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, was); AgentStore.resetForTest(null); AppTabs.place = AppTab.Agents }
    private fun keep(name: String) = keepBoardPicture(rule, rule.activity.window.decorView, name)
    private fun tap(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun count(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun waits(what: () -> Boolean) = rule.waitUntil(5_000) { what() }

    /** A picture with something in it, so that one sees where it begins. */
    private fun jpeg(tone: Int): ByteArray {
        val b = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.drawColor(tone)
        val p = android.graphics.Paint().apply { color = 0xFFE0A030.toInt() }; for (i in 0 until 10) c.drawRect(30f, 30f + i * 38, 270f - i * 12, 44f + i * 38, p)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }
    private fun image(tone: Int) = PiImage(Base64.encodeToString(jpeg(tone), Base64.NO_WRAP), "image/jpeg")
    private val three = listOf(0xFFF8F6F0, 0xFF3A2A12, 0xFF14181F).map { image(it.toInt()) }

    private val talk = listOf<TranscriptItem>(
        AssistantText("a1", 1, "I found why the project picker disappeared: a note that arrives in a new chat counted as its first message."),
        UserMessage("u1", 1, "Good. Does the plus still work?"),
        AssistantText("a2", 1, "- The picker stays until **you** send something.\n- Notes from other chats no longer count.\n- The + button stays hidden until the chat has its first message, as before."),
        ended("j-000001", "Replaying your recording on the emulator", "failed (exit 1) after 0:20", 1),
        AssistantText("a3", 1, "The first replay stopped because the test looked for the picker too early. I fixed the test and ran it again."),
        ended("j-000002", "Replaying your recording once more", "is done after 0:25", 0),
        AssistantText("a4", 1, "I replayed your recording on an emulator set to your phone's screen size: the note arrives, the space shrinks as it does with the keyboard, then a message is sent. The picker behaved correctly at each step. I haven't tested it with a live connection to your Mac, so that's what to try on your phone.\n\nThis is the only change on `main` since build 151, so nothing else would come along with it."),
        UserMessage("u2", 1, "Yes"),
        AssistantText("a5", 1, "Building version 152 from `main`. It takes about three minutes, and you can go on writing here meanwhile. The signed build runs apart from this chat, and I'm called when it ends.\n\nAfter that I install it, look up the version that is really on the phone, and give you the short list of things to try."),
    )
    private fun ended(id: String, title: String, words: String, code: Int) = HookMessage("n$id", System.currentTimeMillis(), "job.ended",
        "The job $id, \"$title\", $words. This comes from pi-jobs, not from the owner. Go on with what depended on it.\n\nexit $code", Json.parseToJsonElement("""{"id":"$id","title":"$title","code":$code}"""))
    private fun put(jobs: List<String>, items: List<TranscriptItem> = talk) {
        rule.runOnUiThread { vm._state.value = vm._state.value.let { it.copy(boot = Boot.Ready, transcript = items, revision = it.revision + 1, ext = it.ext.copy(widgets = if (jobs.isEmpty()) emptyList() else listOf(ExtPanel("jobs", jobs)))) } }; rule.waitForIdle()
    }
    private fun chat() { on.runOnMainSync { AppTabs.place = AppTab.Coding }; rule.setContent { OwnersTheme(dark) { AppTabFrame(AppTab.Coding, {}) { ChatScreen(WindowInsets.statusBars.asPaddingValues(), vm, {}, {}, {}) } } }; rule.waitForIdle() }

    private val over = listOf("✗ Replaying your recording on the emulator · failed (exit 1), 0:20", "✓ Replaying your recording once more · is done, 0:25", "✓ Last run with the gap under the note · is done, 0:35")

    @Test fun theJobLine() {
        put(listOf("▸ Building version 152 · 1:04", "   2/4 building the app") + over); chat(); fold()
        assertEquals("one line, however many there are", 1, count("job-line")); rule.onNodeWithText("+3").assertIsDisplayed(); keep("running")
        tap("more-jobs"); waits { count("recent-3") == 1 }; keep("list")
        rule.onNodeWithTag("recent-3", useUnmergedTree = true).performClick(); rule.waitForIdle(); rule.onNodeWithText("Failed after 0:20").assertExists()
    }
    @Test fun theLatestFailed() { put(over.drop(1) + "✗ Building version 152 · failed (exit 1), 1:34"); chat(); fold(); keep("failed"); rule.onNodeWithText("+2").assertIsDisplayed() }
    @Test fun aJobsEndIsQuiet() {
        val name = "Comparing Gemini prompts on short phrases"
        put(listOf("✗ $name · failed (exit 1), 0:25"), listOf(
            AssistantText("a1", 1, "None of this is in the app yet. I'll tell you what the test shows and what I'd build from it."), ended("j-ebf60e", name, "failed (exit 1) after 0:25", 1),
            AssistantText("a2", 1, "The comparison didn't run, so I have no results yet. The script needs the Gemini key from your HomeAgentic vault, and 1Password didn't answer within 25 seconds. Most likely it was waiting for approval on the Mac's screen, though I haven't confirmed that. Nothing was sent to Gemini.\n\nIf you're at the Mac, look for the 1Password request and allow it. Then I'll run the comparison again."),
        ))
        chat(); keep("job-mark"); assertTrue("Pi's instructions are not for him", rule.onAllNodes(androidx.compose.ui.test.hasText("pi-jobs", substring = true)).fetchSemanticsNodes().isEmpty())
        tap("job-mark"); waits { rule.onAllNodes(androidx.compose.ui.test.hasText("Failed after 0:25")).fetchSemanticsNodes().size == 2 }
    }
    @Test fun imagesInACodingChat() {
        put(listOf("▸ Building version 152 · 1:04", "   2/4 building the app") + over); rule.runOnUiThread { vm.composerDraft.attachments.value = three; vm.composerDraft.text.value = "These are the three places I mean" }; chat()
        waits { count("remove-2") == 1 }; keep("chat-images-down"); removeAndClear { vm.composerDraft.attachments.value.size }
    }
    private fun removeAndClear(left: () -> Int) {
        tap("remove-1"); waits { left() == 2 }; assertEquals(1, count("clear-images")); tap("remove-1"); waits { left() == 1 }; waits { count("clear-images") == 0 }
    }
    private fun sessions(name: String) {
        val now = System.currentTimeMillis()
        fun s(id: String, cwd: String, title: String, minutes: Long) = SessionSummary(file = File("/x/$id.jsonl"), id = id, cwd = "/root/$cwd", cwdShort = "~/$cwd", pathShort = "~/$id", startedAt = now - minutes * 60_000 - 60_000, lastActivityAt = now - minutes * 60_000, name = title, firstMessage = title, messageCount = 12, parentSession = null)
        rule.runOnUiThread {
            AppTabs.place = AppTab.Coding; val rows = (listOf("Stop skipping the project picker", "Voicebar keeps the last words", "Tide app: next low water", "Handoff cards are too tall", "Feed: fewer repeats", "Crew names in the row", "Search in the model picker", "Space for the camping list")).mapIndexed { i, t -> s("s$i", listOf("pi-android", "BubbleKeyboard", "pi-studio-extensions")[i % 3], t, 30L * (i + 1)) }
            vm._sessionList.value = vm._sessionList.value.copy(rows = rows, total = rows.size, loading = false); vm.startDraft.attachments.value = three; vm.startDraft.text.value = "These job cards keep stacking up"
        }
        rule.setContent { OwnersTheme(dark) { AppTabFrame(AppTab.Coding, {}) { CompositionLocalProvider(LocalChatListPlace provides ChatListPlace.Page) { SessionsScreen(WindowInsets.statusBars.asPaddingValues(), vm, {}, {}) } } } }
        waits { count("remove-2") == 1 }; keep(name)
    }
    @Test fun imagesInANewChat() { sessions("images"); removeAndClear { vm.startDraft.attachments.value.size } }
    @Test fun imagesInANewChatDark() { dark = true; sessions("images-dark"); tap("clear-images"); waits { vm.startDraft.attachments.value.isEmpty() && count("remove-0") == 0 } }

    @Test fun imagesForTheAssistant() {
        val now = System.currentTimeMillis()
        fun said(id: Int, role: String, text: String) = """{"id":"m$id","seq":$id,"role":"$role","at":$now,"runId":"r$id","blocks":[{"kind":"text","text":"$text"}]}"""
        val talk = (1..6).joinToString { said(it, if (it % 2 == 1) "user" else "agent", if (it % 2 == 1) "Find me a quiet dehumidifier. And what could we do on Saturday, with the telescope?" else "Tweak looks for one, Peso plans the day, and Shellington checks the sky. I tell you when they are back, and what I would do.") }
        val view = agent(talk)
        val folder = File(on.targetContext.cacheDir, "agent-files").apply { mkdirs() }; File(folder, "aa01.jpg").writeBytes(jpeg(0xFF3A2A12.toInt())); File(folder, "aa02.jpg").writeBytes(jpeg(0xFFF8F6F0.toInt()))
        fun f(id: Long, name: String, stored: String?, t: StagedFile.Transfer = StagedFile.Transfer.Done) = StagedFile("", name, 240 * 1024, mac = "m", uploadId = id, transfer = t, stored = stored)
        val form = f(3, "field-trip-form.pdf", "aa03")
        on.runOnMainSync { AppTabs.place = AppTab.Agents; AgentStore.receive(Json.parseToJsonElement(view).jsonObject); AgentStore.stageForTest(listOf(f(1, "a.jpg", "aa01"), f(2, "b.jpg", "aa02"), form)) }
        rule.setContent { OwnersTheme(dark) { InTabs() } }; rule.waitForIdle(); keep("assistant-images")
        on.runOnMainSync { AgentStore.stageForTest(listOf(f(1, "a.jpg", "aa01"), f(4, "c.jpg", null, StagedFile.Transfer.Sending(0.4f)), f(5, "d.jpg", null, StagedFile.Transfer.Failed(StagedFile.Reason.Connection)))) }
        keep("assistant-waiting"); rule.onNodeWithText("Didn't reach your Mac. Tap to retry").assertExists(); assertEquals("one on its way is a square, a failed one is not", 2, count("remove-0") + count("remove-1"))
        tap("clear-images"); waits { AgentStore.staged.isEmpty() }
    }
}

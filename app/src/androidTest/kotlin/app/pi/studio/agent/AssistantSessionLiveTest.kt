package app.pi.studio.agent

import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.AssistantText
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.studio.attention.StudioAttention
import app.pi.studio.chat.engineLive
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.PiSessionViewModel
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A session that the assistant opened, in the whole app (openspec assistant-fixes-himself): the row under his message leads to
 * it. The same lab as [AgentCardsLiveTest], with the app paired to it first (StudioPairingTest). Needs `-e wholeApp yes`.
 */
@RunWith(AndroidJUnit4::class)
class AssistantSessionLiveTest {
    @Test fun theRowOpensTheSession() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun until(what: String, seconds: Int = 90, done: () -> Boolean) {
            val end = System.currentTimeMillis() + seconds * 1000
            while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; Thread.sleep(150) }
            throw AssertionError("timed out: $what")
        }
        lateinit var vm: PiSessionViewModel
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.engineLive() }
            until("he is there") { AgentStore.summary != null }
            instrumentation.runOnMainSync { AgentStore.enter(chat = true); AgentStore.say("Please mend the bookmarks") }
            until("the question") { AgentStore.view!!.waiting.isNotEmpty() }
            val card = AgentStore.view!!.waiting.first()
            instrumentation.runOnMainSync { AgentStore.answer(card, card.blocks.first(), "allow") { } }
            until("the result") { AgentStore.history.messages.any { m -> m.blocks.any { "has finished" in it.text } } }
            val row = AgentStore.history.messages.flatMap { it.blocks }.last { it.kind == "session" }
            instrumentation.runOnMainSync { AgentStore.leave(chat = true); StudioAttention.opening = ChatAttention(sessionRecordKey(row.sessionFile), AttentionKind.Done, 0, row.label, "", row.workspaceId, row.sessionFile) }
            until("the session is shown") { vm.state.value.transcript.any { it is AssistantText && "keep their order" in it.text } && vm.state.value.meta.sessionFile?.let(::sessionRecordKey) == sessionRecordKey(row.sessionFile) }
        }
    }
}

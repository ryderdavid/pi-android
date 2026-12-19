package app.pi.studio

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.Link
import app.pi.remote.RemoteTailscaleTransport
import app.pi.remote.StudioHttpException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Moving a Scratch conversation into a project, from the phone (openspec unify-chat-into-idea-mode 7.4).
 * Opt-in (`-e ideaLab yes`): the debug build must be paired with `pi-remote-daemon/scripts/idea-lab.ts`
 * through `adb reverse`, whose scripted model answers without tools and which has a `reader` project.
 */
@RunWith(AndroidJUnit4::class)
class StudioMoveTest {
    @Test fun moveScratchConversationIntoAProject() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val profile = checkNotNull(StudioSettings(context).load())
        val api = profile.api()
        val id = api.open(SCRATCH_WORKSPACE).id
        val link = RemoteTailscaleTransport(api, SCRATCH_WORKSPACE, id)
        val queue = LinkedBlockingQueue<JSONObject>()
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch {
            val source = link.inputStream.bufferedReader()
            runCatching { while (true) queue.add(JSONObject(source.readLine() ?: break)) }
        }
        val writer = link.outputStream.bufferedWriter()
        fun send(name: String, args: JSONObject = JSONObject()) {
            writer.write(JSONObject().put("cmd", name).put("id", name).put("args", args).toString())
            writer.newLine()
            writer.flush()
        }
        fun until(match: (JSONObject) -> Boolean): JSONObject {
            while (true) {
                val frame = queue.poll(45, TimeUnit.SECONDS) ?: error("Timeout waiting for the host")
                if (match(frame)) return frame
            }
        }
        try {
            link.connect()
            runBlocking { withTimeout(15_000) { link.status.first { it == Link.LIVE } } }
            until { it.optString("name") == "host.ready" }
            send("session.open")
            until { it.optString("id") == "session.open" }
            send("session.new")
            val fresh = until { it.optString("id") == "session.new" }
            // Scratch starts with Idea mode on (the status rides on the reply's state).
            assertEquals("on", fresh.getJSONObject("data").getJSONObject("state").getJSONObject("extensionStatuses").optString("idea"))
            send("chat.send", JSONObject().put("message", "plan the reader search screen"))
            until { it.optString("name") == "agent" && it.getJSONObject("data").optString("type") == "agent_settled" }

            val refused = runCatching { api.move(id, "repo:../escape") }.exceptionOrNull() as? StudioHttpException
            assertTrue("a destination outside the code folder is refused", refused?.status in setOf(403, 404))
            val file = api.move(id, "repo:reader")
            assertTrue("the copy lives with the project's sessions", file.endsWith(".jsonl"))
            until { it.optString("name") == "agent" && it.getJSONObject("data").optJSONObject("message")?.optString("customType") == "studio.moved" }

            // The copy opens in the project, as the drawer would open it.
            val copy = api.openFile("repo:reader", file)
            assertTrue(copy.id.isNotBlank())
            assertEquals("the same file opens the same process", copy.id, api.openFile("repo:reader", file).id)
        } finally {
            runCatching { send("host.shutdown") }
            link.close()
            scope.cancel()
        }
    }
}

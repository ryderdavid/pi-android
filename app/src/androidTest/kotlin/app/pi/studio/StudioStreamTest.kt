package app.pi.studio

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.remote.Link
import app.pi.remote.RemoteTailscaleTransport
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Explicit opt-in. Starts a fresh SDK session and uses the paired Studio's model. */
@RunWith(AndroidJUnit4::class)
class StudioStreamTest {
    @Test fun realTurnAndHandoff() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveStudio") == "yes")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val profile = checkNotNull(StudioSettings(context).load())
        check(profile.workspace == "repo:pi-android")
        val api = profile.api()
        val id = api.session(profile.workspace)
        val link = RemoteTailscaleTransport(api, profile.workspace, id)
        val queue = LinkedBlockingQueue<JSONObject>()
        val job = CoroutineScope(Dispatchers.IO).launch {
            val source = link.inputStream.bufferedReader()
            runCatching { while (true) queue.add(JSONObject(source.readLine() ?: break)) }
        }
        val writer = link.outputStream.bufferedWriter()
        var seq = 0L
        var deltas = 0
        var queued = false
        var complete = false
        fun receive(): JSONObject {
            val frame = queue.poll(45, TimeUnit.SECONDS) ?: error("Timeout waiting for SDK")
            if (frame.optString("t") == "evt") {
                val next = frame.getLong("seq")
                if (seq > 0L) assertEquals("SDK event sequence",seq + 1, next)
                seq = next
                if (frame.optString("name") == "agent") {
                    val event = frame.getJSONObject("data")
                    when (event.optString("type")) {
                        "message_update" -> deltas++
                        "agent_settled" -> if (queued) complete = true
                    }
                }
            }
            return frame
        }
        fun send(name: String, args: JSONObject = JSONObject()) {
            val request = JSONObject().put("cmd",name).put("id",name).put("args",args)
            writer.write(request.toString())
            writer.newLine()
            writer.flush()
        }
        fun response(name: String): JSONObject {
            while (true) {
                val frame = receive()
                if (frame.optString("id") == name) {
                    assertTrue("SDK rejected " + name,frame.optBoolean("ok"))
                    return frame.getJSONObject("data")
                }
            }
        }
        fun waitFor(status: Link) = runBlocking { withTimeout(15000) { link.status.first { it == status } } }
        try {
            link.connect()
            waitFor(Link.LIVE)
            while (receive().optString("name") != "host.ready") { }
            send("session.open")
            val session = response("session.open").getString("sessionId")
            send("chat.send",JSONObject().put("message","Do not use tools. Reply with the numbers 1 to 60 in ascending order."))
            assertEquals("started",response("chat.send").getString("disposition"))
            send("session.steer",JSONObject().put("message","Reply with only STEERED. No tools."))
            send("session.followUp",JSONObject().put("message","Reply with only FOLLOWED. No tools."))
            queued = true
            response("session.steer")
            response("session.followUp")
            while (deltas == 0 && !complete) receive()
            assertTrue("Expected a live token before disconnect", deltas > 0 && !complete)
            // Drop only this test socket. No radio changes or interference with other clients.
            val socket = link.javaClass.getDeclaredField("socket").apply { isAccessible = true }.get(link)
            Class.forName("okhttp3.WebSocket").getMethod("cancel").invoke(socket)
            waitFor(Link.OFFLINE)
            waitFor(Link.LIVE)
            while (!complete) receive()
            send("session.snapshot",JSONObject().put("messages",true))
            val snapshot = response("session.snapshot")
            assertEquals(session,snapshot.getString("sessionId"))
            val rows = snapshot.getJSONArray("messages")
            val user = mutableListOf<String>()
            val assistant = mutableListOf<String>()
            for (index in 0 until rows.length()) {
                val message = rows.getJSONObject(index)
                when (message.optString("role")) {
                    "user" -> user.add(message.get("content").toString())
                    "assistant" -> assistant.add(message.get("content").toString())
                    "toolResult" -> fail("Unexpected tool call in test")
                }
            }
            assertEquals(3,user.size)
            assertEquals(1,user.count { "STEERED" in it })
            assertEquals(1,user.count { "FOLLOWED" in it })
            assertTrue("Missing follow-up response",assistant.last().contains("FOLLOWED"))
            assertTrue(deltas > 1)
        } finally {
            runCatching { send("host.shutdown") }
            link.close()
            job.cancel()
        }
    }
}

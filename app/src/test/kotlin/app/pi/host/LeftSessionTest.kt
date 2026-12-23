package app.pi.host

import app.pi.ui.newSessionFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec new-chat-fixes D1 to D3: what a conversation that was left may still do. */
class LeftSessionTest {
    private val sent = mutableListOf<String>()
    private val client = PiHostClient({ sent += it })
    private val api = HostEngineApi(HostCommands(client))
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var outcome = "waiting"

    private fun ask() = scope.launch {
        outcome = try { api.newSession(); "answered" } catch (e: CancellationException) { "stopped"; throw e.also { outcome = "stopped" } }
            catch (e: HostCommandException) { "failed ${e.code}" }
    }
    private fun answer(n: Int) = client.onLine("""{"t":"res","id":"c$n","ok":true,"data":{"cancelled":false}}""")

    @Test fun `an answer reaches the conversation that asked`() {
        ask(); answer(1)
        assertEquals("answered", outcome)
    }

    @Test fun `an answer or a closed connection stops quietly once it was left`() {
        ask(); api.left = true; answer(1)
        assertEquals("stopped", outcome)
        api.left = false; ask(); api.left = true; client.close("closed")
        assertEquals("stopped", outcome)
        assertEquals("the commands themselves still went out", 2, sent.size)
    }

    @Test fun `a kept connection works again after coming back`() {
        api.left = true; api.left = false
        ask(); answer(1)
        assertEquals("answered", outcome)
    }

    @Test fun `a connection that dies on its own is still reported, in plain words`() {
        ask(); client.close("closed")
        assertEquals("failed closed", outcome)
        for (code in listOf(HostException.CLOSED, HostException.IO, HostException.TIMEOUT)) {
            val text = newSessionFailure(HostCommandException("session.new", "会话已关闭", code))
            assertTrue(text, "session.new" !in text && "会话已关闭" !in text)
        }
        assertEquals("pi's own reason", newSessionFailure(HostCommandException("session.new", "pi's own reason", "HOST")))
    }

    /** Seen on the A35: the process ending and the app closing it clear the same waiting command at once. */
    @Test fun `closing from two threads at once never throws`() {
        val pool = java.util.concurrent.Executors.newFixedThreadPool(2)
        try {
            repeat(20_000) {
                val c = PiHostClient({ })
                scope.launch { runCatching { c.call("session.new", timeoutMs = 0) } }
                val gate = java.util.concurrent.CyclicBarrier(2)
                val both = List(2) { n -> pool.submit { gate.await(); if (n == 0) c.close("ended") else c.close("closed") } }
                both.forEach { it.get() }
                assertEquals(0, c.pendingCount)
            }
        } finally { pool.shutdownNow() }
    }

    @Test fun `a new chat asks for an empty session instead of saying nothing`() {
        assertEquals("""{"session":{}}""", OpenArgs(empty = true).toJson().toString())
        assertEquals("""{"session":{"continue":true}}""", OpenArgs(continueRecent = true).toJson().toString())
        assertEquals("{}", OpenArgs().toJson().toString())
    }
}

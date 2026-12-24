package app.pi.host

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec follow-moved-session-events: the same chat, now in a new host process that counts from the start. */
class MovedHostTest {
    private val client = PiHostClient({})
    private val seen = mutableListOf<String>()

    private fun event(seq: Int, epoch: Int, name: String) =
        client.onLine("""{"t":"evt","seq":$seq,"epoch":$epoch,"name":"$name","data":{}}""")
    private fun state(epoch: Int, seq: Int) =
        Json.parseToJsonElement("""{"epoch":$epoch,"seq":$seq,"sessionId":"s"}""").jsonObject

    @Test fun `events of the new process are heard`() {
        CoroutineScope(Dispatchers.Unconfined).launch {
            client.signals.collect { if (it is HostSignal.Event) seen += it.name }
        }
        event(1, 0, "host.ready")
        for (seq in 2..900) event(seq, 3, "old")
        seen.clear()
        event(1, 0, "host.ready")
        event(40, 1, "agent")
        event(41, 1, "agent")
        assertEquals(listOf("host.ready", "agent", "agent"), seen)
        assertEquals(1L, client.epoch.value)
        event(41, 1, "repeat")
        event(42, 0, "late")
        assertEquals("repeats and late events are still dropped", 3, seen.size)
    }

    @Test fun `the state of the new process replaces a higher numbered one`() {
        val store = HostStateStore()
        store.offer(state(3, 900))
        assertFalse(store.offer(state(1, 40)))
        store.replace(state(1, 40))
        assertEquals(40L, store.state.value?.seq)
        assertTrue(store.offer(state(1, 41)))
    }
}

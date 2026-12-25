package app.pi.studio.agent

import app.pi.studio.agent.AgentComputer.Phase
import app.pi.studio.agent.AgentComputer.Trouble
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec agent-live-view, on a clock the test moves. */
class AgentComputerTest {
    private var time = 0L
    private val sleepers = mutableListOf<Pair<Long, CompletableDeferred<Unit>>>()
    private fun advance(ms: Long) {
        val end = time + ms
        while (true) {
            sleepers.removeAll { it.second.isCancelled }
            val next = sleepers.filter { it.first <= end }.minByOrNull { it.first } ?: break
            sleepers.remove(next); time = next.first; next.second.complete(Unit)
        }
        time = end
    }
    private inner class Mac : ComputerLink {
        val calls = mutableListOf<String>()
        var state = "running"; var lease: String? = null; var down = false; var refuse = false; var waits: String? = "run1"; var picture = true
        var slowTake: CompletableDeferred<Unit>? = null
        private fun call(name: String) { calls += name; if (down) throw IOException("down"); if (refuse) throw ComputerRefused() }
        private fun mine(held: String?) { if (held != null && held != lease) throw ComputerRefused() }
        override suspend fun status(): ComputerStatus { call("status"); return ComputerStatus(state, state == "running", lease) }
        override suspend fun wake(): ComputerStatus { call("wake"); state = "running"; return status() }
        override suspend fun screen(lease: String?): String? { call("screen:$lease"); mine(lease); return if (picture) "https://h/novnc/session/x/1.a/embed.html" else null }
        override suspend fun take(): String { call("take"); slowTake?.await(); lease = "L" + calls.size; return lease!! }
        override suspend fun keep(lease: String?, used: Boolean) { call("keep:${lease != null}:$used"); mine(lease) }
        override suspend fun give(lease: String?, run: String?, done: Boolean) {
            call("give:$run:$done")
            if (run != null) { if (run != waits) throw ComputerRefused(); waits = null }
            this.lease = null
        }
        fun count(prefix: String) = calls.count { it.startsWith(prefix) }
    }
    private val mac = Mac()
    private val computer = AgentComputer(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), mac, { time }) { ms ->
        CompletableDeferred<Unit>().also { sleepers += (time + ms) to it }.let { gate -> try { gate.await() } finally { gate.cancel() } }
    }
    private fun live() { computer.heard(computer.page!!.serial, "connected"); assertEquals(Phase.Live, computer.phase) }
    private fun opened() { computer.open(); live() }
    private fun controlled() { opened(); computer.take(); live(); assertEquals(mac.lease, computer.lease); assertTrue(computer.page!!.control) }

    @Test fun `a sleeping computer is woken, and without a picture it says so`() {
        mac.state = "suspended"
        opened()
        assertEquals(1, mac.count("wake"))
        assertFalse(computer.page!!.control)
        computer.close()
        mac.picture = false
        computer.open(); advance(60_000)
        assertEquals(Phase.Failed, computer.phase)
        mac.picture = true
        computer.restart(); live()
    }

    @Test fun `a lost screen comes back by itself, but not for ever`() {
        opened(); val first = computer.page!!
        advance(20_000)
        computer.heard(first.serial, "disconnected")
        assertNull(computer.page)
        advance(2_000)
        assertNotEquals("the same address is loaded again", first.serial, computer.page!!.serial)
        computer.heard(first.serial, "failed")
        assertEquals("an earlier page no longer counts", Phase.Connecting, computer.phase)
        live()
        mac.down = true; computer.heard(computer.page!!.serial, "disconnected"); advance(60_000)
        assertEquals(Phase.Failed, computer.phase)
        val calls = mac.count("status"); advance(60_000)
        assertEquals("no loop", calls, mac.count("status"))
    }

    @Test fun `a page that says nothing is a lost one`() {
        computer.open(); val first = computer.page!!.serial
        advance(17_000)
        assertNotEquals(first, computer.page!!.serial)
    }

    @Test fun `control is renewed while it is used, and handed back`() {
        controlled()
        computer.heard(computer.page!!.serial, "input")
        advance(60_000)
        assertEquals(1, mac.count("keep:true:true")); assertEquals(1, mac.count("keep:true:false"))
        computer.handBack(); live()
        assertNull(computer.lease); assertNull(mac.lease); assertFalse(computer.page!!.control)
    }

    @Test fun `closing gives control back and answers nothing, also while it is being taken`() {
        controlled(); computer.close()
        assertNull(mac.lease); assertEquals("run1", mac.waits)
        opened(); mac.slowTake = CompletableDeferred()
        computer.take(); computer.close()
        mac.slowTake!!.complete(Unit)
        assertNull(mac.lease)
        val calls = mac.calls.size; advance(120_000)
        assertEquals("nothing goes on", calls, mac.calls.size)
    }

    @Test fun `control survives a visit to another app, but not a forgotten one`() {
        controlled(); val page = computer.page
        computer.away(); advance(5 * 60_000); computer.back()
        assertEquals(mac.lease, computer.lease); assertEquals(page, computer.page)
        computer.away(); advance(11 * 60_000)
        assertNull(mac.lease); assertNull(computer.lease)
        computer.back(); live()
        assertFalse(computer.page!!.control)
    }

    @Test fun `watching stops while the app is away, so that his computer can sleep`() {
        opened(); computer.away(); assertNull(computer.page)
        val calls = mac.calls.size; advance(5 * 60_000)
        assertEquals(calls, mac.calls.size)
        computer.back(); live()
    }

    @Test fun `a glance neither wakes his computer nor keeps it awake`() {
        mac.state = "booting"
        computer.open(glance = true); advance(5_000)
        assertNull(computer.page); assertEquals(Phase.Connecting, computer.phase)
        mac.state = "running"; advance(2_000); live()
        advance(5 * 60_000)
        assertEquals(0, mac.count("wake") + mac.count("keep"))
        computer.close(); mac.state = "suspended"
        computer.open(glance = true); advance(60_000)
        assertEquals(Phase.Failed, computer.phase); assertEquals(0, mac.count("wake"))
        computer.close(); computer.open()
        assertEquals("the full screen wakes it", 1, mac.count("wake"))
    }

    @Test fun `control that ended elsewhere is said and the picture goes on`() {
        controlled(); mac.lease = "someone"
        advance(30_000)
        assertEquals(Trouble.Ended, computer.trouble); assertNull(computer.lease)
        live(); assertFalse(computer.page!!.control)
    }

    @Test fun `a refusal and a lost connection are told apart`() {
        opened()
        mac.refuse = true; computer.take(); assertEquals(Trouble.Refused, computer.trouble)
        mac.refuse = false; mac.down = true; computer.take(); assertEquals(Trouble.Unreached, computer.trouble)
        assertEquals(Phase.Live, computer.phase); assertFalse(computer.busy)
    }

    @Test fun `his request is answered once`() {
        controlled(); var closed = 0
        computer.answer("run1", done = true) { closed++; computer.close() }
        assertEquals(1, closed); assertNull(mac.lease); assertEquals(1, mac.count("give:"))
        opened(); computer.answer("run1", done = false) { closed++ }
        assertEquals(1, closed); assertEquals(Trouble.TooLate, computer.trouble)
    }

    @Test fun `the page is held to its own address and to a few words`() {
        val base = "https://mac.example:8463/novnc/session/view/17.abc_-/"
        assertEquals(base, AgentScreenPage.base(base + "embed.html?view_only=true&path=%2Fnovnc"))
        for (bad in listOf("https://mac.example/app/x", "file:///novnc/session/view/1.a/embed.html", "https://a/novnc/session/view/1.a/", "https://a/x/novnc/session/view/1.a/e.html"))
            assertNull(bad, AgentScreenPage.base(bad))
        assertTrue(AgentScreenPage.admits(base, base + "core/rfb.js"))
        for (bad in listOf("https://mac.example:8463/rpc/x", base + "../../../../rpc/x", base + "%2E%2e/x", "https://evil.example/", "http://192.168.1.1/"))
            assertFalse(bad, AgentScreenPage.admits(base, bad))
        assertTrue("connect-src wss://mac.example:8463 " in AgentScreenPage.policy(base))
        assertEquals("connected", AgentScreenPage.word("""{"rakazoScreen":"connected"}"""))
        for (bad in listOf(null, "", "connected", """{"rakazoScreen":"take"}""", """{"rakazoScreen":"connected","x":1}""")) assertNull(AgentScreenPage.word(bad))
    }

    @Test fun `only a page with Rakazo's touch buttons is tidied, after its own styles`() {
        val page = "<html><head><style>#mobile-view-controls{}</style></head><body><div id=\"mobile-controls\"></div></body></html>"
        val tidy = AgentScreenPage.tidy(page)
        assertTrue(tidy.indexOf("repeat(4,40px)") in tidy.indexOf("</style>")..tidy.indexOf("</head>"))
        val other = "<html><head></head><body></body></html>"
        assertEquals(other, AgentScreenPage.tidy(other))
    }

    @Test fun `the newest waiting request is the one to answer`() {
        fun asks(run: String, waiting: Boolean) = AgentMessage(id = run, runId = run, blocks = listOf(AgentBlock(kind = "unsupported", type = "computer", label = "why $run", waiting = waiting)))
        assertEquals(ComputerRequest("b", "why b"), AgentRules.request(listOf(asks("a", true), asks("b", true), asks("c", false))))
        assertNull(AgentRules.request(listOf(asks("a", false))))
    }
}

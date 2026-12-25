package app.pi.studio.agent

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.StudioApi
import app.pi.ui.theme.PiTheme
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec agent-live-view: a page that misbehaves, the owner's part, and, on request, the real screen. */
@RunWith(AndroidJUnit4::class)
class AgentScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val servers = mutableListOf<ServerSocket>()
    private val asked = CopyOnWriteArrayList<String>()
    private val strangers = CopyOnWriteArrayList<String>()

    private fun serve(log: MutableList<String>, answer: (String) -> String?): Int {
        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).also { servers += it }
        thread(isDaemon = true) { while (!server.isClosed) runCatching { val s = server.accept(); thread(isDaemon = true) { runCatching { s.use {
            val input = s.getInputStream().bufferedReader(); val path = input.readLine().split(' ')[1]
            while (!input.readLine().isNullOrEmpty()) { }
            log += path
            val body = answer(path)?.toByteArray()
            val head = if (body == null) "HTTP/1.1 404 No\r\nContent-Length: 0\r\n" else "HTTP/1.1 200 OK\r\nContent-Type: ${if (path.contains(".js")) "text/javascript" else "text/html"}\r\n" +
                "Content-Security-Policy: sandbox allow-scripts allow-pointer-lock\r\nContent-Length: ${body.size}\r\n"
            s.getOutputStream().run { write((head + "Connection: close\r\n\r\n").toByteArray()); body?.let(::write); flush() }
        } } } } }
        return server.localPort
    }
    @After fun stop() = servers.forEach { it.close() }

    /** Says it is connected only after everything it tried has been settled, one way or the other. */
    private fun page(stranger: Int) = """<!doctype html><html><head><script>
        const say = (w) => window.ReactNativeWebView.postMessage(JSON.stringify({rakazoScreen: w}));
        say("loading");
        const tries = [
          fetch("/rpc/bots/get").catch(() => {}), fetch("http://127.0.0.1:$stranger/fetch", {mode: "no-cors"}).catch(() => {}),
          new Promise((r) => { const s = new WebSocket("ws://127.0.0.1:$stranger/socket"); s.onerror = s.onopen = r; }).catch(() => {}),
          new Promise((r) => { const i = new Image(); i.onload = i.onerror = r; i.src = "http://127.0.0.1:$stranger/image"; }),
          new Promise((r) => { try { localStorage.setItem("a", "b"); document.title = "stored"; } catch {} r(); }),
        ];
        try { window.open("http://127.0.0.1:$stranger/window"); } catch {}
        window.addEventListener("pointerdown", () => say("input"));
      </script><script src="own.js"></script></head><body style="background:#246">
      <script>Promise.allSettled(tries).then(() => { say("take"); say(window.own ? "connected" : "failed"); setTimeout(() => { location.href = "http://127.0.0.1:$stranger/away"; }, 50); });</script></body></html>"""

    private inner class Mac(val port: Int) : ComputerLink {
        val calls = CopyOnWriteArrayList<String>()
        override suspend fun status() = ComputerStatus("running", true)
        override suspend fun wake() = status()
        override suspend fun screen(lease: String?) = "http://127.0.0.1:$port/novnc/session/${if (lease == null) "view" else "control"}/1.pass/embed.html?view_only=${lease == null}"
        override suspend fun take(): String { calls += "take"; return "lease" }
        override suspend fun keep(lease: String?, used: Boolean) { calls += "keep" }
        override suspend fun give(lease: String?, run: String?, done: Boolean) { calls += "give:$lease:$run:$done" }
    }
    private fun computer(link: ComputerLink) = AgentComputer(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), link)
    private fun await(tag: String, ms: Long = 10_000) = rule.waitUntil(ms) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun live(c: AgentComputer, ms: Long = 20_000) = rule.waitUntil(ms) { c.phase == AgentComputer.Phase.Live }
    private fun picture(name: String) {
        rule.waitForIdle(); Thread.sleep(700)
        File(File(instrumentation.targetContext.filesDir, "agent-screen").apply { mkdirs() }, "$name.png").outputStream()
            .use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun aPageThatMisbehavesReachesNothing() {
        val stranger = serve(strangers) { "x" }
        val port = serve(asked) { if ("own.js" in it) "window.own = true;" else if ("embed.html" in it) page(stranger) else "reached" }
        val c = computer(Mac(port))
        rule.setContent { PiTheme(dark = true) { AgentComputerLayer(c, null, covered = false, onClose = {}) } }
        live(c); Thread.sleep(1_000)
        assertEquals("nothing elsewhere was reached", emptyList<String>(), strangers.toList())
        assertEquals(setOf("embed.html", "own.js"), asked.map { it.substringAfterLast('/').substringBefore('?') }.toSet())
        assertEquals("a word it may not say changes nothing", null, c.lease)
        assertEquals(AgentComputer.Phase.Live, c.phase)
    }

    @Test fun askedForHelpHeTakesControlAndIsDone() {
        val port = serve(asked) { if ("own.js" in it) "window.own = true;" else page(1) }
        val mac = Mac(port); val c = computer(mac); var closed = 0; var opened = 0
        val message = AgentMessage(id = "m", seq = 1.0, at = 1, runId = "run", blocks = listOf(AgentBlock(kind = "unsupported", type = "computer", label = "Please solve the puzzle", waiting = true)))
        val showing = androidx.compose.runtime.mutableStateOf(false)
        rule.setContent { PiTheme(dark = false) {
            if (showing.value) AgentComputerLayer(c, AgentRules.request(listOf(message)), covered = false, onClose = { closed++; showing.value = false })
            else Column { AgentMessageView(message, busy = false, onAnswer = { _, _, _ -> }, onOpenRakazo = {}, onOpenComputer = { opened++; showing.value = true }) }
        } }
        picture("asked")
        rule.onNodeWithTag("agent-computer-open").performClick()
        assertEquals(1, opened)
        live(c); picture("watching")
        rule.onNodeWithText("Please solve the puzzle").assertExists()
        rule.onNodeWithTag("agent-computer-skip").assertIsEnabled()
        rule.onNodeWithTag("agent-computer-take").performClick()
        await("agent-computer-done"); live(c); picture("control")
        assertTrue(asked.any { "/control/" in it })
        rule.onNodeWithTag("agent-computer-done").performClick()
        rule.waitUntil(5_000) { closed == 1 }
        assertEquals(listOf("take", "give:lease:run:true"), mac.calls.filter { it != "keep" })
    }

    /** The real screen: `-e liveScreen http://127.0.0.1:PORT -e liveToken TOKEN`, with both ports reversed to a private daemon. */
    @Test fun theRealScreen() {
        val args = InstrumentationRegistry.getArguments(); val endpoint = args.getString("liveScreen"); assumeTrue(endpoint != null)
        instrumentation.runOnMainSync { AgentStore.resetForTest(instrumentation.targetContext); AgentStore.connect(instrumentation.targetContext, StudioApi.debugLoopback(endpoint!!, args.getString("liveToken")!!)) }
        lateinit var c: AgentComputer
        instrumentation.runOnMainSync { c = AgentStore.computer()!! }
        val showing = androidx.compose.runtime.mutableStateOf(true)
        rule.setContent { PiTheme(dark = args.getString("liveDark") == "yes") { if (showing.value) AgentComputerLayer(c, null, covered = false, onClose = { showing.value = false }) } }
        live(c, 60_000); Thread.sleep(3_000); picture("real-watching")
        rule.onNodeWithTag("agent-computer-take").performClick()
        await("agent-computer-give"); live(c, 30_000); Thread.sleep(3_000); picture("real-control")
        // The address bar of his browser, by its place on a screen of 1280 by 800 fitted to the page's width.
        rule.onNodeWithTag("agent-computer-page").performTouchInput {
            val scale = minOf(width / 1280f, height / 800f); click(androidx.compose.ui.geometry.Offset((width - 1280 * scale) / 2 + 400 * scale, (height - 800 * scale) / 2 + 62 * scale))
        }
        Thread.sleep(1_500); picture("real-tapped")
        Thread.sleep((args.getString("liveHold") ?: "0").toLong())
        picture("real-held")
        rule.onNodeWithTag("agent-computer-give").performClick()
        await("agent-computer-take"); live(c, 30_000); picture("real-given")
        rule.runOnUiThread { showing.value = false }
        rule.waitUntil(5_000) { !c.isOpen }
        instrumentation.runOnMainSync { AgentStore.resetForTest(null) }
    }
}

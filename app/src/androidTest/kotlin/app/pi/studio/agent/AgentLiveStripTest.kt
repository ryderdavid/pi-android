package app.pi.studio.agent

import android.graphics.Bitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.StudioApi
import app.pi.ui.theme.PiTheme
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec live-view-in-chat, in the agent's whole chat with a small stand-in for the Mac and his screen. */
@RunWith(AndroidJUnit4::class)
class AgentLiveStripTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val mac = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
    private val calls = CopyOnWriteArrayList<String>()
    private val page = """<!doctype html><html><head><script>const say = (w) => window.ReactNativeWebView.postMessage(JSON.stringify({rakazoScreen: w}));
        window.addEventListener("pointerdown", () => say("input")); window.addEventListener("load", () => say("connected"));</script></head>
        <body style="margin:0;background:#fff;font:40px sans-serif"><div id="t" style="padding:20px"></div><script>let n = 0; setInterval(() => { t.textContent = "His page, " + ++n; }, 200);</script></body></html>"""

    @Before fun start() {
        thread(isDaemon = true) { while (!mac.isClosed) runCatching { val s = mac.accept(); thread(isDaemon = true) { runCatching { s.use {
            val input = s.getInputStream().bufferedReader(); val (method, path) = input.readLine().split(' ')
            var length = 0
            while (true) { val h = input.readLine(); if (h.isNullOrEmpty()) break; if (h.startsWith("content-length:", true)) length = h.substringAfter(':').trim().toInt() }
            repeat(length) { input.read() }
            val what = path.substringAfter("/agent/computer", "none")
            if (what != "none") calls += what.ifEmpty { "/status" }
            val (type, body) = when {
                "/novnc/" in path -> "text/html" to page
                what == "" && method == "GET" -> "application/json" to """{"state":"running","control":"none","screen":true,"width":1280,"height":800}"""
                what == "/screen" -> "application/json" to """{"url":"http://127.0.0.1:${mac.localPort}/novnc/session/view/1.pass/embed.html?view_only=true"}"""
                what != "none" -> "application/json" to "{}"
                else -> null to ""
            }
            val bytes = body.toByteArray()
            s.getOutputStream().run { write("HTTP/1.1 ${if (type == null) "503 No" else "200 OK"}\r\nContent-Type: ${type ?: "text/plain"}\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(bytes); flush() }
        } } } } }
        instrumentation.runOnMainSync {
            AgentStore.resetForTest(instrumentation.targetContext)
            AgentStore.connect(instrumentation.targetContext, StudioApi.debugLoopback("http://127.0.0.1:${mac.localPort}", "a".repeat(64)))
        }
    }
    @After fun stop() { mac.close(); instrumentation.runOnMainSync { AgentStore.resetForTest(null) } }

    private fun text(seq: Int, role: String, what: String) = AgentMessage(id = "m$seq", seq = seq.toDouble(), role = role, at = System.currentTimeMillis() - 60_000, blocks = listOf(AgentBlock(kind = "text", text = what)))
    private val said = listOf(text(1, "user", "Renew my NextDNS plan please."), text(2, "agent", "I’m signed in and the plan picker is open: Pro Monthly \$1.99 or Pro Yearly \$19.90. Which one should I pick before moving to checkout?"))
    private fun view(driving: String?, mood: String = "idle") = instrumentation.runOnMainSync {
        val v = AgentJson.encodeToJsonElement(AgentView.serializer(), AgentView(id = "a", name = "Test Agent", link = "live", mood = mood, screen = true, driving = driving, messages = said)).jsonObject
        AgentStore.receive(JsonObject(v + ("kind" to JsonPrimitive("agent"))))
    }
    private fun count(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun appears(tag: String) = rule.waitUntil(15_000) { count(tag) > 0 }
    private fun goes(tag: String) = rule.waitUntil(5_000) { count(tag) == 0 }
    private fun live() = rule.waitUntil(15_000) { AgentStore.computer()?.phase == AgentComputer.Phase.Live }
    private fun picture(name: String) {
        rule.waitForIdle(); Thread.sleep(900)
        File(File(instrumentation.targetContext.filesDir, "agent-screen").apply { mkdirs() }, "$name.png").outputStream()
            .use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun itIsSmallUnfoldsWithoutLoadingAgainAndOpensInFull() {
        view(null)
        rule.setContent { PiTheme(dark = InstrumentationRegistry.getArguments().getString("liveDark") == "yes") { InTabs() } }
        rule.waitForIdle(); Thread.sleep(500)
        assertEquals("nothing is loaded for an agent who does not drive", 0, count("agent-live") + calls.size)
        fun height() = rule.onNodeWithTag("agent-live").getBoundsInRoot().let { (it.bottom - it.top).value }

        view("run1", mood = "working"); appears("agent-live"); live(); picture("folded")
        assertTrue("one row: ${height()}", height() in 44f..60f)
        val strip = rule.onNodeWithTag("agent-live").getBoundsInRoot(); val box = rule.onNodeWithTag("agent-input", useUnmergedTree = true).getBoundsInRoot(); val last = rule.onNodeWithTag("agent-message:m2").getBoundsInRoot()
        assertTrue("between his last words and the message box", last.bottom <= strip.top && strip.bottom <= box.top)

        val loads = calls.count { it == "/screen" }
        rule.onNodeWithTag("agent-live-row").performClick(); rule.waitForIdle(); picture("unfolded")
        assertTrue("unfolded: ${height()}", height() > 200f)
        rule.onNodeWithTag("agent-live-row").performClick(); rule.waitForIdle()
        assertTrue(height() < 60f)
        rule.onNodeWithTag("agent-live-picture", useUnmergedTree = true).performClick(); rule.waitForIdle()
        assertTrue("the small picture unfolds it too", height() > 200f)
        assertEquals("the same picture all along", loads, calls.count { it == "/screen" })

        view("run1"); rule.waitForIdle(); picture("asks"); assertTrue("his question is about it", height() > 200f)
        rule.onNodeWithTag("agent-live-picture", useUnmergedTree = true).performClick()
        appears("agent-computer"); goes("agent-live"); live()
        rule.onNodeWithTag("agent-computer-take").assertExists()
        rule.onNodeWithContentDescription("Close the screen").performClick()
        goes("agent-computer"); appears("agent-live"); live()

        rule.onNodeWithTag("agent-input", useUnmergedTree = true).performClick()
        rule.waitUntil(5_000) { height() < 60f }; picture("typing")
        rule.onNodeWithTag("agent-live-row").performClick(); rule.waitUntil(5_000) { height() > 200f }

        rule.onNodeWithTag("agent-live-minimize").performClick()
        goes("agent-live"); appears("agent-live-restore")
        view(null); goes("agent-live-restore")
        view("run1", mood = "working"); appears("agent-live-restore")
        rule.onNodeWithTag("agent-live-restore").performClick()
        appears("agent-live"); live()
        assertTrue("restored folded", height() < 60f)
        rule.onNodeWithTag("agent-live-minimize").performClick()
        appears("agent-live-restore")
        view(null); goes("agent-live"); view("run2", mood = "working"); appears("agent-live"); rule.waitForIdle()
        assertTrue("small again the next time", height() < 60f)
        assertEquals("never woken or taken by a glance", 0, calls.count { it == "/take" || it == "/wake" })
    }
}

package app.pi.studio.agent

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec clear-agent-chat, with a small stand-in for the Mac. */
@RunWith(AndroidJUnit4::class)
class AgentClearTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val mac = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
    private val clears = CopyOnWriteArrayList<String>()
    @Volatile private var status = 200
    private var cleared = 0

    @Before fun start() {
        thread(isDaemon = true) {
            while (!mac.isClosed) runCatching {
                mac.accept().use { s ->
                    val input = s.getInputStream().bufferedReader()
                    val first = input.readLine()
                    var length = 0
                    while (true) { val h = input.readLine(); if (h.isNullOrEmpty()) break; if (h.startsWith("content-length:", true)) length = h.substringAfter(':').trim().toInt() }
                    repeat(length) { input.read() }
                    val clear = "/agent/clear" in first
                    if (clear) clears += first
                    val code = if (clear) status else 503
                    s.getOutputStream().write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}".toByteArray())
                    s.getOutputStream().flush()
                }
            }
        }
        instrumentation.runOnMainSync {
            AgentStore.resetForTest(instrumentation.targetContext)
            AgentStore.connect(instrumentation.targetContext, StudioApi.debugLoopback("http://127.0.0.1:${mac.localPort}", "a".repeat(64)))
        }
    }
    @After fun stop() { mac.close(); instrumentation.runOnMainSync { AgentStore.edit(""); AgentStore.resetForTest(null) } }

    private fun view(canClear: Boolean) = instrumentation.runOnMainSync {
        val view = AgentJson.encodeToJsonElement(AgentView.serializer(), AgentView(id = "a", name = "Test Agent", link = "live", canClear = canClear)).jsonObject
        AgentStore.receive(JsonObject(view + ("kind" to JsonPrimitive("agent"))))
    }
    private fun page() = rule.setContent {
        PiTheme(dark = false) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            AgentPagePanel(emptyList(), wide = false, onOpenCard = {}, onOpenRakazo = {}, onCleared = { cleared++ })
        } }
    }
    private fun ask() { rule.onNodeWithTag("agent-row:clear").performScrollTo().performClick(); rule.onNodeWithTag("agent-clear").assertExists() }
    private fun picture(name: String) {
        rule.waitForIdle(); Thread.sleep(400)
        File(File(instrumentation.targetContext.filesDir, "agent-clear").apply { mkdirs() }, "$name.png").outputStream()
            .use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun anOlderDaemonIsNotAsked() {
        view(canClear = false); page()
        assertEquals("Test Agent", AgentStore.view?.name)
        rule.onAllNodesWithTag("agent-row:clear").assertCountEquals(0)
    }

    @Test fun itAsksFirstAndCancelDeletesNothing() {
        view(canClear = true); page(); picture("page")
        ask(); picture("dialog")
        rule.onNodeWithText("Cancel").performClick()
        rule.waitUntil(3_000) { rule.onAllNodesWithTag("agent-clear").fetchSemanticsNodes().isEmpty() }
        assertEquals(0, clears.size + cleared)
    }

    @Test fun aFailureIsSaidAndCanBeRepeatedAndTheDraftStays() {
        view(canClear = true); page()
        instrumentation.runOnMainSync { AgentStore.edit("half a thought") }
        status = 503
        ask()
        rule.onNodeWithTag("agent-clear-confirm").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("agent-clear-failed").fetchSemanticsNodes().isNotEmpty() }
        picture("failed")
        assertEquals(0, cleared)
        status = 200
        rule.onNodeWithTag("agent-clear-confirm").performClick()
        rule.waitUntil(5_000) { cleared == 1 }
        rule.onAllNodesWithTag("agent-clear").assertCountEquals(0)
        assertEquals(2, clears.size)
        assertEquals("half a thought", AgentStore.draft)
    }
}

package app.pi.studio.agent

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.StudioApi
import app.pi.ui.chat.MessageActionTarget
import app.pi.ui.chat.MessageRole
import app.pi.ui.components.LocalOverlayOpened
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiSheet
import app.pi.ui.theme.PiTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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

/** The agent as a Pi session on his own screen (openspec run-assistant-on-pi D12). */
@RunWith(AndroidJUnit4::class)
class AgentOnPiTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    // Nothing answers there.
    private val mac = StudioApi.debugLoopback("http://127.0.0.1:9", "a".repeat(64))
    private val prefs get() = context.getSharedPreferences("pi_studio_agent.v1." + mac.host.replace(':', '_'), Context.MODE_PRIVATE)
    private fun main(work: () -> Unit) = instrumentation.runOnMainSync(work)
    private fun view(id: String, engine: String?, messages: String = "") = Json.parseToJsonElement(
        """{"kind":"agent","id":"$id","name":"Alex","link":"live","mood":"idle","openUrl":""${engine?.let { ""","engine":"$it"""" } ?: ""},"messages":[$messages],"waiting":[]}""").jsonObject
    @Before @After fun empty() { main { AgentStore.resetForTest(null) }; prefs.edit(commit = true) { clear() } }

    @Test fun whatWasWrittenToOneAgentWaitsForThatOne() {
        prefs.edit(commit = true) { putString("draft", "for the one in Rakazo"); putString("outbox", """[{"id":"old","text":"Order bread","at":1}]""") }
        main { AgentStore.resetForTest(context); AgentStore.connect(context, mac) }
        assertEquals("not lost before anybody is there", "for the one in Rakazo", AgentStore.draft)
        main { AgentStore.receive(view("assistant", "pi")) }
        assertEquals("", AgentStore.draft); assertTrue(AgentStore.outbox.isEmpty())
        main { AgentStore.edit("for the new one"); AgentStore.say("Hello") }
        main { AgentStore.receive(view("bot_1", null)) }
        assertEquals("for the one in Rakazo", AgentStore.draft); assertEquals(listOf("Order bread"), AgentStore.outbox.map { it.text })
        main { AgentStore.receive(view("assistant", "pi")) }
        assertEquals("for the new one", AgentStore.draft); assertEquals(listOf("Hello"), AgentStore.outbox.map { it.text })
    }

    @Test fun heIsToldWhereThePhoneIsWhenHeAsks() {
        val heard = java.util.concurrent.LinkedBlockingQueue<String>()
        val server = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
        val before = AgentStore.where
        Thread {
            runCatching {
                while (true) server.accept().use { s ->
                    val input = s.getInputStream().buffered(); val head = StringBuilder()
                    while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
                    val length = Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                    val body = ByteArray(length); var at = 0
                    while (at < length) at += input.read(body, at, length - at)
                    s.getOutputStream().write("HTTP/1.1 200 OK\r\ncontent-type: application/json\r\ncontent-length: 17\r\nconnection: close\r\n\r\n{\"accepted\":true}".toByteArray())
                    if ("/agent/location" in head) heard.add(String(body))
                }
            }
        }.start()
        try {
            var precise = false
            main {
                AgentStore.where = { _, p -> precise = p; JsonObject(mapOf("ok" to JsonPrimitive(true), "city" to JsonPrimitive("Rodeo"))) }
                AgentStore.resetForTest(context); AgentStore.connect(context, StudioApi.debugLoopback("http://127.0.0.1:${server.localPort}", "a".repeat(64)))
                AgentStore.receive(view("assistant", "pi"))
                AgentStore.receive(Json.parseToJsonElement("""{"kind":"location","id":"q0","precise":true}""").jsonObject) // his screen is not open
                AgentStore.enter(chat = true)
                AgentStore.receive(Json.parseToJsonElement("""{"kind":"location","id":"q1","precise":true}""").jsonObject)
            }
            assertEquals("""{"id":"q1","value":{"ok":true,"city":"Rodeo"}}""", heard.poll(10, java.util.concurrent.TimeUnit.SECONDS))
            assertTrue(precise)
        } finally { main { AgentStore.leave(chat = true); AgentStore.where = before }; server.close() }
    }

    @Test fun nothingOnHisScreenLeadsToRakazo() {
        main {
            AgentStore.resetForTest(context); AgentStore.connect(context, mac)
            AgentStore.receive(view("assistant", "pi", """{"id":"m1","seq":0,"role":"user","at":1,"blocks":[{"kind":"text","text":"Hello"}]},
                {"id":"m2","seq":1,"role":"agent","at":2,"runId":"r","blocks":[{"kind":"text","text":"Good morning."},{"kind":"unsupported","type":"secret","label":"Password","waiting":true}]}"""))
        }
        rule.setContent { PiTheme(dark = false) { AgentScreen(PaddingValues(), covered = false, onOpenSessions = {}, onLeave = {}) } }
        rule.waitForIdle()
        rule.onNodeWithTag("agent-unsupported").assertHasNoClickAction()
        assertEquals(0, rule.onAllNodesWithText("Rakazo", substring = true).fetchSemanticsNodes().size)
        rule.onNodeWithTag("agent-who").performClick(); rule.waitForIdle()
        assertEquals("nor on his page", 0, rule.onAllNodesWithText("Rakazo", substring = true).fetchSemanticsNodes().size)
    }

    @Test fun nothingOfTheOneBeforeCanBeUsedOnTheNext() {
        main {
            AgentStore.resetForTest(context); AgentStore.connect(context, mac)
            AgentStore.receive(view("bot_1", null, """{"id":"m1","seq":0,"role":"user","at":1,"blocks":[{"kind":"text","text":"Hello"}]}"""))
        }
        assertEquals("bot_1", AgentStore.whom)
        // The list of chats knows of the change before his own screen does.
        main { AgentStore.take(Json.parseToJsonElement("""{"agent":{"id":"assistant","name":"Alex","engine":"pi"}}""").jsonObject) }
        assertEquals("assistant", AgentStore.whom); assertEquals(null, AgentStore.view); assertTrue(AgentStore.history.messages.isEmpty())
    }

    @Test fun stopIsThereWhileAQuestionThatOnlyTheMacCanAnswerHoldsHimUp() {
        main {
            // Without a Mac to look for, what was received last stays true.
            AgentStore.resetForTest(context)
            AgentStore.receive(Json.parseToJsonElement(view("assistant", "pi", """{"id":"m1","seq":0,"role":"agent","at":1,"runId":"r","blocks":[{"kind":"unsupported","type":"secret","label":"Password","waiting":true}]}""")
                .toString().replace("\"mood\":\"idle\"", "\"mood\":\"needs_you\"")).jsonObject)
        }
        rule.setContent { PiTheme(dark = false) { AgentScreen(PaddingValues(), covered = false, onOpenSessions = {}, onLeave = {}) } }
        rule.waitForIdle()
        rule.onNodeWithTag("agent-stop").assertExists()
    }

    @Test fun aDraftAnswersOnlyTheFieldItWasTypedFor() {
        fun asking(vararg ids: String) = Json.parseToJsonElement(view("assistant", "pi").toString().replace("\"waiting\":[]", "\"waiting\":[" +
            ids.joinToString { """{"id":"$it","seq":1,"role":"agent","at":1,"runId":"r","blocks":[{"kind":"question","text":"?","state":"pending"}]}""" } + "]")).jsonObject
        fun outgoing() = AgentStore.outbox.last().let { it.text to it.answers }
        main {
            AgentStore.resetForTest(context); AgentStore.connect(context, mac)
            AgentStore.receive(view("assistant", "pi")); AgentStore.edit("I beg"); AgentStore.receive(asking("ask:a")); AgentStore.edit("I began before"); AgentStore.send()
            assertEquals("I began before" to null, outgoing())
            AgentStore.edit("for a"); AgentStore.receive(asking("ask:b")); AgentStore.send()
            assertEquals("for that one or nobody", "for a" to "ask:a", outgoing())
            assertEquals(false, prefs.all.values.any { "for a" in it.toString() })
            AgentStore.edit("spoken", typed = false); AgentStore.edit("spoken, and more"); AgentStore.send()
            assertEquals("spoken, and more" to null, outgoing())
            AgentStore.edit("SECRET"); assertEquals(false, prefs.all.values.any { "SECRET" in it.toString() })
            AgentStore.send(); assertEquals("SECRET" to "ask:b", outgoing())
            assertEquals(false, prefs.all.values.any { "SECRET" in it.toString() })
            assertTrue("the others are kept", prefs.all.values.any { "I began before" in it.toString() })
        }
    }

    @Test fun whatEndedWithoutAPlaceInTheChatIsNotWaitedFor() {
        main {
            AgentStore.resetForTest(context); AgentStore.connect(context, mac)
            AgentStore.receive(view("assistant", "pi")); AgentStore.say("/quiet"); AgentStore.say("Hello")
            val (quiet, hello) = AgentStore.outbox.map { it.id }
            AgentStore.acceptedForTest(quiet, 7)
            AgentStore.receive(JsonObject(view("assistant", "pi") + ("over" to JsonArray(listOf(JsonPrimitive(quiet))))))
            assertEquals(listOf(hello), AgentStore.outbox.map { it.id })
            // The view may say so before the answer to the sending arrives.
            AgentStore.say("/late"); val late = AgentStore.outbox.last().id
            AgentStore.receive(JsonObject(view("assistant", "pi") + ("over" to JsonArray(listOf(JsonPrimitive(late))))))
            assertEquals(listOf(hello, late), AgentStore.outbox.map { it.id })
            AgentStore.acceptedForTest(late, 9); assertEquals(listOf(hello), AgentStore.outbox.map { it.id })
        }
    }

    @Test fun whateverCoversHisChatSaysSo() {
        var told = 0
        var shown by mutableStateOf("")
        rule.setContent { PiTheme(dark = false) { CompositionLocalProvider(LocalOverlayOpened provides { told++ }) {
            MessageActionTarget(null, MessageRole.Assistant, "Good morning.") { Text("Good morning.") }
            if (shown == "sheet") PiSheet(onDismiss = {}) { Text("sheet") }
            if (shown == "dialog") PiDialog(onDismissRequest = {}) { Text("dialog") }
        } } }
        rule.waitForIdle(); assertEquals(0, told)
        rule.onNodeWithText("Good morning.").performTouchInput { longClick() }; rule.waitForIdle(); assertEquals("held down", 1, told)
        shown = "sheet"; rule.waitForIdle(); assertEquals(2, told)
        shown = "dialog"; rule.waitForIdle(); assertEquals(3, told)
    }
}

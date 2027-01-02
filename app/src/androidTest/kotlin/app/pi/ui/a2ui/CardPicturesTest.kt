package app.pi.ui.a2ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.studio.agent.AgentBlock
import app.pi.studio.agent.AgentHistory
import app.pi.studio.agent.AgentMessage
import app.pi.studio.agent.AgentMessageView
import app.pi.studio.agent.AgentTalk
import app.pi.studio.agent.LocalAgentTalk
import app.pi.studio.agent.cardTranscript
import app.pi.ui.theme.PiTheme
import androidx.compose.ui.semantics.getOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val OPEN get() = app.pi.i18n.tr("打开图片", "Open the picture")

/** Pictures in the assistant's cards, with a stand-in for the Mac (openspec load-card-pictures D4). No address here exists. */
@RunWith(AndroidJUnit4::class)
class CardPicturesTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val asked = CopyOnWriteArrayList<String>()
    private var answer: (String, Int) -> FromMac = { url, _ -> FromMac.Bytes(photo(if ("a.jpg" in url) Color.rgb(190, 120, 60) else Color.rgb(60, 120, 170))) }
    private val transcript = MutableStateFlow(emptyList<app.pi.protocol.TranscriptItem>())
    private var there by mutableStateOf(true)

    @Before fun empty() { instrumentation.runOnMainSync { A2uiImageCache.clear() } }
    @After fun end() { scope.cancel() }

    private fun photo(color: Int) = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).let { b -> b.eraseColor(color); ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray() }
    private val a = "https://shop.invalid/a.jpg"; private val b = "https://shop.invalid/b.jpg"; private val mail = "https://mail.invalid/p.jpg"
    private val card = """{"version":"1.0","createSurface":{"surfaceId":"element-picks-1","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Element","name":"ProductPicks","version":1,"title":"Three kettles","child":"c"},{"id":"c","component":"Column","children":["i1","w1","r"]},""" +
        """{"id":"i1","component":"Image","url":"$a","description":"The first kettle","variant":"mediumFeature"},{"id":"w1","component":"Words","text":"The first kettle","role":"title"},{"id":"r","component":"Row","children":["i2","i3"]},""" +
        """{"id":"i2","component":"Image","url":"$b","description":"The second kettle","variant":"smallFeature"},{"id":"i3","component":"Image","url":"$mail","description":"From a mail","variant":"smallFeature"}]}}"""

    private fun show(links: List<String>) {
        val message = AgentMessage(id = "m1", role = "agent", blocks = listOf(AgentBlock(kind = "text", text = "```a2ui\n$card\n```", links = links)))
        transcript.value = cardTranscript(listOf(message))
        val made = A2uiSessionStore(scope, transcript, MutableStateFlow(true), { A2uiLink { _, _, _ -> JsonObject(emptyMap()) } }, waiting = null)
        val talk = object : AgentTalk {
            override val name = "Alex"; override val history = AgentHistory(listOf(message)); override val live = true; override val busy = false
            override val surfaces = made; override val surfacesStarted = true
            override fun say(text: String) = Unit
        }
        val mac: suspend (String) -> FromMac = { url -> asked += url; answer(url, asked.count { it == url }) }
        rule.setContent {
            PiTheme(dark = false) {
                CompositionLocalProvider(LocalAgentTalk provides talk, LocalA2uiStore provides { made }, LocalMacPictures provides mac) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(12.dp)) { if (there) AgentMessageView(message, false, { _, _, _ -> }, {}, onPi = true) }
                }
            }
        }
    }
    private fun until(what: () -> Boolean) = rule.waitUntil(25_000) { what() }
    /** Its place is filled with a picture, which opens and does not load any more. */
    private fun loaded(name: String) = until { rule.onAllNodesWithContentDescription(name).fetchSemanticsNodes().let { n -> n.isNotEmpty() && n.none { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label.let { l -> l != null && l != OPEN } } } }
    private fun shot(name: String) { rule.waitForIdle(); Thread.sleep(900); val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "versions").apply { mkdirs() }; val w = instrumentation.targetContext.resources.configuration.screenWidthDp; File(dir, "$name-$w.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun photosAreThereAtOnceAndTheMailWaits() {
        show(listOf(a, b))
        loaded("The first kettle"); loaded("The second kettle"); shot("pictures")
        assertEquals("only what was found", setOf(a, b), asked.toSet())
        rule.onNodeWithContentDescription("From a mail").performClick(); loaded("From a mail"); assertTrue(mail in asked)
        // Scrolled away and back: not asked again.
        there = false; rule.waitForIdle(); there = true; loaded("The first kettle"); assertEquals(1, asked.count { it == a })
    }
    /** A gallery opens where it was tapped, and a photo in a link stays the link's (openspec tap-card-pictures). */
    @Test fun aTapOpensThePictureAmongThoseOfItsCard() {
        val urls = (1..4).map { "https://shop.invalid/g$it.jpg" }; val linked = "https://shop.invalid/linked.jpg"
        val parts = urls.mapIndexed { i, u -> """{"id":"g$i","component":"Image","url":"$u","description":"Photo ${i + 1}","variant":"header"}""" } +
            """{"id":"l","component":"Link","url":"https://shop.invalid/page","label":"The shop","child":"p"}""" + """{"id":"p","component":"Image","url":"$linked","description":"In a link","variant":"smallFeature"}"""
        val body = """{"version":"1.0","createSurface":{"surfaceId":"g","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Element","name":"QuickView","version":1,"live":true,"title":"Four photos","child":"col"},{"id":"col","component":"Column","children":["g0","g1","g2","g3","l"]},${parts.joinToString(",")}]}}"""
        val mac: suspend (String) -> FromMac = { url -> FromMac.Bytes(photo(Color.rgb(40, 30 + 40 * (url.filter(Char::isDigit).toIntOrNull() ?: 0), 150))) }
        rule.setContent { PiTheme(dark = false) { CompositionLocalProvider(LocalMacPictures provides mac) { Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(12.dp)) { A2uiStandaloneFence(body, true, Modifier, toolUrls = (urls + linked).toSet()) }; CardPictureViewer.Host() } } }
        try { for (i in 1..3) loaded("Photo $i") } finally { shot("gallery") }
        rule.onNodeWithContentDescription("Photo 2").performClick()
        until { runCatching { rule.onNodeWithText("2 / ", substring = true).assertExists() }.isSuccess }; shot("gallery-open")
        rule.onNodeWithText("2 / ", substring = true).assertExists()
        assertEquals("the link keeps its photo", 0, rule.onAllNodesWithContentDescription("In a link").fetchSemanticsNodes().count { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == OPEN })
    }
    @Test fun aMacThatIsNotThereYetIsAskedAgain() {
        answer = { _, n -> if (n < 3) FromMac.Away else FromMac.Bytes(photo(Color.GRAY)) }
        show(listOf(a)); loaded("The first kettle"); assertEquals(3, asked.count { it == a })
    }
    @Test fun oneThatDoesNotComeSaysSoAndKeepsItsPlace() {
        answer = { _, n -> if (n == 1) FromMac.None else FromMac.Bytes(photo(Color.GRAY)) }
        show(listOf(a))
        until { runCatching { rule.onNodeWithText("Didn't load. Tap to retry").assertExists() }.isSuccess }; shot("picture-failed")
        val before = rule.onNodeWithContentDescription("The first kettle").fetchSemanticsNode().size
        rule.onNodeWithContentDescription("The first kettle").performClick(); loaded("The first kettle")
        assertEquals("the chat does not move", before, rule.onNodeWithContentDescription("The first kettle").fetchSemanticsNode().size)
    }
}

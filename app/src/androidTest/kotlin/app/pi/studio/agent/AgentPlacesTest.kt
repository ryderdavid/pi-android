package app.pi.studio.agent

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.screens.SessionsDock
import app.pi.ui.theme.PiTheme
import java.io.File
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The agent in Sessions and in his small header, with a plain figure in place of his private artwork. */
@RunWith(AndroidJUnit4::class)
class AgentPlacesTest {
    @get:Rule val rule = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir get() = File(context.cacheDir, "agent")

    private val quiet = AgentSummary(id = "a", name = "Test Agent", link = "live", mood = "idle", preview = "Your memory is up to date, and both lines now say the same thing.", at = System.currentTimeMillis() - 60_000, artwork = VERSION)
    private val asks = quiet.copy(mood = "needs_you", attention = AgentWish("question", 1, "Shall I move Friday’s dentist to 14:30? The 10:00 slot clashes with the school play."))

    /** One cell of 192 by 208 with a figure from row 33 to row 204, as far from the edges as the real one. */
    @Before fun figure() {
        dir.mkdirs()
        val sheet = Bitmap.createBitmap(192, 208, Bitmap.Config.ARGB_8888)
        Canvas(sheet).drawRect(44f, 33f, 148f, 205f, Paint().apply { color = Color.MAGENTA })
        File(dir, "$VERSION.sheet").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val pose = """{"frames":[[0,0,1000]],"loop":true,"still":0}"""
        File(dir, "$VERSION.json").writeText("""{"version":"$VERSION","cell":{"width":192,"height":208},"poses":{"idle":$pose}}""")
        AgentArtwork.trim()
        AgentStore.take(JsonObject(mapOf("agent" to AgentJson.encodeToJsonElement(AgentSummary.serializer(), quiet))))
    }
    @After fun clean() { AgentStore.take(buildJsonObject { }); AgentArtwork.trim(); File(dir, "$VERSION.sheet").delete(); File(dir, "$VERSION.json").delete() }

    /** openspec agent-beside-search. */
    @Test fun besideTheSearchHeSpeaksOnlyWithSomethingNew() {
        var agent by mutableStateOf(quiet)
        var searching by mutableStateOf(false)
        var opened = 0
        rule.setContent {
            PiTheme(dark = false) {
                Column(Modifier.width(380.dp).background(MaterialTheme.colorScheme.background).testTag("page")) {
                    Box(Modifier.fillMaxWidth().height(60.dp))
                    AgentBubble(agent, quiet = searching, onOpen = { opened++ })
                    SessionsDock("", false, null, {}, {}, 0.dp, leading = { AgentFace(agent, { opened++ }) })
                }
            }
        }
        rule.waitUntil(5_000) { AgentArtwork.sprite != null }
        assertEquals("margins are left out", 33..204, AgentArtwork.sprite!!.body)
        fun bubbles(n: Int) { rule.waitForIdle(); rule.onAllNodesWithTag("agent-bubble").assertCountEquals(n) }

        bubbles(0); figure("quiet")
        val face = rule.onNodeWithTag("agent-session").getBoundsInRoot()
        val search = rule.onNodeWithTag("sessions-search").getBoundsInRoot()
        assertTrue("left of the field", face.right < search.left)
        assertEquals("level with it", (search.top + search.bottom).value, (face.top + face.bottom).value, 1f)
        rule.onNodeWithTag("agent-session").performClick()

        agent = quiet.copy(unread = true); bubbles(1); figure("news")
        agent = asks; bubbles(1); figure("asks")
        rule.onNodeWithTag("agent-bubble").assertTextContains("dentist", substring = true)
        rule.onNodeWithTag("agent-bubble").performClick()
        assertEquals("both open his chat", 2, opened)

        searching = true; bubbles(0)
        rule.onNodeWithTag("agent-session").assertExists()
        searching = false; agent = quiet
        bubbles(0)
        // A short interruption is not worth a word.
        rule.mainClock.autoAdvance = false
        agent = quiet.copy(link = "unreachable")
        rule.mainClock.advanceTimeBy(1_000)
        rule.onAllNodesWithTag("agent-bubble").assertCountEquals(0)
        rule.mainClock.advanceTimeBy(2_000)
        rule.mainClock.autoAdvance = true
        bubbles(1); figure("offline")
        rule.onNodeWithTag("agent-bubble").assertTextContains("Can’t reach Rakazo")
    }

    /** His head is above the circle and his feet are in it. */
    private fun figure(name: String) {
        rule.waitForIdle()
        val image = rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val out = File(context.filesDir, "agent-dock").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val density = rule.density.density
        val face = rule.onNodeWithTag("agent-session").getBoundsInRoot()
        val x = ((face.left + face.right).value / 2 * density).toInt()
        val his = (0 until image.height).filter { y -> image.getPixel(x, y).let { Color.red(it) > Color.green(it) + 25 && Color.blue(it) > Color.green(it) + 25 } }
        assertTrue("he is drawn", his.isNotEmpty())
        assertEquals("head", 8f, face.top.value - his.first() / density, 1f)
        assertEquals("feet", 4f, face.bottom.value - (his.last() + 1) / density, 1f)
    }

    /** openspec agent-pill-alignment. */
    @Test fun inTheSmallHeaderHeStandsInThePill() {
        var large by mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, if (large) 1.6f else 1f)) {
                PiTheme(dark = true) {
                    Box(Modifier.width(300.dp).testTag("page").background(MaterialTheme.colorScheme.background).padding(24.dp)) {
                        AgentPill(AgentPlate("Test Agent", AgentPlate.Tone.Name), AgentPose.Idle, dimmed = false, Modifier.testTag("pill"))
                    }
                }
            }
        }
        rule.waitUntil(5_000) { AgentArtwork.sprite != null }
        for (size in listOf(false, true)) {
            large = size
            rule.waitForIdle()
            val image = rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            File(File(context.filesDir, "agent-dock").apply { mkdirs() }, "pill-$size.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val density = rule.density.density
            val his = (0 until image.height).filter { y -> image.getPixel((56 * density).toInt(), y).let { Color.red(it) > 200 && Color.green(it) < 60 } }
            val plate = rule.onNodeWithTag("agent-plate", useUnmergedTree = true).getBoundsInRoot()
            val row = rule.onNodeWithTag("pill", useUnmergedTree = true).getBoundsInRoot()
            assertEquals("level with the button", (row.top + row.bottom).value / 2, (plate.top + plate.bottom).value / 2, 0.5f)
            assertTrue("full touch target", row.bottom - row.top >= 48.dp)
            // The tag is inside the plate's 4 dp of padding.
            assertEquals("feet on the edge", plate.bottom.value + 4f, (his.last() + 1) / density, 1f)
            assertTrue("head above it", plate.top.value - 4f - his.first() / density in 5f..9f)
        }
    }

    private companion object { const val VERSION = "docktestfigure" }
}

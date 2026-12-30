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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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

    /** openspec smooth-agent-steps. */
    @Test fun thePlateMovesFromStepToStep() {
        var plate by mutableStateOf(AgentPlate("Reading", AgentPlate.Tone.Name))
        rule.setContent {
            PiTheme(dark = true) {
                Box(Modifier.width(360.dp).testTag("page").background(MaterialTheme.colorScheme.background).padding(24.dp)) { NamePlate(plate, Modifier.testTag("whole")) }
            }
        }
        fun shot(name: String) = rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false).also { image ->
            File(File(context.filesDir, "agent-dock").apply { mkdirs() }, "plate-$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        fun width() = rule.onNodeWithTag("whole", useUnmergedTree = true).getBoundsInRoot().let { (it.right - it.left).value }
        /** The colours across the left edge of the plate, at half its height. */
        fun edge(image: Bitmap): List<Int> { val d = rule.density.density; return ((20 * d).toInt()..(30 * d).toInt()).map { image.getPixel(it, (40 * d).toInt()) } }
        val named = edge(shot("name"))
        rule.runOnIdle { plate = AgentPlate("Reading", AgentPlate.Tone.Busy) }; rule.waitForIdle()
        assertEquals("no outline while he works", named, edge(shot("busy")))

        val short = width()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { plate = AgentPlate("Searching the web for telescopes", AgentPlate.Tone.Busy) }
        val on = mutableListOf(short)
        repeat(40) { i -> rule.mainClock.advanceTimeByFrame(); on += width(); if (i in setOf(3, 6, 9, 13)) shot("between-$i") }
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        val long = width()
        assertTrue("it grows", long > short + 40)
        assertEquals("never back on the way", on.sorted(), on)
        assertTrue("it moves and does not jump: $on", on.count { it > short + 1 && it < long - 1 } >= 5)
        rule.onAllNodesWithText("Reading", useUnmergedTree = true).assertCountEquals(0)
        rule.onAllNodesWithText("Searching the web for telescopes", useUnmergedTree = true).assertCountEquals(1)
        shot("after")
    }

    private companion object { const val VERSION = "docktestfigure" }
}

package app.pi.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What scrolls passes behind the parts that stay, and never ends at an edge (openspec floating-pages). */
@RunWith(AndroidJUnit4::class)
class FloatingPageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    /** A phone with three buttons draws a strip behind them, over the very places that are looked at here. */
    @Before fun withoutSystemBars() = rule.runOnUiThread { WindowCompat.getInsetsController(rule.activity.window, rule.activity.window.decorView).hide(WindowInsetsCompat.Type.systemBars()) }
    private val list = LazyListState()
    private var ground = 0; private var tapped = 0

    private fun show(dark: Boolean) = rule.setContent {
        PiTheme(dark = dark) {
            ground = MaterialTheme.colorScheme.background.toArgb()
            PiFloatingPage(modifier = Modifier.testTag("page"), top = { Box(Modifier.height(110.dp)) }, dock = { Box(Modifier.fillMaxWidth().height(62.dp)) }) { space ->
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = space) { items(60) { Box(Modifier.fillMaxWidth().height(40.dp).background(Color.Red).clickable { tapped++ }) } }
            }
        }
    }
    /** How much of the red list shows in each line, 0 to 1. */
    private fun lines(): List<Float> {
        rule.waitForIdle()
        val image = rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        fun far(c: Int) = (android.graphics.Color.red(c) - android.graphics.Color.red(ground)) / (255f - android.graphics.Color.red(ground)) .coerceAtLeast(1f)
        fun green(c: Int) = (android.graphics.Color.green(ground) - android.graphics.Color.green(c)) / android.graphics.Color.green(ground).toFloat().coerceAtLeast(1f)
        return (0 until image.height).map { y -> image.getPixel(image.width / 2, y).let { if (android.graphics.Color.red(ground) > 128) green(it) else far(it) } }
    }
    private fun px(dp: Float) = (dp * rule.density.density).toInt()

    private fun check(dark: Boolean) {
        show(dark)
        val fade = PiSpacing.composerGradientFade.value
        val rest = lines()
        assertTrue("at rest nothing is veiled: ${rest[px(110 + fade) + 3]}", rest[px(110 + fade) + 3] > 0.97f)
        assertEquals("and nothing is above it", 0f, rest[px(110 + fade) - 4], 0.03f)
        rule.runOnIdle { runBlocking { list.scrollToItem(20, 13) } }
        val moved = lines(); val end = moved.size
        assertTrue("gone above the lowest row of the top", moved.take(px(110f - 48f) - 2).all { it < 0.02f })
        assertTrue("gone below the dock's box", moved.takeLast(px(8f) - 2).all { it < 0.02f })
        val top = moved.subList(px(62f), px(110 + fade)); val dock = moved.subList(end - px(62 + 1f), end - px(8f))
        assertTrue("it shows behind the row", top[top.size * 3 / 4] in 0.1f..0.95f)
        for ((name, part) in listOf("top" to top, "dock" to dock.reversed())) {
            assertTrue("$name: no edge, ${part.zipWithNext { a, b -> b - a }.maxOrNull()}", part.zipWithNext().all { (a, b) -> kotlin.math.abs(b - a) < 0.12f })
            assertTrue("$name goes one way", part.zipWithNext().all { (a, b) -> b - a > -0.03f })
        }
        rule.onNodeWithTag("page").performTouchInput { click(Offset(centerX, px(30f).toFloat())) }; rule.waitForIdle()
        assertEquals("what is behind the top is not tapped there", 0, tapped)
        rule.onNodeWithTag("page").performTouchInput { click(center) }; rule.waitForIdle()
        assertEquals(1, tapped)
    }
    /** Behind a pill the page runs up as behind the header of a chat: to the top, and without an edge (openspec floating-page-headers). */
    @Test fun behindAPill() {
        rule.setContent { PiTheme(dark = false) {
            ground = MaterialTheme.colorScheme.background.toArgb()
            PiFloatingPage(modifier = Modifier.testTag("page"), floating = true, top = { Box(Modifier.height(110.dp)) }) { space ->
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = space) { items(60) { Box(Modifier.fillMaxWidth().height(40.dp).background(Color.Red)) } }
            }
        } }
        rule.runOnIdle { runBlocking { list.scrollToItem(20, 13) } }
        val top = lines().take(px(160f))
        assertTrue("gone at the very top", top.first() < 0.03f); assertTrue("it shows behind the pill", top[px(80f)] in 0.3f..0.9f); assertTrue("untouched below", top.last() > 0.97f)
        assertTrue("no edge", top.zipWithNext().all { (a, b) -> kotlin.math.abs(b - a) < 0.05f })
    }
    @Test fun inLight() = check(false)
    @Test fun inDark() = check(true)
    /** Images above a message box stand on the fade, which has ended where the box begins (openspec one-job-line). */
    @Test fun aboveTheBox() {
        rule.setContent { PiTheme(dark = false) {
            ground = MaterialTheme.colorScheme.background.toArgb()
            PiFloatingPage(modifier = Modifier.testTag("page"), top = { }, dock = { androidx.compose.foundation.layout.Column { Box(Modifier.height(88.dp)); Box(Modifier.piDockBox().fillMaxWidth().height(62.dp)) } }) { space ->
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = space) { items(60) { Box(Modifier.fillMaxWidth().height(40.dp).background(Color.Red)) } }
            }
        } }
        rule.runOnIdle { runBlocking { list.scrollToItem(20, 13) } }
        val all = lines(); val end = all.size
        assertTrue("nothing behind the box", all.takeLast(px(60f)).all { it < 0.02f })
        assertTrue("untouched above the fade", all[end - px(150f + 34f)] > 0.97f)
        val images = all.subList(end - px(150f), end - px(62f)); assertTrue("it shows between the images", images[images.size / 3] in 0.15f..0.9f)
        assertTrue("no edge", all.takeLast(px(182f)).zipWithNext().all { (a, b) -> kotlin.math.abs(b - a) < 0.12f })
    }
}

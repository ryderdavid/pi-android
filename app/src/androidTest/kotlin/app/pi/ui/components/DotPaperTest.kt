package app.pi.ui.components

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The dots of Research belong to what scrolls, and go out with it (openspec tabs-on-the-page). */
@RunWith(AndroidJUnit4::class)
class DotPaperTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    /** A phone with three buttons draws a strip behind them, over the very places that are looked at here. */
    @Before fun withoutSystemBars() = rule.runOnUiThread { WindowCompat.getInsetsController(rule.activity.window, rule.activity.window.decorView).hide(WindowInsetsCompat.Type.systemBars()) }
    private var ground = 0

    private fun show(dots: Boolean, dark: Boolean = true, content: @Composable () -> Unit) = rule.setContent {
        PiTheme(dark = dark) { ground = MaterialTheme.colorScheme.background.toArgb(); CompositionLocalProvider(LocalDotPaper provides dots) { Box(Modifier.fillMaxSize().testTag("all")) { content() } } }
    }
    private fun picture(): Bitmap { rule.waitForIdle(); return rule.onNodeWithTag("all").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false) }
    private fun off(a: Int, b: Int) = listOf(16, 8, 0).maxOf { abs((a shr it and 255) - (b shr it and 255)) }
    private val gap get() = (22 * rule.density.density).roundToInt()

    /** Whether the column of pixels through the first dots has one at [y], give or take the edge of a dot. */
    private fun dots(p: Bitmap, rows: IntRange): List<Int> { val x = (p.width % gap) / 2 + gap; return rows.filter { y -> off(p.getPixel(x, y), ground) > 12 && off(p.getPixel(x, y - 1), ground) <= 12 } }
    private val list = LazyListState()
    @Composable private fun Page() = PiFloatingPage(top = { Box(Modifier.height(113.dp)) }, dock = { Box(Modifier.fillMaxWidth().height(97.dp)) }, under = 31.dp) { space ->
        PiScrollingPaper(list)
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = space) { items(60, key = { it }) { Box(Modifier.fillMaxWidth().height(70.dp)) } }
    }
    private fun px(dp: Int) = (dp * rule.density.density).roundToInt()

    @Test fun theyGoWithTheRows() {
        show(true) { Page() }
        val middle = px(260)..px(480); val before = dots(picture(), middle)
        assertTrue("there are dots: $before", before.size >= 8); assertTrue(before.zipWithNext().all { (a, b) -> b - a == gap })
        val way = px(7)
        rule.runOnIdle { runBlocking { assertEquals(way.toFloat(), list.scrollBy(way.toFloat()), 0.5f) } }
        val after = dots(picture(), middle.first - way..middle.last - way)
        assertEquals(before.map { it - way }, after)
        // And over many rows, when none of the first is there any more.
        repeat(30) { rule.runOnIdle { runBlocking { list.scrollBy(px(40).toFloat()) } }; picture() }
        val gone = way + 30 * px(40)
        assertEquals((before.first() - gone).mod(gap), dots(picture(), middle).first().mod(gap))
    }
    @Test fun theyGoOutWithTheRows() {
        show(true, dark = false) { Page() }
        val p = picture()
        // Under the box, and behind the clock, is only the page.
        for (y in (0 until px(20)) + (p.height - px(30) until p.height)) for (x in 0 until p.width step 2) assertTrue("plain at $x,$y", off(p.getPixel(x, y), ground) <= 1)
    }
    @Test fun withoutAListTheyStand() { show(true) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { PiScrollingPaper() } }; assertEquals(gap / 2, dots(picture(), 1..px(200)).first() + rule.density.density.roundToInt(), 2) }
    private fun assertEquals(a: Int, b: Int, room: Int) = assertTrue("$b, not $a", abs(a - b) <= room)
    @Test fun contentIsGoneBelowTheBox() {
        show(true) { PiFloatingPage(top = { }, dock = { Box(Modifier.fillMaxWidth().height(97.dp)) }, under = 31.dp) { Box(Modifier.fillMaxSize().background(Color.Red)) } }
        val p = picture(); val bottom = p.height - (30 * rule.density.density).toInt()
        for (y in bottom until p.height) for (x in 0 until p.width step 3) assertTrue(android.graphics.Color.red(p.getPixel(x, y)) < 90)
        assertEquals(Color.Red.toArgb(), p.getPixel(p.width / 2, p.height / 2))
    }
    @Test fun noOtherPlaceHasThem() { show(false) { Page() }; val p = picture(); for (y in 0 until p.height step 2) for (x in 0 until p.width step 2) assertTrue("$x,$y of ${p.width}x${p.height}: ${Integer.toHexString(p.getPixel(x, y))} on ${Integer.toHexString(ground)}", off(p.getPixel(x, y), ground) <= 1) }
}

package app.pi.ui.components

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

/** The page of Research and its fades are one sheet of dot paper (openspec dot-paper-research). */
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

    /** Every place where a dot belongs has one, all are alike, and nothing else differs from the page. */
    private fun grid(p: Bitmap) {
        val x0 = (p.width % gap) / 2; val r = rule.density.density.toInt() + 2; val dot = p.getPixel(x0 + gap, gap / 2 + gap)
        assertTrue("there are dots", off(dot, ground) > 5)
        for (y in 0 until p.height) for (x in 0 until p.width) {
            val dx = ((x - x0).mod(gap)).let { minOf(it, gap - it) }; val dy = (y - gap / 2).mod(gap).let { minOf(it, gap - it) }
            if (dx == 0 && dy == 0) assertTrue("dot at $x,$y", off(p.getPixel(x, y), dot) <= 3)
            else if (dx > r || dy > r) assertTrue("plain at $x,$y", off(p.getPixel(x, y), ground) <= 1)
        }
    }
    @Composable private fun Page() = PiFloatingPage(top = { Box(Modifier.height(113.dp)) }, dock = { Box(Modifier.fillMaxWidth().height(97.dp)) }, under = 31.dp) { }

    @Test fun fadesOverAnEmptyPageCannotBeSeen() { show(true) { Page() }; grid(picture()) }
    @Test fun inLightToo() { show(true, dark = false) { Page() }; grid(picture()) }
    @Test fun theEdgeOfAChatToo() { show(true) { Box(Modifier.fillMaxSize().piPage(MaterialTheme.colorScheme.background)) { PiChatEdge(117.dp, MaterialTheme.colorScheme.background, clock = 41.dp) } }; grid(picture()) }

    @Test fun twoPanesShowOneGridThatStands() {
        var wide by mutableStateOf(101)
        show(true) { Row { Box(Modifier.width(wide.dp).fillMaxHeight()) { Page() }; Box(Modifier.weight(1f).fillMaxHeight()) { Page() } } }
        grid(picture()); rule.runOnIdle { wide = 153 }; grid(picture())
    }
    @Test fun contentIsGoneBelowTheBox() {
        show(true) { PiFloatingPage(top = { }, dock = { Box(Modifier.fillMaxWidth().height(97.dp)) }, under = 31.dp) { Box(Modifier.fillMaxSize().background(Color.Red)) } }
        val p = picture(); val bottom = p.height - (30 * rule.density.density).toInt()
        for (y in bottom until p.height) for (x in 0 until p.width step 3) assertTrue(android.graphics.Color.red(p.getPixel(x, y)) < 90)
        assertEquals(Color.Red.toArgb(), p.getPixel(p.width / 2, p.height / 2))
    }
    @Test fun noOtherPlaceHasThem() { show(false) { Page() }; val p = picture(); for (y in 0 until p.height step 2) for (x in 0 until p.width step 2) assertTrue("$x,$y of ${p.width}x${p.height}: ${Integer.toHexString(p.getPixel(x, y))} on ${Integer.toHexString(ground)}", off(p.getPixel(x, y), ground) <= 1) }
}

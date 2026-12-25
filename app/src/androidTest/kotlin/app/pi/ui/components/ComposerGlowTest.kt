package app.pi.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Nothing falls below a message box, where the keyboard is (openspec composer-without-glow). */
@RunWith(AndroidJUnit4::class)
class ComposerGlowTest {
    @get:Rule val rule = createComposeRule()

    @Test fun thePageBelowKeepsItsColourAndTheShadowIsNeutral() {
        var dark by mutableStateOf(true); var focused by mutableStateOf(true); var busy by mutableStateOf(false)
        rule.setContent {
            PiTheme(dark = dark) {
                Box(Modifier.testTag("page").background(MaterialTheme.colorScheme.background).padding(40.dp).width(240.dp)) {
                    PiComposerShell(focused = focused, busy = busy) { Box(Modifier.fillMaxWidth().height(80.dp)) }
                }
            }
        }
        for (d in listOf(true, false)) for ((f, b) in listOf(true to false, true to true, false to false)) {
            dark = d; focused = f; busy = b
            rule.waitForIdle()
            val at = rule.density.density
            val image = rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            fun colour(x: Float, y: Float) = image.getPixel((x * at).toInt(), (y * at).toInt()).let { listOf(Color.red(it), Color.green(it), Color.blue(it)) }
            val page = colour(2f, 2f)
            fun off(c: List<Int>) = c.zip(page).maxOf { (a, p) -> abs(a - p) }
            for (y in listOf(122f, 125f, 130f)) assertTrue("below, dark=$d focused=$f busy=$b: ${colour(160f, y)} on $page", off(colour(160f, y)) <= 1)
            val above = colour(160f, 38f)
            assertTrue("above it is only darker: $above on $page", above.zip(page).all { (a, p) -> a <= p + 1 })
            if (!d) assertTrue("the shadow is there", off(above) >= 3)
        }
    }
}

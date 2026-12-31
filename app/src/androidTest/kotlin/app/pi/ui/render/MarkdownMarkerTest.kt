package app.pi.ui.render

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MarkdownMarkerTest {
    @get:Rule val rule = createComposeRule()

    @Test fun bulletTracksFirstLineInk() {
        val markdown = mutableStateOf("- the violin")
        rule.setContent {
            PiTheme(dark = false) {
                Column(Modifier.width(220.dp).background(Color.White).testTag("list")) {
                    PiMarkdownText(markdown.value)
                }
            }
        }
        for (item in listOf("- the violin", "- **The best ones:** with more words to wrap onto a second line")) {
            rule.runOnIdle { markdown.value = item }
            val image = rule.onNodeWithTag("list").captureToImage().asAndroidBitmap()
            val split = with(rule.density) { 15.dp.roundToPx() }
            fun firstInkCenter(columns: IntRange): Float {
                val ink = (0 until image.height).filter { y ->
                    columns.any { x -> android.graphics.Color.red(image.getPixel(x, y)) < 190 }
                }
                val last = ink.zipWithNext().firstOrNull { (a, b) -> b - a > 2 }?.first ?: ink.last()
                return (ink.first() + last) / 2f
            }
            assertEquals(item, firstInkCenter(split until image.width), firstInkCenter(0 until split),
                with(rule.density) { 1.5.dp.toPx() })
        }
    }
}

package app.pi.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.studio.agent.AgentBlock
import app.pi.studio.agent.AgentMessage
import app.pi.studio.agent.AgentMessageView
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiTypographyProfile
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** Text sits where it should in every typeface and size (openspec share-composer-parts), measured from what is drawn. */
@RunWith(AndroidJUnit4::class)
class PiComposerPartsTest {
    @get:Rule val rule = createComposeRule()
    private data class Look(val font: String, val scale: Float, val density: String = PiTypographyProfile.COMFORTABLE)
    private val looks = listOf("sans", "system").flatMap { f -> listOf(0.9f, 1f, 1.3f).map { Look(f, it) } }
    // Dark on plain, so that ink is easy to tell from paper.
    private val paper = PiPalette.Light.copy(pageBg = Color(0xFFFDF6E3), cardBg = Color(0xFFF5EED8), borderMuted = Color(0xFFDCD3B5))

    /** The first and last row of text between [from] and [to] of the width, in pixels. */
    private fun ink(b: Bitmap, from: Float, to: Float): IntRange {
        fun dark(x: Int, y: Int): Boolean { val p = b.getPixel(x, y); return (android.graphics.Color.red(p) + android.graphics.Color.green(p) + android.graphics.Color.blue(p)) < 640 }
        val rows = (b.height / 12 until b.height - b.height / 12).filter { y -> ((b.width * from).toInt() until (b.width * to).toInt()).any { dark(it, y) } }
        return rows.first()..rows.last()
    }
    private fun save(b: Bitmap, name: String) =
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "parts-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test fun oneLineIsCentredOnTheButtonAndMoreLinesEndAtIt() {
        var look by mutableStateOf(looks[0]); var text by mutableStateOf("")
        rule.setContent {
            key(look, text) {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, look.scale)) {
                    PiTheme(dark = false, palette = paper, typographyProfile = PiTypographyProfile.build(density = look.density, proseFont = look.font)) {
                        Box(Modifier.width(380.dp).background(paper.pageBg).padding(20.dp)) {
                            PiComposerShell(focused = false, busy = false, modifier = Modifier.testTag("box")) {
                                PiComposerField(text, {}, "xoxoxoxo") { PiComposerSendButton(ready = false, label = "Send", onSend = {}, modifier = Modifier.testTag("send")) }
                            }
                        }
                    }
                }
            }
        }
        val wrong = mutableListOf<String>()
        for (l in looks) for (t in listOf("", "xoxoxoxo", "xoxo\nxoxo\nxoxo")) {
            look = l; text = t; rule.waitForIdle()
            val shot = rule.onNodeWithTag("box").captureToImage().asAndroidBitmap(); val px = rule.density.density
            val box = rule.onNodeWithTag("box").getBoundsInRoot(); val send = rule.onNodeWithTag("send").getBoundsInRoot()
            val centre = ((send.top + send.bottom) / 2 - box.top).value * px
            val lines = ink(shot, 0.05f, 0.4f)
            save(shot, "${l.font}-${l.scale}-${t.count { it == '\n' }}${if (t.isEmpty()) "hint" else ""}")
            if ('\n' !in t) {
                // x and o have no ascenders: their middle lies a little below the middle of the line.
                val off = ((lines.first + lines.last) / 2f - centre) / px
                if (abs(off - 1f) > 2f) wrong += "$l '${t.take(4)}' is $off dp from the button's middle"
            } else {
                val above = lines.first / px; val below = (shot.height - lines.last) / px
                if (above < 10 || below < 10 || abs(above - below) > 6f) wrong += "$l three lines: $above dp above, $below dp below"
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun aBubbleHasTheSameSpaceAboveAndBelowItsText() {
        var look by mutableStateOf(looks[0]); var mine by mutableStateOf(true)
        rule.setContent {
            key(look, mine) {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, look.scale)) {
                    PiTheme(dark = false, palette = paper, typographyProfile = PiTypographyProfile.build(density = look.density, proseFont = look.font)) {
                        Box(Modifier.width(380.dp).background(paper.pageBg)) {
                            Box(Modifier.testTag("bubble")) {
                                AgentMessageView(AgentMessage(id = "m", role = if (mine) "user" else "agent", blocks = listOf(AgentBlock(kind = "text", text = "HxoH xoxo Hxoxo xoxo Hxoxo xoxo xoxo Hxoxo xoxo xoxo Hxox xoxo xoxo Hxo Hxoxo HxH"))),
                                    busy = false, onAnswer = { _, _, _ -> }, onOpenRakazo = {})
                            }
                        }
                    }
                }
            }
        }
        val wrong = mutableListOf<String>()
        for (l in looks) for (m in listOf(true, false)) {
            look = l; mine = m; rule.waitForIdle()
            val shot = rule.onNodeWithTag("bubble").captureToImage().asAndroidBitmap(); val px = rule.density.density
            val lines = ink(shot, 0.2f, 0.6f)
            val above = lines.first / px; val below = (shot.height - 1 - lines.last) / px
            if (abs(above - below) > 3f) wrong += "$l ${if (m) "owner" else "agent"}: $above dp above, $below dp below"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}

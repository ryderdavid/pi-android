package app.pi.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.models.ModelPill
import app.pi.ui.theme.PiContrast
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** The light composer keeps the header's paper tint (openspec keep-composer-theme-tint). */
@RunWith(AndroidJUnit4::class)
class ComposerThemeTintTest {
    @get:Rule val rule = createComposeRule()

    private data class Paper(val name: String, val page: Color, val card: Color, val border: Color)

    private val papers = listOf(
        Paper("solarized", Color(0xFFFDF6E3), Color(0xFFF5EED8), Color(0xFFDCD3B5)),
        Paper("gruvbox", Color(0xFFFBF1C7), Color(0xFFF9F5D7), Color(0xFFD5C4A1)),
    )

    @Test fun lightComposerMatchesHeaderAndKeepsATintedSheen() {
        var paper by mutableStateOf(papers.first())
        var folded by mutableStateOf(false)
        rule.setContent {
            PiTheme(
                dark = false,
                palette = PiPalette.Light.copy(pageBg = paper.page, cardBg = paper.card, borderMuted = paper.border),
            ) {
                Column(
                    Modifier.testTag("root").background(paper.page).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(40.dp),
                ) {
                    Box(Modifier.testTag("header")) {
                        FloatingTopCapsule(scrolled = false) { Box(Modifier.fillMaxWidth().height(42.dp)) }
                    }
                    Box(Modifier.testTag("composer")) { ComposerUnderTest(folded) }
                }
            }
        }

        val failures = mutableListOf<String>()
        for (p in papers) for (isFolded in listOf(false, true)) {
            paper = p
            folded = isFolded
            rule.waitForIdle()
            val label = "${p.name}-${if (isFolded) "folded" else "expanded"}"
            save(rule.onNodeWithTag("root").captureToImage().asAndroidBitmap(), label)
            val density = rule.density.density
            val header = rule.onNodeWithTag("header").captureToImage().asAndroidBitmap()
            val composer = rule.onNodeWithTag("composer").captureToImage().asAndroidBitmap()
            // Mid-height, just inside the left edge: below the sheen and clear of any content.
            val inset = (4 * density).toInt()
            val headerBody = header.getPixel(inset, (header.height * 0.46f).toInt())
            val body = composer.getPixel(inset, (composer.height * 0.46f).toInt())
            // Under the 2.5 dp edge highlight, inside the sheen and above the text.
            val sheen = composer.getPixel(composer.width / 2, (5 * density).toInt())
            val line = "$label header=${hex(headerBody)} body=${hex(body)} sheen=${hex(sheen)}"
            android.util.Log.i("ComposerThemeTint", line)
            if (channels(headerBody).zip(channels(body)).any { (a, b) -> abs(a - b) > 2 }) failures += "body differs: $line"
            // The sheen may approach the header's page-tinted white, never go past it to pure white.
            val tintedWhite = PiContrast.toRgb(PiContrast.mixOklab(Color.White, p.page, 0.30f))
            if (channels(sheen)[2] > tintedWhite.b) failures += "sheen is bleached: $line"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @androidx.compose.runtime.Composable
    private fun ComposerUnderTest(folded: Boolean) {
        Composer(
            draft = "",
            onDraftChange = {},
            thinkingLevel = "off",
            streaming = false,
            canFollowUp = false,
            canSteer = false,
            model = ModelPill("model", "model", "anthropic"),
            onOpenModel = {},
            onCycleModel = {},
            onCycleThinking = {},
            onPickThinking = {},
            onOpenPalette = {},
            onOpenBash = {},
            onOpenBashExcluded = {},
            onOpenMention = {},
            onPickAttachment = {},
            contextUsage = null,
            onOpenContext = {},
            canClear = false,
            onClear = {},
            onSteer = {},
            onFollowUp = {},
            onSend = {},
            onStop = {},
            folded = folded,
        )
    }

    private fun channels(p: Int) = listOf((p shr 16) and 255, (p shr 8) and 255, p and 255)
    private fun hex(p: Int) = "#%06X".format(p and 0xFFFFFF)

    private fun save(bitmap: Bitmap, name: String) {
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null) ?: return
        File(dir, "tint-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

package app.pi.studio

import android.graphics.Bitmap
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import app.pi.ui.theme.PiTypographyProfile
import java.io.File

/** Solarized with the phone's own font, as on the owner's phone and in the mocks. */
@Composable
internal fun OwnersTheme(dark: Boolean, content: @Composable () -> Unit) {
    val s = PiThemeStudio.masterPresets.first { it.id == "solarized" }
    PiTheme(dark = dark, palette = PiThemeStudio.synthesize(s.canvasFor(dark), s.accentHue), typographyProfile = PiTypographyProfile.build(proseFont = PiTypographyProfile.FONT_SYSTEM), content = content)
}

/** The screen as it is, and the place of everything with a tag, in files/boards: what `design_board` compare needs. Also what stands in sheets. */
internal fun keepBoardPicture(rule: ComposeTestRule, window: View, name: String, /** The board's names for the nth part with a tag. */ names: Map<String, List<String>> = emptyMap()) {
    val on = InstrumentationRegistry.getInstrumentation(); val density = on.targetContext.resources.displayMetrics.density
    rule.waitForIdle(); Thread.sleep(1200); rule.waitForIdle()
    val wide = on.targetContext.resources.configuration.screenWidthDp; val dir = File(on.targetContext.filesDir, "boards").apply { mkdirs() }
    val shot = on.uiAutomation.takeScreenshot(); File(dir, "$name-$wide.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val bars = ViewCompat.getRootWindowInsets(window)!!.getInsets(WindowInsetsCompat.Type.systemBars())
    val parts = ArrayList<String>(); val nth = HashMap<String, Int>()
    fun walk(n: SemanticsNode) {
        val raw = n.config.getOrNull(SemanticsProperties.TestTag); val tag = names[raw]?.let { it.getOrNull(nth.merge(raw!!, 1, Int::plus)!! - 1) } ?: raw; val at = n.positionOnScreen
        if (tag != null && n.size.height > 0) parts += """{"id":"${tag.replace("\"", "")}","x":${at.x / density},"y":${at.y / density},"w":${n.size.width / density},"h":${n.size.height / density}}"""
        n.children.forEach(::walk)
    }
    rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach(::walk)
    File(dir, "$name-$wide.json").writeText("""{"width":${shot.width / density},"height":${shot.height / density},"top":${bars.top / density},"bottom":${bars.bottom / density},"parts":[${parts.joinToString(",")}]}""")
}

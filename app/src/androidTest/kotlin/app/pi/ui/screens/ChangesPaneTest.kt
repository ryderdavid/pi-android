package app.pi.ui.screens

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.i18n.AppLanguage
import app.pi.i18n.PiLocale
import app.pi.studio.changes.*
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import app.pi.ui.theme.PiTypographyProfile
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiTwoPane
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ChangesPaneTest {
    @get:Rule val rule = createComposeRule()
    private val state = ChangesState("lab")
    private val items = listOf(
        Change("one", "inline-files", "Files for the assistant", "pi-android", "installed", needs = 1, request = "Try sharing two files", version = "124", landed = 1796100000000, planned = 1796000000000, events = listOf(Event("124", "phone", 1796200000000)), built = true, installed = true, required = listOf("phone"), verified = listOf("phone"), left = listOf("check", "archive")),
        Change("two", "copy", "Following another copy", "voicebar", "main"),
        Change("three", "quotes", "Quotes in the box", "pi-android", "work", done = 3, total = 5),
        Change("four", "old", "Old plan", "other", "planned", folded = "quiet"),
    )
    private fun show(wide: Boolean, dark: Boolean, scale: Float) {
        state.page = ChangePage(needs = 1, items = items, total = items.size)
        rule.setContent {
            val config = Configuration(LocalConfiguration.current).apply { screenWidthDp = if (wide) 840 else 390 }
            val density = LocalDensity.current.density * LocalConfiguration.current.screenWidthDp / config.screenWidthDp
            CompositionLocalProvider(LocalConfiguration provides config, LocalDensity provides Density(density, scale)) {
                val palette = if (dark) PiPalette.Dark else PiThemeStudio.synthesize(
                    PiThemeStudio.allLightCanvases.first { it.id == "solarized-light" }, 230.0,
                )
                PiTheme(dark, palette, PiTypographyProfile.Default.copy(proseFont = "system", codeFont = "geist_mono")) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("screen")) {
                        PiTwoPane(state.selected != null, list = { ChangeLine(state, 0.dp, it, {}, { _, _ -> }) }, detail = { mod ->
                            Box(mod.testTag("detail")) { if (state.selected != null) ChangePath(items.first()) {} }
                        })
                    }
                }
            }
        }
    }
    private fun shot(label: String) {
        val image = rule.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.filesDir, "changes-$label.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun phoneFilterAndBack() {
        show(false, false, 1f)
        rule.onNodeWithTag("changes-needs").assertHeightIsAtLeast(48.dp).assertHasClickAction()
        rule.onNodeWithTag("change-four").assertDoesNotExist()
        shot("open")
        rule.onNodeWithTag("change-one").performClick()
        rule.onNodeWithTag("detail").assertIsDisplayed()
        rule.onNodeWithTag("changes-list").assertDoesNotExist()
        rule.runOnIdle { assertTrue(state.back()) }
        rule.onNodeWithTag("changes-needs").performClick()
        rule.runOnIdle { assertEquals("needs", state.filter.scope); state.page = ChangePage() }
        rule.onNodeWithTag("changes-open").performClick()
        rule.runOnIdle { assertEquals(Filter(), state.filter) }
    }
    @Test fun bothPanesDark() {
        show(true, true, 1f)
        rule.onNodeWithTag("change-one").performClick()
        rule.onNodeWithTag("detail").assertIsDisplayed()
        rule.onNodeWithTag("change-one").assertIsDisplayed()
        shot("wide")
    }
    @Test fun chineseLargeType() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val original = PiLocale.language
        try {
            rule.runOnIdle { PiLocale.setLanguage(context, AppLanguage.ZhCn) }
            show(false, true, 1.4f)
            rule.onNodeWithText("需要你", substring = true).assertIsDisplayed()
            rule.onNodeWithTag("change-one").assertHeightIsAtLeast(48.dp)
            shot("large")
        } finally { rule.runOnIdle { PiLocale.setLanguage(context, original) } }
    }
}
